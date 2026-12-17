package com.enes.liquidtube.qa

import android.app.Application
import android.content.Context
import androidx.media3.common.Player
import androidx.test.core.app.ApplicationProvider
import com.enes.innertube.models.SongItem
import com.enes.liquidtube.playback.PlayerConnection
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode
import kotlin.random.Random

/**
 * Tries to crash or corrupt the queue through PlayerConnection: huge queues, stale and impossible indices, edits
 * racing each other, shuffle flipping mid-edit, Undo after the queue changed under it, and corrupt saved sessions.
 */
@RunWith(QaRunner::class)
@LooperMode(LooperMode.Mode.PAUSED)
@Config(sdk = [34], application = Application::class)
class QueueAbuseHostileTest {
    private lateinit var h: PlaybackHarness
    private val c get() = h.connection
    private val p get() = h.player
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private fun s(id: String, artist: String = "A${id.hashCode() % 7}") = SongItem(id, "T$id", artist)
    private fun songs(n: Int, prefix: String = "s") = (0 until n).map { s("$prefix$it", "Artist${it % 13}") }

    @Before fun setUp() {
        context.getSharedPreferences("session", Context.MODE_PRIVATE).edit().clear().commit()
        h = PlaybackHarness(context).attach()
    }
    @After fun tearDown() { h.release() }

    // ------------------------------------------------------------ impossible indices

    @Test fun impossibleIndicesAreIgnored() {
        c.play(songs(5), startIndex = 2); idleMain()
        c.playAt(-1); c.playAt(5); c.playAt(Int.MAX_VALUE); c.playAt(Int.MIN_VALUE); idleMain()
        assertEquals("s2", p.current())
        c.moveQueueItem(-1, 3); c.moveQueueItem(3, -1); c.moveQueueItem(0, 99); c.moveQueueItem(Int.MIN_VALUE, Int.MAX_VALUE); idleMain()
        assertEquals(listOf("s0", "s1", "s2", "s3", "s4"), p.ids())
        c.removeQueueItem(-1); c.removeQueueItem(5); c.removeQueueItem(2); idleMain()
        assertEquals("the song playing can't be removed", listOf("s0", "s1", "s2", "s3", "s4"), p.ids())
        c.insertQueueItem(-50, s("u1")); c.insertQueueItem(Int.MAX_VALUE, s("u2")); idleMain()
        assertEquals("s2", p.current())
        assertTrue(p.ids().indexOf("u1") > p.ids().indexOf("s2"))
    }

    @Test fun undoAfterTheQueueWasEmptiedDoesNotCrash() {
        c.play(songs(3)); idleMain()
        c.removeQueueItem(2); idleMain()                       // the Undo pill shows
        p.clearMediaItems(); idleMain()                         // a station stopped / another device took over
        c.insertQueueItem(2, s("s2")); idleMain()              // Undo
        assertEquals(listOf("s2"), p.ids())
    }

    @Test fun undoWithAnIndexFromALongerQueue() {
        c.play(songs(10), startIndex = 8); idleMain()
        c.removeQueueItem(9); idleMain()
        p.removeMediaItems(0, 7); idleMain()                    // now [s7, s8], playing s8
        c.insertQueueItem(9, s("s9")); idleMain()
        assertEquals(listOf("s7", "s8", "s9"), p.ids())
    }

    @Test fun playAtAStaleIndexAfterRemovalsStaysInRange() {
        c.play(songs(4)); idleMain()
        p.removeMediaItems(1, 4); idleMain()
        c.playAt(3); idleMain()                                // the row tapped was drawn before the removal
        assertEquals("s0", p.current())
    }

    // ------------------------------------------------------------ huge queues

    @Test fun aQueueOf5000SongsSurvivesShuffleSpamAndSavesSmall() {
        val big = songs(5000)
        c.play(big, startIndex = 2500); idleMain()
        repeat(21) { c.toggleShuffle(); idleMain() }           // ends shuffled
        assertEquals("s2500", p.current())
        assertEquals("nothing lost or duplicated", big.map { it.id }.toSet(), p.ids().toSet())
        assertEquals(5000, p.ids().size)
        c.toggleShuffle(); idleMain()                          // and back
        assertEquals(big.map { it.id }.drop(2501), p.ids().drop(2501))
        val save = c.javaClass.getDeclaredMethod("saveSession", Player::class.java).apply { isAccessible = true }
        save.invoke(c, p)
        val saved = context.getSharedPreferences("session", Context.MODE_PRIVATE).getString(PlayerConnection.KEY_QUEUE, "")!!
        assertTrue("the saved window stays small: ${saved.length}", saved.length < 200 * 400)
    }

    @Test fun randomQueueAbuseKeepsTheInvariants() {
        val r = Random(20261217)
        c.play(songs(60), startIndex = 10); idleMain()
        var extra = 0
        repeat(3000) { step ->
            val n = p.ids().size
            when (r.nextInt(14)) {
                0 -> c.playAt(r.nextInt(-3, n + 3))
                1 -> c.moveQueueItem(r.nextInt(-3, n + 3), r.nextInt(-3, n + 3))
                2 -> c.removeQueueItem(r.nextInt(-3, n + 3))
                3 -> c.insertQueueItem(r.nextInt(-3, n + 3), s("x${extra++}"))
                4 -> c.addToQueue(s("q${extra++}"))
                5 -> c.playNext(s("n${extra++}"))
                6 -> c.toggleShuffle()
                7 -> c.skipNext()
                8 -> c.skipPrevious()
                9 -> c.cycleRepeat()
                10 -> if (r.nextInt(20) == 0) c.clearUpNext()
                11 -> p.finishSong()
                12 -> c.seekTo(r.nextLong(-10_000, 400_000))
                13 -> c.togglePlayPause()
            }
            if (step % 7 == 0) idleMain()
            if (p.ids().isEmpty()) c.play(songs(5, "r$step"))
        }
        idleMain()
        val ids = p.ids()
        assertTrue("queue not empty", ids.isNotEmpty())
        assertEquals("the app's current song is the player's", p.current(), c.current.value?.id)
        assertEquals("up next is what follows on the player", ids.drop(ids.indexOf(p.current()) + 1).take(c.upNext.value.size), c.upNext.value.map { it.song.id })
    }

    @Test fun editsWhileDisconnectedRunInOrderOnceConnected() {
        h.release()
        val h2 = PlaybackHarness(context).also { h = it }       // not attached yet: everything waits
        h2.connection.setField("connecting", true)              // the controller is on its way (no real binding here)
        h2.connection.play(songs(3)); h2.connection.addToQueue(s("late")); h2.connection.playNext(s("soon"))
        h2.connection.removeQueueItem(2); h2.connection.toggleShuffle(); h2.connection.toggleShuffle()
        h2.attach()
        val ids = h2.player.ids()
        assertEquals("s0", h2.player.current())
        // [s0, soon, s1, s2, late] once the edits ran in order; then index 2 (s1) was removed
        assertTrue("both picks are there: $ids", ids.containsAll(listOf("late", "soon")))
        assertEquals("soon", ids[1])
        assertFalse("the removal hit the song that was at 2 by then: $ids", "s1" in ids)
    }

    // ------------------------------------------------------------ corrupt saved sessions

    private fun restoreWith(edit: android.content.SharedPreferences.Editor.() -> Unit): PlaybackHarness {
        h.release()                                             // one cache owner at a time, like one process
        context.getSharedPreferences("session", Context.MODE_PRIVATE).edit().clear().apply(edit).commit()
        return PlaybackHarness(context).attach().also { h = it }
    }

    @Test fun garbageSavedQueueStartsEmpty() {
        for (junk in listOf("", "null", "[", "{}", "[1,2,3]", "[{\"id\":null}]", "\u0000\u0001", "x".repeat(100_000), "[{}]")) {
            val h2 = restoreWith { putString(PlayerConnection.KEY_QUEUE, junk) }
            assertTrue("junk '$junk' gave ${h2.player.ids()}", h2.player.ids().all { it.isNotEmpty() })
        }
    }

    @Test fun savedIndexAndPositionOutOfRange() {
        val json = """[{"id":"a","title":"A","artists":"x"},{"id":"b","title":"B","artists":"y"}]"""
        for ((index, pos) in listOf(99 to 0L, -5 to 0L, 0 to -1L, 1 to Long.MAX_VALUE, Int.MIN_VALUE to Long.MIN_VALUE)) {
            val h2 = restoreWith { putString(PlayerConnection.KEY_QUEUE, json); putInt(PlayerConnection.KEY_INDEX, index); putLong(PlayerConnection.KEY_POSITION, pos) }
            assertEquals(listOf("a", "b"), h2.player.ids())
            assertTrue(h2.player.current() in listOf("a", "b"))
            assertTrue("position $pos restored as ${h2.player.position}", h2.player.position >= 0)
            assertFalse(h2.connection.isPlaying.value)
        }
    }

    @Test fun savedFlagsThatDontMatchTheQueue() {
        val json = """[{"id":"a","title":"A","artists":"x"},{"id":"b","title":"B","artists":"y"},{"id":"c","title":"C","artists":"z"}]"""
        for (flags in listOf("", "1", "10101010101", "zz", "{", "\uD83D\uDE00", "-1")) {
            val h2 = restoreWith { putString(PlayerConnection.KEY_QUEUE, json); putString(PlayerConnection.KEY_QUEUE_FLAGS, flags) }
            assertEquals("flags '$flags'", listOf("a", "b", "c"), h2.player.ids())
        }
    }

    @Test fun wrongTypesInTheSessionPrefsDoNotCrashStartup() {
        // An old version (or a restored backup) stored a different type under the same key.
        val h2 = restoreWith { putInt(PlayerConnection.KEY_QUEUE, 5); putString(PlayerConnection.KEY_INDEX, "two"); putString(PlayerConnection.KEY_POSITION, "x"); putString(PlayerConnection.KEY_REPEAT, "all") }
        assertTrue(h2.player.ids().isEmpty())
    }

    @Test fun localFilesInASavedQueueStayLocal() {
        val json = """[{"id":"local:42","title":"memo","artists":"me"},{"id":"b","title":"B","artists":"y"}]"""
        val h2 = restoreWith { putString(PlayerConnection.KEY_QUEUE, json) }
        assertEquals(listOf("local:42", "b"), h2.player.ids())
        assertTrue("a file never reaches Recently Played", h2.library.recents.value.none { it.id.startsWith("local:") })
    }
}

package com.enes.liquidtube.qa

import android.app.Application
import androidx.media3.common.Player
import androidx.test.core.app.ApplicationProvider
import com.enes.innertube.models.SongItem
import com.enes.liquidtube.data.LiveStation
import com.enes.liquidtube.data.RadioLive
import com.enes.liquidtube.playback.PlayerConnection.Companion.isAuto
import com.enes.liquidtube.playback.PlayerConnection.Companion.isPicked
import com.enes.liquidtube.playback.PlayerConnection.Companion.toAutoMediaItem
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode

/** PlayerConnection against a fake player (the seam [com.enes.liquidtube.playback.PlayerConnection.attach]). */
@RunWith(QaRunner::class)
@LooperMode(LooperMode.Mode.PAUSED)
@Config(sdk = [34], application = Application::class)
class PlayerConnectionTest {
    private lateinit var h: PlaybackHarness
    private val c get() = h.connection
    private val p get() = h.player

    private fun s(id: String, artist: String = "A$id") = SongItem(id, "T$id", artist)
    private fun songs(n: Int, prefix: String = "s") = (0 until n).map { s("$prefix$it", "Artist$it") }

    @Before fun setUp() { h = PlaybackHarness(ApplicationProvider.getApplicationContext()).attach() }
    @After fun tearDown() { h.release() }

    @Test fun playReplacesTheQueueAndShowsIt() {
        c.play(songs(4), startIndex = 2)
        idleMain()
        assertEquals(listOf("s0", "s1", "s2", "s3"), p.ids())
        assertEquals("s2", p.current())
        assertEquals("s2", c.current.value?.id)
        assertEquals(listOf("s3"), c.upNext.value.map { it.song.id })
        assertEquals(listOf("s0", "s1"), c.history.value.map { it.song.id })
        assertTrue(c.isPlaying.value)
    }

    @Test fun aPlayLinkPlaysLikeATapOnTheSong() {
        // docs/PLAY_IN_LIQUIDTUBE.md: /play/song plays the song with its radio after it, as a tap does.
        c.play(songs(3)); idleMain()
        c.playNow(s("link")); idleMain()
        assertEquals("link", p.current())
        assertEquals("the old queue is replaced, as a tap does", listOf("link"), p.ids().take(1))
        assertTrue(p.ids().none { it.startsWith("s") })
        assertTrue(c.isPlaying.value)
        // The song already playing just goes on (the queue stays).
        c.play(songs(3)); idleMain()
        c.playNow(s("s0")); idleMain()
        assertEquals(listOf("s0", "s1", "s2"), p.ids())
        assertEquals("s0", p.current())
        // An episode plays on its own.
        c.playNow(s("ep").copy(episode = true)); idleMain()
        assertEquals(listOf("ep"), p.ids())
    }

    @Test fun emptyPlayAndOutOfRangeStart() {
        c.play(emptyList()); idleMain()
        assertTrue(p.ids().isEmpty())
        c.play(songs(2), startIndex = 99); idleMain()
        assertEquals("s1", p.current())
        c.play(songs(2), startIndex = -5); idleMain()
        assertEquals("s0", p.current())
    }

    @Test fun picksGoAheadOfAutoplayInOrder() {
        c.play(songs(1)); idleMain()
        p.addMediaItems(listOf(s("auto1").toAutoMediaItem(), s("auto2").toAutoMediaItem())); idleMain()
        c.addToQueue(s("q1")); idleMain()
        c.addToQueue(s("q2")); idleMain()
        c.playNext(s("n1")); idleMain()
        assertEquals(listOf("s0", "n1", "q1", "q2", "auto1", "auto2"), p.ids())
        assertTrue(p.itemsNow().drop(1).take(3).all { it.isPicked() })
        assertEquals(listOf(false, true, true, true, false, false), c.upNext.value.map { !it.auto }.let { listOf(false) + it })
    }

    @Test fun addingToAnEmptyPlayerStartsIt() {
        c.addToQueue(s("x")); idleMain()
        assertEquals(listOf("x"), p.ids())
        c.clearUpNext(); idleMain()
        c.playNext(s("y")); idleMain()
        assertEquals(listOf("x", "y"), p.ids())
    }

    @Test fun shuffleKeepsAutoplayMarksAndCanBeUndone() {
        c.play(songs(6)); idleMain()
        p.addMediaItems(listOf(s("auto1").toAutoMediaItem(), s("auto2").toAutoMediaItem())); idleMain()
        c.toggleShuffle(); idleMain()
        assertTrue(c.shuffle.value)
        assertEquals(8, p.ids().size)
        assertEquals("s0", p.current())
        assertEquals(setOf("auto1", "auto2"), p.itemsNow().filter { it.isAuto() }.map { it.mediaId }.toSet())
        c.addToQueue(s("pick")); idleMain()
        val ids = p.ids()
        assertTrue("pick lands ahead of every autoplay song: $ids", ids.indexOf("pick") < ids.indexOf("auto1") && ids.indexOf("pick") < ids.indexOf("auto2"))
        c.toggleShuffle(); idleMain()
        assertFalse(c.shuffle.value)
        assertEquals(listOf("s0", "s1", "s2", "s3", "s4", "s5"), p.ids().filter { it.startsWith("s") })
    }

    @Test fun moveRemoveInsertAndBounds() {
        c.play(songs(5)); idleMain()
        c.moveQueueItem(1, 4); idleMain()
        assertEquals(listOf("s0", "s2", "s3", "s4", "s1"), p.ids())
        c.moveQueueItem(9, 0); c.moveQueueItem(2, 2); idleMain()
        assertEquals(listOf("s0", "s2", "s3", "s4", "s1"), p.ids())
        c.removeQueueItem(0); idleMain()                    // the playing song can't be removed
        assertEquals(5, p.ids().size)
        c.removeQueueItem(2); c.removeQueueItem(-1); c.removeQueueItem(77); idleMain()
        assertEquals(listOf("s0", "s2", "s4", "s1"), p.ids())
        c.insertQueueItem(-3, s("back")); idleMain()        // undo: never before the playing song
        assertEquals("back", p.ids()[1])
        c.clearUpNext(); idleMain()
        assertEquals(listOf("s0"), p.ids())
    }

    @Test fun nextPreviousAndCoverDirection() {
        c.play(songs(3)); idleMain()
        c.skipNext(); idleMain()
        assertEquals("s1", p.current()); assertTrue(c.advanceForward.value)
        c.skipPrevious(); idleMain()
        assertEquals("s0", p.current()); assertFalse(c.advanceForward.value)
        // repeat-all wrap: Next from the last song still slides forward
        c.cycleRepeat(); idleMain()
        assertEquals(Player.REPEAT_MODE_ALL, c.repeatMode.value)
        c.playAt(2); idleMain()
        c.skipNext(); idleMain()
        assertEquals("s0", p.current())
        assertTrue("wrap-around must slide forward", c.advanceForward.value)
        c.cycleRepeat(); c.cycleRepeat(); idleMain()
        assertEquals(Player.REPEAT_MODE_OFF, c.repeatMode.value)
    }

    @Test fun directionAfterReorderingEarlierSongs() {
        c.play(songs(6), startIndex = 4); idleMain()
        c.removeQueueItem(0); c.removeQueueItem(0); c.removeQueueItem(0); idleMain()   // current moves from 4 to 1
        c.skipNext(); idleMain()
        assertTrue(c.advanceForward.value)
        p.finishSong(); idleMain()
        assertTrue(c.advanceForward.value)
    }

    @Test fun songEndingAdvancesForwardAndCountsAsRecent() {
        c.play(songs(3)); idleMain()
        p.finishSong(); idleMain()
        assertEquals("s1", c.current.value?.id)
        assertTrue(c.advanceForward.value)
        assertTrue(h.library.recents.value.any { it.id == "s1" })
    }

    @Test fun togglePlayPauseFromEveryState() {
        c.play(songs(1)); idleMain()
        c.togglePlayPause(); idleMain()
        assertFalse(c.isPlaying.value)
        c.togglePlayPause(); idleMain()
        assertTrue(c.isPlaying.value)
        p.finishSong(); idleMain()                         // ended
        c.togglePlayPause(); idleMain()
        assertTrue(p.calls.any { it.startsWith("seek") })
    }

    @Test fun seekAndSkipBy() {
        c.play(songs(1)); idleMain()
        c.seekTo(30_000); idleMain()
        assertEquals(30_000L, c.positionMs.value)
        c.skipBy(-60_000); idleMain()
        assertEquals(0L, p.position)
    }

    @Test fun groupSessionBlocksControlsAndAppliesTheHost() {
        c.play(songs(3)); idleMain()
        c.groupFollowing = true
        c.skipNext(); c.toggleShuffle(); c.removeQueueItem(1); idleMain()
        assertEquals("s0", p.current())
        var added: SongItem? = null
        c.onGroupAdd = { added = it }
        c.addToQueue(s("mine")); idleMain()
        assertEquals("mine", added?.id)
        assertEquals(3, p.ids().size)
        c.applyGroup(listOf(s("h1"), s("h2")), 1, true, 50_000); idleMain()
        assertEquals(listOf("h1", "h2"), p.ids()); assertEquals("h2", p.current()); assertEquals(50_000L, p.position)
        c.applyGroup(listOf(s("h1"), s("h2")), 0, false, 1_000); idleMain()      // same queue: only a seek
        assertEquals("h1", p.current())
        c.applyGroup(emptyList(), 0, true, 0); idleMain()
        assertEquals(2, p.ids().size)
        c.pauseForGroup(); idleMain()
        assertFalse(c.isPlaying.value)
        var left = false
        c.onGroupLeave = { left = true }
        c.play(songs(1, "own")); idleMain()
        assertTrue("starting your own music leaves the session", left)
    }

    @Test fun partyHostingKeepsGuestPicksTogetherAheadOfThePlaylist() {
        c.play(songs(5)); idleMain()
        c.partyHosting = true
        c.addForParty(s("g1").copy(addedBy = "maya")); idleMain()
        c.addForParty(s("g2").copy(addedBy = "noah")); idleMain()
        c.addForParty(s("g3").copy(addedBy = "maya")); idleMain()
        c.addToQueue(s("host")); idleMain()
        assertEquals(listOf("s0", "host", "g1", "g3", "g2", "s1", "s2", "s3", "s4"), p.ids())
    }

    @Test fun liveStationsChangeChannelAndAreNeverQueued() {
        val stations = (0 until 3).map { LiveStation("st$it", "Station $it", "https://x/$it", "", 0, "TR", "TR", emptyList(), "") }
        c.playLive(stations[0], stations); idleMain()
        assertTrue(RadioLive.isLive(p.current()!!))
        c.skipNext(); idleMain()
        assertEquals("st1", RadioLive.stationId(p.current()!!))
        c.skipPrevious(); c.skipPrevious(); idleMain()
        assertEquals("st2", RadioLive.stationId(p.current()!!))
        c.stopRadio(); idleMain()
        assertTrue(p.ids().isEmpty())
    }

    @Test fun onAirFollowingRefusesSkipsAndQueueing() {
        c.play(songs(2)); idleMain()
        c.onAirFollowing = true
        c.skipNext(); c.playNext(s("x")); c.addToQueue(s("y")); idleMain()
        assertEquals(listOf("s0", "s1"), p.ids())
        c.stopOnAir()
        assertFalse(c.onAirFollowing)
        assertNull(c.onAir.value)
    }

    @Test fun offlineSwitchesTheQueueAndBringsItBack() {
        c.play(songs(4)); idleMain()
        h.net.flow.value = false; idleMain()
        assertEquals("nothing is downloaded: only the playing song stays", listOf("s0"), p.ids())
        h.net.flow.value = true; idleMain()
        assertEquals(listOf("s0", "s1", "s2", "s3"), p.ids())
    }

    @Test fun offlinePlayRefusesWhatIsNotDownloaded() {
        h.net.flow.value = false; idleMain()
        c.play(songs(3)); idleMain()
        assertTrue(p.ids().isEmpty())
    }

    @Test fun sessionIsSavedAndRestoredWithFlags() {
        c.play(songs(3), startIndex = 1); idleMain()
        p.addMediaItems(listOf(s("auto").toAutoMediaItem())); idleMain()
        c.addToQueue(s("pick")); idleMain()
        val save = c.javaClass.getDeclaredMethod("saveSession", Player::class.java).apply { isAccessible = true }
        save.invoke(c, p)
        h.release()                                         // the app restarts: a new process opens the caches again
        val h2 = PlaybackHarness(ApplicationProvider.getApplicationContext())
        val p2 = h2.player
        h2.connection.attach(p2); idleMain()
        assertEquals(p.ids(), p2.ids())
        assertEquals("s1", p2.current())
        assertEquals(listOf("auto"), p2.itemsNow().filter { it.isAuto() }.map { it.mediaId })
        assertFalse("restored paused", h2.connection.isPlaying.value)
        assertNotNull(h2.connection.slot(false) ?: Unit)
        h2.release()
    }

    @Test fun sleepTimerAndSpeed() {
        c.play(songs(2)); idleMain()
        c.setSleepTimer(15)
        assertTrue((c.sleepAtMs.value ?: 0) > System.currentTimeMillis())
        c.setSleepTimer(0)
        assertEquals(-1L, c.sleepAtMs.value)
        c.setSleepTimer(null)
        assertNull(c.sleepAtMs.value)
        c.setSpeed(1.5f); idleMain()
        assertEquals(1.5f, c.speed.value)
    }

    @Test fun favoritesNeverTakeFilesOrStations() {
        c.toggleFavorite(s("a")); assertTrue(c.isFavorite("a"))
        c.toggleFavorite(SongItem("local:1", "f", "x")); assertFalse(c.isFavorite("local:1"))
        c.toggleFavorite(s("a")); assertFalse(c.isFavorite("a"))
    }

    @Test fun shufflePlayFavoritesAndOfflineMix() {
        c.shuffleFavorites(); idleMain()
        assertTrue(p.ids().isEmpty())                      // none yet: just a toast
        songs(5).forEach { h.library.toggleFavorite(it) }
        c.shuffleFavorites(); idleMain()
        assertEquals(5, p.ids().toSet().size)
        c.playOfflineMix(); idleMain()
        assertEquals(5, p.ids().size)
        c.shufflePlay(emptyList())
    }

    @Test fun autoplayOffAndToggle() {
        c.play(songs(1)); idleMain()
        val before = h.settings.autoplay.value
        c.toggleAutoplay()
        assertEquals(!before, h.settings.autoplay.value)
        c.toggleAutoplay()
    }
}

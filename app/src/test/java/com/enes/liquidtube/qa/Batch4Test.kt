package com.enes.liquidtube.qa

import android.app.Application
import androidx.media3.common.Player
import androidx.test.core.app.ApplicationProvider
import com.enes.innertube.models.SongItem
import com.enes.liquidtube.data.SearchEntry
import com.enes.liquidtube.data.SearchHistory
import com.enes.liquidtube.data.SongOrder
import com.enes.liquidtube.playback.Crossfade
import com.enes.liquidtube.playback.MediaButtons
import com.enes.liquidtube.playback.TwinMatcher
import com.enes.liquidtube.ui.components.SwipeAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.log10

/** The owner's December batch: notification buttons, studio versions, swipes, history order, A–Z, crossfade. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class Batch4Test {
    // ------------------------------------------------------------ notification Repeat button

    @Test fun repeatButtonCyclesAndSaysWhatItIs() {
        assertEquals(Player.REPEAT_MODE_ALL, MediaButtons.nextRepeat(Player.REPEAT_MODE_OFF))
        assertEquals(Player.REPEAT_MODE_ONE, MediaButtons.nextRepeat(Player.REPEAT_MODE_ALL))
        assertEquals(Player.REPEAT_MODE_OFF, MediaButtons.nextRepeat(Player.REPEAT_MODE_ONE))
        assertTrue(MediaButtons.repeat(Player.REPEAT_MODE_ONE).one)
        assertFalse(MediaButtons.repeat(Player.REPEAT_MODE_ALL).one)
        assertEquals("Repeat off", MediaButtons.repeat(Player.REPEAT_MODE_OFF).label)
        assertEquals("Repeat off", MediaButtons.repeat(99).label)
    }

    @Test fun notificationCoversAreAskedForLarge() {
        assertEquals("https://lh3.googleusercontent.com/x=w544-h544", MediaButtons.coverUrl(android.net.Uri.parse("https://lh3.googleusercontent.com/x=w60-h60")))
        assertEquals("content://media/external/audio/albumart/3", MediaButtons.coverUrl(android.net.Uri.parse("content://media/external/audio/albumart/3")))
    }

    // ------------------------------------------------------------ studio version instead of a music video

    private fun s(title: String, type: String?) = SongItem("v", title, "Artist", videoType = type)

    @Test fun musicVideosAndUploadsWantTheSongVersion() {
        assertTrue(TwinMatcher.wantsTwin(s("Song (Official Video)", "MUSIC_VIDEO_TYPE_OMV")))
        assertTrue(TwinMatcher.wantsTwin(s("Song", "MUSIC_VIDEO_TYPE_UGC")))
        assertFalse(TwinMatcher.wantsTwin(s("Song", "MUSIC_VIDEO_TYPE_ATV")))      // already the song
        assertFalse(TwinMatcher.wantsTwin(s("Song", null)))                         // unknown: left alone
        assertFalse(TwinMatcher.wantsTwin(s("Song", "MUSIC_VIDEO_TYPE_OMV").copy(episode = true)))
    }

    @Test fun intentionalVariantsAreKept() {
        val variants = listOf(
            "Song (Live)", "Song - Remix", "Song (Acoustic)", "Song (Sped Up)", "Song (Slowed + Reverb)", "Song (Nightcore)",
            "Song (Radio Edit)", "Song (Extended Version)", "Song (Cover)", "Song (Instrumental)", "Song (Karaoke)", "Song (Unplugged)",
            "Song (Session)", "Song (Demo)", "Song (Mashup)", "Şarkı (Canli)", "Şarkı (Akustik)", "Lied (Akustisch)", "Canción (En Vivo)",
            "Canción (Acústico)", "Canción (Versión)", "Şarkı (Versiyon)", "Canción (En Directo)",
        )
        for (t in variants) assertFalse(t, TwinMatcher.wantsTwin(s(t, "MUSIC_VIDEO_TYPE_OMV")))
        // the tags of the video itself are not variants
        assertTrue(TwinMatcher.wantsTwin(s("Song (Official Music Video) [4K]", "MUSIC_VIDEO_TYPE_OMV")))
    }

    // ------------------------------------------------------------ swipes both ways

    @Test fun swipeDecisions() {
        assertEquals(SwipeAction.Enqueue, SwipeAction.at(90f, 90f))
        assertEquals(SwipeAction.PlayNext, SwipeAction.at(-90f, 90f))
        assertEquals(SwipeAction.None, SwipeAction.at(89f, 90f))
        assertEquals(SwipeAction.None, SwipeAction.at(-89f, 90f))
        assertEquals(50f, SwipeAction.drag(0f, 50f, 124f, leftAllowed = false))
        assertNull("a leftward drag without Play Next scrolls", SwipeAction.drag(0f, -10f, 124f, leftAllowed = false))
        assertEquals(-124f, SwipeAction.drag(-100f, -100f, 124f, leftAllowed = true))
        assertEquals(124f, SwipeAction.drag(100f, 100f, 124f, leftAllowed = true))
        assertNull(SwipeAction.drag(0f, 10f, 124f, leftAllowed = true, rightAllowed = false))
        assertEquals(0f, SwipeAction.drag(-20f, 40f, 124f, leftAllowed = true, rightAllowed = false))    // back to rest, never past
        assertEquals(30f, SwipeAction.drag(40f, -10f, 124f, leftAllowed = false))                       // coming back from the right
    }

    // ------------------------------------------------------------ search history keeps its place

    @Test fun anEntryRisesOnlyWhenUsedAgainAndAgain() {
        val h = SearchHistory(ApplicationProvider.getApplicationContext())
        h.clear()
        listOf("c", "b", "a").forEach { h.add(SearchEntry.Query(it)) }       // a, b, c
        h.reuse(SearchEntry.Query("c"))
        assertEquals(listOf("q:a", "q:b", "q:c"), h.entries.value.map { it.key })   // once: stays
        h.reuse(SearchEntry.Query("c"))
        assertEquals("q:c", h.entries.value.first().key)                              // twice: up
        h.reuse(SearchEntry.Query("b"))
        assertEquals(listOf("q:c", "q:a", "q:b"), h.entries.value.map { it.key })
        h.reuse(SearchEntry.Query("new"))
        assertEquals("q:new", h.entries.value.first().key)                            // not there yet: on top
        assertTrue(SearchHistory.shouldRise(SearchHistory.RISE_AFTER)); assertFalse(SearchHistory.shouldRise(1))
    }

    // ------------------------------------------------------------ fast scroll for every order

    @Test fun lettersForEveryOrder() {
        val songs = listOf(SongItem("1", "Zebra", "Abba"), SongItem("2", "Apple", "Queen"), SongItem("3", "Mango", "Zara"))
        assertEquals(listOf('A', 'M', 'Z'), SongOrder.lettersFor(SongOrder.Name, SongOrder.Name.sort(songs)).map { it.first })
        assertEquals(listOf('A', 'Q', 'Z'), SongOrder.lettersFor(SongOrder.Artist, SongOrder.Artist.sort(songs)).map { it.first })
        assertTrue(SongOrder.lettersFor(SongOrder.Added, songs).isEmpty())
        assertEquals(0, SongOrder.indexAt(-1f, 100)); assertEquals(99, SongOrder.indexAt(2f, 100)); assertEquals(49, SongOrder.indexAt(0.5f, 100)); assertEquals(0, SongOrder.indexAt(0.5f, 0))
    }

    // ------------------------------------------------------------ crossfade

    @Test fun tailTakesOverOnlyWhenWarmAndLinedUp() {
        assertFalse(Crossfade.swapReady(0, 10_000, 5))                 // never started
        assertFalse(Crossfade.swapReady(1_000, 1_399, 5))              // not playing long enough: its sound may not flow yet
        assertFalse(Crossfade.swapReady(1_000, 2_000, 1))              // one lucky check
        assertTrue(Crossfade.swapReady(1_000, 1_400, 2))
    }

    @Test fun repeatOneCrossfadesIntoItself() {
        assertTrue(Crossfade.restartsItself(repeatOne = true, hasNext = true))
        assertTrue(Crossfade.restartsItself(repeatOne = false, hasNext = false))
        assertFalse(Crossfade.restartsItself(repeatOne = false, hasNext = true))
    }

    private fun db(gain: Float) = 20 * log10(gain)

    @Test fun loudnessMatchingTurnsTheLouderOneDown() {
        assertEquals(1f to 1f, Crossfade.matchGains(-6f, -6f, soundCheck = false))
        assertEquals(1f to 1f, Crossfade.matchGains(-2f, -12f, soundCheck = true))        // Sound Check already levels them
        assertEquals(1f to 1f, Crossfade.matchGains(null, -3f, soundCheck = false))       // unknown: nothing
        val (o1, i1) = Crossfade.matchGains(-12f, -6f, soundCheck = false)                  // incoming 6 dB louder
        assertEquals(1f, o1); assertEquals(-6f, db(i1), 0.01f)
        val (o2, i2) = Crossfade.matchGains(-3f, -9f, soundCheck = false)                   // outgoing louder
        assertEquals(-6f, db(o2), 0.01f); assertEquals(1f, i2)
        val (_, i3) = Crossfade.matchGains(-30f, 0f, soundCheck = false)                    // capped: a gentle correction
        assertEquals(-Crossfade.MAX_MATCH_DB, db(i3), 0.01f)
    }

    @Test fun overlapWithGainsHasNoStepsAndEndsAtFullVolume() {
        val gains = Crossfade.matchGains(-12f, -4f, soundCheck = false)
        var lastTail = 2f; var lastMain = -1f
        for (ms in 0..4_000 step 16) {
            val (tail, main) = Crossfade.overlap(ms.toLong(), 4_000, gains)
            assertTrue("tail never rises", tail <= lastTail + 1e-4f)
            assertTrue("new song never dips", main >= lastMain - 1e-4f)
            assertTrue("16 ms steps are small: ${main - lastMain}", lastMain < 0 || main - lastMain < 0.03f)
            lastTail = tail; lastMain = main
        }
        assertEquals(0f, Crossfade.overlap(0, 4_000, gains).second, 1e-6f)                 // starts silent
        assertEquals(1f, Crossfade.overlap(4_000, 4_000, gains).second, 1e-6f)             // ends at full volume: no jump after
        assertEquals(1f, Crossfade.overlap(0, 4_000, gains).first, 1e-6f)                  // outgoing starts where it was
    }
}

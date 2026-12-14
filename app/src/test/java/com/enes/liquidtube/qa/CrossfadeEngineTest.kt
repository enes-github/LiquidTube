package com.enes.liquidtube.qa

import android.app.Application
import android.os.Looper
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import com.enes.liquidtube.playback.CrossfadeEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * The two-player crossfade with fake players and a fake clock. The playing song must never be re-prepared, seeked or
 * reloaded at the crossfade start (that was the audible cut); the next song starts in the other player and the roles flip.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class CrossfadeEngineTest {
    private var clock = 0L
    private fun items(n: Int) = (1..n).map { MediaItem.Builder().setMediaId("s$it").setUri("https://x/$it").build() }
    private fun idle() = shadowOf(Looper.getMainLooper()).idle()

    private class Rig(val a: FakeQueuePlayer, val b: FakeQueuePlayer, val engine: CrossfadeEngine, val flips: MutableList<Pair<Player, Player>>, val log: MutableList<String>)

    private fun rig(fadeMs: Long = 6_000, songs: Int = 3): Rig {
        val a = FakeQueuePlayer(durationMs = 200_000); val b = FakeQueuePlayer(durationMs = 200_000)
        val flips = mutableListOf<Pair<Player, Player>>(); val log = mutableListOf<String>()
        a.setMediaItems(items(songs)); a.prepare(); a.play(); idle()
        val e = CrossfadeEngine(a, b, fadeMsFor = { fadeMs }, onFlip = { n, o -> flips += n to o }, now = { clock }, log = { log += it })
        return Rig(a, b, e, flips, log)
    }

    /** Plays [a] from [fromMs] to [toMs], ticking the engine every 16 ms like the service does. */
    private fun play(r: Rig, fromMs: Long, toMs: Long, step: Long = 16) {
        var pos = fromMs
        while (pos <= toMs) {
            (r.engine.outgoing ?: r.engine.active).let { p -> if (p === r.a || p === r.b) (p as FakeQueuePlayer).setPositionMs(pos) }
            idle(); r.engine.tick(); idle()
            clock += step; pos += step
        }
    }

    @Test fun theSongPlayingIsNeverTouchedAtTheCrossfadeStart() {
        val r = rig()
        r.a.setPositionMs(150_000); idle()
        val callsBefore = r.a.calls.toList()
        // From 10 s before the overlap (which starts at 194 s) to well into it.
        play(r, 184_000, 197_000)
        val touched = r.a.calls.drop(callsBefore.size).filter { it.startsWith("seek") || it == "prepare" || it.startsWith("setMediaItems") || it == "stop" || it.startsWith("pwr false") }
        assertTrue("the playing song was re-prepared, seeked, reloaded or paused at the crossfade start: $touched", touched.isEmpty())
        assertEquals("roles flipped once", 1, r.flips.size)
        assertSame(r.b, r.engine.active); assertSame(r.a, r.engine.outgoing)
        assertEquals("the next song plays in the other player", "s2", r.b.current())
        assertEquals("the old player still plays its own song", "s1", r.a.current())
        assertTrue("and nothing after it, so it can't move on by itself", r.a.ids() == listOf("s1"))
    }

    @Test fun outgoingFadesOneToZeroIncomingZeroToOne() {
        val r = rig(fadeMs = 6_000)
        play(r, 184_000, 194_200)
        assertTrue(r.engine.fading)
        var lastOut = 1.01f; var lastIn = -0.01f
        var t = 0L
        while (r.engine.fading && t < 8_000) {
            idle(); r.engine.tick(); idle()
            if (!r.engine.fading) break
            val o = r.a.volume; val i = r.b.volume
            assertTrue("out falls ($o after $lastOut)", o <= lastOut + 1e-4f); assertTrue("in rises", i >= lastIn - 1e-4f)
            assertTrue("old song still playing during the fade", r.a.isPlaying)
            lastOut = o; lastIn = i
            clock += 50; t += 50
        }
        assertFalse(r.engine.fading)
        assertEquals("the new song at full", 1f, r.b.volume, 0f)
        assertEquals("the old player stopped and waits as the spare", Player.STATE_IDLE, r.a.playbackState)
        assertSame(r.a, r.engine.spare)
    }

    @Test fun rolesFlipBackOnTheNextCrossfade() {
        val r = rig(songs = 4)
        play(r, 184_000, 194_500)
        while (r.engine.fading) { idle(); r.engine.tick(); clock += 50 }
        // The new song (in B) plays to its end: the next crossfade goes back to A, B untouched.
        val bCalls = r.b.calls.size
        play(r, 184_000, 194_500)
        val touched = r.b.calls.drop(bCalls).filter { it.startsWith("seek") || it == "prepare" || it.startsWith("setMediaItems") }
        assertTrue("the playing song in B untouched: $touched", touched.isEmpty())
        assertSame(r.a, r.engine.active); assertEquals("s3", r.a.current())
        assertEquals(2, r.flips.size)
    }

    @Test fun repeatOneCrossfadesIntoItselfWithoutTouchingThePlayingCopy() {
        val r = rig()
        r.a.repeatMode = Player.REPEAT_MODE_ONE; idle()
        play(r, 184_000, 195_000)
        assertSame(r.b, r.engine.active)
        assertEquals("the same song again from the top, in the other player", "s1", r.b.current())
        assertEquals(Player.REPEAT_MODE_ONE, r.b.repeatMode)
        assertEquals("the old copy no longer loops", Player.REPEAT_MODE_OFF, r.a.repeatMode)
    }

    @Test fun aSkipBeforeTheOverlapDropsThePreparedSong() {
        val r = rig()
        play(r, 186_000, 187_000)   // within the prepare lead: the spare has s2
        assertEquals("s2", r.b.current())
        r.a.seekToNextMediaItem(); idle()
        r.engine.tick(); idle()
        assertTrue("the spare is cleared", r.b.mediaItemCount == 0)
        assertTrue(r.flips.isEmpty())
    }

    @Test fun offMeansGaplessUntouched() {
        val r = rig(fadeMs = 0)
        play(r, 184_000, 199_000)
        assertTrue(r.flips.isEmpty()); assertTrue(r.b.calls.none { it.startsWith("setMediaItems") })
        assertEquals(1f, r.a.volume, 0f)
    }

    @Test fun pauseDuringTheFadePausesBoth() {
        val r = rig()
        play(r, 184_000, 194_500)
        assertTrue(r.engine.fading)
        r.engine.active.pause(); idle()
        assertFalse("the fading song pauses with the new one", r.a.playWhenReady)
    }
}

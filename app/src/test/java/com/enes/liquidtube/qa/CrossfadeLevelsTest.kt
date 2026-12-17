package com.enes.liquidtube.qa

import com.enes.liquidtube.data.SongOrder
import com.enes.liquidtube.playback.Crossfade
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * The crossfade's numbers every 50 ms, as the service applies them: the ending song goes 1 → 0, the new one 0 → 1, power
 * stays constant, and the time both are above half volume is short. Printed so a listening test can be compared.
 */
@org.junit.runner.RunWith(com.enes.liquidtube.qa.TimedRunner::class)
class CrossfadeLevelsTest {
    @Test fun twelveSecondFadeEvery50ms() {
        val fade = 12_000L
        var prevOut = 1.01f; var prevIn = -0.01f; var bothLoudMs = 0L
        val table = StringBuilder("ms    out    in     power\\n")
        for (ms in 0..fade step 50) {
            val (out, inn) = Crossfade.overlap(ms, fade)
            assertTrue("out falls at $ms", out <= prevOut + 1e-6f); assertTrue("in rises at $ms", inn >= prevIn - 1e-6f)
            assertEquals("equal power at $ms", 1f, out * out + inn * inn, 0.001f)
            if (out > 0.5f && inn > 0.5f) bothLoudMs += 50
            if (ms % 1000 == 0L) table.append("%5d  %.3f  %.3f  %.3f\\n".format(ms, out, inn, out * out + inn * inn))
            prevOut = out; prevIn = inn
        }
        println(table)
        assertEquals(1f, Crossfade.overlap(0, fade).first, 0f); assertEquals(0f, Crossfade.overlap(0, fade).second, 0f)
        assertEquals(0f, Crossfade.overlap(fade, fade).first, 1e-6f); assertEquals(1f, Crossfade.overlap(fade, fade).second, 0f)
        assertTrue("both above half for at most a fifth of the fade (was a third): $bothLoudMs ms", bothLoudMs <= fade / 5)
        val (outAt1s, inAt1s) = Crossfade.overlap(1_000, fade)
        assertTrue("one second in, the new song is still quiet ($inAt1s) and the old one near full ($outAt1s)", inAt1s < 0.05f && outAt1s > 0.99f)
    }

    @Test fun swapOfTheSameAudioKeepsTheLevel() {
        for (ms in 0..Crossfade.SWAP_MS step 10) {
            val (tail, main) = Crossfade.swapGains(ms)
            assertEquals("amplitudes add to one at $ms (no bump, no dip)", 1f, tail + main, 1e-6f)
        }
        assertEquals(1f to 0f, Crossfade.swapGains(Crossfade.SWAP_MS + 500))
        assertTrue("copies must line up tightly", Crossfade.SWAP_TOLERANCE_MS <= 15L)
    }

    @Test fun loudnessMatchingNeverBoostsTheIncoming() {
        for (inDb in listOf(-20f, -8f, 0f, 3f, 12f)) {
            val g = Crossfade.matchGains(-6f, inDb, soundCheck = false)
            for (ms in 0..6_000L step 50) {
                val (o, i) = Crossfade.overlap(ms, 6_000, g)
                assertTrue("never above full: $o $i", o <= 1f + 1e-6f && i <= 1f + 1e-6f)
                if (ms <= 300) assertTrue("the new song starts silent ($i at $ms ms, in=$inDb dB)", i < 0.01f)
            }
        }
        assertEquals("Sound Check on: levels come from Sound Check, no extra gain", 1f to 1f, Crossfade.matchGains(-6f, 3f, soundCheck = true))
    }

    @Test fun smootherIsAnEasedRamp() {
        assertEquals(0f, Crossfade.smoother(-1f), 0f); assertEquals(1f, Crossfade.smoother(2f), 0f); assertEquals(0.5f, Crossfade.smoother(0.5f), 1e-6f)
        assertTrue(abs(Crossfade.smoother(0.1f)) < 0.01f)
    }

    @Test fun indexJumpsToTheNearestLetterWithSongs() {
        val entries = listOf('#' to 0, 'A' to 3, 'C' to 10, 'M' to 40)
        assertEquals(3, SongOrder.jumpIndex('A', entries))
        assertEquals("B has no songs: the next letter that has (C)", 10, SongOrder.jumpIndex('B', entries))
        assertEquals("after M nothing: back to M", 40, SongOrder.jumpIndex('Z', entries))
        assertEquals(0, SongOrder.jumpIndex('#', entries))
        assertEquals(null, SongOrder.jumpIndex('A', emptyList()))
        assertEquals(27, SongOrder.FULL.size); assertEquals('#', SongOrder.FULL.last())
        assertEquals("# first when its songs come first", '#', SongOrder.fullFor(entries).first())
        assertEquals('#', SongOrder.fullFor(listOf('A' to 0, '#' to 9)).last())
        // A short list: as many rows as fit, letters with dots between, never more rows than room.
        assertEquals(SongOrder.FULL, SongOrder.indexRows(SongOrder.FULL, 40))
        val short = SongOrder.indexRows(SongOrder.FULL, 11)
        assertTrue(short.size <= 11); assertEquals('A', short.first()); assertTrue(short.contains(null)); assertTrue(short.last() != null)
        assertEquals(listOf('A', '#'), SongOrder.indexRows(SongOrder.FULL, 2))
    }
}

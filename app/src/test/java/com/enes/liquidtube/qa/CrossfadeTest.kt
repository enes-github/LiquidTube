package com.enes.liquidtube.qa

import androidx.media3.common.C
import com.enes.liquidtube.playback.Crossfade
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@org.junit.runner.RunWith(com.enes.liquidtube.qa.TimedRunner::class)
class CrossfadeTest {
    @Test fun curveIsEqualPowerAndClamped() {
        assertEquals(0f, Crossfade.curve(-1f), 0f); assertEquals(1f, Crossfade.curve(2f), 1e-6f)
        for (i in 0..100) {
            val x = i / 100f
            val a = Crossfade.curve(x); val b = Crossfade.curve(1f - x)
            assertEquals("power at $x", 1f, a * a + b * b, 1e-4f)
            if (i > 0) assertTrue(a >= Crossfade.curve((i - 1) / 100f))
        }
    }

    @Test fun fadeLengthFromTheSetting() {
        assertEquals(6_000L, Crossfade.fadeMs(6, episode = false))
        assertEquals(0L, Crossfade.fadeMs(6, episode = true))
        assertEquals(0L, Crossfade.fadeMs(-3, episode = false))
    }

    @Test fun eligibility() {
        assertTrue(Crossfade.eligible(5_000, true, 200_000, hasNext = true, repeatOne = false))
        assertFalse(Crossfade.eligible(0, true, 200_000, true, false))
        assertFalse(Crossfade.eligible(5_000, false, 200_000, true, false))
        assertFalse(Crossfade.eligible(5_000, true, C.TIME_UNSET, true, false))         // live radio: no end
        assertFalse(Crossfade.eligible(5_000, true, 14_999, true, false))               // shorter than three fades
        assertTrue(Crossfade.eligible(5_000, true, 15_000, true, false))
        assertFalse(Crossfade.eligible(5_000, true, 200_000, false, false))             // last song
        assertTrue(Crossfade.eligible(5_000, true, 200_000, true, true))                // repeat one: into itself
        assertTrue(Crossfade.eligible(5_000, true, 200_000, false, true))               // even as the only song
    }

    @Test fun windows() {
        val start = Crossfade.overlapStart(200_000, 6_000)
        assertEquals(194_000L, start)
        assertFalse(Crossfade.shouldPrepareTail(185_999, start))
        assertTrue(Crossfade.shouldPrepareTail(186_000, start))
        assertTrue(Crossfade.shouldPrepareTail(193_999, start))
        assertFalse(Crossfade.shouldPrepareTail(194_000, start))
        assertEquals(191_000L, Crossfade.warmStart(start))
        assertEquals(0L, Crossfade.warmStart(1_000))
    }

    @Test fun handoffFade() {
        assertEquals(6_000L, Crossfade.handoffFadeMs(C.TIME_UNSET, 0, 6_000))
        assertEquals(4_000L, Crossfade.handoffFadeMs(200_000, 196_000, 6_000))
        assertEquals(800L, Crossfade.handoffFadeMs(200_000, 199_900, 6_000))        // never shorter than the minimum
        assertEquals(6_000L, Crossfade.handoffFadeMs(200_000, 100_000, 6_000))      // never longer than the setting
        assertEquals(800L, Crossfade.handoffFadeMs(200_000, 199_000, 300))
    }

    @Test fun overlapVolumesMoveTogether() {
        val (tail0, main0) = Crossfade.overlap(0, 4_000)
        assertEquals(1f, tail0, 1e-6f); assertEquals(0f, main0, 1e-6f)
        val (tail1, main1) = Crossfade.overlap(4_000, 4_000)
        assertEquals(0f, tail1, 1e-6f); assertEquals(1f, main1, 1e-6f)
        val (t, m) = Crossfade.overlap(2_000, 4_000)
        assertEquals(t, m, 1e-6f)
        val (tz, mz) = Crossfade.overlap(5, 0)          // a zero fade does not divide by zero
        assertEquals(0f, tz, 1e-6f); assertEquals(1f, mz, 1e-6f)
    }

    @Test fun fadeOutAndSoftStart() {
        assertEquals(1f, Crossfade.fadeOutVolume(200_000, 194_000, 6_000), 1e-6f)
        assertEquals(0f, Crossfade.fadeOutVolume(200_000, 200_000, 6_000), 1e-6f)
        assertEquals(0f, Crossfade.fadeOutVolume(200_000, 210_000, 6_000), 1e-6f)
        assertEquals(0f, Crossfade.softStartVolume(0), 1e-6f)
        assertEquals(1f, Crossfade.softStartVolume(450), 1e-6f)
        assertTrue(Crossfade.softStartVolume(225) in 0.6f..0.8f)
        assertTrue(Crossfade.inSync(45, 45)); assertTrue(Crossfade.inSync(-45, 45)); assertFalse(Crossfade.inSync(46, 45))
    }
}

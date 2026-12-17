package com.enes.liquidtube.qa

import androidx.media3.common.C
import com.enes.innertube.models.LyricLine
import com.enes.liquidtube.playback.SilenceDetector
import com.enes.liquidtube.playback.SkipAssist
import com.enes.liquidtube.playback.SkipOffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Silence detection on decoded PCM, and the intro/break segments found from timed lyrics. */
@org.junit.runner.RunWith(com.enes.liquidtube.qa.TimedRunner::class)
class AudioAnalysisTest {

    // ------------------------------------------------------------ SilenceDetector

    private fun pcm(vararg samples: Short): ByteBuffer {
        val b = ByteBuffer.allocateDirect(samples.size * 2).order(ByteOrder.nativeOrder())
        samples.forEach { b.putShort(it) }
        b.flip()
        return b
    }

    @Test fun silenceAccumulatesInMilliseconds() {
        val d = SilenceDetector()
        d.flush(1000, 1, C.ENCODING_PCM_16BIT)     // 2000 bytes per second
        repeat(10) { d.handleBuffer(pcm(*ShortArray(100) { 0 })) }   // 10 × 200 bytes = 1 s
        assertEquals(1000L, d.silentMs)
    }

    @Test fun oneLoudSampleResetsTheCount() {
        val d = SilenceDetector()
        d.flush(1000, 1, C.ENCODING_PCM_16BIT)
        d.handleBuffer(pcm(*ShortArray(1000) { 0 }))
        assertEquals(1000L, d.silentMs)
        d.handleBuffer(pcm(*ShortArray(10) { if (it == 9) 5000 else 0 }))
        assertEquals(0L, d.silentMs)
    }

    @Test fun thresholdIsStrictlyAbove200AndNegativeSamplesCount() {
        val d = SilenceDetector()
        d.flush(1000, 1, C.ENCODING_PCM_16BIT)
        d.handleBuffer(pcm(200, -200, 200))
        assertTrue(d.silentMs > 0)
        d.handleBuffer(pcm(-201))
        assertEquals(0L, d.silentMs)
    }

    @Test fun shortMinValueDoesNotOverflowAbs() {
        val d = SilenceDetector()
        d.flush(1000, 1, C.ENCODING_PCM_16BIT)
        d.handleBuffer(pcm(Short.MIN_VALUE))
        assertEquals(0L, d.silentMs)
    }

    @Test fun stereoUsesBothChannelsInTheRate() {
        val d = SilenceDetector()
        d.flush(1000, 2, C.ENCODING_PCM_16BIT)     // 4000 bytes per second
        d.handleBuffer(pcm(*ShortArray(2000) { 0 }))
        assertEquals(1000L, d.silentMs)
    }

    @Test fun otherEncodingsAreIgnored() {
        val d = SilenceDetector()
        d.flush(48000, 2, C.ENCODING_PCM_FLOAT)
        d.handleBuffer(pcm(*ShortArray(100_000) { 0 }))
        assertEquals(0L, d.silentMs)
    }

    @Test fun beforeFlushNothingIsCounted() {
        val d = SilenceDetector()
        d.handleBuffer(pcm(0, 0, 0))
        assertEquals(0L, d.silentMs)
    }

    @Test fun zeroSampleRateIsSafe() {
        val d = SilenceDetector()
        d.flush(0, 2, C.ENCODING_PCM_16BIT)
        d.handleBuffer(pcm(0, 0))
        assertEquals(0L, d.silentMs)
    }

    @Test fun bufferPositionIsNotConsumed() {
        // TeeAudioProcessor passes the same buffer on to the audio track: reading it must not move its position.
        val d = SilenceDetector()
        d.flush(1000, 1, C.ENCODING_PCM_16BIT)
        val b = pcm(0, 0, 0, 7000)
        d.handleBuffer(b)
        assertEquals(0, b.position())
        assertEquals(8, b.remaining())
    }

    @Test fun emptyAndOddSizedBuffers() {
        val d = SilenceDetector()
        d.flush(1000, 1, C.ENCODING_PCM_16BIT)
        d.handleBuffer(ByteBuffer.allocate(0))
        assertEquals(0L, d.silentMs)
        d.handleBuffer(ByteBuffer.allocate(3))      // one sample and a stray byte
        assertTrue(d.silentMs >= 1)
    }

    @Test fun resetClears() {
        val d = SilenceDetector()
        d.flush(1000, 1, C.ENCODING_PCM_16BIT)
        d.handleBuffer(pcm(*ShortArray(2000) { 0 }))
        d.reset()
        assertEquals(0L, d.silentMs)
    }

    @Test fun longSilenceDoesNotOverflow() {
        val d = SilenceDetector()
        d.flush(192_000, 8, C.ENCODING_PCM_16BIT)
        val big = pcm(*ShortArray(1_000_000) { 0 })
        repeat(200) { d.handleBuffer(big.duplicate()) }
        assertEquals(200L * 2_000_000 * 1000 / (192_000 * 8 * 2), d.silentMs)
    }

    // ------------------------------------------------------------ SkipAssist segments (private, reached by reflection)

    private data class Seg(val start: Long, val end: Long, val kind: SkipOffer.Kind)

    private fun segments(lines: List<LyricLine>): List<Seg> {
        val unsafe = Class.forName("sun.misc.Unsafe").getDeclaredField("theUnsafe").apply { isAccessible = true }.get(null)
        val skip = unsafe.javaClass.getMethod("allocateInstance", Class::class.java).invoke(unsafe, SkipAssist::class.java)
        val m = SkipAssist::class.java.getDeclaredMethod("segmentsOf", List::class.java).apply { isAccessible = true }
        @Suppress("UNCHECKED_CAST")
        val raw = m.invoke(skip, lines) as List<Any>
        return raw.map { o ->
            fun f(n: String) = o.javaClass.getDeclaredField(n).apply { isAccessible = true }.get(o)
            Seg(f("start") as Long, f("end") as Long, f("kind") as SkipOffer.Kind)
        }
    }

    private fun l(t: Long, s: String) = LyricLine(t, s)

    @Test fun noLyricsNoSegments() {
        assertEquals(emptyList<Seg>(), segments(emptyList()))
        assertEquals(emptyList<Seg>(), segments(listOf(l(0, "♪"), l(40_000, ""), l(90_000, "…"))))
    }

    @Test fun introOfFifteenSecondsOrMore() {
        assertEquals(listOf(Seg(0, 12_000, SkipOffer.Kind.INTRO)), segments(listOf(l(15_000, "Hello"))))
        assertEquals(emptyList<Seg>(), segments(listOf(l(14_999, "Hello"))))
    }

    @Test fun markedBreak() {
        val out = segments(listOf(l(1_000, "a"), l(20_000, "♪"), l(40_000, "b")))
        assertEquals(listOf(Seg(21_000, 37_000, SkipOffer.Kind.BREAK)), out)
    }

    @Test fun markedBreakShorterThanFifteenSecondsIsKept() {
        assertEquals(emptyList<Seg>(), segments(listOf(l(1_000, "a"), l(20_000, ""), l(34_999, "b"))))
    }

    @Test fun unmarkedGapOfThirtySeconds() {
        val out = segments(listOf(l(1_000, "a"), l(31_000, "b")))
        assertEquals(listOf(Seg(11_000, 28_000, SkipOffer.Kind.BREAK)), out)
        assertEquals(emptyList<Seg>(), segments(listOf(l(1_000, "a"), l(30_999, "b"))))
    }

    @Test fun numbersCountAsSung() {
        assertEquals(emptyList<Seg>(), segments(listOf(l(0, "1, 2, 3, 4"), l(10_000, "go"))))
    }

    /** Segments must be well-formed: start < end, otherwise the "skip" seeks backwards or offers an empty jump. */
    @Test fun everySegmentEndsAfterItStarts() {
        val cases = listOf(
            listOf(l(1_000, "a"), l(20_000, ""), l(35_000, "b")),               // marked, exactly 15 s
            listOf(l(0, "a"), l(30_000, "b")),                                  // unmarked, exactly 30 s
            listOf(l(15_000, "a")),                                             // intro exactly 15 s
        )
        for (c in cases) for (s in segments(c)) assertTrue("$s from $c", s.end > s.start)
    }

    /** LRC files are not always sorted: segments still come out forward. */
    @Test fun unsortedLyricLinesStillGiveForwardSegments() {
        val out = segments(listOf(l(60_000, "a"), l(70_000, "♪"), l(10_000, "b"), l(100_000, "c")))
        for (s in out) assertTrue("backward segment $s", s.end > s.start)
        assertTrue("an intro of 60 s was expected", out.any { it.kind == SkipOffer.Kind.INTRO })
    }

    @Test fun negativeTimesAreHandled() {
        val out = segments(listOf(l(-5_000, "a"), l(40_000, "b")))
        assertEquals(listOf(Seg(5_000, 37_000, SkipOffer.Kind.BREAK)), out)
    }

    @Test fun manyLines() {
        val lines = (0 until 10_000).map { l(it * 1_000L, if (it % 100 == 50) "" else "w$it") }
        assertEquals(emptyList<Seg>(), segments(lines))
    }
}

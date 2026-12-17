package com.enes.innertube.qa

import com.enes.innertube.LrcLib
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.Timeout
import kotlin.random.Random

/** Synced lyrics from a third party, read as hostile input: garbage, huge, odd stamps. Never throws, never stalls. */
class LrcHostileTest {
    @get:Rule val timeout: Timeout = Timeout.seconds(60)

    @Test fun garbageNeverThrows() {
        val r = Random(7)
        val alphabet = "[]:.0123456789 \n\r\tabc€🎵\u0000\u202E"
        repeat(2_000) {
            val s = String(CharArray(r.nextInt(0, 300)) { alphabet[r.nextInt(alphabet.length)] })
            val lines = LrcLib.parseLrc(s)
            assertTrue(lines.zipWithNext().all { (a, b) -> a.timeMs <= b.timeMs })
            assertTrue(lines.all { it.timeMs >= 0 })
        }
    }

    @Test fun oddButValidStamps() {
        val lines = LrcLib.parseLrc("[00:01]a\r\n[00:02.5]b\n[00:03.25]c\n[00:04:123]d\n[99:59.999]end\n[00:00.00][00:10.00]twice\n[ar:Someone]\n[offset:+500]\nno stamp\n[0:05.1]short")
        val byText = lines.groupBy { it.text }
        assertEquals(1_000L, byText["a"]!!.single().timeMs)
        assertEquals(2_500L, byText["b"]!!.single().timeMs)
        assertEquals(3_250L, byText["c"]!!.single().timeMs)
        assertEquals(4_123L, byText["d"]!!.single().timeMs)
        assertEquals(listOf(0L, 10_000L), byText["twice"]!!.map { it.timeMs })
        assertEquals(5_100L, byText["short"]!!.single().timeMs)
        assertTrue("tags and plain lines aren't lyrics", lines.none { it.text.startsWith("[") || it.text == "no stamp" })
    }

    @Test fun aHugeFileIsQuick() {
        val big = buildString { repeat(200_000) { i -> append("[%d:%02d.%03d]line %d\n".format((i / 60_000) % 100, (i / 1000) % 60, i % 1000, i)) } }
        val t = System.currentTimeMillis()
        val lines = LrcLib.parseLrc(big)
        assertEquals(200_000, lines.size)
        assertTrue("took ${System.currentTimeMillis() - t} ms", System.currentTimeMillis() - t < 15_000)
    }

    @Test fun oneEnormousLineWithManyStamps() {
        val line = "[00:01.00]".repeat(50_000) + "x"
        val lines = LrcLib.parseLrc(line)
        assertEquals(50_000, lines.size)
        assertTrue(lines.all { it.text == "x" })
    }
}

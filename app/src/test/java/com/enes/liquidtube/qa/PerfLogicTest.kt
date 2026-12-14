package com.enes.liquidtube.qa

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.IntSize
import com.enes.liquidtube.ui.glass.EffectCache
import com.enes.liquidtube.ui.glass.GLASS_SCALE
import com.enes.liquidtube.ui.glass.scaledSize
import com.enes.liquidtube.ui.player.KaraokeFill
import com.enes.liquidtube.ui.player.karaoke
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Test
import kotlin.random.Random

/** The frame-time changes keep the look: the drawn karaoke fill equals the old per-word colours, and caches cache. */
@org.junit.runner.RunWith(org.robolectric.RobolectricTestRunner::class)
@org.robolectric.annotation.Config(sdk = [34], application = android.app.Application::class)
class PerfLogicTest {
    /** dim 0.42 under, white at fill f over it ⇒ 0.42 + 0.58 f: the alpha the old AnnotatedString gave each word. */
    @Test fun drawnKaraokeFillMatchesTheOldColours() {
        val r = Random(1)
        val lines = listOf("Hello darkness my old friend", "a", "  spaced   words  here ", "Şarkı söyle 夜に駆ける", "x".repeat(80))
        for (text in lines) repeat(50) {
            val start = r.nextLong(0, 100_000); val end = start + r.nextLong(-1_000, 12_000); val pos = start + r.nextLong(-2_000, 14_000)
            val old = karaoke(text, start, end, pos)
            val fills = KaraokeFill(text, start, end).at(pos)
            assertEquals(old.spanStyles.size, fills.size)
            old.spanStyles.forEachIndexed { i, span ->
                val composite = 0.42f + fills[i] * (1f - 0.42f)
                assertEquals("$text @ $pos word $i", span.item.color.alpha, composite, 0.01f)
                assertEquals(Color.White.red, span.item.color.red, 0.001f)
            }
        }
    }

    @Test fun effectCacheRebuildsOnlyWhenItsInputsChange() {
        val cache = EffectCache()
        var builds = 0
        val a = cache.get(10f, 100f, 50f) { builds++; androidx.compose.ui.graphics.BlurEffect(1f, 1f) }
        val b = cache.get(10f, 100f, 50f) { builds++; androidx.compose.ui.graphics.BlurEffect(1f, 1f) }
        assertSame(a, b); assertEquals(1, builds)
        val c = cache.get(10f, 101f, 50f) { builds++; androidx.compose.ui.graphics.BlurEffect(1f, 1f) }
        assertNotSame(a, c); assertEquals(2, builds)
        assertSame(cache.shape(10f, 10f, 5f), cache.shape(10f, 10f, 5f))
        assertNotSame(cache.shape(10f, 10f, 5f), cache.shape(10f, 12f, 5f))
    }

    @Test fun halfResolutionSlices() {
        assertEquals(0.5f, GLASS_SCALE)
        assertEquals(IntSize(50, 25), scaledSize(100f, 50f, 0.5f))
        assertEquals(IntSize(1, 1), scaledSize(0f, -3f, 0.5f))
    }
}

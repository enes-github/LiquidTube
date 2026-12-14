package com.enes.liquidtube.qa

import android.app.Application
import androidx.compose.animation.core.SnapSpec
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.TweenSpec
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import com.enes.liquidtube.data.CompactCount
import com.enes.liquidtube.ui.components.Equalizer
import com.enes.liquidtube.ui.components.LocalPageActive
import com.enes.liquidtube.ui.components.dividerPositions
import com.enes.liquidtube.ui.components.edgeFadeAmount
import com.enes.liquidtube.ui.components.segmentOffset
import com.enes.liquidtube.ui.components.swatchFit
import com.enes.liquidtube.ui.theme.AppLanguage
import com.enes.liquidtube.ui.theme.Motion
import com.enes.liquidtube.ui.theme.capitalizedInApp
import com.enes.liquidtube.ui.theme.upperInApp
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Locale

/** The UI audit's fixes that can be checked without a screen: case, counts, layout sums, motion tokens. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class AuditFixesTest {
    @After fun reset() { AppLanguage.code = ""; Motion.setReduced(false) }

    @Test fun turkishUpperCaseKeepsTheDot() {
        AppLanguage.code = "tr"
        assertEquals("DİNLEME", "Dinleme".upperInApp())
        assertEquals("ÖĞRENİN", "Öğrenin".upperInApp())
        assertEquals("IŞIK", "ışık".upperInApp())
        assertEquals("İstanbul", "istanbul".capitalizedInApp())
        AppLanguage.code = "en"
        assertEquals("LISTENING", "listening".upperInApp())
        AppLanguage.code = "de"
        assertEquals("STRASSE", "straße".upperInApp())
    }

    @Test fun countsInTheAppLanguage() {
        assertEquals(20_300_000.0, CompactCount.parse("20.3M")!!, 0.1)
        assertEquals(1_500.0, CompactCount.parse("1.5K")!!, 0.1)
        assertEquals(null, CompactCount.parse("lots"))
        assertEquals(null, CompactCount.parse(""))
        val tr = CompactCount.localize("20.3M", Locale.forLanguageTag("tr"))
        assertTrue("Turkish uses a comma and Mn: $tr", tr.contains("20,3") && tr.contains("Mn"))
        assertEquals("20.3M", CompactCount.localize("20.3M", Locale.ENGLISH))
        assertEquals("not a count is left alone", "Bölüm 3", CompactCount.localize("Bölüm 3", Locale.forLanguageTag("tr")))
    }

    @Test fun eightSwatchesFitANarrowCard() {
        val (size, gap) = swatchFit(296.dp, 8)
        assertTrue("fits: ${size * 8 + gap * 7}", size.value * 8 + gap.value * 7 <= 296.5f)
        assertEquals(34.dp to 12.dp, swatchFit(600.dp, 8))
        assertEquals(34.dp to 12.dp, swatchFit(0.dp, 1))
        val tiny = swatchFit(100.dp, 8)
        assertEquals("never smaller than 26 dp (then the row scrolls)", 26f, tiny.first.value, 0.01f)
    }

    @Test fun dividersOnlyBetweenRowsThatShow() {
        assertEquals(listOf(40, 90), dividerPositions(listOf(40, 50, 30)))
        assertEquals("empty children get no line", listOf(40), dividerPositions(listOf(0, 40, 0, 30, 0)))
        assertEquals(emptyList<Int>(), dividerPositions(listOf(25)))
        assertEquals(emptyList<Int>(), dividerPositions(emptyList()))
    }

    @Test fun segmentPillAndEdgeFades() {
        assertEquals(0f, segmentOffset(300.dp, 3, 0).value, 0.01f)
        assertEquals(200f, segmentOffset(300.dp, 3, 2).value, 0.01f)
        assertEquals("out of range stays on the last", 200f, segmentOffset(300.dp, 3, 9).value, 0.01f)
        assertEquals(0f, segmentOffset(300.dp, 0, 1).value, 0.01f)
        assertEquals(1f, edgeFadeAmount(true), 0f); assertEquals(0f, edgeFadeAmount(false), 0f)
    }

    @Test fun motionTokensAndRemoveAnimations() {
        assertEquals(150, Motion.QUICK); assertEquals(250, Motion.STANDARD); assertEquals(300, Motion.THEME); assertEquals(400, Motion.PAGE)
        assertEquals(40L, Motion.staggerMs(1)); assertEquals(250L, Motion.staggerMs(50)); assertEquals(12, Motion.STAGGER_RISE_DP)
        assertTrue(Motion.page<Float>() is TweenSpec)
        assertTrue(Motion.soft<Float>() is SpringSpec)
        assertEquals(0.8f, (Motion.soft<Float>() as SpringSpec).dampingRatio, 0f)
        assertEquals(600f, (Motion.bouncy<Float>() as SpringSpec).stiffness, 0f)
        Motion.setReduced(true)
        assertTrue(Motion.page<Float>() is SnapSpec && Motion.soft<Float>() is SnapSpec && Motion.quick<Float>() is SnapSpec)
    }
}

/** A still screen asks for no frames: endless animations stop where they cannot be seen or nothing plays. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class IdleFramesTest {
    @get:Rule val rule = createComposeRule()
    @After fun reset() = Motion.setReduced(false)

    @Test fun pausedEqualizerIsIdle() {
        rule.setContent { Equalizer(playing = false, color = Color.Red, modifier = Modifier.size(16.dp)) }
        rule.waitForIdle()   // with endless frames this never returns (AppNotIdleException)
    }

    @Test fun playingEqualizerOnAHiddenPageIsIdle() {
        rule.setContent { CompositionLocalProvider(LocalPageActive provides false) { Equalizer(playing = true, color = Color.Red, modifier = Modifier.size(16.dp)) } }
        rule.waitForIdle()
    }

    @Test fun removeAnimationsStopsTheEqualizer() {
        Motion.setReduced(true)
        rule.setContent { Equalizer(playing = true, color = Color.Red, modifier = Modifier.size(16.dp)) }
        rule.waitForIdle()
    }

    @Test fun driftingPicturesOnAHiddenPageAreIdle() {
        rule.setContent {
            CompositionLocalProvider(LocalPageActive provides false) {
                com.enes.liquidtube.ui.help.DriftingPictures(listOf(com.enes.liquidtube.R.drawable.news_radio_1), height = 100.dp)
            }
        }
        rule.waitForIdle()
    }
}

/** A theme change crossfades every colour over 300 ms and ends exactly on the new palette (instant with Remove animations). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class ThemeCrossfadeTest {
    @get:Rule val rule = createComposeRule()
    @After fun reset() = Motion.setReduced(false)

    @Test fun lerpEndsExactlyOnEachPalette() {
        val dark = com.enes.liquidtube.ui.theme.paletteFor(true); val light = com.enes.liquidtube.ui.theme.paletteFor(false)
        assertEquals(dark, com.enes.liquidtube.ui.theme.lerpColors(dark, light, 0f))
        assertEquals(light, com.enes.liquidtube.ui.theme.lerpColors(dark, light, 1f))
        assertEquals(light, com.enes.liquidtube.ui.theme.lerpColors(dark, light, 7f))
        val mid = com.enes.liquidtube.ui.theme.lerpColors(dark, light, 0.5f)
        assertTrue(mid.background != dark.background && mid.background != light.background)
        assertTrue("flips to light half way", !mid.isDark)
        assertTrue(com.enes.liquidtube.ui.theme.lerpColors(dark, light, 0.49f).isDark)
    }

    private fun run(reduced: Boolean): List<com.enes.liquidtube.ui.theme.AppColors> {
        Motion.setReduced(reduced)
        val dark = androidx.compose.runtime.mutableStateOf(true)
        var seen: com.enes.liquidtube.ui.theme.AppColors? = null
        rule.mainClock.autoAdvance = false
        rule.setContent { com.enes.liquidtube.ui.theme.LiquidTubeTheme(darkTheme = dark.value) { seen = com.enes.liquidtube.ui.theme.AppTheme.colors } }
        rule.mainClock.advanceTimeBy(50)
        val before = seen!!
        rule.runOnUiThread { dark.value = false; androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications() }
        rule.mainClock.advanceTimeBy(150)
        val during = seen!!
        rule.mainClock.advanceTimeBy(400)
        return listOf(before, during, seen!!)
    }

    @Test fun switchingThemeFadesThenLandsOnLight() {
        val (before, during, after) = run(reduced = false)
        assertEquals(com.enes.liquidtube.ui.theme.paletteFor(true), before)
        assertTrue("half way it is neither", during.background != before.background && during.background != after.background)
        assertEquals(com.enes.liquidtube.ui.theme.paletteFor(false), after)
    }

    @Test fun removeAnimationsSwitchesAtOnce() {
        val (_, during, after) = run(reduced = true)
        assertEquals(com.enes.liquidtube.ui.theme.paletteFor(false), during)
        assertEquals(com.enes.liquidtube.ui.theme.paletteFor(false), after)
    }
}

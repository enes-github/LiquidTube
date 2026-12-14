package com.enes.liquidtube.qa

import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import com.enes.liquidtube.data.Translations
import com.enes.liquidtube.ui.components.SwipeLabel
import com.enes.liquidtube.ui.theme.AppLanguage
import com.enes.liquidtube.ui.theme.LiquidTubeTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The labels behind a swiped row, in all four languages at normal and the largest font size (1.3): each one either fits
 * beside its icon on one line, or the strip shows the icon alone (never a clipped or "…" label). Short words are used.
 */
@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)   // real font metrics for real widths
@Config(sdk = [34], application = Application::class, qualifiers = "w320dp-h640dp-xhdpi")
class SwipeLabelTest {
    @get:Rule val rule = createComposeRule()
    @After fun reset() { AppLanguage.code = ""; AppLanguage.translations = emptyMap() }

    private data class Row(val lang: String, val scale: Float, val text: String, val textDp: Float, val roomDp: Float, val fits: Boolean)

    @Test fun everyLanguageFitsOrFallsBackToTheIcon() {
        val ctx = ApplicationProvider.getApplicationContext<Application>()
        val rows = mutableListOf<Row>()
        val loaded = mapOf("de" to Translations.load(ctx, "de"), "es" to Translations.load(ctx, "es"))
        // One composition measures every case (a test may set content once): language and font scale per case.
        val cases = listOf("en", "tr", "de", "es").flatMap { l -> listOf(1f, 1.3f).flatMap { sc -> listOf(true, false).map { Triple(l, sc, it) } } }
        rule.setContent {
            val base = LocalDensity.current
            LiquidTubeTheme {
                val m = rememberTextMeasurer()
                for ((lang, scale, enqueue) in cases) {
                    AppLanguage.code = lang
                    AppLanguage.translations = loaded[lang] ?: emptyMap()
                    val text = SwipeLabel.text(enqueue)
                    CompositionLocalProvider(LocalDensity provides Density(base.density, scale)) {
                        val style = SwipeLabel.style()
                        val widthPx = m.measure(text, style, maxLines = 1, softWrap = false, density = LocalDensity.current).size.width
                        val d = base.density
                        val fits = SwipeLabel.fits(widthPx, SwipeLabel.ICON.value * d, SwipeLabel.GAP.value * d, SwipeLabel.PAD.value * d, SwipeLabel.MAX.value * d)
                        if (rows.none { it.lang == lang && it.scale == scale && it.text == text })
                            rows += Row(lang, scale, text, widthPx / d, SwipeLabel.MAX.value - SwipeLabel.ICON.value - SwipeLabel.GAP.value - SwipeLabel.PAD.value * 2, fits)
                    }
                }
            }
        }
        rule.waitForIdle()
        println(rows.joinToString("\n") { "${it.lang} x${it.scale} \"${it.text}\" ${"%.1f".format(it.textDp)}dp of ${it.roomDp}dp -> ${if (it.fits) "text" else "icon only"}" })
        // Short words, not the menu's: Turkish "Sıradaki", not "Sıradaki Olarak Çal".
        assertEquals("Sıradaki", rows.first { it.lang == "tr" && it.text.startsWith("Sıradaki") }.text)
        assertTrue("every label has its own short translation", rows.none { it.lang in listOf("de", "es") && it.text in listOf("Play Next", "Add to Queue") })
        // At normal size the short labels fit in every language.
        assertTrue("measured for real (not placeholder metrics): $rows", rows.all { it.textDp > it.text.length * 3f })
        assertTrue("at 1.0 all fit: ${rows.filter { it.scale == 1f && !it.fits }}", rows.filter { it.scale == 1f }.all { it.fits })
    }
}

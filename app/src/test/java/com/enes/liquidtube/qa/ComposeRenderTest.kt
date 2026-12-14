package com.enes.liquidtube.qa

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.enes.innertube.models.CollectionItem
import com.enes.innertube.models.CollectionType
import com.enes.innertube.models.FeedShelf
import com.enes.innertube.models.SongItem
import com.enes.liquidtube.data.SettingsStore
import com.enes.liquidtube.ui.components.Avatar
import com.enes.liquidtube.ui.components.AvatarStack
import com.enes.liquidtube.ui.components.BackgroundPicker
import com.enes.liquidtube.ui.components.CollectionCard
import com.enes.liquidtube.ui.components.CollectionRow
import com.enes.liquidtube.ui.components.CollectionShelf
import com.enes.liquidtube.ui.components.DuotoneTile
import com.enes.liquidtube.ui.components.EmptyState
import com.enes.liquidtube.ui.components.Equalizer
import com.enes.liquidtube.ui.components.FeatureShelf
import com.enes.liquidtube.ui.components.GlassGroup
import com.enes.liquidtube.ui.components.GlassGroupRow
import com.enes.liquidtube.ui.components.HeroShelf
import com.enes.liquidtube.ui.components.LargeTitle
import com.enes.liquidtube.ui.components.LoadingBox
import com.enes.liquidtube.ui.components.MixedShelf
import com.enes.liquidtube.ui.components.PlayShuffleButtons
import com.enes.liquidtube.ui.components.PlaylistCover
import com.enes.liquidtube.ui.components.QuickPicksShelf
import com.enes.liquidtube.ui.components.ScreenScaffold
import com.enes.liquidtube.ui.components.SectionHeader
import com.enes.liquidtube.ui.components.SongCard
import com.enes.liquidtube.ui.components.SongRow
import com.enes.liquidtube.ui.components.SongShelf
import com.enes.liquidtube.ui.components.TopPicksShelf
import com.enes.liquidtube.ui.theme.LiquidTubeTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Every shared building block rendered once, light and dark, with hostile data (empty, very long, unicode): none may
 * crash, and the texts must show. Pictures are not loaded (no network): Coil fails quietly.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class ComposeRenderTest {
    @get:Rule val rule = createComposeRule()

    private val long = "A very very long title that will never fit on one line of a phone 🎵 Şarkı Ünlü 夜に駆ける"
    private val songs = listOf(
        SongItem("a", "First Song", "Artist A", "Album", "3:21", "https://i.ytimg.com/vi/a/hqdefault.jpg"),
        SongItem("b", long, long, null, null, null),
        SongItem("c", "", "", episode = true),
        SongItem("local:1", "A File", "Me", thumbnailUrl = "content://media/x"),
    )
    private val cols = listOf(
        CollectionItem("MPRE1", "An Album", "Artist · 2020", null, CollectionType.ALBUM),
        CollectionItem("UC1", "An Artist", null, "https://x/y", CollectionType.ARTIST),
        CollectionItem("VL1", long, long, null, CollectionType.PLAYLIST),
        CollectionItem("MPSP1", "A Show", "Host", null, CollectionType.PODCAST),
    )

    private fun show(dark: Boolean = true, content: @Composable () -> Unit) =
        rule.setContent { LiquidTubeTheme(darkTheme = dark) { Box(Modifier.fillMaxSize()) { content() } } }

    @Test fun songRowsAndCards() {
        var taps = 0
        show {
            Column {
                songs.forEachIndexed { i, s -> SongRow(s, onClick = { taps++ }, showDivider = i % 2 == 0, showDuration = i == 0, status = if (i == 1) "Downloading 40%" else null, line = if (i == 2) "Yesterday · 40 min" else null) }
                SongRow(songs[0], onClick = {}, leading = { Text("1") }, trailing = { Text("+") })
                SongCard(songs[0]) { taps++ }
            }
        }
        rule.onAllNodesWithText("First Song", useUnmergedTree = true)[0].assertExists()
        rule.onAllNodesWithText("First Song", useUnmergedTree = true)[0].performClick()
        assertEquals(1, taps)
    }

    @Test fun shelvesLight() = shelves(dark = false)
    @Test fun shelvesDark() = shelves(dark = true)

    private fun shelves(dark: Boolean) {
        show(dark) {
            androidx.compose.foundation.lazy.LazyColumn {
                item { QuickPicksShelf("Quick picks", songs + songs.map { it.copy(id = it.id + "2") }, { _, _ -> }, onHeaderClick = {}) }
                item { SongShelf("Songs", songs, { _, _ -> }) }
                item { HeroShelf("Hero", songs) { _, _ -> } }
                item { CollectionShelf("Albums", cols) }
                item { TopPicksShelf("Top", cols) }
                item { FeatureShelf("Feature", cols) }
                item { MixedShelf(FeedShelf("Mixed", songs, cols), { _, _ -> }) }
                item { MixedShelf(FeedShelf("Empty", emptyList(), emptyList()), { _, _ -> }) }
            }
        }
        rule.onNodeWithText("Quick picks").assertExists()
    }

    @Test fun smallPieces() {
        var clicked = 0
        show(dark = false) {
            Column {
                LargeTitle("Library", trailing = { Text("x") })
                SectionHeader("Header") { clicked++ }
                SectionHeader("Plain")
                PlayShuffleButtons({ clicked++ }, { clicked++ })
                LoadingBox()
                EmptyState(Icons.Rounded.Star, "Nothing", "Nothing here yet", action = "Retry" to { clicked++ })
                Equalizer(true, Color.Red, Modifier.size(20.dp))
                Equalizer(false, Color.Red, Modifier.size(20.dp))
                Avatar("maya", 30.dp); Avatar("", 30.dp); Avatar("şule", 30.dp)
                AvatarStack(listOf("a", "b", "c", "d", "e"), 24.dp, Color.Black)
                AvatarStack(emptyList(), 24.dp, Color.Black)
                PlaylistCover(emptyList()); PlaylistCover(listOf("https://x/1")); PlaylistCover(listOf("1", "2", "3", "4", "5"))
                DuotoneTile("Pop", listOf(Color.Red, Color.Blue), Icons.Rounded.Star, null, Modifier.size(120.dp)) { clicked++ }
                GlassGroup { GlassGroupRow(Icons.Rounded.Star, "Row", count = 3) { clicked++ }; GlassGroupRow(Icons.Rounded.Star, "Row 2", showDivider = false) {} }
                cols.forEach { CollectionRow(it, showDivider = true) { clicked++ } }
                CollectionCard(cols[0]) { clicked++ }
                CollectionCard(cols[1]) {}
            }
        }
        rule.onNodeWithText("Header").performClick()
        assertEquals(1, clicked)
    }

    @Test fun screenScaffoldWithBackAndBackdrop() {
        var back = 0
        show {
            ScreenScaffold("Favorites", onBack = { back++ }, backdropUrl = "https://x/y.jpg", backdropGlow = true, trailing = { Text("T") }) {
                items(50) { Text("row $it") }
            }
        }
        rule.onNodeWithText("row 0").assertIsDisplayed()
        rule.onAllNodesWithText("Favorites")[0].assertExists()
    }

    @Test fun backgroundPicker() {
        show { BackgroundPicker(SettingsStore(ApplicationProvider.getApplicationContext())) }
        rule.waitForIdle()
    }

    @Test fun gestureGuideAndHelp() {
        show(dark = false) { androidx.compose.foundation.lazy.LazyColumn { item { com.enes.liquidtube.ui.help.GestureList() } } }
        rule.waitForIdle()
    }

    @Test fun launchOverlay() {
        show { com.enes.liquidtube.ui.launch.LaunchOverlay {} }
        rule.mainClock.advanceTimeBy(6_000)
        rule.waitForIdle()
    }
}

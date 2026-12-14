package com.enes.liquidtube.qa

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.material.icons.rounded.Add
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import com.enes.innertube.models.SongItem
import com.enes.liquidtube.data.SongOrder
import com.enes.liquidtube.sync.GroupStripContent
import com.enes.liquidtube.sync.PartyState
import com.enes.liquidtube.sync.ServerSync
import com.enes.liquidtube.ui.components.AlphabetIndex
import com.enes.liquidtube.ui.components.FilterChips
import com.enes.liquidtube.ui.components.LocalOverlay
import com.enes.liquidtube.ui.components.MenuAction
import com.enes.liquidtube.ui.components.MenuSpec
import com.enes.liquidtube.ui.components.OverlayController
import com.enes.liquidtube.ui.components.SongAlphabet
import com.enes.liquidtube.ui.components.SongRow
import com.enes.liquidtube.ui.components.SwipeToEnqueue
import com.enes.liquidtube.ui.components.menuButton
import com.enes.liquidtube.ui.components.pressMenu
import com.enes.liquidtube.ui.theme.LiquidTubeTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Compose UI tests on Robolectric: real layout, real pointer input, no device. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class ComposeUiTest {
    @get:Rule val rule = createComposeRule()

    private val spec = MenuSpec(title = "Song", groups = listOf(listOf(MenuAction("Play Next", androidx.compose.material.icons.Icons.Rounded.Add) {})))

    private fun overlayMenu(o: OverlayController): Any? = OverlayController::class.java.getDeclaredMethod("getMenu\$app_debug").let { it.isAccessible = true; it.invoke(o) }

    // ------------------------------------------------------------ GitHub #6: the ••• button only opens the menu

    @Test fun moreButtonTapOpensTheMenuWithoutPlaying() {
        val overlay = OverlayController()
        var plays = 0
        rule.setContent {
            LiquidTubeTheme(darkTheme = true) {
                CompositionLocalProvider(LocalOverlay provides overlay) {
                    Row(Modifier.fillMaxWidth().height(64.dp).testTag("row").pressMenu(onClick = { plays++ }, menu = { spec })) {
                        Text("Song title", Modifier.width(200.dp))
                        Box(Modifier.size(40.dp).testTag("more").menuButton { spec })
                    }
                }
            }
        }
        rule.onNodeWithTag("more").performClick()
        rule.waitForIdle()
        assertEquals("the ••• tap also played the song", 0, plays)
        assertNotNull(overlayMenu(overlay))
        overlay.dismissMenu()
        rule.onNodeWithText("Song title").performClick()
        rule.waitForIdle()
        assertEquals(1, plays)
    }

    @Test fun holdingMoreOpensOneMenuAndDoesNotPlay() {
        val overlay = OverlayController()
        var plays = 0
        var rowMenus = 0
        rule.setContent {
            LiquidTubeTheme(darkTheme = false) {
                CompositionLocalProvider(LocalOverlay provides overlay) {
                    Row(Modifier.fillMaxWidth().height(64.dp).pressMenu(onClick = { plays++ }, menu = { rowMenus++; spec })) {
                        Text("Song title", Modifier.width(200.dp))
                        Box(Modifier.size(40.dp).testTag("more").menuButton { spec })
                    }
                }
            }
        }
        rule.onNodeWithTag("more").performTouchInput { longClick() }
        rule.waitForIdle()
        assertEquals(0, plays)
        assertEquals("the row opened its own menu too", 0, rowMenus)
        assertNotNull(overlayMenu(overlay))
    }

    @Test fun songRowWithoutMenusStillPlaysOnTap() {
        var plays = 0
        rule.setContent { LiquidTubeTheme(darkTheme = true) { SongRow(SongItem("a", "Row Song", "Artist"), onClick = { plays++ }) } }
        rule.onNodeWithText("Row Song").performClick()
        rule.waitForIdle()
        assertEquals(1, plays)
    }

    // ------------------------------------------------------------ the group strip

    @Test fun groupStripShowsTheStateAndItsButtons() {
        var view by mutableStateOf<ServerSync.GroupView?>(null)
        var returned = 0; var left = 0
        rule.mainClock.autoAdvance = true
        rule.setContent { LiquidTubeTheme(darkTheme = true) { GroupStripContent(view, onReturn = { returned++ }, onLeave = { left++ }) } }
        rule.onNodeWithText("Leave").assertDoesNotExistSafe()
        view = ServerSync.GroupView("c", "Road trip", "maya", "following")
        rule.waitForIdle()
        rule.onNodeWithText("Group session · Road trip · maya controls").assertIsDisplayed()
        rule.onNodeWithText("Leave").performClick()
        assertEquals("leaving asks first", 0, left)
        assertTrue(com.enes.liquidtube.ui.components.Confirm.spec != null)
        com.enes.liquidtube.ui.components.Confirm.accept()
        assertEquals(1, left)
        view = view!!.copy(status = "left")
        rule.waitForIdle()
        rule.onNodeWithText("You left Road trip").assertIsDisplayed()
        rule.onNodeWithText("Return").performClick()
        assertEquals(1, returned)
        view = view!!.copy(status = "away")
        rule.waitForIdle()
        rule.onNodeWithText("maya is away · waiting").assertIsDisplayed()
        view = null                                       // the session ended: it leaves with the last text
        rule.mainClock.advanceTimeBy(1_000)
        rule.waitForIdle()
        rule.onNodeWithText("maya is away · waiting").assertDoesNotExistSafe()
    }

    private fun androidx.compose.ui.test.SemanticsNodeInteraction.assertDoesNotExistSafe() = assertDoesNotExist()

    // ------------------------------------------------------------ the sort pill

    @Test fun sortPillSwitchesTheOrder() {
        var order by mutableStateOf(SongOrder.Added)
        val songs = listOf(SongItem("1", "beta", "Zed"), SongItem("2", "Alpha", "Mia"), SongItem("3", "Çay", "Ali"))
        rule.setContent {
            LiquidTubeTheme(darkTheme = true) {
                androidx.compose.foundation.layout.Column {
                    FilterChips(SongOrder.entries, order, { it.label }, { order = it })
                    order.sort(songs).forEachIndexed { i, s -> Text("$i:${s.title}") }
                }
            }
        }
        rule.onNodeWithText("0:beta").assertIsDisplayed()
        rule.onNodeWithText("Name").performClick()
        rule.onNodeWithText("0:Alpha").assertIsDisplayed()
        rule.onNodeWithText("2:Çay").assertIsDisplayed()
        rule.onNodeWithText("Artist").performClick()
        rule.onNodeWithText("0:Çay").assertIsDisplayed()
        assertEquals(SongOrder.Artist, order)
    }

    // ------------------------------------------------------------ the A–Z strip

    @Test fun alphabetStripJumpsToTheLetter() {
        val songs = SongOrder.Name.sort(('A'..'Z').flatMap { l -> (1..3).map { SongItem("$l$it", "$l song $it", "x") } } + SongItem("9", "99 Luftballons", "x"))
        lateinit var state: androidx.compose.foundation.lazy.LazyListState
        rule.setContent {
            LiquidTubeTheme(darkTheme = true) {
                state = rememberLazyListState()
                Box(Modifier.fillMaxSize()) {
                    LazyColumn(state = state, modifier = Modifier.fillMaxSize()) {
                        item { Text("header") }
                        items(songs, key = { it.id }) { Text(it.title, Modifier.height(48.dp)) }
                    }
                    SongAlphabet(songs, SongOrder.Name, state)
                }
            }
        }
        rule.onNodeWithTag("alphabet-index").assertDoesNotExist()          // hidden until the list moves
        rule.onNodeWithText("header").performTouchInput { swipeUp() }
        rule.onNodeWithTag("alphabet-index").assertIsDisplayed()
        rule.onNodeWithTag("alphabet-index").performTouchInput { swipeDown(startY = top + 1f, endY = bottom - 1f) }
        rule.waitForIdle()
        assertTrue("the list did not jump: ${state.firstVisibleItemIndex}", state.firstVisibleItemIndex > songs.size - 10)
    }

    @Test fun stripFadesOutAfterTheListStops() {
        val songs = SongOrder.Artist.sort((0 until 60).map { SongItem("s$it", "Song $it", "${('A' + it % 20)} artist") })
        rule.setContent {
            LiquidTubeTheme(darkTheme = true) {
                val state = rememberLazyListState()
                Box(Modifier.fillMaxSize()) {
                    LazyColumn(state = state, modifier = Modifier.fillMaxSize().testTag("list")) { items(songs, key = { it.id }) { Text(it.title, Modifier.height(48.dp)) } }
                    SongAlphabet(songs, SongOrder.Artist, state)
                }
            }
        }
        rule.onNodeWithTag("list").performTouchInput { swipeUp() }
        rule.onNodeWithTag("alphabet-index").assertIsDisplayed()
        rule.mainClock.advanceTimeBy(3_000)
        rule.onNodeWithTag("alphabet-index").assertDoesNotExist()
    }

    @Test fun recentlyAddedGetsAThumbInstead() {
        val songs = (0 until 60).map { SongItem("s$it", "Song $it", "x") }
        lateinit var state: androidx.compose.foundation.lazy.LazyListState
        rule.setContent {
            LiquidTubeTheme(darkTheme = true) {
                state = rememberLazyListState()
                Box(Modifier.fillMaxSize()) {
                    LazyColumn(state = state, modifier = Modifier.fillMaxSize().testTag("list")) { items(songs, key = { it.id }) { Text(it.title, Modifier.height(48.dp)) } }
                    SongAlphabet(songs, SongOrder.Added, state)
                }
            }
        }
        rule.onNodeWithTag("list").performTouchInput { swipeUp() }
        rule.onNodeWithTag("alphabet-index").assertDoesNotExist()
        rule.onNodeWithTag("fast-scroll").performTouchInput { swipeDown(startY = top + 1f, endY = bottom - 1f) }
        rule.waitForIdle()
        assertTrue("thumb drag did not scroll: ${state.firstVisibleItemIndex}", state.firstVisibleItemIndex > 40)
    }

    @Test fun alphabetStripOnlyForLongNameSortedLists() {
        val few = (1..5).map { SongItem("$it", "s$it", "x") }
        rule.setContent {
            LiquidTubeTheme(darkTheme = true) {
                val state = rememberLazyListState()
                Box(Modifier.fillMaxSize()) {
                    SongAlphabet(few, SongOrder.Name, state)
                    SongAlphabet((1..40).map { SongItem("$it", "s$it", "x") }, SongOrder.Artist, state)
                }
            }
        }
        rule.onNodeWithTag("alphabet-index").assertDoesNotExist()
    }

    @Test fun alphabetIndexTicksOncePerLetter() {
        val got = mutableListOf<Char>()
        rule.setContent { LiquidTubeTheme(darkTheme = true) { Box(Modifier.fillMaxSize()) { AlphabetIndex(setOf('#', 'A', 'B', 'C')) { got += it } } } }
        rule.onNodeWithTag("alphabet-index").performTouchInput { swipeDown(startY = top + 1f, endY = bottom - 1f) }
        rule.waitForIdle()
        // The whole alphabet is there (Apple Music style): a drag top to bottom reports letters once each, in order, from A to #.
        assertEquals('A', got.first()); assertEquals('#', got.last())
        assertEquals(got.distinct(), got)
        assertEquals(got.sortedBy { com.enes.liquidtube.data.SongOrder.FULL.indexOf(it) }, got)
        assertEquals("Z is drawn though no song starts with it", 1, rule.onAllNodes(androidx.compose.ui.test.hasText("Z"), useUnmergedTree = true).fetchSemanticsNodes().size)
    }

    // ------------------------------------------------------------ swipe to queue

    @Test fun swipeRightAddsOnce() {
        var added = 0
        rule.setContent {
            LiquidTubeTheme(darkTheme = true) {
                SwipeToEnqueue(enabled = true, onEnqueue = { added++ }) { Text("Swipe me", Modifier.fillMaxWidth().height(64.dp).testTag("swipe")) }
            }
        }
        rule.onNodeWithTag("swipe").performTouchInput { swipeRight(startX = left + 2f, endX = right - 2f) }
        rule.waitForIdle()
        assertEquals(1, added)
    }

    @Test fun disabledSwipeDoesNothing() {
        var added = 0
        rule.setContent {
            LiquidTubeTheme(darkTheme = true) {
                SwipeToEnqueue(enabled = false, onEnqueue = { added++ }) { Text("Swipe me", Modifier.fillMaxWidth().height(64.dp).testTag("swipe")) }
            }
        }
        rule.onNodeWithTag("swipe").performTouchInput { swipeRight(startX = left + 2f, endX = right - 2f) }
        rule.waitForIdle()
        assertEquals(0, added)
        assertNull(PartyState.active.value)
        assertFalse(added > 0)
    }
}

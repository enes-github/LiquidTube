package com.enes.liquidtube.qa

import android.app.Application
import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.enes.innertube.models.SongItem
import com.enes.liquidtube.playback.LocalPlayerConnection
import com.enes.liquidtube.ui.components.QuickPicksShelf
import com.enes.liquidtube.ui.components.SongRow
import com.enes.liquidtube.ui.components.SwipeToQueue
import com.enes.liquidtube.ui.theme.LiquidTubeTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Hostile tests for Home's song pages (QuickPicksShelf: a sideways grid of swipe-to-queue rows) and the swipe rows
 * elsewhere. The owner could not swipe across the pages because the rows took the drag. Each test tries to make the
 * grid stick or a song get queued by accident.
 */
@RunWith(QaRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w360dp-h800dp")
class SwipeGridHostileTest {
    @get:Rule val rule = createComposeRule()
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private lateinit var h: PlaybackHarness
    private var plays = mutableListOf<Int>()

    private fun songs(n: Int) = (0 until n).map { SongItem("s$it", "Song $it", "Artist $it") }
    private val seed = SongItem("seed", "Seed", "Seed artist")

    @Before fun setUp() {
        h = PlaybackHarness(context).attach()
        h.connection.play(listOf(seed, SongItem("seed2", "Seed 2", "x"))); idleMain()
    }

    @After fun tearDown() { h.release() }

    private fun show(content: @Composable () -> Unit) {
        rule.setContent {
            LiquidTubeTheme(darkTheme = true) {
                CompositionLocalProvider(LocalPlayerConnection provides h.connection) {
                    Box(Modifier.fillMaxSize()) { content() }
                }
            }
        }
        rule.waitForIdle()
    }

    private fun grid(n: Int) = show {
        LazyColumn(Modifier.fillMaxSize()) {
            item { QuickPicksShelf("Quick picks", songs(n), { _, i -> plays += i }) }
        }
    }

    /** The queue beyond the two seed songs. */
    private fun queued(): List<String> { idleMain(); rule.waitForIdle(); idleMain(); return h.player.ids() - setOf("seed", "seed2") }

    private fun node(text: String): SemanticsNodeInteraction = rule.onAllNodesWithText(text, useUnmergedTree = true)[0]
    private fun leftOf(text: String) = node(text).getUnclippedBoundsInRoot().left.value

    /** Every song row that is (partly) on screen. */
    private fun visibleRows(n: Int) = (0 until n).filter { i ->
        rule.onAllNodesWithText("Song $i", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() &&
            leftOf("Song $i") in -50f..360f
    }

    /** The grid's scroll position and its end, from its semantics (0 = first page, max = last page). */
    private fun range(): Pair<Float, Float> {
        rule.waitForIdle()
        val n = rule.onNode(androidx.compose.ui.test.SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsProperties.HorizontalScrollAxisRange)).fetchSemanticsNode()
        val r = n.config[androidx.compose.ui.semantics.SemanticsProperties.HorizontalScrollAxisRange]
        return r.value() to r.maxValue()
    }
    private fun scrolled() = range().first
    private fun atStart() = range().first <= 0.5f
    private fun atEnd() = range().let { it.first >= it.second - 0.5f }

    /** A horizontal swipe between two x positions on the screen (px; mdpi so px = dp), at the height of [text]'s row. */
    private fun swipeOnScreen(text: String, fromX: Float, toX: Float, duration: Long = 200) {
        val left = node(text).getUnclippedBoundsInRoot().left.value
        node(text).performTouchInput { swipe(Offset(fromX - left, centerY), Offset(toX - left, centerY), duration) }
    }

    private fun swipeRowLeft(i: Int, duration: Long = 200) =
        node("Song $i").performTouchInput { swipeLeft(startX = right - 2f, endX = (right - 2f) - 600f, durationMillis = duration) }

    private fun swipeRowRight(i: Int, duration: Long = 200) =
        node("Song $i").performTouchInput { swipeRight(startX = left + 2f, endX = left + 600f, durationMillis = duration) }

    // ------------------------------------------------------------ the owner's bug: the pages must scroll

    @Test fun swipingLeftFromInsideARowScrollsThePagesAndQueuesNothing() {
        grid(24)
        val before = leftOf("Song 0")
        swipeRowLeft(0)
        rule.waitForIdle()
        val visible = visibleRows(24)
        assertTrue("the grid moved: rows now on screen $visible", visible.none { it < 4 } || leftOf("Song 0") < before - 100)
        assertEquals("nothing queued by a page swipe", emptyList<String>(), queued())
    }

    @Test fun aFastFlingAcrossThePagesQueuesNothing() {
        grid(40)
        var flings = 0
        while (!atEnd() && flings++ < 10) {
            node("Song ${visibleRows(40).first()}").performTouchInput { swipeLeft(startX = right - 2f, endX = left - 300f, durationMillis = 40) }
            rule.waitForIdle()
        }
        assertTrue("flung to the end: ${range()} after $flings", atEnd())
        assertEquals("flinging across the pages queued nothing", emptyList<String>(), queued())
    }

    @Test fun aSlowCrawlLeftStillScrollsThePages() {
        grid(24)
        node("Song 0").performTouchInput {
            down(Offset(right - 4f, centerY))
            repeat(60) { moveBy(Offset(-6f, 0f)); advanceEventTime(30) }
            up()
        }
        assertTrue("slow drag scrolled: ${range()}", scrolled() > 150f)
        assertEquals(emptyList<String>(), queued())
    }

    @Test fun inTheMiddleNeitherDirectionQueuesAndBothScroll() {
        grid(40)
        swipeRowLeft(0); rule.waitForIdle()
        val mid = visibleRows(40).first()
        assertTrue("reached the middle: $mid", mid in 4..32)
        // rightward from the middle scrolls back instead of queueing
        swipeRowRight(mid); rule.waitForIdle()
        assertEquals("rightward in the middle queues nothing", emptyList<String>(), queued())
        assertTrue("and scrolls back: ${visibleRows(40)}", visibleRows(40).first() < mid)
        // leftward again: forward, still nothing queued
        val now = visibleRows(40).first()
        swipeRowLeft(now); rule.waitForIdle()
        assertTrue(visibleRows(40).first() > now)
        assertEquals(emptyList<String>(), queued())
    }

    @Test fun backAtTheStartARightSwipeQueuesAgain() {
        grid(24)
        swipeRowLeft(0); rule.waitForIdle()
        // all the way back
        var tries = 0
        while (!atStart() && tries++ < 10) {
            node("Song ${visibleRows(24).first()}").performTouchInput { swipeRight(startX = left + 2f, endX = left + 700f, durationMillis = 80) }
            rule.waitForIdle()
        }
        assertTrue(atStart())
        assertEquals("scrolling back queued nothing", emptyList<String>(), queued())
        swipeRowRight(1); rule.waitForIdle()
        assertEquals(listOf("s1"), queued())
    }

    @Test fun deliberateRightSwipeOnTheFirstPageQueuesExactlyOnce() {
        grid(24)
        swipeRowRight(2)
        assertEquals(listOf("s2"), queued())
        assertTrue("the page did not move", visibleRows(24).contains(0))
    }

    @Test fun atTheEndALeftSwipePlaysNext() {
        grid(12)
        var tries = 0
        while (!atEnd() && tries++ < 10) {
            node("Song ${visibleRows(12).last()}").performTouchInput { swipeLeft(startX = right - 2f, endX = left - 400f, durationMillis = 60) }
            rule.waitForIdle()
        }
        assertTrue("at the end: ${range()}", atEnd())
        val before = queued()
        assertTrue("getting to the end queued nothing: $before", before.isEmpty())
        swipeRowLeft(11)
        assertEquals("play next goes right after what plays", "s11", h.player.ids()[h.player.ids().indexOf("seed") + 1])
    }

    // ------------------------------------------------------------ odd drags

    @Test fun aDragThatTurnsBackQueuesNothing() {
        grid(24)
        node("Song 1").performTouchInput {
            down(Offset(left + 4f, centerY))
            repeat(10) { moveBy(Offset(30f, 0f)); advanceEventTime(16) }    // 300 px right: armed
            repeat(20) { moveBy(Offset(-30f, 0f)); advanceEventTime(16) }   // and back 600 px left
            up()
        }
        assertEquals("let go back where it started (or past it): nothing", emptyList<String>(), queued())
    }

    @Test fun aRightDragThatStopsShortOfTheTriggerQueuesNothing() {
        grid(24)
        node("Song 1").performTouchInput {
            down(Offset(left + 4f, centerY))
            repeat(5) { moveBy(Offset(12f, 0f)); advanceEventTime(16) }     // 60 px < 90 dp
            up()
        }
        assertEquals(emptyList<String>(), queued())
    }

    @Test fun movesJustUnderTheTouchSlopAreATapNotASwipe() {
        grid(24)
        node("Song 3").performTouchInput {
            down(Offset(centerX, centerY))
            moveBy(Offset(viewConfiguration.touchSlop - 1f, 0f))
            up()
        }
        assertEquals(emptyList<String>(), queued())
        assertTrue("a near-still touch is a tap: $plays", plays.size <= 1)
        assertTrue(plays.all { it == 3 })
    }

    @Test fun movesJustOverTheSlopRightOnPageOneDontLeakToThePlayButton() {
        grid(24)
        node("Song 3").performTouchInput {
            down(Offset(centerX, centerY))
            moveBy(Offset(viewConfiguration.touchSlop + 2f, 0f))
            up()
        }
        assertEquals("a tiny swipe neither plays nor queues", emptyList<Int>(), plays)
        assertEquals(emptyList<String>(), queued())
    }

    @Test fun twoFingersOnOneRowDontQueueTwiceOrCrash() {
        grid(24)
        node("Song 1").performTouchInput {
            down(0, Offset(left + 4f, centerY))
            down(1, Offset(left + 40f, centerY))
            repeat(15) { moveBy(0, Offset(30f, 0f)); moveBy(1, Offset(30f, 0f)); advanceEventTime(16) }
            up(1); up(0)
        }
        val q = queued()
        assertTrue("at most one add: $q", q.size <= 1 && q.all { it == "s1" })
    }

    @Test fun twoFingersPullingApartDontWedgeTheGrid() {
        grid(24)
        node("Song 0").performTouchInput {
            down(0, Offset(centerX, centerY))
            down(1, Offset(centerX + 10f, centerY))
            repeat(10) { moveBy(0, Offset(-25f, 0f)); moveBy(1, Offset(25f, 0f)); advanceEventTime(16) }
            up(0); up(1)
        }
        rule.waitForIdle()
        // the grid still answers a normal swipe afterwards
        swipeRowLeft(visibleRows(24).first()); rule.waitForIdle()
        assertTrue(visibleRows(24).first() >= 2)
        assertEquals(emptyList<String>(), queued())
    }

    @Test fun aTapRightAfterAScrollPlaysTheRowTapped() {
        grid(24)
        swipeRowLeft(0); rule.waitForIdle()
        val target = visibleRows(24).first { leftOf("Song $it") >= 0f }
        node("Song $target").performClick()
        rule.waitForIdle()
        assertEquals(listOf(target), plays)
        assertEquals(emptyList<String>(), queued())
    }

    @Test fun verticalDragsOverTheGridScrollThePageNotTheRows() {
        show {
            LazyColumn(Modifier.fillMaxSize().testTag("page")) {
                item { QuickPicksShelf("Quick picks", songs(24), { _, i -> plays += i }) }
                items(30) { Text("filler $it", Modifier.fillMaxWidth().height(80.dp)) }
            }
        }
        node("Song 1").performTouchInput { swipeUp(startY = bottom - 2f, endY = top - 600f, durationMillis = 200) }
        rule.waitForIdle()
        rule.onNodeWithTag("page").performTouchInput { swipeDown() }
        rule.waitForIdle()
        assertEquals(emptyList<String>(), queued())
        assertEquals(emptyList<Int>(), plays)
    }

    // ------------------------------------------------------------ right-to-left phones (Arabic, Hebrew, Persian system language)

    private fun rtlGrid(n: Int) = show {
        CompositionLocalProvider(androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Rtl) {
            LazyColumn(Modifier.fillMaxSize()) { item { QuickPicksShelf("Quick picks", songs(n), { _, i -> plays += i }) } }
        }
    }

    @Test fun rightToLeftThePagesStillSwipeForward() {
        rtlGrid(24)
        assertTrue(atStart())
        // in RTL the next page is to the left: the finger moves right
        node("Song 0").performTouchInput { swipeRight(startX = left + 2f, endX = left + 600f, durationMillis = 200) }
        assertTrue("an RTL grid scrolls forward from page one: ${range()} queued ${queued()}", scrolled() > 0.5f)
        assertEquals("and queues nothing", emptyList<String>(), queued())
    }

    @Test fun rightToLeftTheFreeDirectionsStillQueue() {
        rtlGrid(24)
        // on page one of an RTL grid the free direction is leftward
        swipeOnScreen("Song 1", 330f, 30f)
        assertTrue("page one stays put: ${range()}", atStart())
        assertEquals("a deliberate swipe on page one acts on the song", listOf("s1"), queued())
    }

    // ------------------------------------------------------------ a grid with one page

    @Test fun oneShortPageSwipesBothWays() {
        grid(3)
        swipeRowRight(0)
        assertEquals(listOf("s0"), queued())
        swipeRowLeft(1)
        assertEquals("play next right after what plays", "s1", h.player.ids()[h.player.ids().indexOf("seed") + 1])
    }

    @Test fun anEmptyGridIsHarmless() {
        grid(0)
        rule.onNodeWithText("Quick picks").performTouchInput { swipeLeft(); swipeRight() }
        assertEquals(emptyList<String>(), queued())
    }

    @Test fun songsArrivingWhileScrolledKeepTheRules() {
        var list by androidx.compose.runtime.mutableStateOf(songs(4))
        show { LazyColumn(Modifier.fillMaxSize()) { item { QuickPicksShelf("Quick picks", list, { _, i -> plays += i }) } } }
        // one page: both directions are allowed
        list = songs(40); rule.waitForIdle()
        // now many pages: a left swipe on page one must scroll, not play next
        swipeRowLeft(0); rule.waitForIdle()
        assertEquals("grew to many pages: leftward scrolls", emptyList<String>(), queued())
        assertTrue(visibleRows(40).first() >= 2)
    }

    // ------------------------------------------------------------ ordinary song lists still swipe both ways

    @Test fun ordinaryListRowsStillQueueAndPlayNext() {
        show {
            LazyColumn(Modifier.fillMaxSize()) {
                items(songs(6), key = { it.id }) { s -> SwipeToQueue(s) { SongRow(s, onClick = {}) } }
            }
        }
        node("Song 0").performTouchInput { swipeRight(startX = left + 2f, endX = left + 500f) }
        assertEquals(listOf("s0"), queued())
        swipeOnScreen("Song 4", 340f, 20f)
        assertEquals("s4", h.player.ids()[h.player.ids().indexOf("seed") + 1])
    }

    @Test fun swipeSpamOnOneRowQueuesOncePerSwipe() {
        show {
            LazyColumn(Modifier.fillMaxSize()) {
                items(songs(3), key = { it.id }) { s -> SwipeToQueue(s) { SongRow(s, onClick = {}) } }
            }
        }
        repeat(10) { node("Song 0").performTouchInput { swipeRight(startX = left + 2f, endX = left + 500f, durationMillis = 30) }; rule.waitForIdle() }
        assertEquals("10 swipes, 10 adds, nothing else", List(10) { "s0" }, queued())
    }
}

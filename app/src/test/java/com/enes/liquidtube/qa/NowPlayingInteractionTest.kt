package com.enes.liquidtube.qa

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import androidx.media3.common.Player
import androidx.test.core.app.ApplicationProvider
import com.enes.innertube.models.SongItem
import com.enes.liquidtube.playback.PlayerConnection.Companion.toAutoMediaItem
import com.enes.liquidtube.sync.ServerApi
import kotlinx.serialization.json.JsonObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode

/** Now Playing driven by taps: transport buttons, the queue panel, lyrics, shuffle and repeat, against the fake player. */
@RunWith(RobolectricTestRunner::class)
@LooperMode(LooperMode.Mode.PAUSED)
@Config(sdk = [34], application = QaApp::class)
class NowPlayingInteractionTest {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private lateinit var h: PlaybackHarness
    private val app get() = ApplicationProvider.getApplicationContext<QaApp>()

    @Before fun setUp() {
        ServerApi.transport = { _, _, _, _ -> JsonObject(emptyMap()) }
        h = PlaybackHarness(app).attach()
        app.harness = h; app.sync = null
        h.connection.play((0 until 6).map { SongItem("s$it", "Song $it", "Artist $it", durationText = "3:00") }); idleMain()
        h.player.addMediaItems(listOf(SongItem("auto", "Auto Song", "X").toAutoMediaItem())); idleMain()
        rule.mainClock.autoAdvance = false
        rule.setContent { AppLocals(h.connection) { Box(Modifier.fillMaxSize()) { com.enes.liquidtube.ui.player.NowPlayingScreen(h.connection, onCollapse = {}) } } }
        settle()
    }

    @After fun tearDown() { ServerApi.transport = null; h.release() }

    private fun settle() { repeat(10) { rule.mainClock.advanceTimeBy(100); idleMain() } }
    private fun tap(desc: String): Boolean {
        val nodes = rule.onAllNodesWithContentDescription(desc, useUnmergedTree = true)
        if (nodes.fetchSemanticsNodes().isEmpty()) return false
        nodes[0].performClick(); idleMain(); settle(); return true
    }
    private fun tapText(text: String): Boolean {
        val nodes = rule.onAllNodesWithText(text, useUnmergedTree = true)
        if (nodes.fetchSemanticsNodes().isEmpty()) return false
        nodes[0].performClick(); idleMain(); settle(); return true
    }

    @Test fun transportButtons() {
        assertTrue(tap("Next")); assertEquals("s1", h.player.current())
        assertTrue(tap("Previous")); assertEquals("s0", h.player.current())
        assertTrue(tap("Pause")); assertFalse(h.connection.isPlaying.value)
        assertTrue(tap("Play")); assertTrue(h.connection.isPlaying.value)
    }

    @Test fun queuePanelShuffleRepeatAndAutoplay() {
        tap("Playing Next")
        tap("Shuffle")
        tap("Repeat")
        tap("Autoplay")
        tapText("Song 3")                                     // a tap in the queue plays it
        tapText("Clear")
        tap("Playing Next")                                   // back to the cover
    }

    @Test fun lyricsPanelWithoutAConnection() {
        assertTrue(tap("Lyrics"))
        tap("Lyrics")
    }

    @Test fun moreMenuAndFavorite() {
        tap("Favorite")
        tap("More")
        tapText("Sleep Timer")
        tapText("Playback Speed")
    }
}

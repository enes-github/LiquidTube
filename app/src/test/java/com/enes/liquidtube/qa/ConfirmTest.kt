package com.enes.liquidtube.qa

import android.app.Application
import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ApplicationProvider
import com.enes.liquidtube.sync.FriendsCache
import com.enes.liquidtube.sync.PartyState
import com.enes.liquidtube.sync.ServerApi
import com.enes.liquidtube.ui.components.Confirm
import com.enes.liquidtube.ui.components.ConfirmHost
import com.enes.liquidtube.ui.navigation.PendingNav
import com.enes.liquidtube.ui.theme.AppLanguage
import com.enes.liquidtube.ui.theme.LiquidTubeTheme
import com.enes.liquidtube.ui.theme.LocalWashFade
import com.enes.liquidtube.ui.theme.Motion
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode

/** The confirmation before anything that loses data or affects others: nothing happens until the red button. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class ConfirmTest {
    @get:Rule val rule = createComposeRule()
    @After fun reset() { Confirm.cancel(); Confirm.inDialog = false }

    private fun host(dialog: Boolean = false) = rule.setContent { LiquidTubeTheme { Box(Modifier.fillMaxSize()) { ConfirmHost(dialog) } } }

    @Test fun cancelDoesNothing() {
        var done = 0
        host()
        rule.runOnUiThread { Confirm.ask("Remove maya?", "You stop seeing…", "Remove") { done++ } }
        rule.waitForIdle()
        assertEquals(1, rule.onAllNodesWithText("Remove maya?").fetchSemanticsNodes().size)
        rule.onNodeWithTag("confirm-cancel").performClick()
        rule.waitForIdle()
        assertEquals(0, done)
        assertNull(Confirm.spec)
        assertEquals("the dialog is gone", 0, rule.onAllNodesWithText("Remove maya?").fetchSemanticsNodes().size)
    }

    @Test fun theRedButtonDoesItOnce() {
        var done = 0
        host()
        rule.runOnUiThread { Confirm.ask("Clear the queue?", "Every song after this one…", "Clear") { done++ } }
        rule.waitForIdle()
        rule.onNodeWithTag("confirm-ok").performClick()
        rule.waitForIdle()
        assertEquals(1, done)
        Confirm.accept()   // a second tap after it closed does nothing
        assertEquals(1, done)
    }

    @Test fun aQuestionShowsOnlyInTheHostOnTop() {
        host(dialog = false)
        rule.runOnUiThread { Confirm.inDialog = true; Confirm.ask("End the party?", "…", "End") {} }
        rule.waitForIdle()
        assertEquals("the app's host stays quiet while the social dialog is open", 0, rule.onAllNodesWithText("End the party?").fetchSemanticsNodes().size)
        rule.runOnUiThread { Confirm.inDialog = false }
        rule.waitForIdle()
        assertEquals(1, rule.onAllNodesWithText("End the party?").fetchSemanticsNodes().size)
    }

    @Test fun backgroundChangeFadesAndEndsOnTheNewOne() {
        val wash = mutableStateOf("none")
        var progress = -1f; var to = ""
        rule.mainClock.autoAdvance = false
        rule.setContent { LiquidTubeTheme(wash = wash.value) { val f = LocalWashFade.current; to = f?.to.orEmpty(); progress = f?.progress?.invoke() ?: -1f } }
        rule.mainClock.advanceTimeBy(50)
        rule.runOnUiThread { wash.value = "aurora"; androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications() }
        rule.mainClock.advanceTimeBy(16)
        rule.mainClock.advanceTimeBy(100)
        assertEquals("aurora", to)
        assertTrue("on its way: $progress", progress in 0f..0.999f)
        rule.mainClock.advanceTimeBy(500)
        assertEquals("ends exactly on the new background", 1f, progress, 0f)
    }
}

/** Destructive actions in the Friends dialog ask first, and the server hears nothing until the answer is yes. */
@RunWith(RobolectricTestRunner::class)
@LooperMode(LooperMode.Mode.PAUSED)
@Config(sdk = [34], application = QaApp::class, qualifiers = "w411dp-h891dp")   // a phone-sized screen: the friend card is on it
class SocialConfirmTest {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private lateinit var h: PlaybackHarness
    private val app get() = ApplicationProvider.getApplicationContext<QaApp>()
    private val calls = mutableListOf<String>()

    @Before fun setUp() {
        AppLanguage.code = "en"
        NoNetwork.install()
        FriendsCache.clear(app)
        ServerApi.transport = { path, _, _, _ ->
            synchronized(calls) { calls += path }
            if (path == "/friends") buildJsonObject { put("share", true); put("friends", buildJsonArray { add(buildJsonObject { put("username", "maya") }) }) }
            else JsonObject(emptyMap())
        }
        app.getSharedPreferences("server_sync", Context.MODE_PRIVATE).edit().putString("token", "t").putString("account", "me").commit()
        h = PlaybackHarness(app).attach()
        app.harness = h; app.sync = null
    }

    @After fun tearDown() { Confirm.cancel(); PendingNav.link.value = null; ServerApi.transport = null; AppLanguage.code = ""; PartyState.leave(); FriendsCache.clear(app); h.release() }

    private fun pump(times: Int = 12) = repeat(times) { rule.mainClock.advanceTimeBy(100); idleMain(); Thread.sleep(3) }

    @Test fun removingAFriendAsksFirst() {
        rule.mainClock.autoAdvance = false
        rule.setContent { AppLocals(h.connection) { Box(Modifier.fillMaxSize()) { com.enes.liquidtube.sync.LinkSheet(h.connection) } } }
        pump(3)
        PendingNav.link.value = "friends" to ""
        pump(20)
        val remove = rule.onAllNodesWithText("Remove Friend", useUnmergedTree = true).fetchSemanticsNodes()
        // The X has "Remove Friend" as its description.
        val byDescription = rule.onAllNodes(androidx.compose.ui.test.hasContentDescription("Remove Friend"), useUnmergedTree = true)
        assertTrue("the friend card is there", remove.isNotEmpty() || byDescription.fetchSemanticsNodes().isNotEmpty())
        byDescription[0].performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        pump(5)
        assertTrue("asked", Confirm.spec?.title?.contains("maya") == true)
        assertFalse("nothing sent yet", synchronized(calls) { calls.any { it == "/friends/remove" } })
        assertTrue("shown inside the dialog", rule.onAllNodesWithTag("confirm-ok", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
        rule.onAllNodesWithTag("confirm-ok", useUnmergedTree = true)[0].performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        pump(10)
        assertTrue("sent after yes", synchronized(calls) { calls.any { it == "/friends/remove" } })
    }

    @Test fun cancellingKeepsTheFriend() {
        rule.mainClock.autoAdvance = false
        rule.setContent { AppLocals(h.connection) { Box(Modifier.fillMaxSize()) { com.enes.liquidtube.sync.LinkSheet(h.connection) } } }
        pump(3)
        PendingNav.link.value = "friends" to ""
        pump(20)
        rule.onAllNodes(androidx.compose.ui.test.hasContentDescription("Remove Friend"), useUnmergedTree = true)[0].performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        pump(5)
        rule.onAllNodesWithTag("confirm-cancel", useUnmergedTree = true)[0].performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        pump(10)
        assertNull(Confirm.spec)
        assertFalse(synchronized(calls) { calls.any { it == "/friends/remove" } })
    }
}

/** A pushed page's back button and large title sit on one row (the title to its right, centred with it). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class HeaderRowTest {
    @get:Rule val rule = createComposeRule()

    @Test fun backButtonAndTitleShareARow() {
        AppLanguage.code = "en"
        rule.setContent {
            LiquidTubeTheme {
                com.enes.liquidtube.ui.components.ScreenScaffold("Appearance", onBack = {}) { item { androidx.compose.material3.Text("row") } }
            }
        }
        rule.waitForIdle()
        val back = rule.onAllNodes(androidx.compose.ui.test.hasContentDescription("Back"), useUnmergedTree = true).fetchSemanticsNodes().first().boundsInRoot
        val title = rule.onAllNodesWithText("Appearance", useUnmergedTree = true).fetchSemanticsNodes().first().boundsInRoot
        assertTrue("title right of the button: $back $title", title.left >= back.right)
        val density = rule.density.density
        assertTrue("vertically centred together (${back.center.y} vs ${title.center.y})", kotlin.math.abs(back.center.y - title.center.y) <= 8 * density)
        AppLanguage.code = ""
    }
}

package com.enes.liquidtube.qa

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.enes.innertube.models.SongItem
import com.enes.liquidtube.sync.PartyState
import com.enes.liquidtube.sync.ServerApi
import com.enes.liquidtube.sync.json
import com.enes.liquidtube.ui.navigation.PendingNav
import com.enes.liquidtube.ui.theme.AppLanguage
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode

/** The friend, party, group and shared-playlist pages (LinkSheet) against a fake server, signed in and out. */
@RunWith(ParameterizedRobolectricTestRunner::class)
@LooperMode(LooperMode.Mode.PAUSED)
@Config(sdk = [34], application = QaApp::class)
class SocialScreensTest(private val signedIn: Boolean, private val lang: String) {
    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "signedIn={0} lang={1}")
        fun params() = listOf(arrayOf<Any>(true, "en"), arrayOf<Any>(false, "tr"), arrayOf<Any>(true, "de"))
    }

    @get:Rule val hangGuard = HangGuard()
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private lateinit var h: PlaybackHarness
    private val app get() = ApplicationProvider.getApplicationContext<QaApp>()
    private fun s(id: String) = SongItem(id, "Song $id", "Artist $id")

    private val answers: Map<String, JsonObject> by lazy {
        mapOf(
            "/friends" to buildJsonObject {
                put("share", true)
                put("friends", buildJsonArray {
                    add(buildJsonObject { put("username", "maya"); put("shares", true); put("now", buildJsonObject { put("song", s("n").json()) })
                        put("party", buildJsonObject { put("code", "P2"); put("name", "Fun"); put("state", "invited"); put("listeners", 3) }) })
                    add(buildJsonObject { put("username", "noah"); put("last", s("l").json()); put("party", buildJsonObject { put("code", "G2"); put("name", "Grp"); put("state", "member"); put("mode", "group") }) })
                    add(buildJsonObject { put("username", "sam") })
                })
                put("incoming", buildJsonArray { add(JsonPrimitive("ali")) }); put("outgoing", buildJsonArray { add(JsonPrimitive("zoe")) })
            },
            "/collab" to buildJsonObject { put("lists", buildJsonArray { add(buildJsonObject { put("id", "C1"); put("title", "Shared mix"); put("by", "maya"); put("songs", 2); put("members", buildJsonArray { add(JsonPrimitive("maya")); add(JsonPrimitive("noah")) }) }) }) },
            "/collab/C1" to buildJsonObject {
                put("title", "Shared mix"); put("by", "maya"); put("mine", true); put("member", true); put("members", buildJsonArray { add(JsonPrimitive("maya")); add(JsonPrimitive("noah")) })
                put("songs", buildJsonArray { add(buildJsonObject { put("id", "a"); put("title", "A"); put("artists", "x"); put("addedBy", "noah") }); add(buildJsonObject { put("id", "b"); put("title", "B"); put("artists", "y"); put("addedBy", "maya") }) })
            },
            "/party/P1" to buildJsonObject {
                put("name", "Road trip"); put("host", "maya"); put("approve", true); put("state", "member")
                put("songs", buildJsonArray { add(s("p1").json()) }); put("listeners", 4)
                put("now", buildJsonObject { put("song", s("now").json()); put("positionMs", 1000); put("playing", true) })
                put("queue", buildJsonArray { add(buildJsonObject { put("id", "q1"); put("title", "Q1"); put("artists", "x"); put("by", "noah") }) })
            },
            "/party/mine" to buildJsonObject { },
            "/share/S1" to buildJsonObject { put("title", "A shared list"); put("by", "maya"); put("songs", buildJsonArray { add(s("sh").json()) }) },
        )
    }

    @Before fun setUp() {
        AppLanguage.code = lang
        NoNetwork.install()
        ServerApi.transport = { path, _, _, _ -> answers.entries.filter { path.startsWith(it.key) }.maxByOrNull { it.key.length }?.value ?: JsonObject(emptyMap()) }
        app.getSharedPreferences("server_sync", Context.MODE_PRIVATE).edit().apply { if (signedIn) putString("token", "t").putString("account", "me") else remove("token") }.commit()
        h = PlaybackHarness(app).attach()
        app.harness = h; app.sync = null
        h.connection.play(listOf(s("1"), s("2"), SongItem("local:9", "memo", "me"))); idleMain()
    }

    @After fun tearDown() { PendingNav.link.value = null; ServerApi.transport = null; AppLanguage.code = ""; PartyState.leave(); h.release() }

    private fun pump(times: Int = 25) = repeat(times) { rule.mainClock.advanceTimeBy(100); idleMain(); Thread.sleep(2) }
    private fun tapText(t: String) { val n = rule.onAllNodesWithText(t, substring = true, useUnmergedTree = true); if (n.fetchSemanticsNodes().isNotEmpty()) runCatching { n[0].performClick(); pump(8) } }

    private fun open(kind: String, code: String) {
        rule.mainClock.autoAdvance = false
        rule.setContent { AppLocals(h.connection) { Box(Modifier.fillMaxSize()) { com.enes.liquidtube.sync.LinkSheet(h.connection) } } }
        pump(5)
        PendingNav.link.value = kind to code
        pump()
    }

    @Test fun friends() { open("friends", ""); tapText("maya"); tapText("Add"); tapText("Requests") }
    @Test fun partyGuest() { open("party", "P1"); tapText("Song"); tapText("Leave") }
    @Test fun partyHost() { open("partyhost", ""); tapText("Start") }
    @Test fun groupHost() { open("grouphost", ""); tapText("Start") }
    @Test fun sharedList() { open("share", "S1"); tapText("Save") }
    @Test fun sharedPlaylistPage() {
        rule.mainClock.autoAdvance = false
        rule.setContent { AppLocals(h.connection) { Box(Modifier.fillMaxSize()) { com.enes.liquidtube.ui.collection.LiquidPlaylistScreen("C1") {} } } }
        pump(30)
        tapText("Song a")
    }
    @Test fun goneAfterClose() { open("friends", ""); PendingNav.link.value = null; pump() }
}

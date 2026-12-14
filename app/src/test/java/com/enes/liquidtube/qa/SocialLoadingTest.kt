package com.enes.liquidtube.qa

import android.app.Application
import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.test.core.app.ApplicationProvider
import com.enes.innertube.models.SongItem
import com.enes.liquidtube.sync.FriendsCache
import com.enes.liquidtube.sync.PartyGuess
import com.enes.liquidtube.sync.PartyState
import com.enes.liquidtube.sync.ServerApi
import com.enes.liquidtube.sync.SocialBack
import com.enes.liquidtube.sync.firstPartyGuess
import com.enes.liquidtube.sync.firstShare
import com.enes.liquidtube.sync.hostCardKind
import com.enes.liquidtube.sync.json
import com.enes.liquidtube.sync.parseFriends
import com.enes.liquidtube.sync.qrMatrix
import com.enes.liquidtube.sync.staggerDelayMs
import com.enes.liquidtube.ui.navigation.PendingNav
import com.enes.liquidtube.ui.theme.AppLanguage
import kotlinx.coroutines.awaitCancellation
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode

/** The social pages' first frame: from what was saved, never a default the server then flips; and the back gesture's rules. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class SocialLogicTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private fun friendsJson(share: Boolean) = buildJsonObject {
        put("share", share)
        put("friends", buildJsonArray { add(buildJsonObject { put("username", "maya"); put("now", buildJsonObject { put("song", SongItem("n", "N", "x").json()) }) }) })
        put("incoming", buildJsonArray { add(JsonPrimitive("ali")) })
    }

    @After fun clear() = FriendsCache.clear(context)

    @Test fun cacheKeepsFriendsAndShareAndSurvivesGarbage() {
        assertNull(FriendsCache.friends(context)); assertNull(FriendsCache.share(context))
        FriendsCache.saveFriends(context, friendsJson(share = false))
        assertEquals(listOf("maya"), FriendsCache.friends(context)!!.friends.map { it.name })
        assertEquals(false, FriendsCache.share(context))
        FriendsCache.saveShare(context, true)
        assertEquals(true, FriendsCache.share(context))
        context.getSharedPreferences("friends_cache", Context.MODE_PRIVATE).edit().putString("friends", "{not json").putString("party", "[1,2]").commit()
        assertNull("a broken copy is no copy", FriendsCache.friends(context))
        assertEquals("a broken party is read as none, not a crash", PartyGuess.None, FriendsCache.party(context))
    }

    @Test fun hostileFriendsAnswersParse() {
        val odd = buildJsonObject {
            put("share", "yes"); put("friends", buildJsonArray { add(JsonPrimitive(3)); add(buildJsonObject { put("username", "ü\u0000名"); put("party", JsonPrimitive("x")) }) })
            put("incoming", JsonPrimitive("ali"))
        }
        val f = parseFriends(odd)
        assertFalse(f.share); assertEquals(listOf("ü\u0000名"), f.friends.map { it.name }); assertTrue(f.incoming.isEmpty())
        assertTrue(parseFriends(JsonObject(emptyMap())).friends.isEmpty())
    }

    @Test fun partyKnownBeforeTheFirstFrame() {
        val saved = PartyGuess.Hosting(buildJsonObject { put("code", "P1"); put("name", "Road trip") })
        // Hosting now (in memory) wins: the saved copy is used when it is the same party.
        assertEquals(saved, firstPartyGuess("P1", false, saved))
        val other = firstPartyGuess("G9", true, saved) as PartyGuess.Hosting
        assertEquals("G9", (other.party["code"] as JsonPrimitive).content)
        assertEquals("group", (other.party["mode"] as JsonPrimitive).content)
        assertEquals(PartyGuess.Unknown, firstPartyGuess(null, false, PartyGuess.Unknown))
        assertEquals(PartyGuess.None, firstPartyGuess(null, false, PartyGuess.None))
        assertEquals(listOf(0, 1, 2), listOf(PartyGuess.Unknown, PartyGuess.None, saved).map(::hostCardKind))
    }

    @Test fun shareSwitchNeverGuesses() {
        assertNull("unknown shows loading", firstShare(null, null))
        assertEquals(false, firstShare(null, false))
        assertEquals("the server's answer wins", true, firstShare(parseFriends(friendsJson(true)), false))
    }

    @Test fun staggerIsSmallAndCapped() {
        assertEquals(0L, staggerDelayMs(-3)); assertEquals(40L, staggerDelayMs(1)); assertEquals(250L, staggerDelayMs(1000))
        com.enes.liquidtube.ui.theme.Motion.setReduced(true)
        try { assertEquals("Remove animations: all at once", 0L, staggerDelayMs(5)) } finally { com.enes.liquidtube.ui.theme.Motion.setReduced(false) }
    }

    @Test fun qrIsMadeForAnyTextOrNothing() {
        assertNotNull(qrMatrix("https://yilansoft.com/liquidtube/webplayer/party/ABC"))
        assertNull("too long for a QR code", qrMatrix("x".repeat(10_000)))
        assertNull(qrMatrix(""))
    }

    @Test fun backGestureMovesTheRightThing() {
        assertEquals(SocialBack.Route.Inner, SocialBack.route(hasInner = true, hasPrevious = true))
        assertEquals(SocialBack.Route.Previous, SocialBack.route(hasInner = false, hasPrevious = true))
        assertEquals(SocialBack.Route.Close, SocialBack.route(hasInner = false, hasPrevious = false))
        assertEquals(0f, SocialBack.follow(-1f), 0f); assertEquals(1f, SocialBack.follow(7f), 0f)
        assertTrue("on the page curve: fast start", SocialBack.follow(0.25f) > 0.25f)
        assertEquals(-250f, SocialBack.underShift(1000f, 1f), 0.01f); assertEquals(0f, SocialBack.underShift(1000f, -2f), 0f)
        assertEquals(400, SocialBack.remainingMs(0f)); assertEquals(120, SocialBack.remainingMs(0.99f))
        assertEquals(120, SocialBack.remainingMs(0f, back = true)); assertEquals(200, SocialBack.remainingMs(0.5f, back = true))
    }
}

/** The Friends page drawn before the server answers (it never does here): only saved values or placeholders show. */
@RunWith(RobolectricTestRunner::class)
@LooperMode(LooperMode.Mode.PAUSED)
@Config(sdk = [34], application = QaApp::class)
class SocialLoadingTest {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private lateinit var h: PlaybackHarness
    private val app get() = ApplicationProvider.getApplicationContext<QaApp>()

    @Before fun setUp() {
        AppLanguage.code = "en"
        NoNetwork.install()
        FriendsCache.clear(app)
        com.enes.liquidtube.ui.components.Confirm.cancel()
        ServerApi.transport = { _, _, _, _ -> awaitCancellation() }   // a server that never answers
        app.getSharedPreferences("server_sync", Context.MODE_PRIVATE).edit().putString("token", "t").putString("account", "me").commit()
        h = PlaybackHarness(app).attach()
        app.harness = h; app.sync = null
    }

    @After fun tearDown() { PendingNav.link.value = null; ServerApi.transport = null; AppLanguage.code = ""; PartyState.leave(); FriendsCache.clear(app); h.release() }

    private fun pump(times: Int = 12) = repeat(times) { rule.mainClock.advanceTimeBy(100); idleMain(); Thread.sleep(2) }
    private fun openFriends() {
        rule.mainClock.autoAdvance = false
        rule.setContent { AppLocals(h.connection) { Box(Modifier.fillMaxSize()) { com.enes.liquidtube.sync.LinkSheet(h.connection) } } }
        pump(3)
        PendingNav.link.value = "friends" to ""
        pump()
    }
    private fun count(tag: String) = rule.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().size
    private fun countText(t: String) = rule.onAllNodesWithText(t, substring = true, useUnmergedTree = true).fetchSemanticsNodes().size

    @Test fun firstVisitShowsPlaceholdersNotDefaults() {
        openFriends()
        assertTrue("friend placeholders", count("friend-placeholder") > 0)
        assertTrue("host card placeholder", count("host-placeholder") > 0)
        assertEquals("the switch shows as loading", 1, count("share-loading"))
        assertEquals("no switch guessed off", 0, rule.onAllNodes(isToggleable(), useUnmergedTree = true).fetchSemanticsNodes().size)
        assertEquals("never both start cards before the answer", 0, countText("Start a party"))
    }

    @Test fun savedShareOnShowsOnAtOnce() {
        FriendsCache.saveFriends(app, buildJsonObject { put("share", true); put("friends", buildJsonArray { add(buildJsonObject { put("username", "maya") }) }) })
        openFriends()
        assertEquals(0, count("share-loading"))
        rule.onNode(isToggleable(), useUnmergedTree = true).assertIsOn()
        assertTrue("the saved friend shows at once", countText("maya") > 0)
        assertEquals(0, count("friend-placeholder"))
    }

    @Test fun savedShareOffStaysOff() {
        FriendsCache.saveShare(app, false)
        openFriends()
        rule.onNode(isToggleable(), useUnmergedTree = true).assertIsOff()
    }

    @Test fun hostingSessionShowsManageNotStart() {
        FriendsCache.saveParty(app, buildJsonObject { put("code", "G1"); put("mode", "group"); put("name", "Grp") })
        openFriends()
        assertTrue(countText("Manage") > 0)
        assertEquals(0, countText("Start a party"))
        assertEquals(0, countText("Start a group session"))
    }

    @Test fun notHostingShowsBothStartCards() {
        FriendsCache.saveParty(app, null)
        openFriends()
        assertTrue(countText("Start a party") > 0 && countText("Start a group session") > 0)
        assertEquals(0, count("host-placeholder"))
    }

    @Test fun hostPageKnowsItsPartyWithoutWaiting() {
        FriendsCache.saveParty(app, buildJsonObject { put("code", "P1"); put("name", "Road trip") })
        rule.mainClock.autoAdvance = false
        rule.setContent { AppLocals(h.connection) { Box(Modifier.fillMaxSize()) { com.enes.liquidtube.sync.LinkSheet(h.connection) } } }
        pump(3)
        PendingNav.link.value = "partyhost" to ""
        pump()
        val texts = rule.onAllNodes(androidx.compose.ui.test.hasText("", substring = true), useUnmergedTree = true).fetchSemanticsNodes().map { n -> n.config.getOrElseNullable(androidx.compose.ui.semantics.SemanticsProperties.Text) { null }?.joinToString().orEmpty() }
        assertTrue("the running party's page, not the start page: $texts", texts.any { it.equals("Your party", ignoreCase = true) } && countText("Friends you invite walk straight in") > 0)
        assertEquals(0, countText("Start Party"))
    }

    // ------------------------------------------------------------ predictive back inside the dialog

    private fun dispatcher() = (org.robolectric.shadows.ShadowDialog.getLatestDialog() as androidx.activity.ComponentDialog).onBackPressedDispatcher
    private fun event(p: Float) = androidx.activity.BackEventCompat(10f, 500f, p, androidx.activity.BackEventCompat.EDGE_LEFT)
    private fun gesture(vararg steps: Float, finish: Boolean) {
        val d = dispatcher()
        d.dispatchOnBackStarted(event(0f)); pump(1)
        steps.forEach { d.dispatchOnBackProgressed(event(it)); pump(1) }
        if (finish) d.onBackPressed() else d.dispatchOnBackCancelled()
        pump(10)
    }

    @Test fun backGestureGoesToThePreviousSocialPage() {
        FriendsCache.saveParty(app, null)
        openFriends()
        PendingNav.link.value = "partyhost" to ""; pump()
        assertTrue("the dialog took the back callback", dispatcher().hasEnabledCallbacks())
        gesture(0.2f, 0.6f, finish = true)
        assertEquals("friends" to "", PendingNav.link.value)
    }

    @Test fun cancelledBackGestureStaysPut() {
        FriendsCache.saveParty(app, null)
        openFriends()
        PendingNav.link.value = "partyhost" to ""; pump()
        gesture(0.3f, 0.5f, finish = false)
        assertEquals("partyhost" to "", PendingNav.link.value)
        assertEquals("the app underneath stays covered", 1f, SocialBack.under.floatValue, 0.01f)
    }

    @Test fun backGestureAtTheFirstPageClosesTheDialog() {
        openFriends()
        gesture(0.4f, 0.9f, finish = true)
        assertNull(PendingNav.link.value)
        pump(10)
        assertEquals("the app underneath back in place", 0f, SocialBack.under.floatValue, 0.01f)
    }
}

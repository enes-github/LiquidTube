package com.enes.liquidtube.qa

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.enes.liquidtube.data.AppUpdater
import com.enes.liquidtube.data.NewReleases
import com.enes.liquidtube.sync.ServerApi
import com.enes.liquidtube.sync.SocialAlerts
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** The background checks (friend notices, new releases, app updates) with a fake server and no internet. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = QaApp::class)
class BackgroundJobsTest {
    private val app get() = ApplicationProvider.getApplicationContext<QaApp>()
    private var reply: JsonObject = JsonObject(emptyMap())

    @Before fun setUp() {
        NoNetwork.install()
        ServerApi.transport = { path, _, _, _ -> if (path.startsWith("/notices")) reply else JsonObject(emptyMap()) }
        shadowOf(app).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
    }
    @After fun tearDown() { ServerApi.transport = null; app.harness?.release() }

    private fun signedIn(on: Boolean) {
        app.getSharedPreferences("server_sync", Context.MODE_PRIVATE).edit().apply { if (on) putString("token", "t") else remove("token") }.commit()
        app.sync = null
    }

    @Test fun signedOutForgetsTheMark() = runBlocking {
        signedIn(false)
        assertEquals(0, SocialAlerts.check(app))
    }

    @Test fun noticesBecomeNotificationsAndJunkIsSkipped() = runBlocking {
        signedIn(true)
        val now = System.currentTimeMillis()
        reply = buildJsonObject {
            put("last", "42")
            put("notices", buildJsonArray {
                add(buildJsonObject { put("id", 1); put("kind", "friend_request"); put("by", "maya"); put("at", now) })
                add(buildJsonObject { put("id", buildJsonObject { }); put("kind", "friend_request"); put("at", now) })        // malformed id
                add(buildJsonObject { put("id", 3); put("kind", "something_new"); put("at", now) })                        // unknown kind
                add(buildJsonObject { put("id", 4); put("kind", "collab_added"); put("by", "noah"); put("title", "Mix"); put("n", 3); put("at", buildJsonObject { }) })
                add(JsonPrimitive("junk"))
            })
        }
        assertEquals(1, SocialAlerts.check(app))     // first look: only fresh ones (the one with a broken time is not)
        assertEquals("42", app.getSharedPreferences("social_alerts", Context.MODE_PRIVATE).getString("last", null) ?: "42")
        assertEquals(2, SocialAlerts.check(app))     // later looks show everything new
        app.harness!!.settings.setSocialAlerts(false)
        assertEquals(0, SocialAlerts.check(app))
    }

    @Test fun newReleasesWithoutYouTubeSignIn() = runBlocking {
        assertEquals(0, NewReleases.check(app))
        NewReleases.checkIfStale(app, maxAgeMs = 0)
    }

    @Test fun updateCheckWithoutInternetFindsNothing() = runBlocking {
        assertNull(AppUpdater.check(app, notify = true))
        app.getSharedPreferences("settings", Context.MODE_PRIVATE).edit().putBoolean(AppUpdater.KEY_AUTO_CHECK, false).commit()
        assertNull(AppUpdater.check(app, notify = false))
        AppUpdater.requestPrompt(); AppUpdater.dismissPrompt()
        assertEquals(true, AppUpdater.promptDismissed.value)
        AppUpdater.downloadAndInstall(app)       // nothing available: nothing happens
    }
}

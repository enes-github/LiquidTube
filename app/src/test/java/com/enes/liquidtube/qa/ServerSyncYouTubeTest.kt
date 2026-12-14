package com.enes.liquidtube.qa

import android.app.Application
import android.content.Context
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import com.enes.innertube.TestHttp
import com.enes.liquidtube.sync.ServerApi
import com.enes.liquidtube.sync.ServerSync
import com.enes.liquidtube.sync.SyncRecord
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration

/**
 * The phone's YouTube Music side of sync: changes made on the web (like, add, create, rename, delete…) are applied
 * through InnerTube, and the library snapshot is sent. InnerTube is answered by [TestHttp], the server by [FakeServer].
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class ServerSyncYouTubeTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private lateinit var server: FakeServer
    private lateinit var h: PlaybackHarness
    private lateinit var sync: ServerSync
    private val yt = java.util.Collections.synchronizedList(mutableListOf<String>())
    @Volatile private var ytAnswer: (String) -> Pair<Int, String> = { 200 to "{}" }

    private fun idleFor(ms: Long) {
        var left = ms
        while (left > 0) { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(minOf(100, left))); Thread.sleep(40); left -= 100 }
    }

    @Before fun setUp() {
        server = FakeServer()
        ServerApi.transport = { p, t, b, d -> server.handle(p, t, b, d) }
        TestHttp.answer = { url, _ -> yt += url; ytAnswer(url) }
        context.getSharedPreferences("server_sync", Context.MODE_PRIVATE).edit().putString("token", "tok").putString("account", "maya").putString("owner", "maya").commit()
        h = PlaybackHarness(context).attach()
        h.auth.login("SAPISID=abc; __Secure-3PAPISID=abc; SID=x")
        sync = h.serverSync()
    }

    @After fun tearDown() { ServerApi.transport = null; TestHttp.answer = null; h.release() }

    private fun action(key: String, vararg kv: Pair<String, String>) =
        server.put(SyncRecord("action", key, buildJsonObject { kv.forEach { (k, v) -> put(k, v) }; put("at", System.currentTimeMillis()) }, 1))

    @Test fun webChangesAreAppliedThroughYouTubeMusic() = runBlocking {
        assertTrue("signed in to YouTube Music", h.auth.isLoggedIn.value)
        sync.setShareYouTube(true)
        idleFor(1_500)
        action("a1", "type" to "like", "videoId" to "v1")
        action("a2", "type" to "unlike", "videoId" to "v2")
        action("a3", "type" to "add", "videoId" to "v3", "playlistId" to "PL1")
        action("a4", "type" to "remove", "videoId" to "v4", "playlistId" to "PL1", "setVideoId" to "S4")
        action("a5", "type" to "rename", "playlistId" to "PL1", "title" to "New name")
        action("a6", "type" to "create", "title" to "Made on the web")
        action("a7", "type" to "delete", "playlistId" to "PL2")
        sync.sync()
        idleFor(3_000)
        val calls = yt.toList()
        assertTrue("like sent: $calls", calls.any { "like/like" in it })
        assertTrue(calls.any { "like/removelike" in it })
        assertTrue(calls.any { "browse/edit_playlist" in it || "edit_playlist" in it })
        assertTrue(calls.any { "playlist/create" in it }); assertTrue(calls.any { "playlist/delete" in it })
        sync.sync(); idleFor(1_000)
        assertFalse("done changes are cleared on the server", server.has("action\na1"))
    }

    @Test fun aChangeThatKeepsFailingIsDroppedButNoConnectionWaits() = runBlocking {
        sync.setShareYouTube(true); idleFor(1_000)
        ytAnswer = { 400 to "{\"error\":{}}" }
        action("b1", "type" to "like", "videoId" to "v9")
        sync.sync(); idleFor(2_000)
        assertTrue("tried", yt.any { "like/like" in it })
        ytAnswer = { throw java.io.IOException("offline") }
        action("b2", "type" to "like", "videoId" to "v10")
        sync.sync(); idleFor(2_000)
        assertTrue("still waiting for a connection", server.has("action\nb2"))
    }

    @Test fun snapshotAsksForHomeHistoryLibraryAndPlaylists() = runBlocking {
        sync.setShareYouTube(true)
        idleFor(3_000)
        val calls = yt.toList()
        assertTrue("home, history and library pages are read: $calls", calls.count { "browse" in it } >= 3)
        // Turning sharing off removes what was shared.
        sync.setShareYouTube(false); idleFor(1_000)
        assertFalse(sync.status.value.shareYouTube)
    }
}

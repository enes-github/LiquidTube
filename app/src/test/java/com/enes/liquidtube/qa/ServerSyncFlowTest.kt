package com.enes.liquidtube.qa

import android.app.Application
import android.content.Context
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import com.enes.innertube.models.SongItem
import com.enes.liquidtube.playback.PlayerConnection.Companion.toMediaItem
import com.enes.liquidtube.sync.PartyState
import com.enes.liquidtube.sync.RemoteDevice
import com.enes.liquidtube.sync.RemoteState
import com.enes.liquidtube.sync.ServerApi
import com.enes.liquidtube.sync.ServerSync
import com.enes.liquidtube.sync.SyncRecord
import com.enes.liquidtube.sync.addSongsTo
import com.enes.liquidtube.sync.addToShared
import com.enes.liquidtube.sync.createShared
import com.enes.liquidtube.sync.friendAction
import com.enes.liquidtube.sync.friendMix
import com.enes.liquidtube.sync.friends
import com.enes.liquidtube.sync.json
import com.enes.liquidtube.sync.merge
import com.enes.liquidtube.sync.setCover
import com.enes.liquidtube.sync.setPrivate
import com.enes.liquidtube.sync.sharedPlaylist
import com.enes.liquidtube.sync.sharedPlaylists
import com.enes.liquidtube.sync.showFriends
import com.enes.liquidtube.sync.similarAccounts
import com.enes.liquidtube.sync.syncJson
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode
import java.time.Duration

/** A small LiquidTube server in memory: the sync rule of the real one, and canned answers for the rest. */
class FakeServer {
    val calls = mutableListOf<Triple<String, String?, String?>>()     // path, token, body
    private val records = LinkedHashMap<String, SyncRecord>()
    private val versions = HashMap<String, Long>()
    private var version = 0L
    var failWith: Int? = null
    val answers = HashMap<String, (String?) -> JsonObject>()

    fun put(r: SyncRecord) { version++; records[r.id] = r; versions[r.id] = version }

    suspend fun handle(path: String, token: String?, body: String?, device: String?): JsonObject {
        calls += Triple(path, token, body)
        failWith?.let { throw ServerApi.HttpError(it) }
        answers.entries.filter { path.startsWith(it.key) }.maxByOrNull { it.key.length }?.let { return it.value(body) }
        if (path == "/sync") {
            val o = syncJson.parseToJsonElement(body!!).jsonObject
            val cursor = (o["cursor"] as JsonPrimitive).content.toLong()
            val sent = o["changes"]!!.jsonArray.map { syncJson.decodeFromJsonElement(SyncRecord.serializer(), it) }
            val sentIds = sent.map { it.id }.toSet()
            sent.forEach { r -> merge(records[r.id], r)?.let { put(it) } }
            val back = records.values.filter { (versions[it.id] ?: 0) > cursor && it.id !in sentIds }
            return buildJsonObject {
                put("changes", syncJson.encodeToJsonElement(ListSerializer(SyncRecord.serializer()), back))
                put("cursor", version); put("hasMore", false)
            }
        }
        return JsonObject(emptyMap())
    }

    fun bodies(path: String) = calls.filter { it.first == path }.mapNotNull { it.third }
    fun has(id: String) = records.containsKey(id) && records[id]?.deleted == false
}

@RunWith(RobolectricTestRunner::class)
@LooperMode(LooperMode.Mode.PAUSED)
@Config(sdk = [34], application = Application::class)
class ServerSyncFlowTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private lateinit var server: FakeServer
    private lateinit var h: PlaybackHarness
    private lateinit var sync: ServerSync

    private fun s(id: String) = SongItem(id, "T$id", "A$id")
    /** Lets [ms] of app time pass, a little at a time, so work coming back from IO threads gets its turn. */
    private fun idleFor(ms: Long) {
        var left = ms
        while (left > 0) { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(minOf(100, left))); Thread.sleep(3); left -= 100 }
        repeat(5) { idleMain(); Thread.sleep(3) }
    }

    @Before fun setUp() {
        server = FakeServer()
        ServerApi.transport = { p, t, b, d -> server.handle(p, t, b, d) }
        context.getSharedPreferences("server_sync", Context.MODE_PRIVATE).edit().putString("token", "tok").putString("account", "maya").putString("owner", "maya").commit()
        h = PlaybackHarness(context).attach()
        sync = h.serverSync()
    }

    @After fun tearDown() {
        ServerApi.transport = null
        PartyState.leave()
        runCatching { runBlocking { sync.endGroupFollowing(tell = false) } }
        sync.stopAlong()
        h.release()
    }

    // ------------------------------------------------------------ hosting a group session

    /** Found again by the Friends page (every 15 s), a group session must stay one: it used to cancel the host's reports. */
    @Test fun groupSessionFoundAgainKeepsReportingToTheGuests() = runBlocking {
        server.answers["/party/mine"] = { buildJsonObject { put("party", buildJsonObject { put("code", "G1"); put("mode", "group") }) } }
        sync.watchParty("G1", group = true)
        val job = { sync.getField("groupReportJob") as kotlinx.coroutines.Job? }
        val first = job()
        assertTrue("reporting", first?.isActive == true)
        sync.partyMine()
        assertTrue("still reporting after partyMine", job()?.isActive == true)
        assertTrue("and not restarted", job() === first)
        assertTrue(sync.hostingGroup)
        assertEquals("G1", com.enes.liquidtube.sync.FriendsCache.party(context).let { (it as com.enes.liquidtube.sync.PartyGuess.Hosting).party["code"]!!.let { c -> (c as JsonPrimitive).content } })
        sync.endParty()
        assertEquals(com.enes.liquidtube.sync.PartyGuess.None, com.enes.liquidtube.sync.FriendsCache.party(context))
        assertTrue(!sync.hostingGroup && sync.hostingParty == null)
    }

    // ------------------------------------------------------------ sync

    @Test fun firstSyncTakesTheServersRecordsThenSendsOurs() = runBlocking {
        server.put(SyncRecord("favorite", "fromweb", buildJsonObject { put("song", s("fromweb").json()); put("addedAt", 5) }, 100))
        h.library.toggleFavorite(s("mine"))
        h.library.addRecent(s("played"))
        sync.sync()
        assertTrue("the web's favorite arrived", h.library.favorites.value.any { it.id == "fromweb" })
        assertTrue("ours went up", server.has("favorite\nmine"))
        assertTrue(server.has("recent\nplayed"))
        assertTrue(sync.status.value.lastSync > 0)
        assertFalse(sync.status.value.failed)
        // nothing new: one more round trip, nothing sent
        val before = server.calls.size
        sync.sync()
        assertEquals(before + 1, server.calls.size)
    }

    @Test fun filesAndStationsNeverReachTheServer() = runBlocking {
        // Even if one slipped into a store (an old backup, a bug), the gate keeps it here.
        h.library.applySync(listOf(SongItem("local:1", "memo", "me")), emptyList(), emptyMap(), mapOf("local:1" to 3), emptyMap(), emptyMap(), emptyMap())
        sync.sync()
        h.library.toggleFavorite(s("ok"))
        sync.sync()
        for ((_, _, body) in server.calls) assertFalse("leak: $body", body.orEmpty().contains("local:") || body.orEmpty().contains("radio:"))
        assertTrue(server.has("favorite\nok"))
    }

    @Test fun unauthorisedSignsOutOtherErrorsMarkFailed() = runBlocking {
        server.failWith = 500
        sync.sync()
        assertTrue(sync.status.value.failed)
        assertTrue(sync.status.value.signedIn)
        server.failWith = 401
        sync.sync()
        assertFalse(sync.status.value.signedIn)
    }

    @Test fun deletionsGoUpAndComeDown() = runBlocking {
        h.library.toggleFavorite(s("x"))
        sync.sync()
        h.library.toggleFavorite(s("x"))
        sync.sync()
        assertFalse(server.has("favorite\nx"))
        server.put(SyncRecord("favorite", "y", buildJsonObject { put("song", s("y").json()); put("addedAt", 1) }, System.currentTimeMillis() + 10))
        sync.sync()
        assertTrue(h.library.favorites.value.any { it.id == "y" })
        server.put(SyncRecord("favorite", "y", kotlinx.serialization.json.JsonNull, System.currentTimeMillis() + 1_000, deleted = true))
        sync.sync()
        assertTrue(h.library.favorites.value.none { it.id == "y" })
    }

    // ------------------------------------------------------------ live state, remote control

    private fun report() = ServerSync::class.java.getDeclaredMethod("report").apply { isAccessible = true }.invoke(sync)
    private fun remember() = ServerSync::class.java.getDeclaredMethod("remember").apply { isAccessible = true }.invoke(sync)
    private fun handle(o: JsonObject) = ServerSync::class.java.getDeclaredMethod("handle", JsonObject::class.java).apply { isAccessible = true }.invoke(sync, o)

    @Test fun reportSaysWhatPlaysButNeverAFile() {
        h.connection.play(listOf(s("a"), SongItem("local:2", "memo", "me"), s("b"))); idleMain()
        report(); idleMain(); idleFor(100)
        val body = server.bodies("/live/state").last()
        assertTrue(body.contains("\"a\"")); assertFalse(body.contains("\"queue\""))
        h.connection.playAt(1); idleMain()
        setField("lastReport", ""); report(); idleMain(); idleFor(100)
        val fileBody = server.bodies("/live/state").last()
        assertTrue("a file is reported as nothing playing: $fileBody", fileBody.contains("\"state\":null"))
        // hosting: the queue goes too, without files
        sync.watchParty("P1"); idleMain()
        h.connection.playAt(0); idleMain()
        setField("lastReport", ""); report(); idleMain(); idleFor(100)
        val hosted = server.bodies("/live/state").last()
        assertTrue(hosted.contains("\"queue\"")); assertFalse(hosted.contains("local:"))
        runBlocking { sync.endParty() }
    }

    private fun setField(name: String, v: Any?) = sync.setField(name, v)

    @Test fun rememberWritesThisPhonesPlaceAndOthersSeeIt() {
        h.connection.play(listOf(s("a"), s("b")), 1); idleMain()
        remember()                                          // launches its own sync on the main thread
        idleFor(1_000)
        assertTrue(server.calls.any { it.third.orEmpty().contains("music:") })
        assertTrue("own place is never offered here", sync.others().isEmpty())
    }

    @Test fun remoteCommandsDriveThePlayer() {
        h.connection.play(listOf(s("a"), s("b"), s("c"))); idleMain()
        fun cmd(vararg pairs: Pair<String, Any>) = handle(buildJsonObject {
            put("type", "command")
            put("command", buildJsonObject { pairs.forEach { (k, v) -> when (v) { is String -> put(k, v); is Number -> put(k, v); is JsonArray -> put(k, v) } } })
        })
        cmd("action" to "pause"); idleMain(); assertFalse(h.connection.isPlaying.value)
        cmd("action" to "play"); idleMain(); assertTrue(h.connection.isPlaying.value)
        cmd("action" to "next"); idleMain(); assertEquals("b", h.player.current())
        cmd("action" to "previous"); idleMain(); assertEquals("a", h.player.current())
        cmd("action" to "seek", "positionMs" to 42_000); idleMain(); assertEquals(42_000L, h.player.position)
        cmd("action" to "enqueue", "songs" to buildJsonArray { add(s("z").json()); add(SongItem("local:9", "f", "x").json()) }); idleMain()
        assertTrue(h.player.ids().contains("z"))
        cmd("action" to "load", "songs" to buildJsonArray { add(s("l1").json()); add(s("l2").json()) }, "index" to 7, "positionMs" to 10_000); idleMain()
        assertEquals(listOf("l1", "l2"), h.player.ids()); assertEquals("l2", h.player.current())
        cmd("action" to "volume", "volume" to 50); cmd("action" to "nonsense"); idleMain()
        handle(buildJsonObject { put("type", "command"); put("command", buildJsonObject { }) }); idleMain()
    }

    @Test fun devicesFromTheLiveChannel() {
        handle(buildJsonObject {
            put("type", "devices")
            put("devices", buildJsonArray {
                add(syncJson.encodeToJsonElement(RemoteDevice.serializer(), RemoteDevice("web-1", "Laptop", "web", RemoteState(s("w"), playing = true, positionMs = 1_000, durationMs = 100_000))))
                add(buildJsonObject { put("broken", true) })
            })
        })
        idleMain()
        assertEquals(listOf("web-1"), sync.devices.value.map { it.id })
        assertEquals("web-1", sync.remote.value?.id)          // this phone is quiet: the playing device is picked up
        sync.command("web-1", "pause"); idleMain(); idleFor(100)
        assertEquals(false, sync.devices.value.single().state?.playing)
        assertTrue(server.calls.any { it.first == "/live/command" })
        sync.command("web-1", "seek") { put("positionMs", 5_000) }; idleMain()
        assertEquals(5_000L, sync.devices.value.single().state?.positionMs)
        sync.continueFrom(sync.devices.value.single()); idleMain()
        assertEquals("w", h.player.current())
        h.connection.play(listOf(s("p"))); idleMain()
        sync.playOn(RemoteDevice("web-1", "Laptop", "web")); idleMain(); idleFor(100)
        assertTrue(server.calls.any { it.first == "/live/command" && it.third.orEmpty().contains("\"load\"") })
    }

    // ------------------------------------------------------------ parties and groups

    @Test fun hostingAPartyAndItsCalls() = runBlocking {
        server.answers["/party/mine"] = { buildJsonObject { put("party", buildJsonObject { put("code", "M1") }) } }
        server.answers["/party/P1/suggest"] = { buildJsonObject { put("songs", buildJsonArray { add(buildJsonObject { put("song", s("sg").json()); put("likedBy", buildJsonArray { add(JsonPrimitive("maya")); add(buildJsonObject { }) }) }); add(JsonPrimitive(1)) }) } }
        server.answers["/party/P1/ask"] = { buildJsonObject { put("state", "member") } }
        server.answers["/party"] = { body -> if (body.orEmpty().contains("\"device\"")) buildJsonObject { put("code", "P1") } else JsonObject(emptyMap()) }
        val code = sync.beginParty(listOf(s("a"), SongItem("local:1", "f", "x")), listOf("noah"), group = false)
        assertEquals("P1", code)
        assertFalse(server.bodies("/party").first().contains("local:"))
        assertTrue(h.connection.partyHosting)
        assertEquals(listOf("sg"), sync.partySuggest("P1").map { it.first.id })
        assertEquals(listOf("maya"), sync.partySuggest("P1").single().second)
        assertEquals("member", sync.partyAsk("P1"))
        sync.partyPlaylist(add = SongItem("local:3", "f", "x"))
        sync.partyPlaylist(add = s("pl"), remove = "old")
        sync.partyRename("Road trip"); sync.partyInvite("P1", "sam"); sync.partyAnswer("P1", "sam", true)
        sync.partyAdd("P1", SongItem("radio:x~aHR0cA", "r", "x"))
        sync.partyAdd("P1", s("added"))
        assertNotNull(sync.partyMine())
        sync.endParty()
        assertFalse(h.connection.partyHosting)
        val paths = server.calls.map { it.first }
        assertTrue(paths.containsAll(listOf("/party/playlist", "/party/rename", "/party/P1/invite", "/party/P1/answer", "/party/close")))
        for ((_, _, body) in server.calls) assertFalse(body.orEmpty().contains("local:") || body.orEmpty().contains("radio:"))
    }

    @Test fun followingAGroupPlaysWhatTheHostPlays() {
        server.answers["/party/G1/sync"] = {
            buildJsonObject {
                put("now", 1_000_000L)
                put("state", buildJsonObject {
                    put("songs", buildJsonArray { add(s("h1").json()); add(s("h2").json()) }); put("index", 1)
                    put("playing", true); put("positionMs", 30_000); put("at", 1_000_000L)
                })
            }
        }
        sync.joinGroup("G1", "Road trip", "maya")
        assertEquals("following", sync.group.value?.status)
        assertEquals("G1", PartyState.active.value?.code)
        idleFor(2_500)
        assertEquals(listOf("h1", "h2"), h.player.ids())
        assertEquals("h2", h.player.current())
        // your own music: you step out (and the swipe goes back to your own queue)
        h.connection.play(listOf(s("mine"))); idleMain()
        assertEquals("left", sync.group.value?.status)
        assertNull(PartyState.active.value)
        sync.returnToGroup()
        assertEquals("following", sync.group.value?.status)
        server.answers["/party/G1/sync"] = { buildJsonObject { put("away", true) } }
        idleFor(2_500)
        assertEquals("away", sync.group.value?.status)
        server.answers["/party/G1/sync"] = { buildJsonObject { put("ended", true) } }
        idleFor(2_500)
        assertNull(sync.group.value)
    }

    @Test fun groupHostSaysNothingWhileAFilePlays() {
        server.answers["/party"] = { buildJsonObject { put("code", "G2") } }
        h.connection.play(listOf(SongItem("local:1", "memo", "me"), s("next"))); idleMain()
        runBlocking { sync.beginParty(listOf(s("next")), emptyList(), group = true) }
        idleFor(3_000)
        assertTrue("the guests were told something plays while the host plays a file", server.bodies("/party/state").isEmpty())
        h.connection.playAt(1); idleMain()
        idleFor(1_500)
        assertTrue(server.bodies("/party/state").last().contains("\"next\""))
        runBlocking { sync.endParty() }
    }

    @Test fun listenAlongFollowsUntilThePartyIsGone() {
        server.answers["/party/L1"] = { buildJsonObject { put("now", buildJsonObject { put("song", s("along").json()); put("positionMs", 60_000); put("playing", "true") }) } }
        sync.listenAlong("L1")
        assertEquals("L1", sync.along.value)
        idleFor(3_500)
        assertEquals("along", h.player.current())
        server.answers.remove("/party/L1")
        server.failWith = 404
        idleFor(3_500)
        assertNull(sync.along.value)
        server.failWith = null
    }

    @Test fun addingToAGroupAsAFollower() = runBlocking {
        sync.joinGroup("G3", "g", "h")
        sync.addToGroup(s("x"))
        server.failWith = 404; sync.addToGroup(s("y")); server.failWith = 409; sync.addToGroup(s("y")); server.failWith = 403; sync.addToGroup(s("y")); server.failWith = 0; sync.addToGroup(s("y"))
        server.failWith = null
        sync.endGroupFollowing(tell = true)
        assertNull(sync.group.value)
        assertTrue(server.calls.any { it.first == "/party/G3/leave" })
    }

    // ------------------------------------------------------------ friends and shared playlists (Together)

    @Test fun togetherCallsParseHostileReplies() = runBlocking {
        server.answers["/collab/C1"] = { buildJsonObject {
            put("title", "Shared"); put("by", "maya"); put("mine", true); put("member", true)
            put("members", buildJsonArray { add(JsonPrimitive("maya")); add(buildJsonObject { }) })
            put("songs", buildJsonArray { add(buildJsonObject { put("id", "a"); put("title", "t"); put("artists", "x"); put("addedBy", "noah") }); add(JsonPrimitive(5)) })
        } }
        server.answers["/collab"] = { body -> if (body == null) buildJsonObject { put("lists", buildJsonArray { add(buildJsonObject { put("id", "C1"); put("title", "Shared"); put("songs", "12x") }); add(JsonPrimitive("junk")) }) } else buildJsonObject { put("id", "C9") } }
        server.answers["/friends/suggest"] = { buildJsonObject { put("names", buildJsonArray { add(JsonPrimitive("maya")); add(JsonPrimitive(3)) }) } }
        server.answers["/friends/mix"] = { buildJsonObject { put("songs", buildJsonArray { add(s("m").json()) }) } }
        server.answers["/friends"] = { body -> if (body != null) JsonObject(emptyMap()) else buildJsonObject {
            put("share", true)
            put("friends", buildJsonArray {
                add(buildJsonObject { put("username", "maya"); put("shares", true); put("now", buildJsonObject { put("song", s("n").json()) }); put("last", s("l").json())
                    put("party", buildJsonObject { put("code", "P"); put("name", "Fun"); put("state", "member"); put("listeners", "many"); put("mode", "group") }) })
                add(buildJsonObject { put("username", "noah") })
            })
            put("incoming", buildJsonArray { add(JsonPrimitive("sam")) }); put("outgoing", JsonPrimitive("bad"))
        } }
        val lists = sync.sharedPlaylists()
        assertEquals(1, lists.size); assertEquals(0, lists[0].songs)
        val pl = sync.sharedPlaylist("C1")
        assertEquals(listOf("maya"), pl.members); assertEquals("noah", pl.songs.single().second)
        assertEquals("C9", sync.createShared("New", listOf(s("a"), SongItem("local:1", "f", "x"))))
        assertFalse(server.bodies("/collab").last().contains("local:"))
        sync.addToShared("C1", SongItem("local:2", "f", "x"))
        sync.addToShared("C1", s("b"))
        sync.addSongsTo("C1", listOf(s("c")))
        sync.setPrivate("C1", true); sync.setCover("C1", null)
        val f = sync.friends()
        assertTrue(f.share); assertEquals(2, f.friends.size)
        assertEquals("n", f.friends[0].now?.id); assertEquals("l", f.friends[0].last?.id); assertEquals(1, f.friends[0].party?.listeners); assertTrue(f.friends[0].party!!.group)
        assertEquals(listOf("sam"), f.incoming); assertTrue(f.outgoing.isEmpty())
        assertEquals(listOf("maya", "3"), sync.similarAccounts("ma ya&"))   // a number reads as its text
        assertEquals(listOf("m"), sync.friendMix("maya").map { it.id })
        sync.friendAction("add", "sam"); sync.showFriends(false)
        assertTrue(sync.together.value > 0)
    }

    @Test fun accountCallsWithHostileReplies() = runBlocking {
        server.answers["/sessions"] = { buildJsonObject { put("sessions", buildJsonArray {
            add(buildJsonObject { put("id", "1"); put("seen", 5) }); add(buildJsonObject { put("id", "2"); put("current", true) })
        }) } }
        server.answers["/me"] = { buildJsonObject { put("account", buildJsonObject { put("email", "m@x"); put("emailVerified", false) }) } }
        server.answers["/share/"] = { buildJsonObject { put("title", "T"); put("by", "maya"); put("songs", buildJsonArray { add(s("a").json()); add(JsonPrimitive(1)) }) } }
        server.answers["/share"] = { buildJsonObject { put("id", "S1") } }
        server.answers["/pair/info"] = { buildJsonObject { put("name", "Chrome") } }
        assertEquals(listOf("2", "1"), sync.sessions().map { it.id })
        sync.removeSession("1")
        sync.refreshAccount()
        assertEquals("m@x", sync.status.value.email); assertFalse(sync.status.value.emailVerified)
        val shared = sync.shared("abc")
        assertEquals("T", shared.first); assertEquals(1, shared.third.size)
        assertEquals("https://yilansoft.com/liquidtube/webplayer/share/S1", sync.shareLink("Mix", listOf(s("a"))))
        assertEquals("Chrome", sync.browserName("code"))
        sync.approveBrowser("code")
        server.answers["/sessions"] = { buildJsonObject { put("sessions", JsonPrimitive("bad")) } }
        assertTrue(sync.sessions().isEmpty())
    }
}

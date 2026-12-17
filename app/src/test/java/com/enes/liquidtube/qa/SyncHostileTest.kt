package com.enes.liquidtube.qa

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.enes.innertube.models.SongItem
import com.enes.liquidtube.data.PlayLink
import com.enes.liquidtube.sync.Outbound
import com.enes.liquidtube.sync.ServerApi
import com.enes.liquidtube.sync.ServerSync
import com.enes.liquidtube.sync.json
import com.enes.liquidtube.sync.syncJson
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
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
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode

/**
 * The server and other devices as adversaries: live events of the wrong shape, remote commands with absurd values,
 * links that try to steer the app's signed-in calls, and words that look like file ids.
 */
@RunWith(QaRunner::class)
@LooperMode(LooperMode.Mode.PAUSED)
@Config(sdk = [34], application = Application::class)
class SyncHostileTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private lateinit var server: FakeServer
    private lateinit var h: PlaybackHarness
    private lateinit var sync: ServerSync

    private fun s(id: String) = SongItem(id, "T$id", "A$id")

    @Before fun setUp() {
        server = FakeServer()
        ServerApi.transport = { p, t, b, d -> server.handle(p, t, b, d) }
        context.getSharedPreferences("server_sync", Context.MODE_PRIVATE).edit().putString("token", "tok").putString("account", "maya").putString("owner", "maya").commit()
        h = PlaybackHarness(context).attach()
        sync = h.serverSync()
    }

    @After fun tearDown() { ServerApi.transport = null; h.release() }

    private fun handle(o: JsonObject) =
        runCatching { ServerSync::class.java.getDeclaredMethod("handle", JsonObject::class.java).apply { isAccessible = true }.invoke(sync, o) }
            .exceptionOrNull()?.let { (it as? java.lang.reflect.InvocationTargetException)?.targetException ?: it }

    // ------------------------------------------------------------ words that look like ids

    @Test fun wordsThatStartLikeFileIdsAreNotBlanked() {
        val song = SongItem("abc", "radio: the hits of 1999", "local: natives")
        val body = buildJsonObject { put("song", song.json()); put("query", "radio: chill") }.toString()
        val sent = syncJson.parseToJsonElement(Outbound.scrub(body)!!).jsonObject
        val back = sent["song"]!!.jsonObject
        assertEquals("radio: the hits of 1999", (back["title"] as JsonPrimitive).content)
        assertEquals("local: natives", (back["artists"] as JsonPrimitive).content)
        assertEquals("radio: chill", (sent["query"] as JsonPrimitive).content)
    }

    @Test fun realFileAndStationIdsStillNeverLeave() {
        val body = buildJsonObject {
            put("songs", buildJsonArray { add(SongItem("local:12", "memo", "me").json()); add(s("ok").json()); add(SongItem("radio:9f!~aHR0cHM6Ly94", "FM", "x").json()) })
            put("key", "favorite\nlocal:12"); put("device", "device:local:3")
        }.toString()
        val sent = Outbound.scrub(body)
        assertNull("the record named a file: nothing goes", sent)
        val list = Outbound.scrub(buildJsonObject { put("songs", buildJsonArray { add(SongItem("local:12", "memo", "me").json()); add(s("ok").json()) }) }.toString())!!
        assertFalse(list.contains("local:12")); assertTrue(list.contains("\"ok\""))
    }

    @Test fun searchHistoryEntriesThatLookLikeIdsStillSync() {
        val sent = Outbound.scrub(buildJsonObject { put("key", "radio: hits"); put("text", "radio: hits") }.toString())
        assertNotNull("a search for 'radio: hits' is kept", sent)
    }

    // ------------------------------------------------------------ links that try to steer signed-in calls

    @Test fun sessionLinksOnlyTakePlainIds() {
        fun seg(vararg p: String) = listOf("liquidtube", "webplayer", *p)
        assertEquals("party" to "AB12", PlayLink.session(seg("party", "AB12")))
        assertEquals("share" to "x_Y-9", PlayLink.session(seg("share", "x_Y-9")))
        for (bad in listOf("../../sessions", "..", "a/b", "a?b=c", "a#b", "", " ", "ab cd", "a\nb", "%2e%2e", "x".repeat(200), "ä", "../me")) {
            assertNull("'$bad' must not become a call", PlayLink.session(seg("party", bad)))
        }
        assertNull(PlayLink.session(seg("admin", "x")))
        assertNull(PlayLink.session(listOf("evil", "webplayer", "party", "x")))
        assertNull(PlayLink.session(seg("party")))
    }

    // ------------------------------------------------------------ hostile live events

    @Test fun liveEventsOfTheWrongShapeDontCrashOrChangeAnything() {
        h.connection.play(listOf(s("a"), s("b"))); idleMain()
        val events = listOf(
            buildJsonObject { },
            buildJsonObject { put("type", 5) },
            buildJsonObject { put("type", "devices") },
            buildJsonObject { put("type", "devices"); put("devices", "nope") },
            buildJsonObject { put("type", "devices"); put("devices", buildJsonArray { add(JsonPrimitive(1)); add(buildJsonObject { put("id", 3) }) }) },
            buildJsonObject { put("type", "command") },
            buildJsonObject { put("type", "command"); put("command", "play") },
            buildJsonObject { put("type", "command"); put("command", buildJsonObject { put("action", buildJsonArray { }) }) },
            buildJsonObject { put("type", "together"); put("x", true) },
            buildJsonObject { put("type", "\u0000") },
        )
        for (e in events) {
            val err = handle(e)
            // The live loop catches what handle throws, but a crash in a coroutine it starts would take the app down.
            idleMain()
            assertTrue("event $e: ${err?.javaClass?.simpleName}", err == null || err is IllegalArgumentException || err is NullPointerException || err is ClassCastException)
        }
        assertEquals(listOf("a", "b"), h.player.ids())
    }

    private fun cmd(vararg pairs: Pair<String, Any?>) = buildJsonObject {
        put("type", "command")
        put("command", buildJsonObject {
            pairs.forEach { (k, v) -> when (v) { is String -> put(k, v); is Number -> put(k, v); is kotlinx.serialization.json.JsonElement -> put(k, v); null -> put(k, kotlinx.serialization.json.JsonNull) } }
        })
    }

    @Test fun remoteCommandsWithAbsurdValues() {
        h.connection.play(listOf(s("a"), s("b"), s("c"))); idleMain()
        for (c in listOf(
            cmd("action" to "seek", "positionMs" to -50_000), cmd("action" to "seek", "positionMs" to Long.MAX_VALUE), cmd("action" to "seek", "positionMs" to "soon"),
            cmd("action" to "volume", "volume" to Double.NaN), cmd("action" to "volume", "volume" to 1e300), cmd("action" to "volume", "volume" to -40), cmd("action" to "volume", "volume" to "loud"),
            cmd("action" to "load", "songs" to buildJsonArray { }), cmd("action" to "load", "songs" to "x"), cmd("action" to "load", "songs" to buildJsonArray { add(JsonPrimitive(1)) }, "index" to 3),
            cmd("action" to "load", "songs" to buildJsonArray { add(s("l1").json()) }, "index" to Int.MAX_VALUE, "positionMs" to -1),
            cmd("action" to "load", "songs" to buildJsonArray { add(s("l2").json()) }, "index" to "-7"),
            cmd("action" to "enqueue", "songs" to buildJsonArray { add(buildJsonObject { put("id", JsonPrimitive(null as String?)) }) }),
            cmd("action" to null), cmd("action" to "next"), cmd("action" to "next"), cmd("action" to "next"), cmd("action" to "previous"),
        )) {
            assertNull("command $c threw", handle(c))
            idleMain()
        }
        shadowIdle(1_000)
        assertTrue("still a queue", h.player.ids().isNotEmpty())
        assertTrue("position never negative: ${h.player.position}", h.player.position >= 0)
    }

    @Test fun aFloodOfEnqueueCommandsStaysQuick() {
        h.connection.play(listOf(s("seed"))); idleMain()
        val songs = buildJsonArray { repeat(3_000) { add(s("e$it").json()) } }
        val t = System.currentTimeMillis()
        assertNull(handle(cmd("action" to "enqueue", "songs" to songs)))
        idleMain()
        val took = System.currentTimeMillis() - t
        assertEquals(3_001, h.player.ids().size)
        assertTrue("3000 remote adds took ${took}ms", took < 20_000)
    }

    @Test fun devicesFloodKeepsOnlyReadableOnes() {
        val list = buildJsonArray {
            repeat(500) { i -> add(buildJsonObject { put("id", "d$i"); put("name", "x".repeat(i)); put("type", "web") }) }
            repeat(50) { add(buildJsonObject { put("junk", it) }) }
        }
        assertNull(handle(buildJsonObject { put("type", "devices"); put("devices", list) }))
        idleMain()
        assertEquals(500, sync.devices.value.size)
    }

    private fun shadowIdle(ms: Long) = org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(ms))
}

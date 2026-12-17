package com.enes.liquidtube.qa

import androidx.media3.common.Player
import com.enes.innertube.models.SongItem
import com.enes.liquidtube.playback.CoverDirection
import com.enes.liquidtube.playback.QueueOrder
import com.enes.liquidtube.sync.Outbound
import com.enes.liquidtube.sync.SyncRecord
import com.enes.liquidtube.sync.SyncState
import com.enes.liquidtube.sync.json
import com.enes.liquidtube.sync.syncJson
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** The fixes of the first round, each checked from the outside. */
@org.junit.runner.RunWith(com.enes.liquidtube.qa.TimedRunner::class)
class FixesTest {
    private val file = SongItem("local:42", "Voice memo", "Me", thumbnailUrl = "content://media/external/audio/albumart/1")
    private val station = SongItem("radio:uuid~aHR0cHM6Ly9wcml2YXRl", "Station", "TR")
    private val song = SongItem("yt1", "Real", "Artist")

    /** The guard every server body passes: whatever is built, no file or station id is left in it. */
    private fun assertNoLeak(body: String) {
        val sent = Outbound.scrub(body) ?: return
        assertFalse("a file left the phone: $sent", sent.contains("local:"))
        assertFalse("a station left the phone: $sent", sent.contains("radio:"))
    }

    @Test fun syncChangesWithFilesAndStationsAreScrubbed() {
        val s = SyncState("dev")
        for (x in listOf(file, station, song)) {
            s.put("favorite", x.id, buildJsonObject { put("song", x.json()); put("addedAt", 1) }, 5)
            s.put("playcount", "dev:${x.id}", buildJsonObject { put("n", 3); put("song", x.json()) }, 5)
            s.put("listening", "dev:2026-12:${x.id}", buildJsonObject { put("n", 3) }, 5)
        }
        s.put("playlist", "p1", buildJsonObject { put("title", "Mix"); put("songs", JsonArray(listOf(file.json(), song.json(), station.json()))) }, 5)
        val body = buildJsonObject { put("cursor", 0); put("changes", syncJson.encodeToJsonElement(ListSerializer(SyncRecord.serializer()), s.records.values.toList())) }.toString()
        assertNoLeak(body)
        val sent = Outbound.scrub(body)!!
        assertTrue("the real song still goes", sent.contains("\"yt1\""))
        assertTrue("the playlist still goes, without the file", sent.contains("\"Mix\""))
    }

    @Test fun partyQueueAndStateAreScrubbed() {
        val body = buildJsonObject {
            put("device", "and-1")
            put("state", buildJsonObject { put("song", file.json()); put("playing", true) })
            put("queue", buildJsonArray {
                for (x in listOf(file, song, station)) add(buildJsonObject { put("id", x.id); put("title", x.title); put("thumbnailUrl", x.thumbnailUrl) })
            })
        }.toString()
        assertNoLeak(body)
        val sent = syncJson.parseToJsonElement(Outbound.scrub(body)!!)
        assertEquals(JsonNull, (sent as kotlinx.serialization.json.JsonObject)["state"]!!.let { (it as kotlinx.serialization.json.JsonObject)["song"] })
        assertEquals(1, (sent["queue"] as JsonArray).size)
    }

    @Test fun aBodyThatIsOnlyAFileIsNotSentAtAll() {
        assertNull(Outbound.scrub(buildJsonObject { put("id", "local:1"); put("title", "x") }.toString()))
        assertNull(Outbound.scrub("\"radio:abc\""))
    }

    /** The server call itself: a body that is only a file is never sent (no connection is even opened). */
    @Test fun serverCallWithOnlyAFileSendsNothing() {
        val reply = kotlinx.coroutines.runBlocking {
            com.enes.liquidtube.sync.ServerApi.call("/played", body = buildJsonObject { put("id", "local:9"); put("title", "memo") }.toString())
        }
        assertTrue(reply.isEmpty())
    }

    @Test fun bodiesWithoutFilesAreUntouched() {
        val body = """{"a":[1,2,{"id":"yt"}],"title":"local radio show"}"""
        assertEquals(body, Outbound.scrub(body))
        assertEquals("not json local:", Outbound.scrub("not json local:"))
        // free text that merely mentions the words is kept
        val text = buildJsonObject { put("title", "My local: thoughts") }.toString()
        assertTrue(Outbound.scrub(text)!!.contains("My local: thoughts"))
    }

    @Test fun localIdsInsideKeys() {
        assertTrue(Outbound.isLocalId("local:1"))
        assertTrue(Outbound.isLocalId("radio:x"))
        assertTrue(Outbound.isLocalId("dev:local:1"))
        assertTrue(Outbound.isLocalId("favorite\nlocal:1"))
        assertTrue(Outbound.isLocalId("dev:2026-12:radio:x~y"))
        assertFalse(Outbound.isLocalId("yt1"))
        assertFalse(Outbound.isLocalId("Local:1"))
        assertFalse(Outbound.isLocalId(""))
        assertEquals(listOf(song), Outbound.songs(listOf(file, song, station)))
        assertNull(Outbound.song(file)); assertEquals(song, Outbound.song(song)); assertNull(Outbound.song(null))
    }

    /** Fuzz: random nested bodies with files and stations sprinkled in never let one through. */
    @Test fun fuzzNoBodyEverLeaks() {
        val r = Random(11)
        val ids = listOf("local:${r.nextInt()}", "radio:a~b", "yt${r.nextInt()}", "dev:local:9", "plain")
        fun gen(depth: Int): kotlinx.serialization.json.JsonElement = when (if (depth > 4) 3 else r.nextInt(4)) {
            0 -> buildJsonObject { repeat(r.nextInt(4)) { put(listOf("id", "key", "videoId", "title", "x")[r.nextInt(5)], gen(depth + 1)) } }
            1 -> JsonArray(List(r.nextInt(4)) { gen(depth + 1) })
            2 -> JsonPrimitive(r.nextInt())
            else -> JsonPrimitive(ids[r.nextInt(ids.size)])
        }
        repeat(2_000) { assertNoLeak(gen(0).toString()) }
    }

    // ------------------------------------------------------------ party picks ahead of the host's remaining playlist

    private fun at(by: List<String?>, auto: List<Boolean>, picked: List<Boolean>, who: String?) =
        QueueOrder.partyIndex(listOf<String?>(null) + by, listOf(false) + auto, listOf(false) + picked, 0, who)

    @Test fun aGuestsFirstPickGoesAheadOfTheHostsPlaylist() {
        // now, then 50 songs of the playlist the party started with
        val n = 50
        assertEquals(1, at(List(n) { null }, List(n) { false }, List(n) { false }, "maya"))
    }

    @Test fun picksStayInOrderAndGrouped() {
        // now, host pick, maya, noah, playlist, playlist, auto
        val by = listOf(null, "maya", "noah", null, null, null)
        val auto = listOf(false, false, false, false, false, true)
        val picked = listOf(true, true, true, false, false, false)
        assertEquals(3, at(by, auto, picked, "maya"))     // right after her first one
        assertEquals(4, at(by, auto, picked, "sam"))      // a new guest after everyone's picks, ahead of the playlist
        assertEquals(2, at(by, auto, picked, null))       // the host's next pick joins the host's group on top
    }

    @Test fun pickedPartyPropertyHolds() {
        val r = Random(3)
        val people = listOf(null, "maya", "noah", "")
        repeat(300) {
            val by = mutableListOf<String?>(null); val auto = mutableListOf(false); val picked = mutableListOf(false)
            repeat(r.nextInt(0, 8)) { by += null; auto += false; picked += false }     // the playlist
            repeat(r.nextInt(0, 4)) { by += null; auto += true; picked += false }      // autoplay
            repeat(r.nextInt(1, 12)) {
                val who = people[r.nextInt(people.size)]
                val i = QueueOrder.partyIndex(by, auto, picked, 0, who)
                by.add(i, who); auto.add(i, false); picked.add(i, true)
            }
            val firstOther = (1 until by.size).firstOrNull { !picked[it] } ?: by.size
            assertTrue("picks not contiguous after now: $by $picked", (1 until firstOther).all { picked[it] } && (firstOther until by.size).none { picked[it] })
        }
    }

    // ------------------------------------------------------------ cover direction

    private val auto = Player.MEDIA_ITEM_TRANSITION_REASON_AUTO
    private val seek = Player.MEDIA_ITEM_TRANSITION_REASON_SEEK
    private val change = Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED

    @Test fun nextAndPreviousSayTheirOwnDirection() {
        assertEquals(true, CoverDirection.decide(seek, true, 0, 9, 10, repeatAll = true))     // Next at the wrap-around
        assertEquals(false, CoverDirection.decide(seek, false, 9, 0, 10, repeatAll = true))
        assertEquals(true, CoverDirection.decide(auto, false, 0, 9, 10, false))               // a song ending is always forward
    }

    @Test fun serviceJumpsAreJudgedByPositionIncludingTheWrapAround() {
        assertEquals(true, CoverDirection.decide(seek, null, 0, 9, 10, repeatAll = true))      // crossfade into the wrap
        assertEquals(false, CoverDirection.decide(seek, null, 9, 0, 10, repeatAll = true))
        assertEquals(false, CoverDirection.decide(seek, null, 0, 9, 10, repeatAll = false))    // a real jump back
        assertEquals(true, CoverDirection.decide(seek, null, 5, 2, 10, false))
        assertNull(CoverDirection.decide(seek, null, 3, 3, 10, false))
        assertNull(CoverDirection.decide(seek, null, -1, 3, 10, false))
        assertNull(CoverDirection.decide(change, true, 3, 0, 10, false))                      // a new queue keeps the last one
        assertEquals(true, CoverDirection.decide(seek, null, 1, 0, 2, repeatAll = true))       // two songs: 0 → 1 is just forward
    }
}

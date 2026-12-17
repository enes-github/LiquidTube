package com.enes.liquidtube.qa

import com.enes.innertube.models.SongItem
import com.enes.liquidtube.data.ReleaseNotes
import com.enes.liquidtube.sync.ContinueFrom
import com.enes.liquidtube.sync.SyncRecord
import com.enes.liquidtube.sync.continueOffers
import com.enes.liquidtube.sync.merge
import com.enes.liquidtube.sync.searchEntryOf
import com.enes.liquidtube.sync.song
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

@org.junit.runner.RunWith(com.enes.liquidtube.qa.TimedRunner::class)
class FuzzAndOffersTest {
    // ------------------------------------------------------------ Continue Listening offers

    private fun from(at: Long, vararg ids: String, index: Int = 0, device: String = "d") =
        ContinueFrom("n", ids.map { SongItem(it, "t", "a") }, index, 0, at, device = device)

    @Test fun offersAreNewestFirstWithoutTheCurrentSongOrDuplicates() {
        val here = listOf(from(10, "a"), from(30, "b"))
        val others = listOf(from(20, "a", device = "web"), from(40, "c", "d", index = 1, device = "web"), from(50, "x", device = "tv"))
        val out = continueOffers(here, others, currentId = "x")
        assertEquals(listOf("d", "b", "a"), out.map { it.songs[it.index].id })
        assertEquals("web", out.last().device)       // the newer copy of "a" wins
    }

    @Test fun offersAreCappedAndSkipBrokenOnes() {
        val many = (1..20).map { from(it.toLong(), "s$it") }
        assertEquals(8, continueOffers(many, emptyList(), null).size)
        assertTrue(continueOffers(listOf(from(1, "a", index = 3)), emptyList(), null).isEmpty())
        assertTrue(continueOffers(emptyList(), emptyList(), null).isEmpty())
    }

    // ------------------------------------------------------------ fuzz: merge is a well-behaved CRDT-ish rule

    private fun randomValue(r: Random): JsonElement = when (r.nextInt(6)) {
        0 -> JsonNull
        1 -> buildJsonObject { put("n", r.nextInt(-5, 50)) }
        2 -> buildJsonObject { put("n", r.nextDouble(0.0, 50.0)) }
        3 -> buildJsonObject { put("n", buildJsonObject { put("x", 1) }) }
        4 -> JsonArray(listOf(JsonPrimitive(r.nextInt())))
        else -> buildJsonObject { put("n", "${r.nextInt(50)}") }
    }

    @Test fun fuzzMergeNeverThrowsAndIsOrderIndependentForCounters() {
        val r = Random(21)
        repeat(5_000) {
            val kind = listOf("playcount", "listening", "daypart", "favorite", "setting")[r.nextInt(5)]
            val recs = List(r.nextInt(1, 6)) { SyncRecord(kind, "k", randomValue(r), r.nextLong(-10, 10), r.nextBoolean()) }
            fun fold(list: List<SyncRecord>) = list.fold(null as SyncRecord?) { cur, inc -> merge(cur, inc) ?: cur }
            val a = fold(recs); val b = fold(recs.shuffled(r))
            if (kind in setOf("playcount", "listening", "daypart")) {
                fun amount(x: SyncRecord?) = ((x?.value as? JsonObject)?.get("n") as? JsonPrimitive)?.content?.toDoubleOrNull() ?: 0.0
                assertEquals("the biggest amount wins whatever the order", amount(a), amount(b), 1e-9)
            } else {
                assertEquals("the newest time wins whatever the order", a!!.updatedAt, b!!.updatedAt)
            }
        }
    }

    @Test fun fuzzJunkSongsAndSearchEntriesNeverThrow() {
        val r = Random(4)
        fun junk(d: Int): JsonElement = when (if (d > 3) 2 else r.nextInt(4)) {
            0 -> JsonObject((0 until r.nextInt(4)).associate { listOf("id", "title", "artists", "entry", "t", "song", "text", "item")[r.nextInt(8)] to junk(d + 1) })
            1 -> JsonArray(List(r.nextInt(3)) { junk(d + 1) })
            2 -> JsonPrimitive(listOf("query", "song", "collection", "x", "")[r.nextInt(5)])
            else -> JsonNull
        }
        repeat(5_000) { val j = junk(0); j.song(); searchEntryOf(j) }
    }

    @Test fun fuzzReleaseNotesNeverThrow() {
        val r = Random(8)
        val parts = listOf("## ", "<!-- lang:", "en -->", "tr -->", "\n", "- ", "**", "[a](b)", "Neu", "yenilik", "Full Changelog", "x")
        repeat(3_000) {
            val body = (0 until r.nextInt(20)).joinToString("") { parts[r.nextInt(parts.size)] }
            ReleaseNotes.forLanguage(body, listOf("en", "tr", "de", "es", "")[r.nextInt(5)])
        }
    }
}

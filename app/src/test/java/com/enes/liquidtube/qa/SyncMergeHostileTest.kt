package com.enes.liquidtube.qa

import com.enes.innertube.models.CollectionItem
import com.enes.innertube.models.CollectionType
import com.enes.innertube.models.SongItem
import com.enes.liquidtube.data.SearchEntry
import com.enes.liquidtube.sync.SyncRecord
import com.enes.liquidtube.sync.SyncState
import com.enes.liquidtube.sync.json
import com.enes.liquidtube.sync.long
import com.enes.liquidtube.sync.merge
import com.enes.liquidtube.sync.searchEntryOf
import com.enes.liquidtube.sync.song
import com.enes.liquidtube.sync.syncKey
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Ignore
import org.junit.Test

/** Must match shared/merge.ts of the web repository: same rule on server and every client. */
@org.junit.runner.RunWith(com.enes.liquidtube.qa.TimedRunner::class)
class SyncMergeHostileTest {
    private fun rec(kind: String, key: String, value: JsonElement, at: Long, deleted: Boolean = false) = SyncRecord(kind, key, value, at, deleted)
    private fun n(v: Long) = buildJsonObject { put("n", v) }

    // ------------------------------------------------------------ last writer wins

    @Test fun nothingKnownTakesIncoming() {
        val r = rec("favorite", "a", JsonNull, 5)
        assertSame(r, merge(null, r))
    }

    @Test fun newerWinsOlderAndEqualLose() {
        val cur = rec("favorite", "a", JsonPrimitive(1), 100)
        assertNotNull(merge(cur, cur.copy(updatedAt = 101)))
        assertNull(merge(cur, cur.copy(updatedAt = 100, value = JsonPrimitive(2))))   // tie keeps current
        assertNull(merge(cur, cur.copy(updatedAt = 99)))
    }

    @Test fun deletionIsJustANewerRecord() {
        val cur = rec("favorite", "a", JsonPrimitive(1), 100)
        val del = cur.copy(updatedAt = 101, deleted = true, value = JsonNull)
        assertEquals(true, merge(cur, del)?.deleted)
        // ...and a re-add after the deletion wins again
        assertEquals(false, merge(del, cur.copy(updatedAt = 102))?.deleted)
    }

    @Test fun clockSkewFromTheFutureBlocksLaterLocalChanges() {
        // A device whose clock runs a year ahead writes a record; honest devices can't override it for a year.
        val future = rec("setting", "theme", JsonPrimitive("dark"), System.currentTimeMillis() + 365L * 86_400_000)
        val honest = rec("setting", "theme", JsonPrimitive("light"), System.currentTimeMillis())
        assertNull(merge(future, honest))   // documented behaviour of last-writer-wins: shared with the web merge.ts
    }

    @Test fun negativeAndZeroTimestamps() {
        val cur = rec("recent", "a", JsonNull, -5)
        assertNotNull(merge(cur, cur.copy(updatedAt = 0)))
        assertNull(merge(cur.copy(updatedAt = 0), cur))
        assertNotNull(merge(rec("x", "k", JsonNull, Long.MIN_VALUE), rec("x", "k", JsonNull, Long.MIN_VALUE + 1)))
    }

    // ------------------------------------------------------------ counters: the bigger n wins, never the newer

    @Test fun countersKeepTheBiggerAmountAndTheLaterTime() {
        val cur = rec("playcount", "dev:a", n(5), 200)
        val more = rec("playcount", "dev:a", n(6), 100)
        val merged = merge(cur, more)!!
        assertEquals(6L, merged.value.long("n"))
        assertEquals(200L, merged.updatedAt)
        assertNull(merge(cur, rec("playcount", "dev:a", n(5), 999)))   // same amount: nothing changes
        assertNull(merge(cur, rec("playcount", "dev:a", n(4), 999)))
    }

    @Test fun allThreeCounterKindsAreCounters() {
        for (kind in listOf("playcount", "listening", "daypart")) {
            assertNull(kind, merge(rec(kind, "k", n(10), 1), rec(kind, "k", n(3), 50)))
        }
        // and others are not
        assertNotNull(merge(rec("favorite", "k", n(10), 1), rec("favorite", "k", n(3), 50)))
    }

    @Test fun counterWithMissingOrNullValueCountsAsZero() {
        assertNotNull(merge(rec("playcount", "k", JsonNull, 1), rec("playcount", "k", n(1), 1)))
        assertNull(merge(rec("playcount", "k", n(1), 1), rec("playcount", "k", buildJsonObject { }, 1)))
        assertNull(merge(rec("playcount", "k", n(0), 1), rec("playcount", "k", JsonArray(emptyList()), 1)))
    }

    @Test fun counterAsStringNumberIsReadLikeTheWeb() {
        // merge.ts does Number("7") = 7
        val s = buildJsonObject { put("n", "7") }
        assertEquals(7L, s.long("n"))
    }

    /** merge.ts reads Number(5.5) = 5.5 > 5; the app reads 5.5 as 0, so the two disagree. */
    @Test fun bug_fractionalCounterDisagreesWithTheWeb() {
        val cur = rec("listening", "k", n(5), 1)
        val incoming = rec("listening", "k", buildJsonObject { put("n", 5.5) }, 1)
        // The web keeps 5.5 (bigger); the app must too for both to agree.
        assertNotNull("app drops a counter the server keeps", merge(cur, incoming))
    }

    /** A malformed counter ("n" an object) throws out of merge, which aborts the whole sync run. */
    @Test fun bug_malformedCounterValueThrowsInsteadOfCountingAsZero() {
        val bad = rec("playcount", "k", buildJsonObject { put("n", buildJsonObject { put("x", 1) }) }, 1)
        val cur = rec("playcount", "k", n(1), 1)
        // The web's Number({}) is NaN, NaN > 1 is false: nothing changes. The app throws IllegalArgumentException.
        assertNull(merge(cur, bad))
    }

    @Test fun deletedCounterNeverReplacesAValue() {
        // An erase sent as a deleted counter with n = 0 does nothing (same as merge.ts).
        assertNull(merge(rec("playcount", "k", n(9), 1), rec("playcount", "k", JsonNull, 9_999, deleted = true)))
    }

    // ------------------------------------------------------------ SyncState

    @Test fun stateIdsUseANewlineSoKeysWithColonsDontCollide() {
        val s = SyncState("dev")
        s.put("a:b", "c", JsonNull, 1)
        s.put("a", "b:c", JsonNull, 1)
        assertEquals(2, s.records.size)
        assertEquals(2, s.dirty.size)
    }

    @Test fun deletedRecordsAreNotLive() {
        val s = SyncState("dev")
        s.put("favorite", "a", JsonNull, 1, deleted = true)
        s.put("favorite", "b", JsonNull, 1)
        assertEquals(listOf("b"), s.live("favorite").map { it.key })
        assertNull(s.get("favorite", "a"))
        assertNotNull(s.get("favorite", "b"))
    }

    @Test fun keyWithNewlineCollidesWithAnotherKind() {
        // "a\nb" + "c" vs "a" + "b\nc": the id scheme can't tell them apart.
        val s = SyncState("dev")
        s.put("a\nb", "c", JsonPrimitive(1), 1)
        s.put("a", "b\nc", JsonPrimitive(2), 1)
        assertEquals(1, s.records.size)   // documented: keys must never contain a newline
    }

    @Test fun stateSurvivesJsonRoundTrip() {
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        val s = SyncState("and-1234", cursor = 77, imported = true)
        s.put("favorite", "ü😀", buildJsonObject { put("song", SongItem("ü😀", "T", "A").json()) }, 5)
        s.seenSettings["theme"] = "\"dark\""
        val back = json.decodeFromString(SyncState.serializer(), json.encodeToString(SyncState.serializer(), s))
        assertEquals(s, back)
    }

    // ------------------------------------------------------------ long()

    @Test fun longHelperIsForgiving() {
        assertEquals(0L, JsonNull.long("n"))
        assertEquals(0L, JsonPrimitive(3).long("n"))
        assertEquals(0L, JsonArray(listOf(JsonPrimitive(1))).long("n"))
        assertEquals(0L, buildJsonObject { put("n", JsonNull) }.long("n"))
        assertEquals(0L, buildJsonObject { put("n", "abc") }.long("n"))
        assertEquals(0L, buildJsonObject { put("n", true) }.long("n"))
        assertEquals(Long.MAX_VALUE, buildJsonObject { put("n", Long.MAX_VALUE) }.long("n"))
        assertEquals(Long.MAX_VALUE, buildJsonObject { put("n", "9223372036854775808") }.long("n"))   // too big: saturates
        assertEquals(5L, buildJsonObject { put("n", 5.9) }.long("n"))
        assertEquals(-4L, buildJsonObject { put("n", -4) }.long("n"))
    }

    /** Fixed with the malformed-counter bug: a nested array reads as 0 instead of throwing. */
    @Test fun longHelperReadsANestedArrayAsZero() {
        assertEquals(0L, buildJsonObject { put("n", JsonArray(listOf(JsonPrimitive(1)))) }.long("n"))
    }

    // ------------------------------------------------------------ songs and search entries

    @Test fun songRoundTripKeepsEveryStoredField() {
        val s = SongItem("id", "Tïtle 🎵", "Ärtist", "Album", "3:21", "https://x/y.jpg", "UC1", "MPRE1", "set1", episode = true, addedBy = "", videoType = "MUSIC_VIDEO_TYPE_OMV")
        val back = s.json().song()!!
        assertEquals(s, back)
        assertEquals(true, back.episode)
        assertEquals("", back.addedBy)
        assertNull("videoType is never stored", back.videoType)
    }

    @Test fun songFromJunkIsNull() {
        assertNull(JsonNull.song())
        assertNull(JsonPrimitive("x").song())
        assertNull(buildJsonObject { put("title", "no id") }.song())
        assertNull(buildJsonObject { put("id", 5); put("title", "t") }.song())
    }

    @Test fun songIgnoresUnknownFields() {
        assertEquals("a", buildJsonObject { put("id", "a"); put("title", "t"); put("artists", "x"); put("future", 1) }.song()?.id)
    }

    @Test fun searchEntriesRoundTrip() {
        val entries = listOf(
            SearchEntry.Query("  Drake  "),
            SearchEntry.Song(SongItem("s", "t", "a")),
            SearchEntry.Collection(CollectionItem("MPRE1", "Album", type = CollectionType.ALBUM)),
        )
        for (e in entries) {
            val wrapped = buildJsonObject { put("entry", e.json()!!) }
            assertEquals(e, searchEntryOf(wrapped))
        }
        assertNull("genre tiles stay on the phone", SearchEntry.Genre("Pop").json())
    }

    @Test fun searchEntryOfJunk() {
        assertNull(searchEntryOf(JsonNull))
        assertNull(searchEntryOf(buildJsonObject { }))
        assertNull(searchEntryOf(buildJsonObject { put("entry", buildJsonObject { put("t", "genre"); put("name", "x") }) }))
        assertNull(searchEntryOf(buildJsonObject { put("entry", buildJsonObject { put("t", "query") }) }))
        assertNull(searchEntryOf(buildJsonObject { put("entry", buildJsonObject { put("t", "song"); put("song", "x") }) }))
        assertNull(searchEntryOf(buildJsonObject { put("entry", "x") }))
    }

    @Test fun queryKeyIsCaseAndSpaceInsensitiveAndTruncated() {
        assertEquals(SearchEntry.Query("Drake").syncKey, SearchEntry.Query("  dRAKE ").syncKey)
        val long = "x".repeat(500)
        assertEquals(90, SearchEntry.Query(long).syncKey.length)
    }

    /** Two different long searches that share their first 88 characters get the same sync key: the second overwrites the first. */
    @Test fun longQueriesSharingAPrefixCollide() {
        val a = SearchEntry.Query("y".repeat(100) + " one")
        val b = SearchEntry.Query("y".repeat(100) + " two")
        assertEquals(a.syncKey, b.syncKey)
    }

    @Test fun songEqualityIgnoresEpisodeAndAddedBy() {
        // Equality is used for StateFlow dedupe and list diffs: a party pick and the same song from search compare equal.
        val a = SongItem("x", "t", "a")
        assertEquals(a, a.copy(addedBy = "maya"))
        assertEquals(a, a.copy(episode = true))
        assertEquals(a.hashCode(), a.copy(addedBy = "maya", episode = true).hashCode())
        assertTrue(a != a.copy(setVideoId = "s"))
    }
}

package com.enes.liquidtube.qa

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.enes.innertube.models.SongItem
import com.enes.liquidtube.data.EpisodeState
import com.enes.liquidtube.data.LibraryStore
import com.enes.liquidtube.data.PodcastStore
import com.enes.liquidtube.data.SearchEntry
import com.enes.liquidtube.data.SearchHistory
import com.enes.liquidtube.data.SettingsStore
import com.enes.liquidtube.data.Show
import com.enes.liquidtube.sync.SyncReconciler
import com.enes.liquidtube.sync.SyncState
import com.enes.liquidtube.sync.json
import com.enes.liquidtube.sync.long
import com.enes.liquidtube.sync.merge
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Ignore
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The bridge between the app's stores and the sync records (SyncReconciler), with real stores on Robolectric. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class RoboReconcilerTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private lateinit var library: LibraryStore
    private lateinit var settings: SettingsStore
    private lateinit var searches: SearchHistory
    private lateinit var podcasts: PodcastStore
    private lateinit var r: SyncReconciler

    @Before fun setUp() {
        library = LibraryStore(context); settings = SettingsStore(context); searches = SearchHistory(context); podcasts = PodcastStore(context)
        r = SyncReconciler(library, settings, searches, podcasts)
    }

    private fun song(id: String) = SongItem(id, "T$id", "A")

    @Test fun firstCollectStampsOldDataAsVeryOld() {
        library.toggleFavorite(song("f1"))
        val s = r.collect(SyncState("dev"))
        assertTrue(s.imported)
        assertEquals(1L, s.get("favorite", "f1")!!.updatedAt)
    }

    @Test fun firstCollectDoesNotRecreateAFavoriteTheServerDeleted() {
        library.toggleFavorite(song("f1"))
        val s = SyncState("dev")
        s.records["favorite\nf1"] = com.enes.liquidtube.sync.SyncRecord("favorite", "f1", JsonNull, 50, deleted = true)
        val out = r.collect(s)
        assertTrue(out.records["favorite\nf1"]!!.deleted)
    }

    @Test fun removingAFavoriteLaterWritesADeletion() {
        library.toggleFavorite(song("f1"))
        var s = r.collect(SyncState("dev"))
        library.toggleFavorite(song("f1"))
        s = r.collect(s)
        assertNull(s.get("favorite", "f1"))
        assertTrue(s.records["favorite\nf1"]!!.deleted)
    }

    @Test fun playCountsAddOnlyThisPhonesNewPlays() {
        repeat(3) { library.addRecent(song("a")) }
        var s = r.collect(SyncState("dev"))
        assertEquals(3L, s.get("playcount", "app-import:a")!!.value.long("n"))
        r.apply(s)
        library.addRecent(song("a"))
        s = r.collect(s)
        assertEquals(1L, s.get("playcount", "dev:a")!!.value.long("n"))
        r.apply(s)
        assertEquals(4, library.playCounts.value["a"])
        // a second collect without new plays changes nothing
        val before = s.records.toMap()
        s = r.collect(s)
        assertEquals(before.filterKeys { it.startsWith("playcount") }, s.records.filterKeys { it.startsWith("playcount") })
    }

    @Test fun otherDevicesPlaysAreSummed() {
        val s = r.collect(SyncState("dev"))
        merge(null, com.enes.liquidtube.sync.SyncRecord("playcount", "web-1:x", buildJsonObject { put("n", 5) }, 10))!!.let { s.records[it.id] = it }
        merge(null, com.enes.liquidtube.sync.SyncRecord("playcount", "and-2:x", buildJsonObject { put("n", 2) }, 10))!!.let { s.records[it.id] = it }
        r.apply(s)
        assertEquals(7, library.playCounts.value["x"])
    }

    @Test fun listeningTimeKeysWithColonsSurviveTheRoundTrip() {
        library.listen(song("a"), 61_000)
        val s = r.collect(SyncState("dev"))
        val keys = s.live("listening").map { it.key }
        assertTrue(keys.all { it.startsWith("app-import:") && it.count { c -> c == ':' } == 2 })
        r.apply(s)
        assertEquals(61_000L, library.listening.value.values.single()["a"])
    }

    @Test fun neverPickedBackgroundAndThemeAreNotWritten() {
        val s = r.collect(SyncState("dev"))
        assertNull(s.get("setting", "background"))
        assertNull(s.get("setting", "theme"))
        assertNotNull(s.get("setting", "accent"))
        assertEquals(1L, s.get("setting", "accent")!!.updatedAt)
    }

    @Test fun aChangedSettingIsStampedNow() {
        var s = r.collect(SyncState("dev"))
        settings.setAccent(3)
        val t0 = System.currentTimeMillis()
        s = r.collect(s)
        assertTrue(s.get("setting", "accent")!!.updatedAt >= t0)
    }

    @Test fun settingsFromTheAccountAreApplied() {
        val s = r.collect(SyncState("dev"))
        s.put("setting", "theme", buildJsonObject { put("v", "dark") }, 999)
        s.put("setting", "theme2", buildJsonObject { put("v", "ignored") }, 999)
        s.put("setting", "autoplay", buildJsonObject { put("v", false) }, 999)
        r.apply(s)
        assertEquals("dark", settings.themeMode.value)
        assertFalse(settings.autoplay.value)
    }

    @Test fun anUnknownThemeValueIsRefused() {
        val s = r.collect(SyncState("dev"))
        s.put("setting", "theme", buildJsonObject { put("v", "neon") }, 999)
        r.apply(s)
        assertEquals("system", settings.themeMode.value)
    }

    /**
     * BUG (robustness): a setting record whose value is not an object (here JsonNull without deleted = true) makes
     * apply() throw; sync() catches it as a failure, the record stays, and every later sync fails the same way.
     */
    @Test fun bug_malformedSettingRecordBreaksEverySync() {
        val s = r.collect(SyncState("dev"))
        s.put("setting", "autoplay", buildJsonObject { put("v", "maybe") }, 999)
        s.put("setting", "language", JsonNull, 999)
        s.put("setting", "accent", buildJsonObject { put("v", "#zzzzzz") }, 999)
        runCatching { r.apply(s) }.exceptionOrNull()?.let { throw AssertionError("apply crashed on a malformed setting", it) }
    }

    /** Same for a live favorite whose value is not an object: apply() throws instead of skipping it. */
    @Test fun bug_malformedFavoriteRecordBreaksEverySync() {
        val s = r.collect(SyncState("dev"))
        s.put("favorite", "x", kotlinx.serialization.json.JsonPrimitive("x"), 999)
        runCatching { r.apply(s) }.exceptionOrNull()?.let { throw AssertionError("apply crashed on a malformed favorite", it) }
    }

    @Test fun searchDeletionsOnlyWhileTheHistoryIsNotFull() {
        searches.clear()
        searches.add(SearchEntry.Query("one")); searches.add(SearchEntry.Query("two"))
        var s = r.collect(SyncState("dev"))
        searches.remove(SearchEntry.Query("one"))
        s = r.collect(s)
        assertTrue(s.records["search\nq:one"]!!.deleted)
    }

    @Test fun genreTilesAreNeverSynced() {
        searches.clear()
        searches.add(SearchEntry.Genre("Pop"))
        val s = r.collect(SyncState("dev"))
        assertTrue(s.live("search").isEmpty())
    }

    /**
     * BUG: apply() says "Genre tiles live only on this phone: keep them where they were", but it rebuilds the history as
     * (synced entries + genre tiles), so a genre tile tapped last moves from the top to the bottom on every sync, and
     * disappears once 60 synced entries exist.
     */
    @Test fun bug_genreTilesMoveToTheBottomOnEverySync() {
        searches.clear()
        searches.add(SearchEntry.Query("older"))
        searches.add(SearchEntry.Genre("Pop"))                  // tapped last: on top
        val s = r.collect(SyncState("dev"))
        r.apply(s)
        assertEquals("g:Pop", searches.entries.value.first().key)
    }

    @Test fun podcastsAndEpisodePlaces() {
        podcasts.toggleFollow(Show("MPSP1", "Show"))
        val ep = SongItem("e1", "Ep", "Show", episode = true)
        podcasts.put(mapOf("e1" to EpisodeState(ep, 60_000, 600_000, false, 1_000)))
        var s = r.collect(SyncState("dev"))
        assertNotNull(s.get("podcast", "MPSP1"))
        assertEquals(1_000L, s.get("episode", "e1")!!.updatedAt)
        s.put("episode", "e1", com.enes.liquidtube.sync.syncJson.encodeToJsonElement(EpisodeState.serializer(), EpisodeState(ep, 90_000, 600_000, false, 2_000)), 2_000)
        r.apply(s)
        assertEquals(90_000L, podcasts.resumeAt("e1"))
        podcasts.toggleFollow(Show("MPSP1", "Show"))
        s = r.collect(s)
        assertTrue(s.records["podcast\nMPSP1"]!!.deleted)
    }

    @Test fun recentsCarryThePlayTime() {
        library.addRecent(song("r1"))
        val s = r.collect(SyncState("dev"))
        val rec = s.get("recent", "r1")!!
        assertEquals(rec.updatedAt, rec.value.long("playedAt"))
        assertTrue((rec.value as kotlinx.serialization.json.JsonObject)["song"].toString().contains("\"r1\""))
    }

    @Test fun noRecordEverNamesAFileOrAStation() {
        // Every public way into the stores for a file / station
        val file = SongItem("local:1", "f", "a")
        val radio = SongItem("radio:x~aHR0cHM6Ly94", "r", "a")
        for (x in listOf(file, radio)) { library.addRecent(x); library.toggleFavorite(x); library.listen(x, 99_000) }
        val s = r.collect(SyncState("dev"))
        val leaked = s.records.values.filter { it.key.contains("local:") || it.key.contains("radio:") || it.value.toString().contains("local:") || it.value.toString().contains("radio:") }
        assertEquals(emptyList<Any>(), leaked)
    }

    /** Defence in depth: a search entry for a file (nothing stops SearchHistory from holding one) is synced as it is. */
    @Test fun aFileInTheSearchHistoryWouldBeSynced() {
        searches.clear()
        searches.add(SearchEntry.Song(SongItem("local:5", "f", "a")))
        val s = r.collect(SyncState("dev"))
        assertNotNull(s.get("search", "s:local:5"))   // documents the missing guard (see report)
    }
}

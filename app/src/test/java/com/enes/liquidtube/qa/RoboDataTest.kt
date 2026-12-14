package com.enes.liquidtube.qa

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.enes.innertube.models.LyricLine
import com.enes.innertube.models.Lyrics
import com.enes.innertube.models.SongItem
import com.enes.liquidtube.data.Backup
import com.enes.liquidtube.data.LibraryStore
import com.enes.liquidtube.data.LiveStation
import com.enes.liquidtube.data.LocalMusic
import com.enes.liquidtube.data.LyricsStore
import com.enes.liquidtube.data.OnAirState
import com.enes.liquidtube.data.RadioApi
import com.enes.liquidtube.data.RadioLive
import com.enes.liquidtube.data.SearchEntry
import com.enes.liquidtube.data.SearchHistory
import com.enes.liquidtube.data.SmartPlaylists
import com.enes.liquidtube.data.SponsorSegments
import com.enes.liquidtube.playback.StreamResolver
import com.enes.liquidtube.sync.ActiveParty
import com.enes.liquidtube.sync.PartyState
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import org.junit.After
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
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class RoboDataTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private fun station(id: String = "uuid-1", url: String = "https://stream.example.com/live.mp3", hls: Boolean = false, country: String = "Türkiye", tags: List<String> = listOf("pop", "rock")) =
        LiveStation(id, "Radyo 😀", url, "MP3", 128, country, "TR", tags, "", hls)

    @After fun tidy() { PartyState.leave() }

    // ------------------------------------------------------------ radio ids

    @Test fun radioIdCarriesTheStreamAddress() {
        val s = station(url = "http://例え.jp/ストリーム?a=1&b=ü~x")
        val id = RadioLive.idOf(s)
        assertTrue(id.startsWith("radio:uuid-1~"))
        assertTrue(RadioLive.isLive(id))
        assertTrue(LocalMusic.isLocal(id))
        assertFalse(LocalMusic.isFile(id))
        assertEquals(s.url, RadioLive.url(id))
        assertEquals("uuid-1", RadioLive.stationId(id))
        assertFalse(RadioLive.isHls(id))
    }

    @Test fun hlsIsMarkedInTheId() {
        val id = RadioLive.idOf(station(hls = true))
        assertTrue(RadioLive.isHls(id))
        assertEquals("uuid-1", RadioLive.stationId(id))
        assertTrue(RadioLive.isHls(RadioLive.idOf(station(url = "https://x/y/index.m3u8"))))
    }

    @Test fun brokenRadioIds() {
        assertNull(RadioLive.url("radio:abc"))
        assertNull(RadioLive.url("radio:abc~"))
        assertEquals("abc", RadioLive.stationId("radio:abc"))
        assertFalse(RadioLive.isLive("Radio:abc"))
        assertFalse(RadioLive.isLive(""))
        assertNull(RadioLive.stationOf(SongItem("radio:abc", "t", "a")))
        // garbage base64 must not crash
        RadioLive.url("radio:abc~%%%%")
    }

    /** A station whose id ends with "!" is read back as an HLS stream. */
    @Test fun stationIdEndingWithBangIsMistakenForHls() {
        val id = RadioLive.idOf(station(id = "weird!", hls = false))
        assertTrue(RadioLive.isHls(id))                 // documents the ambiguity of the id format
        assertEquals("weird", RadioLive.stationId(id))
    }

    @Test fun stationSurvivesASongRoundTrip() {
        val s = station()
        val song = RadioLive.song(s)
        assertEquals("Türkiye · pop", song.artists)
        assertNull(song.thumbnailUrl)
        val back = RadioLive.stationOf(song)!!
        assertEquals(s.id, back.id); assertEquals(s.url, back.url); assertEquals("Türkiye", back.country); assertEquals(listOf("pop"), back.tags)
    }

    @Test fun stationWithoutCountryOrTags() {
        assertEquals("Live radio", RadioLive.song(station(country = "", tags = emptyList())).artists)
    }

    @Test fun blankCountryIsDropped() {
        assertEquals("jazz", RadioLive.song(station(country = "   ", tags = listOf("jazz"))).artists)
    }

    @Test fun stationJsonValidation() {
        fun j(vararg pairs: Pair<String, String>) = buildJsonObject { pairs.forEach { put(it.first, it.second) } }
        assertNull(RadioLive.fromJson(j("url" to "https://x")))
        assertNull(RadioLive.fromJson(j("id" to "a", "url" to "ftp://x")))
        assertNull(RadioLive.fromJson(j("id" to "a")))
        assertNotNull(RadioLive.fromJson(j("id" to "a", "url" to "http://x")))
        val full = buildJsonObject {
            put("id", "a"); put("url", "https://x"); put("bitrate", "not a number"); put("hls", "true")
            put("tags", buildJsonArray { add(kotlinx.serialization.json.JsonPrimitive("t")); add(buildJsonObject { }) })
        }
        val s = RadioLive.fromJson(full)!!
        assertEquals(0, s.bitrate)
        assertTrue(s.hls)
        assertEquals(listOf("t"), s.tags)
    }

    @Test fun favoritesToggleCapAndPersist() {
        RadioLive.init(context)
        val list = (0 until 70).map { station(id = "s$it") }
        list.forEach { RadioLive.toggleFavorite(it) }
        assertEquals(60, RadioLive.favorites.value.size)
        assertEquals("s69", RadioLive.favorites.value.first().id)
        assertTrue(RadioLive.isFavorite("s69"))
        RadioLive.toggleFavorite(station(id = "s69"))
        assertFalse(RadioLive.isFavorite("s69"))
        val saved = context.getSharedPreferences("radio_live", Context.MODE_PRIVATE).getString("favorites", "")!!
        assertFalse(saved.contains("\"s69\""))
        list.forEach { if (RadioLive.isFavorite(it.id)) RadioLive.toggleFavorite(it) }
    }

    // ------------------------------------------------------------ On Air parsing (private parse)

    private fun parse(o: JsonObject): OnAirState? {
        val m = RadioApi::class.java.getDeclaredMethod("parse", JsonObject::class.java).apply { isAccessible = true }
        return m.invoke(RadioApi, o) as OnAirState?
    }

    private val song = buildJsonObject { put("id", "v1"); put("title", "T"); put("artists", "A") }

    @Test fun onAirStateTimes() {
        val st = parse(buildJsonObject {
            put("id", "pop"); put("listeners", 12)
            putJsonObject("current") { put("song", song); put("offsetMs", 30_000); put("startedAt", 1_000_000); put("endsAt", 1_200_000) }
            put("upcoming", buildJsonArray { add(buildJsonObject { put("song", song) }); add(buildJsonObject { }) })
            put("colors", buildJsonArray { add(kotlinx.serialization.json.JsonPrimitive("#ff0000")); add(kotlinx.serialization.json.JsonPrimitive("zz")) })
        })!!
        assertEquals(12, st.listeners)
        assertEquals(170_000L, st.endsInMs)
        assertEquals(30_000L, st.offsetMs)
        assertEquals(1, st.upcoming.size)
        assertEquals(listOf(0xFFFF0000L), st.colors)
        assertEquals(st, RadioApi.infoOf("pop"))
    }

    @Test fun onAirOffsetPastTheEndNeverGoesNegative() {
        val st = parse(buildJsonObject {
            put("id", "x")
            putJsonObject("current") { put("song", song); put("offsetMs", 500_000); put("startedAt", 0); put("endsAt", 100_000) }
        })!!
        assertEquals(0L, st.endsInMs)
    }

    @Test fun onAirWithoutIdOrCurrent() {
        assertNull(parse(buildJsonObject { put("listeners", 3) }))
        val st = parse(buildJsonObject { put("id", "x") })!!
        assertNull(st.song); assertEquals(0L, st.endsInMs); assertEquals(0, st.listeners)
    }

    /** An 8-digit colour with alpha keeps no alpha: the top byte is forced to FF. */
    @Test fun onAirColourWithAlphaLosesIt() {
        val st = parse(buildJsonObject { put("id", "x"); put("colors", buildJsonArray { add(kotlinx.serialization.json.JsonPrimitive("#80112233")) }) })!!
        assertEquals(0xFF112233L, st.colors.single())   // the 0x80 alpha is replaced by 0xFF
    }

    // ------------------------------------------------------------ stream addresses

    @Test fun placeholderUris() {
        assertEquals("https://music.youtube.com/watch?v=abc", StreamResolver.placeholderUri("abc"))
        assertEquals("content://media/external/audio/media/42", StreamResolver.placeholderUri("local:42"))
        val s = station()
        assertEquals(s.url, StreamResolver.placeholderUri(RadioLive.idOf(s)))
        assertEquals("https://invalid.invalid/", StreamResolver.placeholderUri("radio:broken"))
    }

    // ------------------------------------------------------------ SponsorBlock reply (private parse)

    @Suppress("UNCHECKED_CAST")
    private fun sponsors(body: String, id: String): List<LongRange> {
        val m = SponsorSegments::class.java.getDeclaredMethod("parse", String::class.java, String::class.java).apply { isAccessible = true }
        return m.invoke(SponsorSegments, body, id) as List<LongRange>
    }

    @Test fun sponsorSegmentsForOurVideoOnly() {
        val body = """[
            {"videoID":"other","segments":[{"segment":[1.0, 100.0]}]},
            {"videoID":"me","segments":[{"segment":[60.5, 90.25]},{"segment":[5.0, 7.9]},{"segment":[10.0, 40.0]}]}
        ]"""
        assertEquals(listOf(10_000L..40_000L, 60_500L..90_250L), sponsors(body, "me"))
        assertEquals(emptyList<LongRange>(), sponsors(body, "nobody"))
        assertEquals(emptyList<LongRange>(), sponsors("[]", "me"))
    }

    @Test fun sponsorSegmentsReversedOrOverlapping() {
        val body = """[{"videoID":"me","segments":[{"segment":[90.0, 10.0]},{"segment":[10.0, 50.0]},{"segment":[20.0, 80.0]}]}]"""
        // reversed is dropped; overlaps are kept as they are (SkipAssist then skips twice)
        assertEquals(listOf(10_000L..50_000L, 20_000L..80_000L), sponsors(body, "me"))
    }

    @Test(expected = Exception::class)
    fun sponsorReplyThatIsNotJsonThrows() { sponsors("<html>", "me") }

    // ------------------------------------------------------------ library store: files and stations stay out

    @Test fun localFilesAndStationsNeverEnterTheLibrary() {
        val lib = LibraryStore(context)
        val file = SongItem("local:7", "My File", "Me")
        val radio = RadioLive.song(station())
        for (s in listOf(file, radio)) {
            lib.addRecent(s); lib.listen(s, 60_000); lib.toggleFavorite(s)
        }
        assertTrue(lib.recents.value.isEmpty())
        assertTrue(lib.favorites.value.isEmpty())
        assertTrue(lib.playCounts.value.isEmpty())
        assertTrue(lib.listening.value.values.all { it.isEmpty() })
        assertTrue(lib.dayparts.value.values.all { it.isEmpty() })
    }

    @Test fun episodesAreRecentButNotCounted() {
        val lib = LibraryStore(context)
        val ep = SongItem("ep", "E", "Show", episode = true)
        lib.addRecent(ep); lib.listen(ep, 60_000)
        assertEquals(listOf("ep"), lib.recents.value.map { it.id })
        assertNull(lib.playCounts.value["ep"])
        assertTrue(lib.listening.value.values.all { "ep" !in it })
    }

    @Test fun recentsDedupeCapAndPartyNameDropped() {
        val lib = LibraryStore(context)
        repeat(150) { lib.addRecent(SongItem("s$it", "t", "a", addedBy = "maya")) }
        lib.addRecent(SongItem("s10", "t", "a"))
        assertEquals(100, lib.recents.value.size)
        assertEquals("s10", lib.recents.value.first().id)
        assertEquals(1, lib.recents.value.count { it.id == "s10" })
        assertTrue(lib.recents.value.all { it.addedBy == null })
        assertEquals(2, lib.playCounts.value["s10"])
        assertTrue(lib.frequent.value.any { it.id == "s10" })
    }

    @Test fun applySyncOnlyGrows() {
        val lib = LibraryStore(context)
        lib.addRecent(SongItem("a", "t", "x")); lib.addRecent(SongItem("a", "t", "x")); lib.addRecent(SongItem("a", "t", "x"))
        lib.applySync(emptyList(), emptyList(), mapOf("a" to 1L), mapOf("a" to 1, "b" to 4), mapOf("2026-01" to mapOf("a" to 5L)), emptyMap(), emptyMap())
        assertEquals(3, lib.playCounts.value["a"])     // never lowered
        assertEquals(4, lib.playCounts.value["b"])
        assertTrue((lib.lastPlayed.value["a"] ?: 0) > 1L)
        assertEquals(5L, lib.listening.value["2026-01"]?.get("a"))
    }

    /** What arrives from the account is stored as it is, even a file id from a faulty client (nothing re-checks it). */
    @Test fun applySyncAcceptsALocalIdFromTheServer() {
        val lib = LibraryStore(context)
        lib.applySync(listOf(SongItem("local:9", "f", "a")), emptyList(), emptyMap(), mapOf("local:9" to 2), emptyMap(), emptyMap(), emptyMap())
        assertEquals("local:9", lib.favorites.value.single().id)
    }

    @Test fun corruptStoredJsonIsIgnored() {
        context.getSharedPreferences("library", Context.MODE_PRIVATE).edit()
            .putString("recents", "{not json").putString("play_counts", "[1,2]").putString("listening", "null").commit()
        val lib = LibraryStore(context)
        assertTrue(lib.recents.value.isEmpty())
        assertTrue(lib.playCounts.value.isEmpty())
    }

    // ------------------------------------------------------------ search history

    @Test fun searchHistoryDedupeCapAndPodcasts() {
        val h = SearchHistory(context)
        h.clear()
        repeat(80) { h.add(SearchEntry.Query("q$it")) }
        assertEquals(SearchHistory.MAX, h.entries.value.size)
        h.add(SearchEntry.Query("  Q5  "))
        assertEquals(1, h.entries.value.count { it.key == "q:q5" })
        h.add(SearchEntry.Collection(com.enes.innertube.models.CollectionItem("MPSP1", "Show", type = com.enes.innertube.models.CollectionType.PODCAST)))
        assertTrue(h.entries.value.none { it.key == "c:MPSP1" })
        h.addOpened(SearchEntry.Song(SongItem("s", "t", "a")), "Q5")
        assertEquals("s:s", h.entries.value.first().key)
        assertTrue(h.entries.value.none { it.key == "q:q5" })
    }

    @Test fun searchHistoryReloadsAndMigratesTheOldFormat() {
        context.getSharedPreferences("search", Context.MODE_PRIVATE).edit().clear().putString("history", "one\n\ntwo\n").commit()
        val h = SearchHistory(context)
        assertEquals(listOf("q:one", "q:two"), h.entries.value.map { it.key })
        h.add(SearchEntry.Genre("Pop"))
        assertEquals(listOf("g:Pop", "q:one", "q:two"), SearchHistory(context).entries.value.map { it.key })
    }

    /** Nothing in the store stops a file on the phone from becoming a search entry (and then a synced "search" record). */
    @Test fun searchHistoryAcceptsAFileOnThePhone() {
        val h = SearchHistory(context)
        h.add(SearchEntry.Song(SongItem("local:3", "f", "a")))
        assertEquals("s:local:3", h.entries.value.first().key)
    }

    // ------------------------------------------------------------ smart playlists

    @Test fun smartPlaylistsFromListening() {
        val lib = LibraryStore(context)
        repeat(3) { lib.addRecent(SongItem("a", "A", "x")) }
        lib.addRecent(SongItem("b", "B", "x"))
        lib.listen(SongItem("a", "A", "x"), 120_000)
        lib.listen(SongItem("b", "B", "x"), 30_000)
        val all = SmartPlaylists.all(lib, emptyMap())
        val onRepeat = all.first { it.id == SmartPlaylists.ON_REPEAT }
        assertEquals(listOf("a"), onRepeat.songs.map { it.id })     // b has less than a minute
        val most = all.first { it.id == SmartPlaylists.MOST_PLAYED }
        assertEquals(listOf("a"), most.songs.map { it.id })          // b played once
        assertNull(SmartPlaylists.timeMix(lib))                      // fewer than 8 songs
    }

    @Test fun timeMixNeedsEightSongsOfAMinute() {
        val lib = LibraryStore(context)
        val part = com.enes.liquidtube.data.daypart()
        repeat(8) { lib.listen(SongItem("s$it", "t", "a"), 60_000) }
        val mix = SmartPlaylists.timeMix(lib, part)!!
        assertEquals(8, mix.songs.size)
        assertEquals(SmartPlaylists.TIME_PREFIX + part, mix.id)
    }

    // ------------------------------------------------------------ party state with a real context

    @Test fun joinAndLeaveAreSaved() {
        val saved = mutableListOf<ActiveParty?>()
        PartyState.init(context, ActiveParty("old", "Old"), { saved += it }) { _, _ -> 200 }
        assertEquals("old", PartyState.active.value?.code)
        PartyState.join(ActiveParty("c", "n"))
        PartyState.leave()
        assertEquals(listOf(ActiveParty("c", "n"), null), saved)
    }

    // ------------------------------------------------------------ online backup must not carry files or stations

    /**
     * BUG (data leak): the daily online backup (AutoBackup → Backup.export → ServerSync.uploadBackup) copies the whole
     * "session" store (the saved queue and the music/podcast slots) and every saved lyrics file. A file on the phone or a
     * radio station in the queue, or lyrics fetched for a file, therefore reach the server with their ids, titles and
     * (for stations) the stream address.
     */
    @Test fun bug_onlineBackupCarriesFilesAndStationsToTheServer() {
        val file = SongItem("local:42", "Voice memo — secret", "Me", thumbnailUrl = "content://media/external/audio/albumart/1")
        val radio = RadioLive.song(station(url = "https://private.example/stream"))
        val queue = kotlinx.serialization.json.Json.encodeToString(kotlinx.serialization.builtins.ListSerializer(SongItem.serializer()), listOf(file, radio, SongItem("yt1", "t", "a")))
        context.getSharedPreferences("session", Context.MODE_PRIVATE).edit().putString("queue", queue).putInt("index", 0).commit()
        LyricsStore.init(context)
        LyricsStore.write(file, Lyrics(synced = listOf(LyricLine(0, "la")), source = "LRCLIB"))
        val out = File(context.cacheDir, "server-backup.json")
        runBlocking { Backup.export(context, Uri.fromFile(out)).getOrThrow() }
        val text = out.readText()
        assertFalse("a file on the phone is in the upload", text.contains("local:42"))
        assertFalse("a radio station is in the upload", text.contains("radio:"))
    }
}

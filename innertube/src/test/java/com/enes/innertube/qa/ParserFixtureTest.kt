package com.enes.innertube.qa

import com.enes.innertube.InnerTube
import com.enes.innertube.hiResThumbnail
import com.enes.innertube.models.CollectionItem
import com.enes.innertube.models.CollectionType
import com.enes.innertube.models.FeedShelf
import com.enes.innertube.models.SearchPage
import com.enes.innertube.models.SongItem
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Ignore
import org.junit.Test
import java.lang.reflect.InvocationTargetException

/**
 * Offline tests of the YouTube Music response parsers, on saved JSON fixtures (src/test/resources/fixtures) shaped like
 * the renderers the parser reads. No network: the private parsers are called directly.
 */
class ParserFixtureTest {
    private fun fixture(name: String): JsonObject =
        Json.parseToJsonElement(javaClass.classLoader!!.getResource("fixtures/$name")!!.readText()).jsonObject

    private fun call(name: String, vararg args: Any?): Any? {
        val m = InnerTube::class.java.declaredMethods.first { it.name == name && it.parameterCount == args.size }
        m.isAccessible = true
        return try { m.invoke(InnerTube, *args) } catch (e: InvocationTargetException) { throw e.targetException }
    }

    private fun responsive(o: JsonObject) = call("parseResponsive", o)
    private val rows by lazy { fixture("rows_localized.json") }
    private fun row(k: String) = responsive(rows[k]!!.jsonObject)

    // ------------------------------------------------------------ search page

    @Test fun searchPageParsesSongsDropsDuplicatesAndBlankRows() {
        val page = call("searchPage", fixture("search_songs.json"), false) as SearchPage
        val songs = page.items.map { it as SongItem }
        assertEquals(listOf("vid00000001", "vid00000002"), songs.map { it.id })
        val s = songs[0]
        assertEquals("Blinding Lights", s.title)
        assertEquals("The Weeknd", s.artists)
        assertEquals("After Hours", s.album)
        assertEquals("3:20", s.durationText)
        assertEquals("UCweeknd", s.artistId)
        assertEquals("MPREafter", s.albumId)
        assertEquals("https://lh3.googleusercontent.com/song1=w544-h544-l90-rj", s.thumbnailUrl)
        assertEquals("MUSIC_VIDEO_TYPE_ATV", s.videoType)
        assertEquals("Unknown Artist", songs[1].artists)
        assertEquals("NEXTTOKEN", page.continuation)
    }

    @Test fun searchPageOfAnEmptyOrStrangeResponse() {
        assertEquals(SearchPage(emptyList(), null), call("searchPage", JsonObject(emptyMap()), false))
        val weird = buildJsonObject { put("musicResponsiveListItemRenderer", "not an object"); put("x", JsonArray(listOf(JsonPrimitive(1)))) }
        assertEquals(SearchPage(emptyList(), null), call("searchPage", weird, true))
    }

    // ------------------------------------------------------------ rows

    @Test fun englishCountTextIsNotAnAlbum() {
        val s = row("video_en") as SongItem
        assertEquals("Artist", s.artists)
        assertNull(s.album)
        assertEquals("3:00", s.durationText)
    }

    /**
     * BUG: InnerTube.hl follows the app language (tr/de/es), so YouTube words view counts in that language
     * ("12 Mn görüntüleme", "1,2 Mio. Aufrufe"); isCountText only knows English endings, and the count becomes the album.
     */
    @Test fun bug_localizedViewCountBecomesTheAlbumTurkish() {
        val s = row("video_tr") as SongItem
        assertEquals("Sezen Aksu", s.artists)
        assertNull("view count taken as album: ${s.album}", s.album)
    }

    @Test fun bug_localizedViewCountBecomesTheAlbumGerman() {
        val s = row("video_de") as SongItem
        assertNull("view count taken as album: ${s.album}", s.album)
    }

    /** BUG: any 4-digit group is dropped as a "year", so an album titled with a number ("1989", "1999", "2112") is lost. */
    @Test fun bug_albumNamed1989IsDroppedAsAYear() {
        val s = row("album_1989") as SongItem
        assertEquals("Taylor Swift", s.artists)
        assertEquals("1989", s.album)
    }

    @Test fun englishEpisodeRowsAreNotSongs() {
        assertNull(row("episode_en"))
    }

    /** BUG: episode rows are recognised by the English labels "Episode"/"Podcast" only; with hl=tr they come back as songs. */
    @Test fun bug_localizedEpisodeRowIsParsedAsASong() {
        assertNull("a Turkish episode row became a song: ${row("episode_tr")}", row("episode_tr"))
    }

    private fun songRow(col1: String, videoType: String? = null): SongItem? {
        val type = videoType?.let { ""","watchEndpointMusicSupportedConfigs":{"watchEndpointMusicConfig":{"musicVideoType":"$it"}}""" }.orEmpty()
        val o = Json.parseToJsonElement("""{"overlay":{"x":{"watchEndpoint":{"videoId":"v1"$type}}},"flexColumns":[
            {"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"T"}]}}},
            {"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[$col1]}}}]}""").jsonObject
        return responsive(o) as SongItem?
    }

    private val artistLink = """"navigationEndpoint":{"browseEndpoint":{"browseId":"UCx","browseEndpointContextSupportedConfigs":{"browseEndpointContextMusicConfig":{"pageType":"MUSIC_PAGE_TYPE_ARTIST"}}}}"""

    /** Fixed (B22): an artist really named "Video" or "Single" is the artist when its run links to an artist page. */
    @Test fun bug_artistNamedLikeATypeWordIsKept() {
        assertEquals("Video", songRow("""{"text":"Video",$artistLink},{"text":" • "},{"text":"Album"},{"text":" • "},{"text":"3:00"}""")!!.artists)
        assertEquals("Single", songRow("""{"text":"Song"},{"text":" • "},{"text":"Single",$artistLink},{"text":" • "},{"text":"3:00"}""")!!.artists)
        // without a link the first type word is still the type
        assertEquals("Artist A", songRow("""{"text":"Video"},{"text":" • "},{"text":"Artist A"},{"text":" • "},{"text":"3:00"}""")!!.artists)
    }

    @Test fun albumThatLooksLikeALengthIsKept() {
        val s = songRow("""{"text":"Song"},{"text":" • "},{"text":"JAY-Z"},{"text":" • "},{"text":"4:44"},{"text":" • "},{"text":"3:52"}""")!!
        assertEquals("4:44", s.album); assertEquals("3:52", s.durationText)
    }

    @Test fun episodesAreKnownByTheirTypeInAnyLanguage() {
        assertNull(songRow("""{"text":"3 Ara 2026"},{"text":" • "},{"text":"Program"}""", "MUSIC_VIDEO_TYPE_PODCAST_EPISODE"))
        for (label in listOf("Folge", "Episodio", "Bölüm")) assertNull(label, songRow("""{"text":"$label"},{"text":" • "},{"text":"Show"}"""))
    }

    @Test fun albumRowIsTheAlbumEvenWithAPlayButton() {
        val c = row("album_row") as CollectionItem
        assertEquals("MPREalbum01", c.browseId)
        assertEquals(CollectionType.ALBUM, c.type)
        assertEquals("The Weeknd · 2020", c.subtitle)
    }

    @Test fun libraryArtistPagesOpenTheRealArtist() {
        val c = row("library_artist_row") as CollectionItem
        assertEquals("UCartist1", c.browseId)
        assertEquals(CollectionType.ARTIST, c.type)
        assertEquals("12 songs", c.subtitle)
    }

    @Test fun podcastRowKeepsItsChannel() {
        val c = row("podcast_row") as CollectionItem
        assertEquals(CollectionType.PODCAST, c.type)
        assertEquals("UChost01", c.channelId)
        // "Podcast" is not among the stripped type words: it stays in the subtitle (other types lose theirs).
        assertEquals("Podcast · Host Channel", c.subtitle)
    }

    @Test fun playlistTrackColumns() {
        val s = row("playlist_track") as SongItem
        assertEquals("Band", s.artists)
        assertEquals("Record", s.album)
        assertEquals("1:02:03", s.durationText)
        assertEquals("SETID123", s.setVideoId)
        val c = row("playlist_track_counts") as SongItem
        assertNull(c.album)
    }

    @Test fun malformedRows() {
        assertNull(responsive(JsonObject(emptyMap())))
        assertNull(responsive(buildJsonObject { put("flexColumns", "x") }))
        assertNull(responsive(buildJsonObject { put("flexColumns", JsonArray(listOf(JsonPrimitive(1), JsonObject(emptyMap())))) }))
        // title but neither a video nor a page
        val titleOnly = Json.parseToJsonElement("""{"flexColumns":[{"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"x"}]}}}]}""").jsonObject
        assertNull(responsive(titleOnly))
        // page without a known pageType falls through to null
        val unknownPage = Json.parseToJsonElement("""{"navigationEndpoint":{"browseEndpoint":{"browseId":"FEx"}},"flexColumns":[{"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"x"}]}}}]}""").jsonObject
        assertNull(responsive(unknownPage))
    }

    @Test fun runsWithNonTextEntriesAreSkipped() {
        val o = Json.parseToJsonElement("""{"playlistItemData":{"videoId":"v"},"flexColumns":[{"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"A"},{"icon":1},"str",{"text":"B"}]}}}]}""").jsonObject
        assertEquals("AB", (responsive(o) as SongItem).title)
    }

    // ------------------------------------------------------------ carousels (home, explore)

    @Suppress("UNCHECKED_CAST")
    @Test fun carouselsParseDedupeAndSkipJunk() {
        val shelves = call("parseCarousels", fixture("home_carousels.json")) as List<FeedShelf>
        assertEquals(listOf("Quick picks"), shelves.map { it.title })
        val shelf = shelves.single()
        val ids = shelf.items.map { (it as? SongItem)?.id ?: (it as CollectionItem).browseId }
        assertEquals(listOf("VLRDmix1", "MPREsingleA", "songVideo01"), ids)
        val mix = shelf.collections.first()
        assertEquals(CollectionType.PLAYLIST, mix.type)
        assertEquals("https://i.ytimg.com/vi/x/hqdefault.jpg", mix.thumbnailUrl)
        val song = shelf.songs.single()
        assertEquals("Singer", song.artists)
        assertEquals("UCsinger", song.artistId)
        assertEquals("FEmusic_more", shelf.more?.browseId)
        assertEquals("a=b", shelf.more?.params)
    }

    @Suppress("UNCHECKED_CAST")
    @Test fun sectionItemsMixTwoRowAndListRows() {
        val items = call("sectionItems", fixture("home_carousels.json")) as List<Any>
        assertTrue(items.any { it is SongItem && it.id == "songVideo01" })
        assertEquals(items.size, items.map { (it as? SongItem)?.id ?: (it as CollectionItem).browseId }.toSet().size)
    }

    // ------------------------------------------------------------ small helpers

    @Suppress("UNCHECKED_CAST")
    private fun bullets(vararg runs: String) = call("splitBullets", runs.toList()) as List<String>

    @Test fun bulletSplitting() {
        assertEquals(listOf("a", "b c"), bullets("a", " • ", "b", " c"))
        assertEquals(emptyList<String>(), bullets())
        assertEquals(emptyList<String>(), bullets(" • ", "•", "  "))
        assertEquals(listOf("a•b"), bullets("a•b"))       // a bullet inside a run is text
    }

    @Test fun countTexts() {
        for (t in listOf("1.2M views", "300 plays", "12 songs", "5K listeners", "223M monthly audience", "8M subscribers",
                "1,2 Mn görüntüleme", "12 Titel", "1,2 Mio. Aufrufe", "3 M de visualizaciones", "5 mil reproducciones", "40 B dinlenme")) assertTrue(t, call("isCountText", t) as Boolean)
        for (t in listOf("views", "Album", "3:20", "50 Cent", "21 Savage", "99 Luftballons", "Görüntüleme", "Titel")) assertFalse(t, call("isCountText", t) as Boolean)
    }

    @Test fun continuationTokens() {
        assertEquals("c:T", call("continuationToken", buildJsonObject { put("continuationCommand", buildJsonObject { put("token", "T") }) }))
        assertEquals("n:N", call("continuationToken", buildJsonObject { put("x", JsonArray(listOf(buildJsonObject { put("nextContinuationData", buildJsonObject { put("continuation", "N") }) }))) }))
        assertNull(call("continuationToken", JsonObject(emptyMap())))
        assertEquals("T" to true, call("decodeToken", "c:T"))
        assertEquals("N" to false, call("decodeToken", "n:N"))
        assertEquals("raw" to false, call("decodeToken", "raw"))
        assertEquals("" to true, call("decodeToken", "c:"))
    }

    @Test fun sapisidFromCookie() {
        assertEquals("abc", call("parseSapisid", "A=1; SAPISID=abc; __Secure-3PAPISID=def"))
        assertEquals("def", call("parseSapisid", "__Secure-3PAPISID=def"))
        assertEquals("a=b", call("parseSapisid", "SAPISID=a=b"))
        assertNull(call("parseSapisid", ""))
        assertNull(call("parseSapisid", "=x; ;;sapisid=lower"))
    }

    @Test fun cookieSetterTracksSignIn() {
        val before = InnerTube.cookie
        try {
            InnerTube.cookie = "   "
            assertNull(InnerTube.cookie); assertFalse(InnerTube.isLoggedIn)
            InnerTube.cookie = "SAPISID=x"
            assertTrue(InnerTube.isLoggedIn)
            InnerTube.cookie = "NID=1"
            assertFalse(InnerTube.isLoggedIn)
        } finally { InnerTube.cookie = before }
    }

    @Test fun thumbnails() {
        assertEquals("https://lh3.googleusercontent.com/a=w544-h544-l90-rj", hiResThumbnail("https://lh3.googleusercontent.com/a=w60-h60-l90-rj"))
        assertEquals("https://yt3.ggpht.com/a=s544-c-k", hiResThumbnail("https://yt3.ggpht.com/a=s88-c-k"))
        assertEquals("https://lh3.googleusercontent.com/a=w300-h300", hiResThumbnail("https://lh3.googleusercontent.com/a=w60-h60", 300))
        assertEquals("https://i.ytimg.com/vi/x/hqdefault.jpg", hiResThumbnail("https://i.ytimg.com/vi/x/mqdefault.jpg"))
        assertEquals("https://i.ytimg.com/vi/x/maxresdefault.jpg", hiResThumbnail("https://i.ytimg.com/vi/x/maxresdefault.jpg"))
        assertEquals("content://x", hiResThumbnail("content://x"))
        assertEquals("", hiResThumbnail(""))
    }

    /** Fixed: sddefault (640×480) used to be swapped for the smaller hqdefault (480×360). */
    @Test fun bug_sdThumbnailIsNotDowngraded() {
        assertEquals("https://i.ytimg.com/vi/x/sddefault.jpg", hiResThumbnail("https://i.ytimg.com/vi/x/sddefault.jpg"))
    }

    @Test fun browseIdTypes() {
        assertEquals(CollectionType.ALBUM, InnerTube.typeForBrowseId("MPREb_x"))
        assertEquals(CollectionType.ARTIST, InnerTube.typeForBrowseId("UCx"))
        assertEquals(CollectionType.ARTIST, InnerTube.typeForBrowseId("MPLAUCx"))
        assertEquals(CollectionType.PLAYLIST, InnerTube.typeForBrowseId("VLPLx"))
        assertEquals(CollectionType.PLAYLIST, InnerTube.typeForBrowseId(""))
        // a podcast show id is not recognised as a podcast here
        assertEquals(CollectionType.PLAYLIST, InnerTube.typeForBrowseId("MPSPx"))
    }

    @Test fun repairOfSongsSavedWithTheTypeAsArtist() {
        assertEquals(SongItem("a", "t", "Real Artist"), InnerTube.repaired(SongItem("a", "t", "Şarkı", album = "Real Artist")))
        assertEquals("Canción", InnerTube.repaired(SongItem("a", "t", "Canción")).artists)   // no album: nothing to repair from
        val ok = SongItem("a", "t", "Real Artist", album = "Album")
        assertEquals(ok, InnerTube.repaired(ok))
    }

    /**
     * Fixed in part: an artist really named like a type word ("Single", "EP", "Video") without an album is no longer
     * renamed. With an album it can't be told apart from a song saved by the old mistake, so it is still repaired.
     */
    @Test fun bug_artistReallyNamedLikeATypeWordIsKept() {
        assertEquals("EP", InnerTube.repaired(SongItem("a", "t", "EP")).artists)
        assertEquals("Single", InnerTube.repaired(SongItem("a", "t", "Single", album = " ")).artists)
        assertEquals("Their Album", InnerTube.repaired(SongItem("a", "t", "Artist", album = "Their Album")).artists)
    }

    @Test fun loudness() {
        val fmt = buildJsonObject { put("loudnessDb", "-7.5") }
        assertEquals(-7.5f, InnerTube.loudnessOf(JsonObject(emptyMap()), fmt))
        val res = buildJsonObject { put("playerConfig", buildJsonObject { put("audioConfig", buildJsonObject { put("perceptualLoudnessDb", "-12") }) }) }
        assertEquals(-12f, InnerTube.loudnessOf(res, JsonObject(emptyMap())))
        assertNull(InnerTube.loudnessOf(JsonObject(emptyMap()), buildJsonObject { put("loudnessDb", "loud") }))
    }

    @Suppress("UNCHECKED_CAST")
    @Test fun buildSongFromGroups() {
        fun b(vararg g: String) = call("buildSong", "id", "t", g.toList(), null, null, null, null, null) as SongItem
        assertEquals("Unknown Artist", b().artists)
        assertEquals("A", b("Song", "A", "3:00").artists)
        assertEquals("4:00", b("A", "3:00", "4:00").durationText)   // the last duration wins
        assertNull(b("A", "1.2M views").album)
        assertEquals("1:00:00", b("A", "B", "1:00:00").durationText)
    }

    @Test fun deeplyNestedJsonDoesNotOverflowTheStack() {
        var e: JsonElement = buildJsonObject { put("musicResponsiveListItemRenderer", buildJsonObject { }) }
        repeat(2_000) { e = JsonArray(listOf(e)) }
        val page = call("searchPage", buildJsonObject { put("x", e) }, false) as SearchPage
        assertTrue(page.items.isEmpty())
    }
}

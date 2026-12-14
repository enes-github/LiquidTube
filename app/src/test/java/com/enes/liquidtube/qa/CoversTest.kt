package com.enes.liquidtube.qa

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.enes.innertube.TestHttp
import com.enes.innertube.models.SongItem
import com.enes.liquidtube.playback.AudioTwins
import com.enes.liquidtube.playback.Covers
import com.enes.liquidtube.playback.MediaButtons
import com.enes.liquidtube.playback.TwinMatcher
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Artwork choice: a song whose item only has a frame of its video gets the release's square cover (as on the web);
 * a song with album art keeps it; with no release cover the video frame stays. Also for a guard-swapped music video.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class CoversTest {
    private val app: Application get() = ApplicationProvider.getApplicationContext()
    private val searches = mutableListOf<String>()

    private val video = SongItem(
        "omv0000001", "Güneş - Suçlarımdan Biri (Official Video)", "Güneş", thumbnailUrl = "https://i.ytimg.com/vi/omv0000001/hqdefault.jpg",
        durationText = "3:20", videoType = "MUSIC_VIDEO_TYPE_OMV",
    )
    private val album = "https://lh3.googleusercontent.com/album-art=w120-h120-l90-rj"
    /** Search results come back at full size. */
    private val albumBig = "https://lh3.googleusercontent.com/album-art=w544-h544-l90-rj"

    private fun item(id: String, title: String, artist: String, thumb: String, type: String) = """
      {"musicResponsiveListItemRenderer": {
        "thumbnail": {"musicThumbnailRenderer": {"thumbnail": {"thumbnails": [{"url": "$thumb", "width": 120}]}}},
        "overlay": {"musicItemThumbnailOverlayRenderer": {"content": {"musicPlayButtonRenderer": {"playNavigationEndpoint": {"watchEndpoint": {"videoId": "$id", "watchEndpointMusicSupportedConfigs": {"watchEndpointMusicConfig": {"musicVideoType": "$type"}}}}}}}},
        "flexColumns": [
          {"musicResponsiveListItemFlexColumnRenderer": {"text": {"runs": [{"text": "$title", "navigationEndpoint": {"watchEndpoint": {"videoId": "$id"}}}]}}},
          {"musicResponsiveListItemFlexColumnRenderer": {"text": {"runs": [{"text": "Song"}, {"text": " • "},
            {"text": "$artist", "navigationEndpoint": {"browseEndpoint": {"browseId": "UCx", "browseEndpointContextSupportedConfigs": {"browseEndpointContextMusicConfig": {"pageType": "MUSIC_PAGE_TYPE_ARTIST"}}}}},
            {"text": " • "}, {"text": "3:21"}]}}}]}}"""

    private fun searchAnswer(vararg items: String) = """{"contents": {"tabbedSearchResultsRenderer": {"tabs": [{"tabRenderer": {"content": {"sectionListRenderer": {"contents": [
        {"musicShelfRenderer": {"contents": [${items.joinToString(",")}]}}]}}}}]}}}"""

    @Before fun setUp() { Covers.init(app); Covers.clear(); FakeWeb.install() }
    @After fun tearDown() { TestHttp.answer = null; Covers.clear() }

    private fun answerSearch(body: String) { TestHttp.answer = { url, _ -> if ("search" in url) { searches += url; 200 to body } else 200 to "{}" } }

    @Test fun theReleaseCoverIsPickedForAVideoFrame() {
        val candidates = listOf(
            video.copy(id = "omv2"),                                                                   // the video again (a frame)
            SongItem("atv1", "Suçlarımdan Biri", "Başka Biri", thumbnailUrl = "https://lh3.googleusercontent.com/other", videoType = "MUSIC_VIDEO_TYPE_ATV"),
            SongItem("atv2", "Suçlarımdan Biri", "Güneş", thumbnailUrl = album, videoType = "MUSIC_VIDEO_TYPE_ATV"),
        )
        assertEquals(album, TwinMatcher.pickCover(video, candidates))
        assertNull("no square art among them", TwinMatcher.pickCover(video, candidates.take(1)))
        assertNull(TwinMatcher.pickCover(video.copy(title = "", artists = ""), candidates))
        // An upload on someone else's channel, titled "Artist - Song Video Klip" (Melek by Hadise, uploaded by roniproduction).
        val upload = SongItem("ugc1", "Hadise -  Melek Video Klip", "roniproduction", thumbnailUrl = "https://i.ytimg.com/vi/ugc1/hqdefault.jpg", videoType = "MUSIC_VIDEO_TYPE_UGC")
        val melek = SongItem("atv3", "Melek", "Hadise", thumbnailUrl = album, videoType = "MUSIC_VIDEO_TYPE_ATV")
        assertEquals(album, TwinMatcher.pickCover(upload, listOf(SongItem("x", "Melek", "Başkası", thumbnailUrl = "https://lh3.googleusercontent.com/z"), melek)))
    }

    @Test fun nowPlayingAndEverythingElseGetTheSquareCover() = runBlocking {
        answerSearch(searchAnswer(item("atv2", "Suçlarımdan Biri", "Güneş", album, "MUSIC_VIDEO_TYPE_ATV")))
        assertEquals("before the lookup: the frame", video.thumbnailUrl, Covers.coverFor(video))
        assertEquals(albumBig, Covers.lookUp(video))
        assertEquals(albumBig, Covers.coverFor(video))
        assertEquals("by id too (notification)", albumBig, Covers.coverFor(video.id, video.thumbnailUrl))
        // Asked once: the answer is remembered.
        Covers.lookUp(video); assertEquals(1, searches.size)
    }

    @Test fun albumArtStaysAndNoReleaseCoverKeepsTheFrame() = runBlocking {
        answerSearch(searchAnswer())
        val withAlbum = video.copy(id = "atv9", thumbnailUrl = album)
        assertEquals(album, Covers.lookUp(withAlbum)); assertTrue("no lookup for album art", searches.isEmpty())
        assertEquals("nothing found: the video frame (cropped square by the artwork view)", video.thumbnailUrl, Covers.lookUp(video))
        assertEquals(video.thumbnailUrl, Covers.coverFor(video))
        // Offline: not remembered as "none", tried again later.
        Covers.clear(); TestHttp.answer = { _, _ -> throw java.io.IOException("offline") }
        assertEquals(video.thumbnailUrl, Covers.lookUp(video))
        answerSearch(searchAnswer(item("atv2", "Suçlarımdan Biri", "Güneş", album, "MUSIC_VIDEO_TYPE_ATV")))
        assertEquals(albumBig, Covers.lookUp(video))
    }

    @Test fun aGuardSwappedVideoShowsItsStudioVersionsCover() {
        answerSearch(searchAnswer(item("atv2", "Suçlarımdan Biri", "Güneş", album, "MUSIC_VIDEO_TYPE_ATV")))
        val twins = AudioTwins(app)
        AudioTwins.hint(video)
        assertEquals("plays the studio version", "atv2", twins.streamIdFor(video.id))
        assertEquals("and shows its square cover", albumBig, Covers.coverFor(video))
    }

    @Test fun videoIdsAreReadFromFrameAddresses() {
        assertEquals("omv0000001", MediaButtons.videoIdOf("https://i.ytimg.com/vi/omv0000001/hqdefault.jpg"))
        assertEquals("abc_DEF-12", MediaButtons.videoIdOf("https://i.ytimg.com/vi_webp/abc_DEF-12/sddefault.webp"))
        assertNull(MediaButtons.videoIdOf(album))
        assertTrue(Covers.isVideoFrame(null)); assertTrue(Covers.isVideoFrame(video.thumbnailUrl)); assertTrue(!Covers.isVideoFrame(album))
    }
}

package com.enes.liquidtube.qa

import android.app.Application
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.test.core.app.ApplicationProvider
import com.enes.innertube.models.SongItem
import com.enes.liquidtube.playback.CarLibrary
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.TimeUnit

/** The library Android Auto browses (no YouTube: the network is closed, so those folders come back empty). */
@RunWith(QaRunner::class)
@Config(sdk = [34], application = Application::class)
class CarLibraryTest {
    private lateinit var h: PlaybackHarness
    private lateinit var car: CarLibrary

    @Before fun setUp() {
        h = PlaybackHarness(ApplicationProvider.getApplicationContext())
        car = CarLibrary(h.repository, h.library, h.downloads, h.playCache, CoroutineScope(Dispatchers.Unconfined))
        listOf(SongItem("a", "A", "x"), SongItem("b", "B", "y")).forEach { h.library.addRecent(it); h.library.toggleFavorite(it) }
    }
    @After fun tearDown() = h.release()

    private val nothingPlaying = { androidx.media3.session.MediaSession.MediaItemsWithStartPosition(emptyList(), -1, androidx.media3.common.C.TIME_UNSET) }
    private fun ids(parent: String) = car.children(parent, null).get(10, TimeUnit.SECONDS).value!!.map { it.mediaId }

    @Test fun rootAndFolders() {
        assertEquals("root", car.root(null).get().value!!.mediaId)
        assertEquals(listOf("home", "library", "offline", "recents"), ids("root"))
        assertEquals(listOf("favorites", "col:VLLM", "playlists", "downloads"), ids("library"))
        assertEquals(listOf("b", "a"), ids("favorites"))
        assertEquals(listOf("b", "a"), ids("recents"))
        assertTrue(ids("downloads").isEmpty()); assertTrue(ids("offline").isEmpty())
        assertTrue(ids("home").isEmpty()); assertTrue(ids("playlists").isEmpty()); assertTrue(ids("col:MPRE1").isEmpty())
        assertTrue(ids("nonsense").isEmpty())
    }

    @Test fun itemsArePlayableAndKnownAfterListing() {
        assertEquals(androidx.media3.session.SessionError.ERROR_BAD_VALUE, car.item("a").get().resultCode)
        ids("favorites")
        val item = car.item("a").get().value!!
        assertEquals(true, item.mediaMetadata.isPlayable)
        assertEquals(MediaMetadata.MEDIA_TYPE_MUSIC, item.mediaMetadata.mediaType)
    }

    @Test fun aTappedSongPlaysItsWholeList() {
        ids("recents")
        val r = car.resolve(listOf(MediaItem.Builder().setMediaId("a").build()), 0, 5_000, nothingPlaying).get(10, TimeUnit.SECONDS)
        assertEquals(listOf("b", "a"), r.mediaItems.map { it.mediaId })
        assertEquals(1, r.startIndex)
        assertEquals(5_000L, r.startPositionMs)
        assertNotNull(r.mediaItems[0].localConfiguration)
    }

    @Test fun completeItemsPassThroughAndAnIdThatIsNoSongKeepsWhatPlays() {
        val full = MediaItem.Builder().setMediaId("q").setUri("https://x").build()
        assertEquals(full, car.complete(full))
        // An item the player can't load never reaches it (it threw in the session, which crashed our own controller).
        val playing = androidx.media3.session.MediaSession.MediaItemsWithStartPosition(listOf(full), 0, 1_234L)
        val bare = MediaItem.Builder().setMediaId("zzz").build()
        val r = car.resolve(listOf(bare), 0, 0) { playing }.get(10, TimeUnit.SECONDS)
        assertEquals(listOf("q"), r.mediaItems.map { it.mediaId })
        assertEquals(0, r.startIndex)
        assertEquals(1_234L, r.startPositionMs)
        assertTrue(car.completeAll(listOf(bare, MediaItem.Builder().setMediaId("\u0000").build())).isEmpty())
    }

    @Test fun junkInAListIsLeftOutAndTheStartFollowsTheSong() {
        val song = car.complete(MediaItem.Builder().setMediaId("fJ9rUzIMcZQ").build())
        assertNotNull(song.localConfiguration)
        val junk = MediaItem.Builder().setMediaId("nope").build()
        val r = car.resolve(listOf(junk, song, junk), 1, 7_000, nothingPlaying).get(10, TimeUnit.SECONDS)
        assertEquals(listOf("fJ9rUzIMcZQ"), r.mediaItems.map { it.mediaId })
        assertEquals(0, r.startIndex)
        assertEquals(7_000L, r.startPositionMs)
        // The start was junk: play the rest from its beginning.
        val s = car.resolve(listOf(song, junk), 1, 7_000, nothingPlaying).get(10, TimeUnit.SECONDS)
        assertEquals(0, s.startIndex)
        assertEquals(0L, s.startPositionMs)
        assertEquals(listOf("fJ9rUzIMcZQ"), car.completeAll(listOf(junk, song)).map { it.mediaId })
    }

    @Test fun voiceSearchWithoutAConnectionPlaysNothing() {
        val q = MediaItem.Builder().setRequestMetadata(MediaItem.RequestMetadata.Builder().setSearchQuery("tarkan").build()).build()
        val r = car.resolve(listOf(q), 0, 0, nothingPlaying).get(10, TimeUnit.SECONDS)
        assertTrue(r.mediaItems.isEmpty())
        val page = car.searchResult("nothing", 0, 10, null).get().value!!
        assertTrue(page.isEmpty())
    }
}

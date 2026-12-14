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
@RunWith(RobolectricTestRunner::class)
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
        val r = car.resolve(listOf(MediaItem.Builder().setMediaId("a").build()), 0, 5_000).get(10, TimeUnit.SECONDS)
        assertEquals(listOf("b", "a"), r.mediaItems.map { it.mediaId })
        assertEquals(1, r.startIndex)
        assertEquals(5_000L, r.startPositionMs)
        assertNotNull(r.mediaItems[0].localConfiguration)
    }

    @Test fun unknownAndCompleteItemsPassThrough() {
        val bare = MediaItem.Builder().setMediaId("zzz").build()
        val r = car.resolve(listOf(bare), 0, 0).get(10, TimeUnit.SECONDS)
        assertEquals(listOf("zzz"), r.mediaItems.map { it.mediaId })
        val full = MediaItem.Builder().setMediaId("q").setUri("https://x").build()
        assertEquals(full, car.complete(full))
    }

    @Test fun voiceSearchWithoutAConnectionPlaysNothing() {
        val q = MediaItem.Builder().setRequestMetadata(MediaItem.RequestMetadata.Builder().setSearchQuery("tarkan").build()).build()
        val r = car.resolve(listOf(q), 0, 0).get(10, TimeUnit.SECONDS)
        assertTrue(r.mediaItems.isEmpty())
        val page = car.searchResult("nothing", 0, 10, null).get().value!!
        assertTrue(page.isEmpty())
    }
}

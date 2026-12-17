package com.enes.liquidtube.qa

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.enes.innertube.models.SongItem
import com.enes.liquidtube.data.LibraryStore
import com.enes.liquidtube.data.PodcastStore
import com.enes.liquidtube.data.SearchHistory
import com.enes.liquidtube.data.SettingsStore
import com.enes.liquidtube.playback.Covers
import com.enes.liquidtube.sync.SyncReconciler
import com.enes.liquidtube.sync.SyncState
import com.enes.liquidtube.sync.json
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Songs that reach the app as their music video show the album's cover once Covers finds it; what goes to the
 * account (Recently Played, favorites, Continue, the live state friends see) must carry that cover too, not the
 * video frame. A file on the phone never sends a picture.
 */
@RunWith(QaRunner::class)
@Config(sdk = [34], application = Application::class)
class AlbumCoverUploadTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val frame = "https://i.ytimg.com/vi/vid00000001/hqdefault.jpg"
    private val album = "https://lh3.googleusercontent.com/album-cover=w544-h544"
    private fun video(id: String = "vid00000001") = SongItem(id, "Song", "Band", thumbnailUrl = frame)

    @Before fun clean() = Covers.clear()
    @After fun after() = Covers.clear()

    private fun cover(e: kotlinx.serialization.json.JsonElement) = (e as JsonObject)["thumbnailUrl"]?.jsonPrimitive?.contentOrNull

    @Test fun uploadsUseTheAlbumCoverOnceKnown() {
        val s = video()
        assertSame("nothing known yet: sent as it is", s, Covers.forUpload(s))
        assertEquals(frame, cover(s.json()))
        Covers.remember(s.id, album)
        assertEquals(album, Covers.forUpload(s).thumbnailUrl)
        assertEquals(album, cover(s.json()))
        // everything else is kept
        assertEquals(s.copy(thumbnailUrl = album), Covers.forUpload(s))
        // a song with a real cover keeps its own
        val studio = SongItem("abc00000001", "S", "B", thumbnailUrl = "https://lh3.googleusercontent.com/own")
        assertSame(studio, Covers.forUpload(studio))
    }

    @Test fun aFileOnThePhoneNeverSendsAPicture() {
        val local = SongItem("local:42", "Mine", "Me", thumbnailUrl = "content://media/external/audio/albumart/7")
        assertNull(Covers.forUpload(local).thumbnailUrl)
        assertNull(cover(local.json()))
        Covers.remember("local:42", album)
        assertNull(Covers.forUpload(local).thumbnailUrl)
    }

    @Test fun aFoundCoverIsAnnounced() = runBlocking {
        val heard = async(Dispatchers.Unconfined, start = CoroutineStart.UNDISPATCHED) { withTimeout(5_000) { Covers.arrived.first() } }
        Covers.remember("vid00000001", album)
        assertEquals("vid00000001", heard.await())
    }

    @Test fun recentlyPlayedAndFavoritesGoUpAgainWithTheAlbumCover() {
        val library = LibraryStore(context)
        val r = SyncReconciler(library, SettingsStore(context), SearchHistory(context), PodcastStore(context))
        val s = video()
        library.addRecent(s); library.toggleFavorite(s)
        var state = r.collect(SyncState("dev"))
        state = r.collect(state.copy(dirty = mutableSetOf()))
        val recentBefore = state.get("recent", s.id)!!
        val favoriteBefore = state.get("favorite", s.id)!!
        assertEquals(frame, cover((recentBefore.value as JsonObject)["song"]!!))
        assertTrue("nothing to send again yet", state.dirty.isEmpty())

        Covers.remember(s.id, album)
        state = r.collect(state.copy(dirty = mutableSetOf()))
        val recent = state.get("recent", s.id)!!
        assertEquals(album, cover((recent.value as JsonObject)["song"]!!))
        assertEquals("played at the same time", (recentBefore.value as JsonObject)["playedAt"], (recent.value as JsonObject)["playedAt"])
        assertTrue("newer, so the server takes it", recent.updatedAt > recentBefore.updatedAt)
        assertEquals(album, cover((state.get("favorite", s.id)!!.value as JsonObject)["song"]!!))
        assertTrue(state.get("favorite", s.id)!!.updatedAt > favoriteBefore.updatedAt)
        assertTrue(state.dirty.containsAll(listOf(recent.id, "favorite\n${s.id}")))

        // and only once
        state = r.collect(state.copy(dirty = mutableSetOf()))
        assertTrue(state.dirty.isEmpty())
    }
}

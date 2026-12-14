package com.enes.liquidtube.qa

import android.app.Application
import android.net.Uri
import androidx.media3.common.MimeTypes
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import com.enes.innertube.models.SongItem
import com.enes.liquidtube.data.LiveStation
import com.enes.liquidtube.data.RadioLive
import com.enes.liquidtube.playback.LiveAwareDataSource
import com.enes.liquidtube.playback.PlayerConnection.Companion.isAuto
import com.enes.liquidtube.playback.PlayerConnection.Companion.toAutoMediaItem
import com.enes.liquidtube.playback.PlayerConnection.Companion.toMediaItem
import com.enes.liquidtube.playback.PlayerConnection.Companion.toSong
import com.enes.liquidtube.playback.QueueOrder
import com.enes.liquidtube.playback.QueueFlags
import com.enes.liquidtube.playback.PlayerConnection.Companion.isPicked
import com.enes.liquidtube.playback.PlayerConnection.Companion.toPickedMediaItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Ignore
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class RoboPlaybackTest {

    // ------------------------------------------------------------ queue items

    private val full = SongItem("v1", "Tïtle 🎵", "Ärtist", "Album", "3:21", "https://lh3.googleusercontent.com/x=w544-h544", "UC1", "MPRE1", "set1", episode = true, addedBy = "maya")

    @Test fun mediaItemRoundTripKeepsTheSong() {
        val back = full.toMediaItem().toSong()
        assertEquals(full.id, back.id); assertEquals(full.title, back.title); assertEquals(full.artists, back.artists)
        assertEquals(full.album, back.album); assertEquals(full.durationText, back.durationText); assertEquals(full.thumbnailUrl, back.thumbnailUrl)
        assertEquals(full.artistId, back.artistId); assertEquals(full.albumId, back.albumId)
        assertEquals("maya", back.addedBy)
        assertTrue(back.episode)
    }

    /** The playlist position id is not carried by the queue item, so "remove from playlist" from the queue can't work. */
    @Test fun setVideoIdIsLostInTheQueue() {
        assertNull(full.toMediaItem().toSong().setVideoId)
    }

    @Test fun guestWithoutAccountStaysDistinctFromTheHost() {
        assertEquals("", SongItem("a", "t", "x", addedBy = "").toMediaItem().toSong().addedBy)
        assertNull(SongItem("a", "t", "x").toMediaItem().toSong().addedBy)
    }

    @Test fun minimalSongAndMissingMetadata() {
        val back = SongItem("a", "", "").toMediaItem().toSong()
        assertEquals("", back.title)
        assertNull(back.thumbnailUrl)
        assertFalse(back.episode)
        val bare = androidx.media3.common.MediaItem.Builder().setMediaId("x").build().toSong()
        assertEquals("Unknown", bare.title); assertEquals("Unknown Artist", bare.artists)
    }

    @Test fun autoFlag() {
        val s = SongItem("a", "t", "x")
        assertFalse(s.toMediaItem().isAuto())
        assertTrue(s.toAutoMediaItem().isAuto())
        assertEquals("a", s.toAutoMediaItem().toSong().id)
    }

    /**
     * Fixed (product rule "picks always play before autoplay"): toggleShuffle, restoreSession and goOnline used to rebuild
     * queue items from their songs, which dropped the autoplay mark. The saved queue now carries QueueFlags and the
     * shuffle moves the items themselves.
     */
    @Test fun bug_autoplayFlagIsLostWhenTheQueueIsRebuilt() {
        val queue = listOf(SongItem("now", "t", "a").toMediaItem()) + (1..3).map { SongItem("auto$it", "t", "a").toAutoMediaItem() }
        val before = QueueOrder.insertAfterChosen(queue.map { it.isAuto() }, 0)
        // restart: what saveSession writes, and what restoreSession builds from it
        val restored = QueueFlags.rebuild(queue.map { it.toSong() }, QueueFlags.encode(queue))
        assertEquals("Add to Queue position before the rebuild", 1, before)
        assertEquals("after a restart", before, QueueOrder.insertAfterChosen(restored.map { it.isAuto() }, 0))
        // shuffle: the items are reordered, not rebuilt
        val shuffled = listOf(queue[0]) + QueueFlags.reorder(queue.drop(1), listOf("auto3", "auto1", "auto2"))
        assertEquals("after a shuffle", before, QueueOrder.insertAfterChosen(shuffled.map { it.isAuto() }, 0))
    }

    @Test fun restartKeepsPicksAndAutoplayApart() {
        val items = listOf(SongItem("a", "t", "x").toMediaItem(), SongItem("b", "t", "x").toPickedMediaItem(), SongItem("c", "t", "x").toAutoMediaItem(),
            SongItem("d", "t", "x", addedBy = "maya").toMediaItem())
        assertEquals("-pap", QueueFlags.encode(items))
        val back = QueueFlags.rebuild(items.map { it.toSong() }, "-pap")
        assertEquals(listOf(false, true, false, true), back.map { it.isPicked() })
        assertEquals(listOf(false, false, true, false), back.map { it.isAuto() })
    }

    @Test fun savedQueueFromAnOlderVersionHasNoFlags() {
        val songs = listOf(SongItem("a", "t", "x"), SongItem("b", "t", "x"))
        assertTrue(QueueFlags.rebuild(songs, null).none { it.isAuto() })
        assertTrue(QueueFlags.rebuild(songs, "a").none { it.isAuto() })     // wrong length: ignored
        assertEquals(emptyList<Any>(), QueueFlags.rebuild(emptyList(), ""))
    }

    @Test fun reorderKeepsDuplicatesAndUnknownItems() {
        val a1 = SongItem("a", "t", "x").toAutoMediaItem(); val a2 = SongItem("a", "t", "x").toAutoMediaItem(); val b = SongItem("b", "t", "x").toMediaItem()
        val out = QueueFlags.reorder(listOf(a1, b, a2), listOf("b", "a", "zzz"))
        assertEquals(listOf("b", "a", "a"), out.map { it.mediaId })
        assertTrue(out[1] === a1 && out[2] === a2)
        assertEquals(emptyList<Any>(), QueueFlags.reorder(emptyList(), listOf("x")))
    }

    @Test fun radioItemsPointAtTheStreamAndHlsGetsItsType() {
        val hls = RadioLive.song(LiveStation("s", "S", "https://x/y", "", 0, "", "", emptyList(), "", hls = true))
        val item = hls.toMediaItem()
        assertEquals("https://x/y", item.localConfiguration!!.uri.toString())
        assertEquals(MimeTypes.APPLICATION_M3U8, item.localConfiguration!!.mimeType)
        val plain = RadioLive.song(LiveStation("s", "S", "https://x/y.mp3", "", 0, "", "", emptyList(), "")).toMediaItem()
        assertNull(plain.localConfiguration!!.mimeType)
    }

    @Test fun songItemsUseThePlaceholderAndTheirIdAsCacheKey() {
        val item = SongItem("abc", "t", "a").toMediaItem()
        assertEquals("music.youtube.com", item.localConfiguration!!.uri.host)
        assertEquals("abc", item.localConfiguration!!.customCacheKey)
        assertEquals("content", SongItem("local:5", "t", "a").toMediaItem().localConfiguration!!.uri.scheme)
    }

    // ------------------------------------------------------------ LiveAwareDataSource

    private class FakeSource(val name: String, val log: MutableList<String>) : DataSource {
        val listeners = mutableListOf<TransferListener>()
        var opened: DataSpec? = null
        var closed = false
        override fun addTransferListener(transferListener: TransferListener) { listeners += transferListener }
        override fun open(dataSpec: DataSpec): Long { opened = dataSpec; log += "$name open ${dataSpec.uri}"; return 123 }
        override fun read(buffer: ByteArray, offset: Int, length: Int): Int { log += "$name read"; return 7 }
        override fun getUri(): Uri? = opened?.uri
        override fun getResponseHeaders(): Map<String, List<String>> = mapOf("x" to listOf(name))
        override fun close() { closed = true; log += "$name close" }
    }

    private class FakeFactory(val name: String, val log: MutableList<String>) : DataSource.Factory {
        val made = mutableListOf<FakeSource>()
        override fun createDataSource(): DataSource = FakeSource(name, log).also { made += it }
    }

    private fun source(songs: FakeFactory, direct: FakeFactory): LiveAwareDataSource =
        LiveAwareDataSource::class.java.getDeclaredConstructor(DataSource.Factory::class.java, DataSource.Factory::class.java).newInstance(songs, direct)

    @Test fun songsGoThroughTheCachesStationsGoStraight() {
        val log = mutableListOf<String>()
        val songs = FakeFactory("songs", log); val direct = FakeFactory("direct", log)
        val ds = source(songs, direct)
        assertEquals(123, ds.open(DataSpec(Uri.parse("https://music.youtube.com/watch?v=a"))))
        assertEquals(7, ds.read(ByteArray(10), 0, 10))
        assertEquals(listOf("songs"), ds.responseHeaders["x"])
        ds.close()
        ds.open(DataSpec(Uri.parse("https://stream.radio.example/live")))
        assertEquals(1, songs.made.size); assertEquals(1, direct.made.size)
        assertTrue(songs.made.single().closed)
    }

    @Test fun lookalikeHostsAreNotTreatedAsSongs() {
        val log = mutableListOf<String>()
        val songs = FakeFactory("songs", log); val direct = FakeFactory("direct", log)
        val ds = source(songs, direct)
        for (u in listOf("https://music.youtube.com.evil.example/x", "https://MUSIC.YOUTUBE.COM/watch?v=a", "https://www.youtube.com/watch?v=a")) {
            ds.open(DataSpec(Uri.parse(u))); ds.close()
        }
        // Uri.getHost keeps the case it was given: an upper-case placeholder would bypass the caches (only the app makes these).
        assertEquals(0, songs.made.size)
        assertEquals(3, direct.made.size)
    }

    @Test fun listenersReachEverySource() {
        val log = mutableListOf<String>()
        val songs = FakeFactory("songs", log); val direct = FakeFactory("direct", log)
        val ds = source(songs, direct)
        val l = object : TransferListener {
            override fun onTransferInitializing(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean) {}
            override fun onTransferStart(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean) {}
            override fun onBytesTransferred(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean, bytesTransferred: Int) {}
            override fun onTransferEnd(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean) {}
        }
        ds.addTransferListener(l)
        ds.open(DataSpec(Uri.parse("https://music.youtube.com/watch?v=a"))); ds.close()
        ds.open(DataSpec(Uri.parse("https://radio/x"))); ds.close()
        assertSame(l, songs.made.single().listeners.single())
        assertSame(l, direct.made.single().listeners.single())
    }

    @Test fun unopenedSourceIsInert() {
        val ds = source(FakeFactory("s", mutableListOf()), FakeFactory("d", mutableListOf()))
        assertEquals(-1, ds.read(ByteArray(1), 0, 1))
        assertNull(ds.uri)
        assertTrue(ds.responseHeaders.isEmpty())
        ds.close(); ds.close()
    }

    @Test fun closeForgetsTheSourceEvenWhenItThrows() {
        val throwing = object : DataSource.Factory {
            override fun createDataSource(): DataSource = object : DataSource {
                override fun addTransferListener(transferListener: TransferListener) {}
                override fun open(dataSpec: DataSpec) = 0L
                override fun read(buffer: ByteArray, offset: Int, length: Int) = 0
                override fun getUri(): Uri? = null
                override fun close() = throw java.io.IOException("boom")
            }
        }
        val ds = source(FakeFactory("s", mutableListOf()), FakeFactory("d", mutableListOf()))
        val viaThrowing = LiveAwareDataSource::class.java.getDeclaredConstructor(DataSource.Factory::class.java, DataSource.Factory::class.java).newInstance(throwing, throwing)
        viaThrowing.open(DataSpec(Uri.parse("https://music.youtube.com/watch?v=a")))
        runCatching { viaThrowing.close() }
        assertEquals(-1, viaThrowing.read(ByteArray(1), 0, 1))
        ds.close()
    }
}

package com.enes.liquidtube.playback

import com.enes.liquidtube.data.runSuspendCatching
import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateMapOf
import com.enes.innertube.InnerTube
import com.enes.innertube.models.SongItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * Square release covers for songs whose item only carries a frame of their video (music videos and uploads have an
 * i.ytimg.com picture: a 16:9 frame that shows zoomed and cut when made square). Like the web player, the matching
 * release's cover is looked up (a song search, same title and artist) and remembered; the video frame is used only when
 * no release cover exists. Everything that shows a song's artwork asks [coverFor] / [rememberCover].
 */
object Covers {
    /** A video frame (or nothing): worth looking up the release's cover. */
    fun isVideoFrame(url: String?): Boolean = url == null || "i.ytimg.com" in url

    /** video id -> cover url ("" = looked up, none). Kept between runs. */
    private val found = ConcurrentHashMap<String, String>()
    /** The same, observable by screens: a cover that arrives redraws them. */
    private val shown = mutableStateMapOf<String, String>()
    private var file: File? = null

    fun init(context: Context) {
        val f = File(context.filesDir, "covers.tsv")
        file = f
        runCatching {
            // Only covers found are kept between runs: a "none" is asked again next time (matching improves, releases appear).
            if (f.exists()) f.forEachLine { line -> line.split('\t').takeIf { it.size == 2 && it[1].isNotEmpty() }?.let { (id, url) -> found[id] = url } }
        }
    }

    /** What to show for [song] right now: its own art unless that is a video frame with a known release cover. */
    fun coverFor(song: SongItem): String? {
        val own = song.thumbnailUrl
        if (!isVideoFrame(own)) return own
        return found[song.id]?.takeIf { it.isNotEmpty() } ?: own
    }

    /** The same by id and the picture it has (for the notification, which only knows the media item). */
    fun coverFor(id: String, own: String?): String? = if (!isVideoFrame(own)) own else found[id]?.takeIf { it.isNotEmpty() } ?: own

    /** Records a cover found elsewhere (e.g. the studio version picked for a music video). */
    fun remember(id: String, url: String?) {
        if (url == null || isVideoFrame(url) || found[id] == url) return
        put(id, url)
    }

    private fun put(id: String, url: String) {
        found[id] = url
        runCatching { shown[id] = url }
        if (url.isNotEmpty()) runCatching { file?.let { synchronized(this) { it.appendText("$id\t$url\n") } } }
    }

    /** Looks up [song]'s release cover when it only has a video frame; returns what to show. Never throws. */
    suspend fun lookUp(song: SongItem): String? {
        if (!isVideoFrame(song.thumbnailUrl) || song.episode || song.id.startsWith("local:") || song.id.startsWith("radio:")) return song.thumbnailUrl
        found[song.id]?.let { return it.ifEmpty { song.thumbnailUrl } }
        val query = "${TwinMatcher.clean(song.title)} ${song.artists.substringBefore(',')}".trim()
        val cover = runSuspendCatching { withContext(Dispatchers.IO) { TwinMatcher.pickCover(song, InnerTube.searchSongs(query)) } }
            .getOrElse { return song.thumbnailUrl }   // offline: try again another time
        put(song.id, cover.orEmpty())
        return cover ?: song.thumbnailUrl
    }

    /** Read in composition: a screen showing [id] redraws when its cover arrives. */
    internal fun observed(id: String): String? = runCatching { shown[id] }.getOrNull()

    /** For tests. */
    internal fun clear() { found.clear(); runCatching { shown.clear() } }
}

/** [song]'s cover for a screen: the release cover when its item only has a video frame (looked up once, then remembered). */
@Composable
fun rememberCover(song: SongItem?): String? {
    if (song == null) return null
    val own = song.thumbnailUrl
    if (!Covers.isVideoFrame(own)) return own
    LaunchedEffect(song.id) { Covers.lookUp(song) }
    return Covers.observed(song.id)?.takeIf { it.isNotEmpty() } ?: Covers.coverFor(song)
}

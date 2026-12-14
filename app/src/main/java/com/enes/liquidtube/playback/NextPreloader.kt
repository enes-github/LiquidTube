package com.enes.liquidtube.playback

import android.util.Log
import androidx.annotation.OptIn
import androidx.core.net.toUri
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.CacheWriter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Gets the next song ready while the current one plays, so skips and crossfades don't wait
 * on the network. On Wi-Fi the whole song goes into the listening cache; on mobile data
 * (or Data Saver) only its stream address is looked up, which costs next to nothing.
 */
@OptIn(UnstableApi::class)
class NextPreloader(
    private val player: Player,
    private val cache: CacheDataSource.Factory,
    private val resolver: StreamResolver,
    private val scope: CoroutineScope,
    private val isSaved: (String) -> Boolean,
    private val wholeSong: () -> Boolean,
    private val evict: (String) -> Unit,
    private val onSaved: () -> Unit,
) : Player.Listener {
    @Volatile private var targetId: String? = null
    @Volatile private var playingId: String? = null
    private var job: Job? = null
    /** Every fetch still running (a cancelled job doesn't stop a blocking writer), so none is left behind. */
    private val writers = java.util.concurrent.ConcurrentHashMap<String, CacheWriter>()

    override fun onMediaItemTransition(mediaItem: androidx.media3.common.MediaItem?, reason: Int) = plan()
    override fun onTimelineChanged(timeline: Timeline, reason: Int) = plan()
    override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) = plan()
    override fun onRepeatModeChanged(repeatMode: Int) = plan()
    override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) = plan()

    private fun plan() {
        playingId = player.currentMediaItem?.mediaId
        // Paused: leave whatever is already being fetched alone, and start nothing new.
        if (!player.playWhenReady) return
        val index = player.nextMediaItemIndex
        val id = if (index != C.INDEX_UNSET) player.getMediaItemAt(index).mediaId else null
        if (id == targetId) return
        // A song being fetched that is now the one playing is still wanted: let it finish. Any other stops.
        for ((fetching, w) in writers) if (fetching != playingId && fetching != id) w.cancel()
        job?.cancel()
        targetId = id
        if (id == null || isSaved(id)) return
        job = scope.launch {
            delay(4_000) // the current song gets the connection first; skipping around costs nothing
            val whole = wholeSong()
            withContext(Dispatchers.IO) { fetch(id, whole) }
            onSaved()
        }
    }

    private fun fetch(id: String, whole: Boolean) {
        val spec = DataSpec.Builder().setUri(StreamResolver.placeholderUri(id).toUri()).setKey(id).build()
        runCatching {
            if (whole) {
                val w = CacheWriter(cache.createDataSource(), spec, null, null)
                writers[id] = w
                try { w.cache() } finally { writers.remove(id, w) }
                Log.i("LiquidTube", "Preloaded next song $id")
            } else {
                resolver.prefetch(id)
            }
        }.onFailure {
            Log.i("LiquidTube", "Preload of $id stopped: ${it.javaClass.simpleName}")
            // A half-saved song can't be trusted later (the stream format may differ).
            if (whole && targetId != id && playingId != id) evict(id)
        }
    }

    fun release() {
        writers.values.forEach { it.cancel() }
        job?.cancel()
    }
}

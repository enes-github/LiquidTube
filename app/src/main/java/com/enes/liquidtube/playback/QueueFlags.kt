package com.enes.liquidtube.playback

import androidx.media3.common.MediaItem
import com.enes.innertube.models.SongItem
import com.enes.liquidtube.playback.PlayerConnection.Companion.isAuto
import com.enes.liquidtube.playback.PlayerConnection.Companion.isPicked
import com.enes.liquidtube.playback.PlayerConnection.Companion.toAutoMediaItem
import com.enes.liquidtube.playback.PlayerConnection.Companion.toMediaItem
import com.enes.liquidtube.playback.PlayerConnection.Companion.toPickedMediaItem

/**
 * What kind of entry each queue item is (added by autoplay, picked by somebody, or part of the list that was started),
 * kept wherever the queue is rebuilt: a shuffle, coming back online, and the saved queue after a restart. Without it,
 * autoplay songs would turn into picks and the next Add to Queue would land behind them.
 */
object QueueFlags {
    private const val AUTO = 'a'
    private const val PICKED = 'p'
    private const val PLAIN = '-'

    fun flag(item: MediaItem): Char = when { item.isAuto() -> AUTO; item.isPicked() -> PICKED; else -> PLAIN }

    /** One letter per item, saved next to the queue. */
    fun encode(items: List<MediaItem>): String = items.joinToString("") { flag(it).toString() }

    fun item(song: SongItem, flag: Char?): MediaItem = when (flag) {
        AUTO -> song.toAutoMediaItem()
        PICKED -> song.toPickedMediaItem()
        else -> song.toMediaItem()
    }

    /** The saved songs as queue items again; [flags] may be missing (saved by an older version) or of another length. */
    fun rebuild(songs: List<SongItem>, flags: String?): List<MediaItem> {
        val f = flags?.takeIf { it.length == songs.size }
        return songs.mapIndexed { i, s -> item(s, f?.get(i)) }
    }

    /** [items] in the order of [ids] (each id once, as the shuffle returns them); items not named go last, in their order. */
    fun reorder(items: List<MediaItem>, ids: List<String>): List<MediaItem> {
        val pool = items.groupBy { it.mediaId }.mapValues { ArrayDeque(it.value) }
        val out = ids.mapNotNull { pool[it]?.removeFirstOrNull() }
        val used = java.util.Collections.newSetFromMap(java.util.IdentityHashMap<MediaItem, Boolean>()).apply { addAll(out) }
        return out + items.filter { it !in used }
    }
}

package com.enes.liquidtube.qa

import android.os.Looper
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.SimpleBasePlayer
import androidx.media3.common.util.UnstableApi
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture

/**
 * A queue-only player for tests: a real Player (SimpleBasePlayer does the timeline, shuffle order, next/previous and
 * listener events) with no audio. Songs "load" at once and last [durationMs].
 */
@UnstableApi
class FakeQueuePlayer(looper: Looper = Looper.getMainLooper(), private val durationMs: Long = 200_000) : SimpleBasePlayer(looper) {
    private var items = mutableListOf<MediaItem>()
    private var uids = mutableListOf<Any>()
    private var currentUid: Any? = null
    var position = 0L
    private var playWhenReadyNow = false
    private var playbackStateNow = Player.STATE_IDLE
    private var shuffle = false
    private var repeat = Player.REPEAT_MODE_OFF
    private var speed = 1f
    private var vol = 1f
    private var nextUid = 0
    private var discontinuity: Int? = null
    val calls = mutableListOf<String>()

    private fun index() = currentUid?.let { uids.indexOf(it) }?.takeIf { it >= 0 } ?: if (items.isEmpty()) C.INDEX_UNSET else 0

    override fun getState(): State {
        val b = State.Builder()
            .setAvailableCommands(Player.Commands.Builder().addAllCommands().build())
            .setPlaylist(items.mapIndexed { i, item -> MediaItemData.Builder(uids[i]).setMediaItem(item).setDurationUs(durationMs * 1000).build() })
            .setPlayWhenReady(playWhenReadyNow, Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST)
            .setPlaybackState(if (items.isEmpty()) Player.STATE_IDLE else playbackStateNow)
            .setShuffleModeEnabled(shuffle)
            .setRepeatMode(repeat)
            .setPlaybackParameters(PlaybackParameters(speed))
            .setVolume(vol)
        if (items.isNotEmpty()) b.setCurrentMediaItemIndex(index()).setContentPositionMs(position)
        discontinuity?.let { b.setPositionDiscontinuity(it, position); discontinuity = null }
        return b.build()
    }

    private fun done(): ListenableFuture<*> = Futures.immediateVoidFuture()

    override fun handleSetMediaItems(mediaItems: MutableList<MediaItem>, startIndex: Int, startPositionMs: Long): ListenableFuture<*> {
        calls += "setMediaItems"
        items = mediaItems.toMutableList()
        uids = MutableList(items.size) { nextUid++ }
        val at = if (startIndex == C.INDEX_UNSET) 0 else startIndex
        currentUid = uids.getOrNull(at)
        position = if (startPositionMs == C.TIME_UNSET) 0 else startPositionMs
        return done()
    }

    override fun handleAddMediaItems(index: Int, mediaItems: MutableList<MediaItem>): ListenableFuture<*> {
        calls += "add@$index"
        val at = index.coerceIn(0, items.size)
        items.addAll(at, mediaItems)
        uids.addAll(at, List(mediaItems.size) { nextUid++ })
        if (currentUid == null) currentUid = uids.firstOrNull()
        return done()
    }

    override fun handleRemoveMediaItems(fromIndex: Int, toIndex: Int): ListenableFuture<*> {
        calls += "remove $fromIndex-$toIndex"
        val cur = index()
        val removedCurrent = cur in fromIndex until toIndex
        repeat(toIndex - fromIndex) { items.removeAt(fromIndex); uids.removeAt(fromIndex) }
        if (removedCurrent) currentUid = uids.getOrNull(fromIndex.coerceAtMost(uids.lastIndex))
        return done()
    }

    override fun handleMoveMediaItems(fromIndex: Int, toIndex: Int, newIndex: Int): ListenableFuture<*> {
        calls += "move $fromIndex-$toIndex->$newIndex"
        val movedItems = items.subList(fromIndex, toIndex).toList(); val movedUids = uids.subList(fromIndex, toIndex).toList()
        repeat(toIndex - fromIndex) { items.removeAt(fromIndex); uids.removeAt(fromIndex) }
        items.addAll(newIndex, movedItems); uids.addAll(newIndex, movedUids)
        return done()
    }

    override fun handleReplaceMediaItems(fromIndex: Int, toIndex: Int, mediaItems: MutableList<MediaItem>): ListenableFuture<*> {
        handleRemoveMediaItems(fromIndex, toIndex); return handleAddMediaItems(fromIndex, mediaItems)
    }

    override fun handleSeek(mediaItemIndex: Int, positionMs: Long, seekCommand: Int): ListenableFuture<*> {
        calls += "seek $mediaItemIndex/$positionMs"
        if (mediaItemIndex in uids.indices) currentUid = uids[mediaItemIndex]
        position = if (positionMs == C.TIME_UNSET) 0 else positionMs
        return done()
    }

    override fun handleSetPlayWhenReady(playWhenReady: Boolean): ListenableFuture<*> { calls += "pwr $playWhenReady"; playWhenReadyNow = playWhenReady; return done() }
    override fun handlePrepare(): ListenableFuture<*> { calls += "prepare"; playbackStateNow = Player.STATE_READY; return done() }
    override fun handleStop(): ListenableFuture<*> { calls += "stop"; playbackStateNow = Player.STATE_IDLE; return done() }
    override fun handleSetShuffleModeEnabled(shuffleModeEnabled: Boolean): ListenableFuture<*> { shuffle = shuffleModeEnabled; return done() }
    override fun handleSetRepeatMode(repeatMode: Int): ListenableFuture<*> { repeat = repeatMode; return done() }
    override fun handleSetPlaybackParameters(playbackParameters: PlaybackParameters): ListenableFuture<*> { speed = playbackParameters.speed; return done() }
    override fun handleSetVolume(volume: Float): ListenableFuture<*> { vol = volume; return done() }
    override fun handleRelease(): ListenableFuture<*> = done()

    /** The song ends and the next one starts by itself (an automatic transition). */
    fun finishSong() {
        val next = index() + 1
        val target = when {
            next < uids.size -> next
            repeat == Player.REPEAT_MODE_ALL && uids.isNotEmpty() -> 0
            else -> { playbackStateNow = Player.STATE_ENDED; invalidateState(); return }
        }
        currentUid = uids[target]; position = 0
        discontinuity = Player.DISCONTINUITY_REASON_AUTO_TRANSITION
        invalidateState()
    }

    fun ids(): List<String> = items.map { it.mediaId }
    fun current(): String? = items.getOrNull(index())?.mediaId
    fun itemsNow(): List<MediaItem> = items.toList()
    fun setPositionMs(ms: Long) { position = ms; invalidateState() }
}

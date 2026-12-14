package com.enes.liquidtube.playback

import androidx.media3.common.Player

/**
 * Notices a song that is meant to be playing but never gets going: play pressed, the player stuck loading, the
 * position not moving (shown as 0:00 with the pause button). A stream that hangs without an error (a dead Premium
 * stream, a broken cache entry) never reaches the error handler, so this is what rescues it: first a fresh start of
 * the same song (new stream, broken cache dropped, Premium set aside), then, if it is stuck again, the next song.
 */
class StallWatch(private val limitMs: Long = LIMIT_MS) {
    enum class Action { NONE, RECOVER, SKIP }

    private var id: String? = null
    private var lastPosition = -1L
    private var stuckSince = 0L
    private var recovered = false

    fun check(nowMs: Long, mediaId: String?, playWhenReady: Boolean, state: Int, positionMs: Long): Action {
        if (mediaId != id) { id = mediaId; recovered = false; stuckSince = 0; lastPosition = positionMs; return Action.NONE }
        val waiting = playWhenReady && (state == Player.STATE_BUFFERING || state == Player.STATE_IDLE)
        val moved = positionMs != lastPosition
        lastPosition = positionMs
        if (!waiting || moved || mediaId == null) { stuckSince = 0; return Action.NONE }
        if (stuckSince == 0L) { stuckSince = nowMs; return Action.NONE }
        if (nowMs - stuckSince < limitMs) return Action.NONE
        stuckSince = nowMs
        return if (!recovered) { recovered = true; Action.RECOVER } else Action.SKIP
    }

    companion object {
        /** How long a song may load without moving before it is rescued. */
        const val LIMIT_MS = 15_000L
    }
}

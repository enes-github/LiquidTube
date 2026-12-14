package com.enes.liquidtube.playback

import androidx.media3.common.Player

/**
 * Which way the Now Playing cover slides at a song change: forward (in from the right) or back. Next and Previous say
 * it themselves ([pending]); a song ending into the next is forward; any other jump (a crossfade, a tap in the queue) is
 * judged by where in the queue it went, a wrap-around of repeat-all included.
 */
object CoverDirection {
    /** The new direction, or null to keep the current one (a new queue, say). */
    fun decide(reason: Int, pending: Boolean?, index: Int, last: Int, count: Int, repeatAll: Boolean): Boolean? = when {
        reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO -> true
        reason != Player.MEDIA_ITEM_TRANSITION_REASON_SEEK -> null
        pending != null -> pending
        index < 0 || last < 0 || index == last -> null
        // With two songs a wrap looks like a plain step: only longer queues can be told apart.
        repeatAll && count > 2 && last == count - 1 && index == 0 -> true
        repeatAll && count > 2 && last == 0 && index == count - 1 -> false
        else -> index > last
    }
}

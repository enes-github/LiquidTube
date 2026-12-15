package com.enes.liquidtube.sync

import androidx.activity.BackEventCompat
import androidx.compose.animation.core.SeekableTransitionState
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

/**
 * Predictive back on the social pages (the full-screen link dialog): while the gesture is held the page follows the
 * finger and the page underneath shows, a quarter to the left, like the app's own pages; letting go finishes the move,
 * cancelling slides it back.
 */
object SocialBack {
    /** A page inside a social screen that steps back on its own first (Friends' Add Friend and requests). */
    @Volatile var inner: (suspend (Flow<BackEventCompat>) -> Unit)? = null

    /**
     * Where the app under the dialog sits: 1 moved a quarter to the left (a social page covers it), 0 in place. Read in
     * the draw phase by the app's pages, so a frame of the gesture costs no recomposition.
     */
    val under = mutableFloatStateOf(0f)

    enum class Route { Inner, Previous, Close }

    /** What a back gesture moves: the inner page first, then the social page before this one, else the dialog itself. */
    fun route(hasInner: Boolean, hasPrevious: Boolean): Route = when {
        hasInner -> Route.Inner
        hasPrevious -> Route.Previous
        else -> Route.Close
    }

    /** The page's move for a gesture [progress], on the app's page curve (the same as seeking its 400 ms push). */
    fun follow(progress: Float): Float = SocialEasing.transform(progress.coerceIn(0f, 1f))

    /** How long the rest of the move takes once let go (or cancelled) at [moved] (0..1): never a jump, never slow. */
    fun remainingMs(moved: Float, back: Boolean = false): Int {
        val left = if (back) moved.coerceIn(0f, 1f) else 1f - moved.coerceIn(0f, 1f)
        return (left * SocialMillis).toInt().coerceIn(120, SocialMillis)
    }

    /** Size and place of the background a sliding page paints behind itself. */
    data class Backdrop(val width: Int, val height: Int, val x: Int, val y: Int)

    /**
     * The screen's background behind a page sliding inside it: the screen's size ([frameW] x [frameH]), placed so it lines
     * up with the screen's own (the sliding area sits at [offX], [offY] in the screen). Until the screen is measured, the
     * page's own size at its own place: opaque either way, so the page underneath never shows through.
     */
    fun pageBackdrop(frameW: Int, frameH: Int, offX: Int, offY: Int, pageW: Int, pageH: Int): Backdrop =
        if (frameW <= 0 || frameH <= 0) Backdrop(pageW.coerceAtLeast(0), pageH.coerceAtLeast(0), 0, 0)
        else Backdrop(maxOf(frameW, pageW + offX.coerceAtLeast(0)), maxOf(frameH, pageH + offY.coerceAtLeast(0)), -offX, -offY)

    /** The underneath page's shift in pixels for a page [width] (a quarter to the left at most). */
    fun underShift(width: Float, under: Float): Float = -width / 4f * under.coerceIn(0f, 1f)
}

/**
 * Drives an AnimatedContent on [state] back to [back] with the gesture: seeks while held, finishes on release and then
 * calls [commit] (which makes [back] the real state), or slides back and calls [cancelled].
 */
internal suspend fun <T> seekBack(
    progress: Flow<BackEventCompat>,
    state: SeekableTransitionState<T>,
    back: T,
    before: () -> Unit = {},
    cancelled: () -> Unit = {},
    commit: () -> Unit,
) {
    before()
    var last = 0f
    try {
        progress.collect { e -> last = e.progress.coerceIn(0f, 1f); state.seekTo(last, back) }
        state.animateTo(back)
        commit()
    } catch (e: CancellationException) {
        withContext(NonCancellable) {
            // Slides back over the rest of the page's time, frame by frame, then settles where it was.
            val length = SocialBack.remainingMs(last, back = true) * 1_000_000f
            val start = withFrameNanos { it }
            while (true) {
                val f = ((withFrameNanos { it } - start) / length).coerceIn(0f, 1f)
                runCatching { state.seekTo(last * (1f - SocialEasing.transform(f)), back) }
                if (f >= 1f) break
            }
            runCatching { state.snapTo(state.currentState) }
        }
        cancelled()
        throw e
    }
}

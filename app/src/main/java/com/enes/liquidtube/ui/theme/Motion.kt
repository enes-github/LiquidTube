package com.enes.liquidtube.ui.theme

import android.content.Context
import android.provider.Settings
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween

/**
 * The shared motion tokens of LiquidTube and LiquidSurf (both apps use these same numbers):
 *
 *   quick     150 ms          small fades, presses, a label changing
 *   standard  250 ms          most state changes (a card swapping, a switch)
 *   theme     300 ms          colours changing (theme, accent, background)
 *   page      400 ms          pages and sheets moving, content arriving
 *   PushEasing CubicBezier(0.2, 0.9, 0.1, 1)   fast start, long soft landing (the page curve)
 *   soft      spring(dampingRatio 0.8, stiffness 400)   sliding pills, things following a choice
 *   bouncy    spring(dampingRatio 0.7, stiffness 600)   a little overshoot, for playful pops
 *   stagger   40 ms per item, at most 250 ms in all, rising 12 dp   content arriving in a list
 *
 * With the system's "Remove animations" on (animator duration scale 0), every token snaps and endless animations stop
 * (see [reduced], read by animationsAllowed()).
 */
object Motion {
    const val QUICK = 150
    const val STANDARD = 250
    const val THEME = 300
    const val PAGE = 400
    const val STAGGER_STEP = 40
    const val STAGGER_MAX = 250
    const val STAGGER_RISE_DP = 12

    /** When item [index] of a list starts arriving (ms), on the shared stagger: 0 with Remove animations. */
    fun staggerMs(index: Int): Long = if (reduced) 0L else (index.coerceAtLeast(0) * STAGGER_STEP).coerceAtMost(STAGGER_MAX).toLong()
    val PushEasing = CubicBezierEasing(0.2f, 0.9f, 0.1f, 1f)

    /** True when the phone asks for no animation. Read at start and whenever the app comes back. */
    @Volatile var reduced = false
        private set

    fun read(context: Context) {
        reduced = runCatching { Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }.getOrDefault(false)
    }

    /** For tests and previews. */
    internal fun setReduced(on: Boolean) { reduced = on }

    fun <T> quick(): FiniteAnimationSpec<T> = if (reduced) snap() else tween(QUICK, easing = PushEasing)
    fun <T> standard(): FiniteAnimationSpec<T> = if (reduced) snap() else tween(STANDARD, easing = PushEasing)
    fun <T> theme(): FiniteAnimationSpec<T> = if (reduced) snap() else tween(THEME, easing = PushEasing)
    fun <T> page(): FiniteAnimationSpec<T> = if (reduced) snap() else tween(PAGE, easing = PushEasing)
    fun <T> soft(): FiniteAnimationSpec<T> = if (reduced) snap() else spring(dampingRatio = 0.8f, stiffness = 400f)
    fun <T> bouncy(): FiniteAnimationSpec<T> = if (reduced) snap() else spring(dampingRatio = 0.7f, stiffness = 600f)
}

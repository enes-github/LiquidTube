package com.enes.liquidtube.qa

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.TweenSpec
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.enes.liquidtube.sync.SocialEasing
import com.enes.liquidtube.sync.SocialMillis
import com.enes.liquidtube.sync.slideByOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Proxy

/**
 * The pure parts of the app's motion: the page curve, and the sideways slide between social pages by their order.
 * Composable-only motion (GroupStrip, NavHost, menus) is reviewed by reading; see the report.
 */
@org.junit.runner.RunWith(com.enes.liquidtube.qa.TimedRunner::class)
class AnimationLogicTest {

    private fun pushEasing(): Easing {
        val k = Class.forName("com.enes.liquidtube.ui.navigation.AppScaffoldKt")
        val f = k.getDeclaredField("PushEasing").apply { isAccessible = true }
        return f.get(null) as Easing
    }

    private fun assertWellFormed(name: String, e: Easing) {
        assertEquals("$name(0)", 0f, e.transform(0f), 1e-4f)
        assertEquals("$name(1)", 1f, e.transform(1f), 1e-4f)
        var last = -1f
        for (i in 0..1000) {
            val y = e.transform(i / 1000f)
            assertTrue("$name not monotonic at ${i / 1000f}: $y < $last", y >= last - 1e-4f)
            assertTrue("$name overshoots at ${i / 1000f}: $y", y in -1e-4f..1.0001f)
            last = y
        }
    }

    @Test fun pageCurvesAreWellFormed() {
        assertWellFormed("PushEasing", pushEasing())
        assertWellFormed("SocialEasing", SocialEasing)
    }

    /** "The same curve and length as opening a page": the social screens claim to match the navigation push. */
    @Test fun socialMotionMatchesThePagePush() {
        val push = pushEasing() as CubicBezierEasing
        for (i in 0..100) assertEquals(push.transform(i / 100f), SocialEasing.transform(i / 100f), 1e-6f)
        assertEquals(400, SocialMillis)   // TabNavHost uses tween(400, PushEasing)
    }

    @Test fun pushCurveIsFrontLoaded() {
        // Most of the move happens early (an iOS-like push): half way in time is well past half way in distance.
        assertTrue(pushEasing().transform(0.5f) > 0.8f)
    }

    // ------------------------------------------------------------ slideByOrder

    @Suppress("UNCHECKED_CAST")
    private fun <T> scope(from: T, to: T): AnimatedContentTransitionScope<T> =
        Proxy.newProxyInstance(javaClass.classLoader, arrayOf(AnimatedContentTransitionScope::class.java)) { _, m, args ->
            when (m.name) {
                "getInitialState" -> from
                "getTargetState" -> to
                // the real scope just attaches the size transform
                "using" -> (args[0] as ContentTransform).let { ContentTransform(it.targetContentEnter, it.initialContentExit, it.targetContentZIndex, args[1] as androidx.compose.animation.SizeTransform?) }
                else -> throw UnsupportedOperationException(m.name)
            }
        } as AnimatedContentTransitionScope<T>

    private fun call(o: Any, name: String): Any? {
        val m = o.javaClass.methods.first { (it.name == name || it.name.startsWith("$name\$")) && it.parameterCount == 0 }
        m.isAccessible = true
        return m.invoke(o)
    }

    private fun data(transition: Any): Any = call(transition, "getData")!!

    private fun slideOf(transition: Any): Pair<(IntSize) -> IntOffset, Any> {
        val d = data(transition)
        val slide = call(d, "getSlide")
        assertNotNull("no slide in $d", slide)
        @Suppress("UNCHECKED_CAST")
        val offset = call(slide!!, "getSlideOffset") as (IntSize) -> IntOffset
        val spec = call(slide, "getAnimationSpec")!!
        return offset to spec
    }

    private fun fadeOf(transition: Any): Any? {
        val d = data(transition)
        return call(d, "getFade")
    }

    private fun transform(from: Int, to: Int): ContentTransform = slideByOrder<Int> { it }.invoke(scope(from, to))

    private val size = IntSize(1080, 2000)

    @Test fun forwardComesInFromTheRightAndPushesLeft() {
        val t = transform(0, 2)
        val (enter, _) = slideOf(t.targetContentEnter)
        val (exit, _) = slideOf(t.initialContentExit)
        assertEquals(IntOffset(1080, 0), enter(size))
        assertEquals(IntOffset(-1080, 0), exit(size))
    }

    @Test fun backwardComesInFromTheLeft() {
        val t = transform(3, 1)
        val (enter, _) = slideOf(t.targetContentEnter)
        val (exit, _) = slideOf(t.initialContentExit)
        assertEquals(IntOffset(-1080, 0), enter(size))
        assertEquals(IntOffset(1080, 0), exit(size))
    }

    @Test fun samePageArrivesFromTheRight() {
        val (enter, _) = slideOf(transform(1, 1).targetContentEnter)
        assertEquals(IntOffset(1080, 0), enter(size))
    }

    @Test fun enterAndExitMoveTogetherWithTheSameTiming() {
        val t = transform(0, 1)
        val (_, inSpec) = slideOf(t.targetContentEnter)
        val (_, outSpec) = slideOf(t.initialContentExit)
        inSpec as TweenSpec<*>; outSpec as TweenSpec<*>
        assertEquals(inSpec.durationMillis, outSpec.durationMillis)
        assertEquals(inSpec.delay, outSpec.delay)
        assertEquals(SocialMillis, inSpec.durationMillis)
        assertEquals(SocialEasing, inSpec.easing)
        assertEquals(SocialEasing, outSpec.easing)
    }

    @Test fun nothingFades() {
        val t = transform(0, 1)
        assertEquals(null, fadeOf(t.targetContentEnter))
        assertEquals(null, fadeOf(t.initialContentExit))
    }

    @Test fun clipsDuringTheSlide() {
        val t = transform(0, 1)
        assertNotNull(t.sizeTransform)
        assertTrue(t.sizeTransform!!.clip)
    }

    @Test fun orderFunctionIsAskedForBothStates() {
        val asked = mutableListOf<String>()
        slideByOrder<String> { asked += it; it.length }.invoke(scope("aa", "b"))
        assertEquals(setOf("aa", "b"), asked.toSet())
    }

    @Test fun extremeOrders() {
        val (enter, _) = slideOf(slideByOrder<Int> { it }.invoke(scope(Int.MAX_VALUE, Int.MIN_VALUE)).targetContentEnter)
        assertEquals(IntOffset(-1080, 0), enter(size))
    }
}

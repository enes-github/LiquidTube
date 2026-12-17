package com.enes.liquidtube.qa

import android.app.Application
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import com.enes.liquidtube.ui.components.SharedTransitionLayoutNoLeak
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.lang.ref.WeakReference

/**
 * Screens that leave must be freed. On the emulator, turning the phone 12 times kept 8 MainActivity instances
 * (LeakCanary: Compose Animation's app-wide shared-transition observer held each old SharedTransitionScope and,
 * through it, the whole old screen), the heap filled to its limit and the app stopped answering.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@RunWith(QaRunner::class)
@Config(sdk = [34], application = Application::class)
class ComposeLeakHostileTest {
    @get:Rule val rule = createComposeRule()

    @Composable
    private fun SharedTransitionScope.withASharedElement() {
        AnimatedVisibility(visible = true) {
            Box(Modifier.size(10.dp).sharedElement(rememberSharedContentState("cover"), this))
        }
    }

    private fun leaves(layout: @Composable (@Composable SharedTransitionScope.() -> Unit) -> Unit): WeakReference<Any>? {
        var show by mutableStateOf(true)
        var ref: WeakReference<Any>? = null
        rule.setContent { if (show) layout { ref = WeakReference(this); withASharedElement() } }
        rule.waitForIdle()
        rule.mainClock.advanceTimeBy(1_000)
        show = false
        rule.waitForIdle()
        return ref
    }

    private fun observerMaps(): List<Any?> {
        val obs = Class.forName("androidx.compose.animation.SharedTransitionScopeKt").getMethod("getSharedTransitionObserver").invoke(null)!!
        val vec = obs.getField("observedScopeMaps")!!
        val content = vec.getField("content") as Array<*>
        val size = vec.javaClass.getMethod("getSize").invoke(vec) as Int
        return content.take(size).map { m -> runCatching { m!!.getField("onChanged")!!.getField("this\$0") }.getOrNull() }
    }

    /** The scopes Compose's app-wide shared-transition observer still holds (through each one's onChanged). */
    private fun heldScopes(): List<Any?> {
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(2_000))
        val obs = Class.forName("androidx.compose.animation.SharedTransitionScopeKt").getMethod("getSharedTransitionObserver").invoke(null)!!
        val vec = obs.getField("observedScopeMaps")!!
        val content = vec.getField("content") as Array<*>
        val size = vec.javaClass.getMethod("getSize").invoke(vec) as Int
        return content.take(size).map { m -> runCatching { m!!.getField("onChanged")!!.getField("this\$0") }.getOrNull() }
    }

    @Test fun theAppsSharedTransitionLayoutLetsGoOfItsScreen() {
        val ref = leaves { content -> SharedTransitionLayoutNoLeak { content() } }
        val scope = ref?.get()
        assertNotNull(scope)
        assertTrue("the observer still holds the screen that left", heldScopes().none { it === scope })
    }

    /** The library bug itself: if this starts failing, Compose fixed it and SharedTransitionLayoutNoLeak can go. */
    @Test fun composeAnimationsOwnLayoutKeepsItsScreen() {
        val ref = leaves { content -> SharedTransitionLayout { content() } }
        val scope = ref?.get()
        assertNotNull(scope)
        assertTrue("Compose Animation still holds the scope after it left (see SharedTransitionNoLeak.kt)", heldScopes().any { it === scope })
    }
}

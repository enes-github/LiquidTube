package com.enes.liquidtube.ui.components

import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier

/**
 * [SharedTransitionLayout] that lets go of its screen when it leaves. Compose Animation 1.7 keeps every
 * SharedTransitionScope in one app-wide observer and never removes it, so each Activity that is recreated (turning
 * the phone, switching dark mode or the language) stayed in memory with its whole screen, megabytes each, until the
 * heap filled and the app stuttered and stopped answering (seen on the test emulator as an ANR).
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun SharedTransitionLayoutNoLeak(modifier: Modifier = Modifier, content: @Composable SharedTransitionScope.() -> Unit) {
    SharedTransitionLayout(modifier) {
        val scope = this
        DisposableEffect(scope) { onDispose { SharedTransitionLeak.release(scope) } }
        content()
    }
}

internal object SharedTransitionLeak {
    /** Compose's own observer of shared transitions (internal to Compose Animation, reached by name). */
    private val observer: androidx.compose.runtime.snapshots.SnapshotStateObserver? by lazy {
        runCatching {
            Class.forName("androidx.compose.animation.SharedTransitionScopeKt").getMethod("getSharedTransitionObserver").invoke(null)
                as androidx.compose.runtime.snapshots.SnapshotStateObserver
        }.getOrNull()
    }

    /**
     * Forgets [scope]. Taking the screen apart still changes state the scope watches, which signs it up again, so it is
     * also forgotten once that has settled.
     */
    fun release(scope: Any) {
        clear(scope)
        val main = android.os.Handler(android.os.Looper.getMainLooper())
        main.post { clear(scope) }
        main.postDelayed({ clear(scope) }, 1_000)
    }

    private fun clear(scope: Any) { runCatching { observer?.clear(scope) } }
}

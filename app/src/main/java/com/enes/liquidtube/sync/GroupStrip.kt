package com.enes.liquidtube.sync

import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.animation.animateContentSize
import com.enes.liquidtube.ui.components.bounceClick
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.enes.liquidtube.ui.theme.AppTheme
import com.enes.liquidtube.ui.theme.tr
import kotlinx.coroutines.launch

/**
 * Tells a follower, on Now Playing, that they are in a group session and what is going on: listening along, the host
 * being away, or having stepped out (with the way back in).
 */
@Composable
internal fun GroupStrip(modifier: Modifier = Modifier) {
    val sync = rememberServerSync()
    val view by sync.group.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    GroupStripContent(
        view, modifier,
        onReturn = { sync.returnToGroup() },
        onLeave = { scope.launch { sync.endGroupFollowing(tell = true) } },
    )
}

/** The strip itself, for [view]: it slides in when a session starts and out when it ends. */
@Composable
internal fun GroupStripContent(view: ServerSync.GroupView?, modifier: Modifier = Modifier, onReturn: () -> Unit, onLeave: () -> Unit) {
    // Kept a moment after the session is gone, so it can leave instead of vanishing (updated after composition).
    var last by remember { mutableStateOf(view) }
    val shown = remember { androidx.compose.animation.core.MutableTransitionState(false) }
    androidx.compose.runtime.LaunchedEffect(view) {
        if (view != null) last = view
        shown.targetState = view != null
    }
    val g = view ?: last ?: return
    if (!shown.currentState && !shown.targetState) return
    val c = AppTheme.colors
    androidx.compose.animation.AnimatedVisibility(
        visibleState = shown,
        // Comes down a little and fades in; goes back up the same way, with the same timing. No bounce, no zoom.
        enter = androidx.compose.animation.fadeIn(GroupStripMotion.fade()) +
            androidx.compose.animation.slideInVertically(GroupStripMotion.slide()) { -it / 2 },
        exit = androidx.compose.animation.fadeOut(GroupStripMotion.fade()) +
            androidx.compose.animation.slideOutVertically(GroupStripMotion.slide()) { -it / 2 },
    ) {
    Row(
        modifier.animateContentSize(androidx.compose.animation.core.tween(250, easing = SocialEasing)).clip(CircleShape).background(c.accent.copy(alpha = 0.22f)).border(1.dp, c.accent.copy(alpha = 0.7f), CircleShape)
            .padding(start = 12.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Group, null, tint = Color.White, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(7.dp))
        Text(
            when (g.status) {
                "away" -> tr("%s is away · waiting", "%s yok · bekleniyor").format(g.host)
                "left" -> tr("You left %s", "%s oturumundan ayrıldınız").format(g.name)
                else -> tr("Group session · %1\$s · %2\$s controls", "Grup oturumu · %1\$s · %2\$s yönetiyor").format(g.name, g.host)
            },
            style = AppTheme.type.footnote.copy(fontWeight = FontWeight.SemiBold), color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        Spacer(Modifier.width(8.dp))
        if (g.status == "left") {
            Chip(tr("Return", "Dön"), onReturn)
            Spacer(Modifier.width(4.dp))
            Chip("✕", onLeave)
        } else Chip(tr("Leave", "Ayrıl")) { com.enes.liquidtube.ui.components.Confirm.leaveSession(group = true, onLeave) }
    }
    }
}

@Composable
private fun Chip(label: String, onClick: () -> Unit) {
    Text(
        label, style = AppTheme.type.footnote.copy(fontWeight = FontWeight.Bold), color = Color.Black,
        modifier = Modifier.clip(CircleShape).background(Color.White).bounceClick(onClick = onClick).padding(horizontal = 10.dp, vertical = 4.dp),
    )
}

/** The group strip's motion, the same both ways: the page curve and length for the move, a shorter fade on that curve. */
internal object GroupStripMotion {
    const val FADE_MS = 220
    fun fade() = androidx.compose.animation.core.tween<Float>(FADE_MS, easing = SocialEasing)
    fun slide() = androidx.compose.animation.core.tween<androidx.compose.ui.unit.IntOffset>(SocialMillis, easing = SocialEasing)
}

package com.enes.liquidtube.ui.components

import androidx.compose.material.icons.rounded.Forward30
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import com.enes.liquidtube.ui.theme.tr
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.enes.liquidtube.playback.PlayerConnection
import com.enes.liquidtube.ui.glass.GlassBackdrop
import com.enes.liquidtube.ui.glass.liquidGlass
import com.enes.liquidtube.ui.theme.AppTheme
import com.enes.liquidtube.ui.theme.chromeGlass

/** Floating Liquid Glass capsule mini-player. */
@Composable
fun MiniPlayer(
    connection: PlayerConnection,
    backdrop: GlassBackdrop,
    onExpand: () -> Unit,
    modifier: Modifier = Modifier,
    artModifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val song by connection.current.collectAsStateWithLifecycle()
    val isPlaying by connection.isPlaying.collectAsStateWithLifecycle()
    val isBuffering by connection.isBuffering.collectAsStateWithLifecycle()
    val c = AppTheme.colors
    val remote = com.enes.liquidtube.sync.controlledDevice()
    val groupSync = com.enes.liquidtube.sync.rememberServerSync()
    val group by groupSync.group.collectAsStateWithLifecycle()
    val onAirId by connection.onAir.collectAsStateWithLifecycle()
    if (remote?.state != null) {
        // Another device is playing: the same capsule controls it, and says so.
        var devices by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
        Box {
            Box(
                modifier
                    .shadow(24.dp, CircleShape, ambientColor = Color.Black.copy(alpha = 0.3f), spotColor = Color.Black.copy(alpha = 0.35f))
                    .liquidGlass(backdrop, chromeGlass(c.isDark))
                    // The accent ring says: this is another device you are controlling.
                    .border(1.8.dp, c.accent.copy(alpha = 0.85f), CircleShape)
                    .pressMenu(onClick = { devices = true }, menu = null)
                    .padding(start = 9.dp, end = 8.dp),
                contentAlignment = Alignment.CenterStart,
            ) { com.enes.liquidtube.sync.RemoteMiniContent(remote, compact) }
            if (devices) com.enes.liquidtube.ui.player.PlayOnSheet(song?.id, onDismiss = { devices = false })
        }
        return
    }
    val current = song ?: return
    val menus = LocalMenus.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val swipe = androidx.compose.runtime.remember { androidx.compose.animation.core.Animatable(0f) }
    val swipeThreshold = with(androidx.compose.ui.platform.LocalDensity.current) { 60.dp.toPx() }

    Box(
        modifier
            .shadow(24.dp, CircleShape, ambientColor = Color.Black.copy(alpha = 0.3f), spotColor = Color.Black.copy(alpha = 0.35f))
            .liquidGlass(backdrop, chromeGlass(c.isDark))
            // In a group session the capsule says so, like when another device is being controlled.
            .then(if ((group != null && group?.status != "left") || onAirId != null) Modifier.border(1.8.dp, c.accent.copy(alpha = 0.85f), CircleShape) else Modifier)
            .pressMenu(onClick = onExpand, menu = { menus?.song(current) })
            .pointerInput(Unit) {
                detectVerticalDragGestures { _, dragAmount -> if (dragAmount < -10f) onExpand() }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragEnd = {
                        val dx = swipe.value
                        val w = size.width.toFloat().coerceAtLeast(1f)
                        // Slide the old song out just far enough to be fully faded (so the swap is
                        // hidden), switch, drop the new song in on the other side, then let it glide
                        // home on one continuous spring — no stiff "wall" or holding on the old song.
                        val hide = w * 0.6f
                        scope.launch {
                            when {
                                dx <= -swipeThreshold -> {
                                    swipe.animateTo(-hide, tween(120, easing = FastOutLinearInEasing))
                                    connection.skipNext()
                                    swipe.snapTo(hide)
                                    swipe.animateTo(0f, spring(dampingRatio = 0.85f, stiffness = 280f))
                                }
                                dx >= swipeThreshold -> {
                                    swipe.animateTo(hide, tween(120, easing = FastOutLinearInEasing))
                                    connection.skipPrevious()
                                    swipe.snapTo(-hide)
                                    swipe.animateTo(0f, spring(dampingRatio = 0.85f, stiffness = 280f))
                                }
                                else -> swipe.animateTo(0f, spring(dampingRatio = 0.72f, stiffness = 420f))
                            }
                        }
                    },
                ) { change, dragAmount ->
                    change.consume()
                    scope.launch { swipe.snapTo(swipe.value + dragAmount) }
                }
            }
            .padding(start = 9.dp, end = 8.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Row(
            Modifier.graphicsLayer {
                translationX = swipe.value
                // Fade right down to nothing by ~60% of the width, so the song swaps while hidden.
                alpha = (1f - kotlin.math.abs(swipe.value) / (size.width.coerceAtLeast(1f) * 0.6f)).coerceIn(0f, 1f)
            },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Artwork(com.enes.liquidtube.playback.rememberCover(current), artModifier.size(if (compact) 40.dp else 44.dp), corner = if (compact) 20.dp else 10.dp)
            Spacer(Modifier.width(11.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    current.title,
                    style = AppTheme.type.subhead.copy(fontWeight = FontWeight.SemiBold),
                    color = c.label,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!compact) {
                    val g = group
                    if (g != null && g.status == "left") {
                        // Stepped out by playing your own music: one tap to go back.
                        Text(
                            tr("Back to %s ›", "%s oturumuna dön ›").format(g.name),
                            style = AppTheme.type.footnote.copy(fontWeight = FontWeight.SemiBold), color = c.accent, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.clickable { groupSync.returnToGroup() },
                        )
                    } else Text(
                        if (g != null) tr("Group session · %s", "Grup oturumu · %s").format(g.name)
                        else if (onAirId != null) tr("On Air · ", "Canlı · ") + (com.enes.liquidtube.data.RadioApi.infoOf(onAirId!!)?.name ?: onAirId!!)
                        else current.artists,
                        style = AppTheme.type.footnote,
                        color = if (g != null || onAirId != null) c.accent else c.secondaryLabel,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (isBuffering && isPlaying) {
                Box(Modifier.size(42.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = c.label, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                }
            } else {
                MiniButton(
                    if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    if (isPlaying) tr("Pause", "Duraklat") else tr("Play", "Çal"),
                    size = 34.dp,
                ) { connection.togglePlayPause() }
            }
            if (!compact) {
                if (connection.current.collectAsStateWithLifecycle().value?.episode == true) {
                    MiniButton(Icons.Rounded.Forward30, tr("Forward 30 seconds", "30 saniye ileri"), size = 30.dp) { connection.skipBy(30_000) }
                } else if (group != null && group?.status != "left") {
                    // Members can't skip, so this spot becomes the quick way to put a song in the host's queue.
                    MiniButton(Icons.AutoMirrored.Rounded.PlaylistAdd, tr("Add songs to the queue", "Sıraya şarkı ekle"), size = 32.dp) {
                        com.enes.liquidtube.ui.navigation.PendingNav.partyTab.value = 2
                        com.enes.liquidtube.ui.navigation.PendingNav.link.value = "party" to (group?.code ?: "")
                    }
                } else {
                    MiniButton(Icons.Rounded.FastForward, tr("Next", "Sonraki"), size = 32.dp) { connection.skipNext() }
                }
            }
        }
    }
}

@Composable
private fun MiniButton(icon: ImageVector, description: String, size: Dp, onClick: () -> Unit) {
    Box(
        Modifier.size(46.dp).bounceClick(pressedScale = 0.8f, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, description, tint = AppTheme.colors.label, modifier = Modifier.size(size))
    }
}

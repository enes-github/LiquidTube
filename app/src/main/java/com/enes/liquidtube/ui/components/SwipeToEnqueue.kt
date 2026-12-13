package com.enes.liquidtube.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.enes.innertube.models.SongItem
import com.enes.liquidtube.playback.LocalPlayerConnection
import com.enes.liquidtube.ui.theme.tr
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * iOS-style leading swipe action: dragging a song row to the right reveals a green
 * "add to queue" strip; past the trigger it commits (with a haptic) and the row springs
 * back where it was. Taps and vertical scrolling pass straight through, same as the
 * Now Playing queue's swipe-to-remove.
 */
@Composable
fun SwipeToEnqueue(
    enabled: Boolean,
    onEnqueue: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val offset = remember { Animatable(0f) }
    val density = LocalDensity.current
    val triggerPx = with(density) { 90.dp.toPx() }
    val maxPx = with(density) { 124.dp.toPx() }
    var armed by remember { mutableStateOf(false) }
    val enqueue by rememberUpdatedState(onEnqueue)
    val haptic = LocalHapticFeedback.current
    val iconScale by animateFloatAsState(if (armed) 1.2f else 1f, spring(dampingRatio = 0.42f, stiffness = 420f), label = "qscale")

    Box(
        modifier
            .fillMaxWidth()
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectHorizontalDragGestures(
                    onDragEnd = {
                        val commit = offset.value >= triggerPx
                        if (commit) enqueue()
                        scope.launch {
                            if (commit) {
                                // Confirm: nudge to full, hold a beat, then ease home with a soft bounce.
                                offset.animateTo(maxPx, tween(120))
                                offset.animateTo(0f, spring(dampingRatio = 0.55f, stiffness = 170f))
                            } else {
                                offset.animateTo(0f, spring(dampingRatio = 0.82f, stiffness = 260f))
                            }
                            armed = false
                        }
                    },
                    onDragCancel = {
                        armed = false
                        scope.launch { offset.animateTo(0f) }
                    },
                ) { change, dragAmount ->
                    // Only claim rightward drags; a left/neutral drag leaves scrolling alone.
                    if (dragAmount < 0 && offset.value <= 0f) return@detectHorizontalDragGestures
                    change.consume()
                    val next = (offset.value + dragAmount).coerceIn(0f, maxPx)
                    if (next >= triggerPx && !armed) {
                        armed = true
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    } else if (next < triggerPx && armed) {
                        armed = false
                    }
                    scope.launch { offset.snapTo(next) }
                }
            },
    ) {
        val revealed = offset.value
        if (revealed > 0.5f) {
            // matchParentSize pins this layer to the row's real height (the list measures
            // rows with unbounded height, so a bare fillMaxHeight would collapse to a sliver).
            Box(Modifier.matchParentSize()) {
                Box(
                    Modifier
                        .align(Alignment.CenterStart)
                        .fillMaxHeight()
                        .width(with(density) { revealed.toDp() })
                        .background(Color(0xFF30D158).copy(alpha = if (armed) 1f else 0.78f)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (revealed > triggerPx * 0.45f) {
                        Icon(
                            Icons.AutoMirrored.Rounded.PlaylistAdd,
                            tr("Add to queue", "Sıraya ekle"),
                            tint = Color.White,
                            modifier = Modifier.size(24.dp).graphicsLayer { scaleX = iconScale; scaleY = iconScale },
                        )
                    }
                }
            }
        }
        Box(Modifier.offset { IntOffset(offset.value.roundToInt(), 0) }) { content() }
    }
}

/** [SwipeToEnqueue] for a song row: swiping it right adds the song to the queue. */
@Composable
fun SwipeToQueue(song: SongItem, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val connection = LocalPlayerConnection.current
    SwipeToEnqueue(enabled = connection != null, onEnqueue = { addForSwipe(connection, song) }, modifier = modifier, content = content)
}

/**
 * What the swipe adds to. In a party or a group session it is that session's queue (a guest's song goes to the host's player,
 * and a host's own queue is the session's queue); otherwise it is this phone's queue.
 */
fun addForSwipe(connection: com.enes.liquidtube.playback.PlayerConnection?, song: SongItem) {
    when (com.enes.liquidtube.sync.PartyState.swipeTarget(song, com.enes.liquidtube.data.LocalMusic.isLocal(song.id))) {
        com.enes.liquidtube.sync.SwipeTarget.Session -> com.enes.liquidtube.sync.PartyState.addAsync(song)
        com.enes.liquidtube.sync.SwipeTarget.OwnQueue -> connection?.addToQueue(song)
    }
}

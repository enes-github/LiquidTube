package com.enes.liquidtube.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import com.enes.liquidtube.ui.theme.AppTheme
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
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
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.ui.input.pointer.positionChange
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
 * iOS-style swipe actions on a song row: dragging it to the right reveals a green "Add to Queue" strip, to the left an
 * orange "Play Next" one; past the trigger it commits (with a haptic) and the row springs back where it was. Taps and
 * vertical scrolling pass straight through, same as the Now Playing queue's swipe-to-remove.
 */
@Composable
fun SwipeToEnqueue(
    enabled: Boolean,
    onEnqueue: () -> Unit,
    modifier: Modifier = Modifier,
    /** Right-to-left: play next. Null leaves leftward drags alone (to whatever scrolls). */
    onPlayNext: (() -> Unit)? = null,
    /** False leaves rightward drags alone (a grid that can scroll back). */
    enqueueEnabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val offset = remember { Animatable(0f) }
    val density = LocalDensity.current
    val triggerPx = with(density) { 90.dp.toPx() }
    val maxPx = with(density) { 124.dp.toPx() }
    var armed by remember { mutableStateOf(false) }
    val enqueue by rememberUpdatedState(onEnqueue)
    val playNext by rememberUpdatedState(onPlayNext)
    // Read live inside the gesture: a grid allows queueing only on its first page, which changes as it scrolls.
    val rightAllowed by rememberUpdatedState(enqueueEnabled)
    val haptic = LocalHapticFeedback.current
    val iconScale by animateFloatAsState(if (armed) 1.2f else 1f, spring(dampingRatio = 0.42f, stiffness = 420f), label = "qscale")

    Box(
        modifier
            .fillMaxWidth()
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                val finish = {
                    val action = SwipeAction.at(offset.value, triggerPx)
                    when (action) {
                        SwipeAction.Enqueue -> enqueue()
                        SwipeAction.PlayNext -> playNext?.invoke()
                        SwipeAction.None -> Unit
                    }
                    scope.launch {
                        if (action != SwipeAction.None) {
                            // Confirm: nudge to full, hold a beat, then ease home with a soft bounce.
                            offset.animateTo(if (action == SwipeAction.Enqueue) maxPx else -maxPx, tween(120))
                            offset.animateTo(0f, spring(dampingRatio = 0.55f, stiffness = 170f))
                        } else {
                            offset.animateTo(0f, spring(dampingRatio = 0.82f, stiffness = 260f))
                        }
                        armed = false
                    }
                }
                val move: (androidx.compose.ui.input.pointer.PointerInputChange, Float) -> Unit = { change, dragAmount ->
                    val next = SwipeAction.drag(offset.value, dragAmount, maxPx, leftAllowed = playNext != null, rightAllowed = rightAllowed)
                    if (next != null) {
                        change.consume()
                        val nowArmed = SwipeAction.at(next, triggerPx) != SwipeAction.None
                        if (nowArmed && !armed) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        armed = nowArmed
                        scope.launch { offset.snapTo(next) }
                    }
                }
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    // The row only takes a drag that starts in a direction it can act on. Any other drag is left
                    // unconsumed, so a sideways grid around the row (Home's song pages) scrolls instead.
                    val start = awaitHorizontalTouchSlopOrCancellation(down.id) { change, over ->
                        if (if (over > 0) rightAllowed else playNext != null) { move(change, over) }
                    } ?: return@awaitEachGesture
                    val ended = horizontalDrag(start.id) { change -> move(change, change.positionChange().x) }
                    if (ended || offset.value != 0f) finish() else { armed = false; scope.launch { offset.animateTo(0f) } }
                }
            },
    ) {
        val revealed = offset.value
        if (kotlin.math.abs(revealed) > 0.5f) {
            val right = revealed > 0
            // matchParentSize pins this layer to the row's real height (the list measures
            // rows with unbounded height, so a bare fillMaxHeight would collapse to a sliver).
            Box(Modifier.matchParentSize()) {
                Box(
                    Modifier
                        .align(if (right) Alignment.CenterStart else Alignment.CenterEnd)
                        .fillMaxHeight()
                        .width(with(density) { kotlin.math.abs(revealed).toDp() })
                        .background((if (right) Color(0xFF30D158) else Color(0xFFFF9F0A)).copy(alpha = if (armed) 1f else 0.78f)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (kotlin.math.abs(revealed) > triggerPx * 0.45f) {
                        // Short labels (their own strings; menus keep the full wording). Shown beside the icon only when
                        // they fit the strip on one line at this font size; otherwise the icon alone, the words read out.
                        val label = SwipeLabel.text(right)
                        val measurer = androidx.compose.ui.text.rememberTextMeasurer()
                        val style = SwipeLabel.style()
                        val textPx = remember(label, style, density) { measurer.measure(label, style, maxLines = 1, softWrap = false).size.width }
                        val fits = SwipeLabel.fits(textPx, with(density) { SwipeLabel.ICON.toPx() }, with(density) { SwipeLabel.GAP.toPx() }, with(density) { SwipeLabel.PAD.toPx() }, maxPx)
                        val showText = fits && kotlin.math.abs(revealed) >= textPx + with(density) { (SwipeLabel.ICON + SwipeLabel.GAP + SwipeLabel.PAD * 2).toPx() }
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = label }) {
                            Icon(
                                if (right) Icons.AutoMirrored.Rounded.PlaylistAdd else Icons.AutoMirrored.Rounded.QueueMusic,
                                null,
                                tint = Color.White,
                                modifier = Modifier.size(SwipeLabel.ICON).graphicsLayer { scaleX = iconScale; scaleY = iconScale },
                            )
                            if (showText) {
                                Spacer(Modifier.width(SwipeLabel.GAP))
                                Text(label, style = style, color = Color.White, maxLines = 1, softWrap = false)
                            }
                        }
                    }
                }
            }
        }
        Box(Modifier.offset { IntOffset(offset.value.roundToInt(), 0) }) { content() }
    }
}

/** The label behind a swiped row: short wording, and whether it fits beside the icon. */
object SwipeLabel {
    val ICON = 22.dp
    val GAP = 5.dp
    val PAD = 8.dp
    /** The widest the strip opens (see SwipeToQueue). */
    val MAX = 124.dp

    fun text(enqueue: Boolean): String =
        if (enqueue) com.enes.liquidtube.ui.theme.trKey("swipe.addToQueue", "Add to Queue", "Sıraya Ekle")
        else com.enes.liquidtube.ui.theme.trKey("swipe.playNext", "Play Next", "Sıradaki")

    @Composable
    fun style() = AppTheme.type.caption.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)   // 12 sp: "Add to Queue" and "Als Nächstes" fit at normal size

    /** Icon, gap and text inside the open strip with its padding on both sides. */
    fun fits(textPx: Int, iconPx: Float, gapPx: Float, padPx: Float, stripPx: Float): Boolean = textPx + iconPx + gapPx + padPx * 2 <= stripPx
}

/** The swipe's decisions, apart from the gesture so they can be tested. */
enum class SwipeAction {
    None, Enqueue, PlayNext;

    companion object {
        /** What letting go at [offset] does: right past the trigger adds to the queue, left past it plays next. */
        fun at(offset: Float, trigger: Float): SwipeAction = when {
            offset >= trigger -> Enqueue
            offset <= -trigger -> PlayNext
            else -> None
        }

        /** The new offset for a drag step, or null when the drag isn't the row's (a leftward drag without Play Next). */
        fun drag(offset: Float, amount: Float, max: Float, leftAllowed: Boolean, rightAllowed: Boolean = true): Float? {
            if (!leftAllowed && amount < 0 && offset <= 0f) return null
            if (!rightAllowed && amount > 0 && offset >= 0f) return null
            return (offset + amount).coerceIn(if (leftAllowed) -max else 0f, if (rightAllowed) max else 0f)
        }
    }
}

/** [SwipeToEnqueue] for a song row: swiping it right adds the song to the queue. */
@Composable
fun SwipeToQueue(song: SongItem, modifier: Modifier = Modifier, enabled: Boolean = true, playNextEnabled: Boolean = true, enqueueEnabled: Boolean = true, content: @Composable () -> Unit) {
    val connection = LocalPlayerConnection.current
    SwipeToEnqueue(
        enabled = enabled && connection != null, onEnqueue = { addForSwipe(connection, song) }, modifier = modifier, enqueueEnabled = enqueueEnabled,
        onPlayNext = if (playNextEnabled) ({ playNextForSwipe(connection, song) }) else null, content = content,
    )
}

/** Swiped right to left: plays next. In a party or group session it goes to the session's queue, like the other way. */
fun playNextForSwipe(connection: com.enes.liquidtube.playback.PlayerConnection?, song: SongItem) {
    when (com.enes.liquidtube.sync.PartyState.swipeTarget(song, com.enes.liquidtube.data.LocalMusic.isLocal(song.id))) {
        com.enes.liquidtube.sync.SwipeTarget.Session -> com.enes.liquidtube.sync.PartyState.addAsync(song)
        com.enes.liquidtube.sync.SwipeTarget.OwnQueue -> connection?.playNext(song)
    }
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

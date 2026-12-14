package com.enes.liquidtube.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.foundation.layout.statusBars
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.enes.liquidtube.data.SongOrder
import com.enes.liquidtube.sync.frosted
import com.enes.liquidtube.ui.theme.AppTheme
import com.enes.liquidtube.ui.theme.tr
import kotlinx.coroutines.launch
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.IntOffset
import kotlinx.coroutines.delay

/** Song lists get the fast-scroll strip (letters, or a thumb for Recently Added) from this many songs on. */
const val ALPHABET_MIN_SONGS = 30

/**
 * Whether [SongAlphabet] is there for this list (any order). The strip is narrow, sits at the very edge and shows only
 * while scrolling, so rows keep their full width: their duration and ••• stay clear of it.
 */
fun alphabetShown(sorted: List<com.enes.innertube.models.SongItem>, @Suppress("UNUSED_PARAMETER") order: SongOrder) = sorted.size >= ALPHABET_MIN_SONGS

/** No room is taken from the rows (kept for callers): the index shows only while scrolling, at the very edge. */
val AlphabetRoom = 0.dp

/** What the index takes at the right edge (its 20 dp column, 3 dp from the edge, and a little air before a row's •••). */
val ALPHABET_ROOM = 26.dp

/**
 * How much of [ALPHABET_ROOM] the rows give up right now (0..1): it follows the index fading in and out, so a row's
 * duration and ••• move aside while the letters show and never sit under them.
 */
class AlphabetRoomState {
    internal val fraction = androidx.compose.animation.core.Animatable(0f)
    val shown: Float get() = fraction.value
}

@Composable
fun rememberAlphabetRoom(): AlphabetRoomState = remember { AlphabetRoomState() }

/** The row makes room for the index while it shows (read while laying out: no recomposition as it animates). */
fun Modifier.alphabetRoom(state: AlphabetRoomState?): Modifier = if (state == null) this else this.layout { measurable, constraints ->
    val room = (ALPHABET_ROOM.toPx() * state.fraction.value).toInt()
    val max = if (constraints.hasBoundedWidth) (constraints.maxWidth - room).coerceAtLeast(0) else constraints.maxWidth
    val placeable = measurable.measure(constraints.copy(minWidth = constraints.minWidth.coerceAtMost(max), maxWidth = max))
    layout(if (constraints.hasBoundedWidth) constraints.maxWidth else placeable.width, placeable.height) { placeable.place(0, 0) }
}

/** How long the strip stays after the list stops moving. */
const val ALPHABET_LINGER_MS = 1_500L

/**
 * The index of a long list, as in Apple Music: the whole alphabet (A–Z and #) in a narrow column of small accent
 * letters, spread evenly over the list's visible height, no background; letters without songs are dimmed. Touch or drag
 * it to jump (a letter without songs goes to the next one that has some); a large glass bubble to the left shows the
 * letter, and each new letter ticks. [onDragging] says when a finger is on it (it then stays shown).
 */
@Composable
fun BoxScope.AlphabetIndex(
    available: Set<Char>, visible: Boolean = true, letters: List<Char> = SongOrder.FULL,
    /** Where the list it indexes is visible (px from the top of this box, top to bottom); null fills the box. Read while laying out. */
    span: (() -> IntRange?)? = null,
    onDragging: (Boolean) -> Unit = {}, onLetter: (Char) -> Unit,
) {
    if (available.size < 2) return
    val c = AppTheme.colors
    val haptic = LocalHapticFeedback.current
    var active by remember { mutableStateOf<Char?>(null) }
    var bubble by remember { mutableStateOf(' ') }
    var fingerY by remember { mutableFloatStateOf(0f) }
    var height by remember { mutableIntStateOf(0) }
    val jump by rememberUpdatedState(onLetter)
    val dragging by rememberUpdatedState(onDragging)
    val alpha by animateFloatAsState(
        if (visible || active != null) 1f else 0f,
        if (visible) com.enes.liquidtube.ui.theme.Motion.quick() else com.enes.liquidtube.ui.theme.Motion.standard(), label = "azAlpha",
    )
    if (alpha == 0f && !visible) return
    fun touch(y: Float) {
        fingerY = y.coerceIn(0f, height.toFloat())
        val l = SongOrder.letterAt(y, height, letters) ?: return
        if (l == active) return
        active = l
        bubble = l
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        jump(l)
    }
    val edge = with(androidx.compose.ui.platform.LocalDensity.current) { 10.dp.roundToPx() }
    val bottomInset = LocalBottomInset.current
    Box(
        Modifier.align(Alignment.TopEnd)
            // Only as tall as the part of the list that shows (below the header, above the mini player and tab bar), and
            // following it as the header scrolls away: laid out from the list's state, never recomposed for it.
            .then(
                if (span != null) Modifier.layout { measurable, constraints ->
                    val r = span() ?: IntRange(0, constraints.maxHeight)
                    val top = (r.first + edge).coerceIn(0, constraints.maxHeight)
                    val h = (r.last - edge - top).coerceAtLeast(0)
                    val placeable = measurable.measure(constraints.copy(minHeight = h, maxHeight = h))
                    layout(placeable.width, constraints.maxHeight) { placeable.place(0, top) }
                } else Modifier.fillMaxHeight().padding(top = 16.dp, bottom = bottomInset + 16.dp)
            )
            .graphicsLayer { this.alpha = alpha },
    ) {
        Column(
            Modifier
                .padding(end = 3.dp)
                .fillMaxHeight()
                .width(20.dp)
                .onSizeChanged { height = it.height }
                .testTag("alphabet-index")
                .semantics { contentDescription = tr("Jump to letter", "Harfe atla") }
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        down.consume()
                        dragging(true)
                        touch(down.position.y)
                        while (true) {
                            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) { change.consume(); break }
                            change.consume()
                            touch(change.position.y)
                        }
                        active = null
                        dragging(false)
                    }
                },
            verticalArrangement = Arrangement.SpaceEvenly,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // As many rows as fit (13 dp each): the whole alphabet when there is room, else every other letter with a dot
            // between, as Apple Music does on a short list. Touch still maps over the whole alphabet.
            val rowPx = with(androidx.compose.ui.platform.LocalDensity.current) { 13.dp.roundToPx() }
            val rows by remember(letters) { androidx.compose.runtime.derivedStateOf { if (height <= 0) letters.size else height / rowPx } }
            SongOrder.indexRows(letters, rows).forEach { l ->
                Text(
                    l?.toString() ?: "•",
                    style = AppTheme.type.caption2.copy(fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 13.sp),
                    color = if (l == null || l in available) c.accent else c.accent.copy(alpha = 0.32f),
                )
            }
        }
        // The big letter to the left of the finger, on glass. Fades only: nothing pops or flashes.
        AnimatedVisibility(
            visible = active != null,
            enter = fadeIn(com.enes.liquidtube.ui.theme.Motion.quick()),
            exit = fadeOut(com.enes.liquidtube.ui.theme.Motion.standard()),
            modifier = Modifier.align(Alignment.TopEnd).offset { IntOffset(-(20 + 3 + 16).dp.roundToPx(), (fingerY - 32.dp.toPx()).toInt()) },
        ) {
            Box(Modifier.size(64.dp).frosted(CircleShape, strong = true), contentAlignment = Alignment.Center) {
                Text(bubble.toString(), style = AppTheme.type.title1.copy(fontWeight = FontWeight.Bold), color = if (bubble in available) c.accent else c.secondaryLabel)
            }
        }
    }
}

/**
 * For Recently Added (no letters): a slim draggable thumb at the right edge, placed by where the list is; dragging it
 * scrolls the list. Drawn from the list's state while drawing, so scrolling never recomposes it.
 */
@Composable
fun BoxScope.FastScrollThumb(state: LazyListState, count: Int, start: () -> Int, visible: Boolean, onDragging: (Boolean) -> Unit = {}) {
    if (count < 2) return
    val c = AppTheme.colors
    var trackHeight by remember { mutableIntStateOf(0) }
    var held by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val dragging by rememberUpdatedState(onDragging)
    val alpha by animateFloatAsState(if (visible || held) 1f else 0f, tween(if (visible) 160 else 320), label = "thumbAlpha")
    if (alpha == 0f && !visible) return
    fun go(y: Float) {
        val i = SongOrder.indexAt(y / trackHeight.coerceAtLeast(1), count)
        scope.launch { state.scrollToItem((start() + i).coerceAtLeast(0)) }
    }
    Box(
        Modifier
            .align(Alignment.CenterEnd)
            .padding(end = 4.dp)
            .fillMaxHeight(0.5f)
            .width(12.dp)
            .graphicsLayer { this.alpha = alpha }
            .onSizeChanged { trackHeight = it.height }
            .testTag("fast-scroll")
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume(); held = true; dragging(true); go(down.position.y)
                    while (true) {
                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) { change.consume(); break }
                        change.consume(); go(change.position.y)
                    }
                    held = false; dragging(false)
                }
            }
            .drawBehind {
                val w = 4.dp.toPx()
                val thumbH = 36.dp.toPx().coerceAtMost(size.height)
                val first = (state.firstVisibleItemIndex - start()).coerceIn(0, count - 1)
                val y = (size.height - thumbH) * first / (count - 1).coerceAtLeast(1)
                drawRoundRect(c.label.copy(alpha = 0.12f), topLeft = Offset(size.width - w, 0f), size = Size(w, size.height), cornerRadius = CornerRadius(w / 2))
                drawRoundRect(c.accent, topLeft = Offset(size.width - w, y), size = Size(w, thumbH), cornerRadius = CornerRadius(w / 2))
            },
    )
}

/**
 * The fast-scroll strip for a list whose songs are its last items (but [trailingItems] after them), in any order:
 * letters of the titles (Name) or artists (Artist), a thumb for Recently Added. It fades in when the list scrolls, stays
 * while a finger is on it, and fades out [ALPHABET_LINGER_MS] after the list stops.
 */
@Composable
fun BoxScope.SongAlphabet(sorted: List<com.enes.innertube.models.SongItem>, order: SongOrder, state: LazyListState, trailingItems: Int = 0, room: AlphabetRoomState? = null) {
    if (!alphabetShown(sorted, order)) {
        LaunchedEffect(Unit) { room?.fraction?.snapTo(0f) }
        return
    }
    val scope = rememberCoroutineScope()
    var dragging by remember { mutableStateOf(false) }
    var lingering by remember { mutableStateOf(false) }
    val scrolling = state.isScrollInProgress
    LaunchedEffect(scrolling, dragging) {
        if (scrolling || dragging) lingering = true
        else { delay(ALPHABET_LINGER_MS); lingering = false }
    }
    val visible = scrolling || dragging || lingering
    // The rows make room as the index fades in, and take it back as it fades out (same timing as its fade).
    LaunchedEffect(visible, room) {
        room?.fraction?.animateTo(if (visible) 1f else 0f, if (visible) com.enes.liquidtube.ui.theme.Motion.quick() else com.enes.liquidtube.ui.theme.Motion.standard())
    }
    val start = { state.layoutInfo.totalItemsCount - trailingItems - sorted.size }
    val entries = remember(sorted, order) { SongOrder.lettersFor(order, sorted) }
    if (entries.size < 2) {
        FastScrollThumb(state, sorted.size, start, visible) { dragging = it }
        return
    }
    val available = remember(entries) { entries.mapTo(HashSet()) { it.first } }
    val density = androidx.compose.ui.platform.LocalDensity.current
    // Nothing above the bar that covers the top of the page once scrolled (status bar, small title row).
    val statusTop = androidx.compose.foundation.layout.WindowInsets.statusBars.getTop(density)
    val minTop = statusTop + with(density) { (NavBarHeight + PageTopGap).roundToPx() }
    val span = remember(state, sorted.size, trailingItems) {
        {
            val info = state.layoutInfo
            val first = info.totalItemsCount - trailingItems - sorted.size
            val bottom = info.viewportEndOffset - info.afterContentPadding
            val songsTop = info.visibleItemsInfo.firstOrNull { it.index >= first }?.let { if (it.index == first) it.offset else info.viewportStartOffset } ?: bottom
            val top = maxOf(songsTop, info.viewportStartOffset, minTop)
            if (bottom - top < 120) null else top..bottom
        }
    }
    AlphabetIndex(available, visible, letters = remember(entries) { SongOrder.fullFor(entries) }, span = span, onDragging = { dragging = it }) { letter ->
        val at = SongOrder.jumpIndex(letter, entries) ?: return@AlphabetIndex
        scope.launch { state.scrollToItem((start() + at).coerceAtLeast(0)) }
    }
}

package com.enes.liquidtube.ui.player

import androidx.compose.ui.draw.drawBehind
import androidx.compose.material.icons.rounded.Replay
import com.enes.liquidtube.ui.theme.tr
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.rounded.History
import android.app.Activity
import android.media.AudioManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.first
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import com.enes.liquidtube.ui.navigation.PendingNav
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.FormatQuote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.text.drawText
import androidx.compose.material.icons.rounded.CloseFullscreen
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Share
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import androidx.palette.graphics.Palette
import coil3.SingletonImageLoader
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.request.crossfade
import coil3.request.transformations
import coil3.toBitmap
import com.enes.liquidtube.playback.PlayerConnection
import com.enes.liquidtube.playback.QueueEntry
import com.enes.liquidtube.ui.components.Artwork
import com.enes.liquidtube.ui.components.LocalNavActions
import com.enes.liquidtube.ui.components.formatMs
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntOffset
import androidx.compose.foundation.layout.offset
import androidx.compose.material.icons.rounded.AllInclusive
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.zIndex
import android.content.Intent
import android.media.MediaRouter2
import android.os.Build
import android.provider.Settings
import androidx.compose.material.icons.rounded.Airplay
import androidx.compose.material.icons.rounded.CastConnected
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.TimerOff
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import com.enes.liquidtube.ui.components.bounceClick
import com.enes.liquidtube.ui.components.pressMenu
import com.enes.liquidtube.ui.components.menuButton
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.positionInRoot
import com.enes.liquidtube.ui.glass.glassChip
import com.enes.liquidtube.ui.components.MenuAction
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.toArgb
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import com.enes.liquidtube.ui.theme.AppTheme
import com.enes.liquidtube.ui.theme.InterDisplay
import com.enes.innertube.models.LyricLine
import com.enes.innertube.models.Lyrics
import com.enes.innertube.models.SongItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/** Light tint pulled from the artwork; artist name, sliders and icons use it (iOS 26). */
private val LocalTint = compositionLocalOf { Color.White }

private val Dim: Color
    @Composable get() = LocalTint.current.copy(alpha = 0.62f)

/** Where the landscape cover rests in one layout; remembers the last spot once it's gone. */
private class CoverSlot {
    var coords: androidx.compose.ui.layout.LayoutCoordinates? = null
    private var lastSize: androidx.compose.ui.unit.IntSize? = null
    private var lastPosition: Offset? = null

    fun currentSize(): androidx.compose.ui.unit.IntSize? =
        coords?.takeIf { it.isAttached }?.size?.also { lastSize = it } ?: lastSize

    fun currentPosition(relativeTo: androidx.compose.ui.layout.LayoutCoordinates): Offset? =
        coords?.takeIf { it.isAttached && relativeTo.isAttached }
            ?.let { relativeTo.localPositionOf(it, Offset.Zero) }
            ?.also { lastPosition = it } ?: lastPosition

    fun lastKnown(): Offset? = lastPosition
}

/** Landscape Now Playing: a smaller, evenly sized set of controls that fits the short height. */
private val LocalCompactControls = compositionLocalOf { false }

private enum class PanelMode { Artwork, Lyrics, Queue }

@Composable
fun NowPlayingScreen(
    connection: PlayerConnection,
    onCollapse: () -> Unit,
    containerModifier: Modifier = Modifier,
    artModifier: Modifier = Modifier,
    shown: Boolean = true,
) {
    val song by connection.current.collectAsStateWithLifecycle()
    val current = song ?: return
    val isPlaying by connection.isPlaying.collectAsStateWithLifecycle()
    val advanceForward by connection.advanceForward.collectAsStateWithLifecycle()
    // The position changes four times a second: it is read only where it is shown (WithPosition), so the rest of this
    // big screen is not recomposed with it.
    val durationMs by connection.durationMs.collectAsStateWithLifecycle()
    val upNext by connection.upNext.collectAsStateWithLifecycle()
    val shuffle by connection.shuffle.collectAsStateWithLifecycle()
    val repeatMode by connection.repeatMode.collectAsStateWithLifecycle()
    val favorites by connection.library.favorites.collectAsStateWithLifecycle()
    val isFavorite = favorites.any { it.id == current.id }
    val nav = LocalNavActions.current

    var mode by rememberSaveable { mutableStateOf(PanelMode.Artwork) }
    var lyricsFull by rememberSaveable { mutableStateOf(false) }
    val shareScope = rememberCoroutineScope()
    val shareContext = androidx.compose.ui.platform.LocalContext.current
    val shareLyrics: (List<String>, Long?) -> Unit = { lines, startMs ->
        shareScope.launch { runCatching { LyricsShare.share(shareContext, current, lines, startMs) } }
    }
    // The release's square cover when the item only has a video frame (as the web player shows it).
    val currentCover = com.enes.liquidtube.playback.rememberCover(current)
    val palette = rememberArtworkPalette(currentCover)
    val topColor = palette.top
    val boxyArt by connection.settings.boxyNowPlaying.collectAsStateWithLifecycle()

    var lyrics by remember(current.id) { mutableStateOf<Lyrics?>(null) }
    var lyricsLoading by remember(current.id) { mutableStateOf(true) }
    val online by connection.network.online.collectAsStateWithLifecycle()
    // Re-fetches when the connection comes back, if the first try found nothing.
    LaunchedEffect(current.id, online) {
        if (lyrics != null) return@LaunchedEffect
        lyricsLoading = true
        lyrics = connection.lyrics(current, durationMs)
        lyricsLoading = false
    }

    // Translation under each line (toggle in the lyrics header; language in Settings).
    val translateOn by connection.settings.translateLyrics.collectAsStateWithLifecycle()
    val translateTo by connection.settings.translateTo.collectAsStateWithLifecycle()
    val translations by androidx.compose.runtime.produceState<List<String>?>(null, current.id, lyrics, translateOn, translateTo) {
        value = null
        val l = lyrics ?: return@produceState
        if (!translateOn) return@produceState
        val lines = l.synced?.map { it.text } ?: l.plain.orEmpty().lines()
        value = com.enes.liquidtube.data.LyricsTranslator.translate(
            current.id, lines, com.enes.liquidtube.data.LyricsTranslator.target(translateTo),
        )
    }
    val tablet = com.enes.liquidtube.ui.components.isTablet()
    // Buttons in the Now Playing header are bigger on a tablet, where 40dp looks tiny.
    val headerButton = if (tablet) 52.dp else 40.dp
    val translateButton: @Composable () -> Unit = {
        CircleButton(
            Icons.Rounded.Translate, if (translateOn) tr("Hide Translation", "Çeviriyi Gizle") else tr("Translate", "Çevir"),
            modifier = Modifier.graphicsLayer { alpha = if (translateOn) 1f else 0.55f },
            size = headerButton,
            onClick = { connection.settings.setTranslateLyrics(!translateOn) },
        )
        Spacer(Modifier.width(10.dp))
    }
    val scope = rememberCoroutineScope()
    val offsetY = remember { Animatable(0f) }
    val dismissPx = with(LocalDensity.current) { 150.dp.toPx() }
    // Reopened while it was still closing (after a swipe down): the same sheet comes back,
    // so it has to spring back up from wherever the swipe left it, not stay half way down.
    LaunchedEffect(shown) {
        if (shown && offsetY.value != 0f) offsetY.animateTo(0f, spring(dampingRatio = 0.85f, stiffness = 380f))
    }

    ForceLightSystemBars()
    BackHandler { if (mode != PanelMode.Artwork) mode = PanelMode.Artwork else onCollapse() }

    val toggleFavorite = { connection.toggleFavorite(current) }
    val openArtist: (() -> Unit)? = current.artistId?.let { id ->
        {
            onCollapse()
            nav.openCollection(id)
        }
    }

    val context = LocalContext.current
    val landscape = com.enes.liquidtube.ui.components.isLandscape()
    CompositionLocalProvider(LocalTint provides palette.tint) {
        Box(
            // The swipe down moves the sheet by placement (read in the layout phase, no recomposition), outside the shared
            // bounds: the cover's shared element then sees the same position as the sheet in the same frame, and the
            // morph to the mini-player starts from where the cover is on screen. (As a draw-only translation inside the
            // shared bounds, the cover, drawn in the transition overlay while the opening still settled, stayed behind.)
            Modifier
                .offset { androidx.compose.ui.unit.IntOffset(0, offsetY.value.roundToInt()) }
                .then(containerModifier)
                .fillMaxSize()
                .graphicsLayer {
                    shape = RoundedCornerShape(if (offsetY.value > 1f) 32.dp else 0.dp)
                    clip = true
                }
                .background(palette.bottom)
                .pointerInput(Unit) { detectTapGestures { } } // swallow taps so they don't hit the screen below
                .draggable(
                    orientation = Orientation.Vertical,
                    state = rememberDraggableState { delta ->
                        scope.launch { offsetY.snapTo((offsetY.value + delta).coerceAtLeast(0f)) }
                    },
                    onDragStopped = { velocity ->
                        if (offsetY.value > dismissPx || velocity > 1800f) onCollapse()
                        else offsetY.animateTo(0f, spring(dampingRatio = 0.85f))
                    },
                ),
        ) {
            // In a group session this says so, who controls it, and how to leave or come back.
            com.enes.liquidtube.sync.GroupStrip(Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 4.dp).zIndex(20f))
            if (landscape) {
                // Landscape: cover + title on the left, controls on the right. Opening lyrics or
                // the queue gives them the whole left side: the cover shrinks and flies up to a
                // small header above the controls (one moving image, so it reads as one object).
                LandscapeBackdrop(currentCover, palette)
                val premiumIds by connection.quality.premiumIds.collectAsStateWithLifecycle()
                val lyricsButtons: @Composable () -> Unit = {
                    if (lyrics != null) {
                        translateButton()
                        CircleButton(Icons.Rounded.Share, tr("Share Lyrics", "Sözleri Paylaş"), onClick = {
                            val l = lyrics
                            val synced = l?.synced
                            val now = connection.positionMs.value
                            val i = synced?.indexOfLast { it.timeMs <= now + 300 }?.coerceAtLeast(0) ?: 0
                            val text = synced?.drop(i)?.take(2)?.map { it.text }?.filter { it.isNotBlank() }
                                ?: l?.plain.orEmpty().lines().filter { it.isNotBlank() }.take(2)
                            if (text.isNotEmpty()) shareLyrics(text, synced?.getOrNull(i)?.timeMs ?: now)
                        })
                        Spacer(Modifier.width(10.dp))
                    }
                }
                // No full-screen lyrics in landscape: the controls always stay beside them.
                val showControls = true

                // Where the cover sits in each layout (in this box's coordinates).
                val bigSlot = remember { CoverSlot() }
                val smallSlot = remember { CoverSlot() }
                // While things move, re-place the cover every frame (the header slides in with
                // its own animation, which the cover must follow to the last pixel).
                var tick by remember { androidx.compose.runtime.mutableIntStateOf(0) }
                LaunchedEffect(mode) {
                    val end = System.nanoTime() + 1_400_000_000L
                    while (System.nanoTime() < end) androidx.compose.runtime.withFrameNanos { tick++ }
                }
                val collapse by animateFloatAsState(
                    if (mode == PanelMode.Artwork) 0f else 1f,
                    spring(dampingRatio = 0.82f, stiffness = 260f),
                    label = "coverFly",
                )
                val coverAlpha by animateFloatAsState(if (showControls) 1f else 0f, tween(220), label = "coverAlpha")
                val pausedScale by animateFloatAsState(
                    if (isPlaying) 1f else 0.86f,
                    spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessLow),
                    label = "landArtScale",
                )

                CompositionLocalProvider(LocalCompactControls provides true) {
                androidx.compose.foundation.layout.BoxWithConstraints(
                    Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .displayCutoutPadding()
                        .padding(start = 32.dp, end = 32.dp, top = 6.dp, bottom = 10.dp),
                ) {
                    // Tablets have a lot of width to spare: push the two halves further apart.
                    val gap = if (tablet) 72.dp else 48.dp
                    val controlsWidth = (maxWidth - gap) * 0.5f
                    Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                        AnimatedContent(
                            targetState = mode,
                            transitionSpec = { fadeIn(tween(260, delayMillis = 60)) togetherWith fadeOut(tween(160)) },
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                            label = "panelLand",
                        ) { panel ->
                            when (panel) {
                                PanelMode.Artwork -> if (tablet) {
                                    // Tablet: a real, big cover on the left (no flying cover, and no
                                    // title here — the title lives on the right now).
                                    androidx.compose.foundation.layout.BoxWithConstraints(
                                        Modifier.fillMaxSize(), contentAlignment = Alignment.Center,
                                    ) {
                                        val side = minOf(maxWidth, maxHeight).coerceAtLeast(120.dp)
                                        val shape = RoundedCornerShape(18.dp)
                                        Box(
                                            Modifier.size(side)
                                                .shadow(28.dp, shape, ambientColor = Color.Black.copy(alpha = 0.5f), spotColor = Color.Black.copy(alpha = 0.6f))
                                                .clip(shape),
                                        ) { Artwork(currentCover, Modifier.fillMaxSize(), corner = 18.dp) }
                                    }
                                } else LandscapeCover(
                                    current, isFavorite, openArtist, toggleFavorite,
                                    onSlot = { bigSlot.coords = it },
                                ) { SongMoreMenu(current, connection, onCollapse) }
                                PanelMode.Lyrics -> Box(
                                    Modifier.fillMaxSize().padding(
                                        // Tablets: give the lyrics a wide, calm margin so they
                                        // stop reading like a packed page of a book.
                                        if (tablet) PaddingValues(top = 44.dp, bottom = 44.dp, start = 28.dp, end = 40.dp)
                                        else PaddingValues(top = 8.dp)
                                    )
                                ) {
                                    WithPosition(connection) { positionMs ->
                                    LyricsPanel(
                                        lyrics, lyricsLoading, positionMs, connection::seekTo,
                                        full = false, onToggleFull = {}, onShare = shareLyrics,
                                        translations = translations,
                                    )}
                                }
                                PanelMode.Queue -> Box(Modifier.fillMaxSize().padding(top = 14.dp)) {
                                    QueuePanel(
                                        upNext = upNext,
                                        connection = connection,
                                        shuffle = shuffle,
                                        repeatMode = repeatMode,
                                        accent = topColor,
                                    )
                                }
                            }
                        }
                        // Full-screen lyrics: the controls step aside and the lyrics get the width.
                        androidx.compose.animation.AnimatedVisibility(
                            visible = showControls,
                            enter = androidx.compose.animation.expandHorizontally() + fadeIn(),
                            exit = androidx.compose.animation.shrinkHorizontally() + fadeOut(),
                        ) {
                            Row {
                                Spacer(Modifier.width(gap))
                                // The controls: scrubber, transport, volume and the tab row.
                                // On a tablet they breathe a little more between rows.
                                val vgap = if (tablet) 16.dp else 4.dp
                                val controlsBody: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit = {
                                    WithPosition(connection) { positionMs ->
                                    Scrubber(
                                        positionMs, durationMs, onSeek = connection::seekTo,
                                        badge = if (current.id in premiumIds) "256 kbps" else null,
                                    )}
                                    Spacer(Modifier.height(vgap))
                                    Transport(
                                        isPlaying = isPlaying,
                                        onPrevious = connection::skipPrevious,
                                        onToggle = connection::togglePlayPause,
                                        onNext = connection::skipNext,
                                    )
                                    Spacer(Modifier.height(vgap))
                                    VolumeRow()
                                    Spacer(Modifier.height(if (tablet) 22.dp else 14.dp))
                                    Row(
                                        Modifier.fillMaxWidth().padding(horizontal = 24.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        ToggleIcon(
                                            Icons.Rounded.FormatQuote, tr("Lyrics", "Sözler"), mode == PanelMode.Lyrics, topColor,
                                            dimmed = !lyricsLoading && lyrics == null,
                                        ) { mode = if (mode == PanelMode.Lyrics) PanelMode.Artwork else PanelMode.Lyrics }
                                        OutputButton(topColor)
                                        ToggleIcon(
                                            Icons.AutoMirrored.Rounded.QueueMusic, tr("Playing Next", "Sıradaki"), mode == PanelMode.Queue, topColor,
                                        ) { mode = if (mode == PanelMode.Queue) PanelMode.Artwork else PanelMode.Queue }
                                    }
                                }
                                // The song (big cover + title) that sits above the controls while
                                // lyrics or the queue are open.
                                val header: @Composable () -> Unit = {
                                    LandscapeHeader(
                                        current, isFavorite, toggleFavorite,
                                        onSlot = { smallSlot.coords = it },
                                        extra = if (mode == PanelMode.Lyrics) lyricsButtons else ({}),
                                        big = tablet,
                                    )
                                }
                                if (tablet) {
                                    // Crossfade between the artwork view (song info above the
                                    // controls) and the lyrics/queue view (big poster cover above
                                    // the controls), so switching panels animates smoothly.
                                    AnimatedContent(
                                        targetState = mode != PanelMode.Artwork,
                                        transitionSpec = { fadeIn(tween(300, delayMillis = 40)) togetherWith fadeOut(tween(200)) },
                                        modifier = Modifier.width(controlsWidth).fillMaxHeight(),
                                        label = "rightLand",
                                    ) { songOpen ->
                                        if (songOpen) {
                                            // Lyrics/queue: a big cover, centered, with the title,
                                            // artist and buttons laid over the artwork itself. The
                                            // controls keep their place at the bottom, gap between.
                                            androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
                                                val coverSide = minOf(maxWidth, maxHeight - 320.dp).coerceIn(180.dp, 460.dp)
                                                val coverShape = RoundedCornerShape(18.dp)
                                                Column(Modifier.fillMaxSize().padding(vertical = 20.dp)) {
                                                    Box(
                                                        Modifier
                                                            .align(Alignment.CenterHorizontally)
                                                            .size(coverSide)
                                                            .shadow(26.dp, coverShape, ambientColor = Color.Black.copy(alpha = 0.5f), spotColor = Color.Black.copy(alpha = 0.6f))
                                                            .clip(coverShape),
                                                    ) {
                                                        Artwork(currentCover, Modifier.fillMaxSize(), corner = 18.dp)
                                                        // Scrims keep the overlaid text/buttons legible.
                                                        Box(
                                                            Modifier.align(Alignment.TopCenter).fillMaxWidth().fillMaxHeight(0.34f)
                                                                .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.42f), Color.Transparent))),
                                                        )
                                                        Box(
                                                            Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(0.52f)
                                                                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.7f)))),
                                                        )
                                                        Row(
                                                            Modifier.align(Alignment.TopEnd).padding(12.dp),
                                                            verticalAlignment = Alignment.CenterVertically,
                                                        ) {
                                                            if (mode == PanelMode.Lyrics) lyricsButtons()
                                                            CircleButton(
                                                                if (isFavorite) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                                                                tr("Favorite", "Favori"), onClick = toggleFavorite,
                                                            )
                                                        }
                                                        Column(Modifier.align(Alignment.BottomStart).padding(18.dp)) {
                                                            Text(current.title, style = AppTheme.type.title1, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                                            Text(current.artists, style = AppTheme.type.title3, color = Color.White.copy(alpha = 0.82f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                        }
                                                    }
                                                    Spacer(Modifier.height(28.dp))
                                                    Spacer(Modifier.weight(1f))
                                                    controlsBody()
                                                }
                                            }
                                        } else {
                                            // Artwork: the song info sits just above the controls as one
                                            // cohesive block, centered — not stretched to the edges.
                                            Column(
                                                Modifier.fillMaxSize(),
                                                verticalArrangement = Arrangement.Center,
                                            ) {
                                                TitleRow(current, isFavorite, openArtist, toggleFavorite) {
                                                    SongMoreMenu(current, connection, onCollapse)
                                                }
                                                Spacer(Modifier.height(30.dp))
                                                WithPosition(connection) { positionMs ->
                                                Scrubber(
                                                    positionMs, durationMs, onSeek = connection::seekTo,
                                                    badge = if (current.id in premiumIds) "256 kbps" else null,
                                                )}
                                                Spacer(Modifier.height(18.dp))
                                                Transport(
                                                    isPlaying = isPlaying,
                                                    onPrevious = connection::skipPrevious,
                                                    onToggle = connection::togglePlayPause,
                                                    onNext = connection::skipNext,
                                                )
                                                Spacer(Modifier.height(18.dp))
                                                VolumeRow()
                                                Spacer(Modifier.height(24.dp))
                                                Row(
                                                    Modifier.fillMaxWidth().padding(horizontal = 24.dp),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically,
                                                ) {
                                                    ToggleIcon(
                                                        Icons.Rounded.FormatQuote, tr("Lyrics", "Sözler"), mode == PanelMode.Lyrics, topColor,
                                                        dimmed = !lyricsLoading && lyrics == null,
                                                    ) { mode = if (mode == PanelMode.Lyrics) PanelMode.Artwork else PanelMode.Lyrics }
                                                    OutputButton(topColor)
                                                    ToggleIcon(
                                                        Icons.AutoMirrored.Rounded.QueueMusic, tr("Playing Next", "Sıradaki"), mode == PanelMode.Queue, topColor,
                                                    ) { mode = if (mode == PanelMode.Queue) PanelMode.Artwork else PanelMode.Queue }
                                                }
                                            }
                                        }
                                    }
                                } else {
                                    // Phones in landscape: unchanged.
                                    Column(
                                        Modifier.width(controlsWidth).fillMaxHeight(),
                                        verticalArrangement = Arrangement.Center,
                                    ) {
                                        androidx.compose.animation.AnimatedVisibility(
                                            visible = mode != PanelMode.Artwork,
                                            enter = androidx.compose.animation.expandVertically(spring(dampingRatio = 0.86f, stiffness = 300f)) + fadeIn(tween(260, delayMillis = 80)),
                                            exit = androidx.compose.animation.shrinkVertically(spring(dampingRatio = 0.86f, stiffness = 300f)) + fadeOut(tween(140)),
                                        ) { header() }
                                        controlsBody()
                                    }
                                }
                            }
                        }
                    }
                }

                }
                // The one cover, flying between its big spot and the header above the controls.
                // Its size and position are worked out during layout, from where the two slots
                // are in this very frame, so it lands exactly in place with no jump at the end.
                // Tablets draw their own covers (a big left cover in artwork, a poster on the
                // right for lyrics/queue), so the flyer is phone-only here.
                if (!tablet) {
                val t = collapse
                LandscapeFlyingCover(
                    url = currentCover,
                    modifier = Modifier
                        .fillMaxSize()
                        .layout { measurable, constraints ->
                            @Suppress("UNUSED_EXPRESSION") tick
                            val k = collapse
                            // The cover must be measured and placed in every pass, including the
                            // preview ("lookahead") pass the open animation runs first; skipping
                            // a pass crashes. Slot positions are only read in the real pass.
                            // Either spot may not exist yet (e.g. rotated into landscape with lyrics
                            // open: the big spot was never laid out), so each falls back to the other.
                            val bigSize = bigSlot.currentSize()
                            val smallSize = smallSlot.currentSize()
                            val from = bigSize ?: smallSize
                            val to = smallSize ?: bigSize
                            val w = if (from == null || to == null) 1 else (from.width + (to.width - from.width) * k).roundToInt().coerceAtLeast(1)
                            val h = if (from == null || to == null) 1 else (from.height + (to.height - from.height) * k).roundToInt().coerceAtLeast(1)
                            val placeable = measurable.measure(androidx.compose.ui.unit.Constraints.fixed(w, h))
                            val lookahead = isLookingAhead
                            layout(constraints.maxWidth, constraints.maxHeight) {
                                val me = if (lookahead) null else coordinates
                                val big = me?.let { bigSlot.currentPosition(it) } ?: bigSlot.lastKnown()
                                val small = me?.let { smallSlot.currentPosition(it) } ?: smallSlot.lastKnown()
                                val p0 = big ?: small
                                val p1 = small ?: big
                                if (p0 != null && p1 != null) {
                                    placeable.place(
                                        (p0.x + (p1.x - p0.x) * k).roundToInt(),
                                        (p0.y + (p1.y - p0.y) * k).roundToInt(),
                                    )
                                } else {
                                    placeable.place(0, 0)
                                }
                            }
                        }
                        .graphicsLayer {
                            val scale = pausedScale + (1f - pausedScale) * collapse
                            scaleX = scale
                            scaleY = scale
                            alpha = if (bigSlot.lastKnown() == null && smallSlot.lastKnown() == null) 0f else coverAlpha
                        },
                    artModifier = Modifier,
                    corner = (14f - 6f * t).dp,
                    shadow = (28f * (1f - t) + 6f * t).dp,
                )
                }
            } else {
            // A file may have no cover: the boxed look then shows a note, not an empty screen.
            if (boxyArt || com.enes.liquidtube.data.LocalMusic.isLocal(current.id)) {
                // Boxy: the landscape look in portrait — a blurred backdrop with a smaller
                // square cover (drawn in the Artwork panel below) instead of full-bleed art.
                LandscapeBackdrop(currentCover, palette)
            } else {
                FullBleedArtwork(
                    url = currentCover,
                    palette = palette,
                    sharp = mode == PanelMode.Artwork,
                    isPlaying = isPlaying,
                    artModifier = if (mode == PanelMode.Artwork) artModifier else Modifier,
                )
            }

            Column(
                Modifier
                    // Tablets: keep the player a centered, phone-width column so the sliders and
                    // buttons don't stretch across the whole slab (the artwork behind stays full).
                    .then(if (tablet) Modifier.align(Alignment.TopCenter).widthIn(max = 600.dp) else Modifier)
                    .fillMaxWidth()
                    .fillMaxHeight()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 30.dp),
            ) {
                Box(
                    Modifier
                        .align(Alignment.CenterHorizontally)
                        .padding(top = 6.dp)
                        .size(width = 40.dp, height = 5.dp)
                        .clip(CircleShape)
                        .background(palette.tint.copy(alpha = 0.55f)),
                )

                AnimatedContent(
                    targetState = mode,
                    transitionSpec = { fadeIn(tween(240)) togetherWith fadeOut(tween(160)) },
                    modifier = Modifier.weight(1f),
                    label = "panel",
                ) { panel ->
                    val headerArt = if (mode != PanelMode.Artwork) artModifier else Modifier
                    when (panel) {
                        PanelMode.Artwork -> Column(Modifier.fillMaxSize()) {
                            // A file may have no cover: the boxed look then shows a note, not an empty screen.
                            if (boxyArt || com.enes.liquidtube.data.LocalMusic.isLocal(current.id)) {
                                // The cover slides in from the side the song came from (next from the
                                // right, previous from the left), the old one sliding out the other way.
                                AnimatedContent(
                                    targetState = current,
                                    contentKey = { it.id },
                                    transitionSpec = {
                                        val dir = if (advanceForward) 1 else -1
                                        val slideSpec = spring<IntOffset>(dampingRatio = 0.9f, stiffness = 260f)
                                        (slideInHorizontally(slideSpec) { w -> dir * w } + fadeIn(tween(260))) togetherWith
                                            (slideOutHorizontally(slideSpec) { w -> -dir * w } + fadeOut(tween(260)))
                                    },
                                    modifier = Modifier.weight(1f),
                                    label = "boxyCover",
                                ) { s ->
                                    // Only the settling cover carries the shared-element key, so the
                                    // mini-player → full-screen morph never sees two with the same id.
                                    val art = if (mode == PanelMode.Artwork && transition.targetState == EnterExitState.Visible) artModifier else Modifier
                                    BigArtwork(com.enes.liquidtube.playback.rememberCover(s), isPlaying, Modifier.fillMaxSize(), art)
                                }
                            } else {
                                Spacer(Modifier.weight(1f))
                            }
                            TitleRow(current, isFavorite, openArtist, toggleFavorite, big = tablet) {
                                SongMoreMenu(current, connection, onCollapse, big = tablet)
                            }
                        }
                        PanelMode.Lyrics -> Column(Modifier.fillMaxSize()) {
                            CompactHeader(current, isFavorite, toggleFavorite, headerArt, big = tablet)
                            Box(Modifier.weight(1f).fillMaxWidth()) {
                                WithPosition(connection) { positionMs ->
                                LyricsPanel(
                                    lyrics, lyricsLoading, positionMs, connection::seekTo,
                                    full = lyricsFull, onToggleFull = { lyricsFull = !lyricsFull }, onShare = shareLyrics,
                                    translations = translations,
                                )}
                                // Translate, share and full screen: in the corner of the lyrics, so the
                                // header keeps room for the song’s name.
                                Row(Modifier.align(Alignment.BottomEnd).padding(bottom = 4.dp)) {
                                        if (lyrics != null) {
                                            translateButton()
                                            CircleButton(Icons.Rounded.Share, tr("Share Lyrics", "Sözleri Paylaş"), size = headerButton, onClick = {
                                                val l = lyrics
                                                val synced = l?.synced
                                                val now = connection.positionMs.value
                            val i = synced?.indexOfLast { it.timeMs <= now + 300 }?.coerceAtLeast(0) ?: 0
                                                val text = synced?.drop(i)?.take(2)?.map { it.text }?.filter { it.isNotBlank() }
                                                    ?: l?.plain.orEmpty().lines().filter { it.isNotBlank() }.take(2)
                                                if (text.isNotEmpty()) shareLyrics(text, synced?.getOrNull(i)?.timeMs ?: now)
                                            })
                                            Spacer(Modifier.width(10.dp))
                                            CircleButton(
                                                if (lyricsFull) Icons.Rounded.CloseFullscreen else Icons.Rounded.OpenInFull,
                                                if (lyricsFull) tr("Exit Full Screen", "Tam Ekrandan Çık") else tr("Full Screen", "Tam Ekran"),
                                                size = headerButton,
                                                onClick = { lyricsFull = !lyricsFull },
                                            )
                                        }
                                }
                            }
                        }
                        PanelMode.Queue -> Column(Modifier.fillMaxSize()) {
                            CompactHeader(current, isFavorite, toggleFavorite, headerArt, big = tablet)
                            QueuePanel(
                                upNext = upNext,
                                connection = connection,
                                shuffle = shuffle,
                                repeatMode = repeatMode,
                                accent = topColor,
                            )
                        }
                    }
                }

                // Full-screen lyrics: the controls step aside, only the lyrics stay.
                androidx.compose.animation.AnimatedVisibility(
                    visible = !(mode == PanelMode.Lyrics && lyricsFull),
                    enter = androidx.compose.animation.expandVertically() + fadeIn(),
                    exit = androidx.compose.animation.shrinkVertically() + fadeOut(),
                ) {
                Column {
                Spacer(Modifier.height(22.dp))
                val premiumIds by connection.quality.premiumIds.collectAsStateWithLifecycle()
                WithPosition(connection) { positionMs ->
                Scrubber(
                    positionMs, durationMs, onSeek = connection::seekTo,
                    badge = if (current.id in premiumIds) "256 kbps" else null,
                )}
                Spacer(Modifier.height(18.dp))
                Transport(
                    isPlaying = isPlaying,
                    onPrevious = connection::skipPrevious,
                    onToggle = connection::togglePlayPause,
                    onNext = connection::skipNext,
                )
                Spacer(Modifier.height(22.dp))
                VolumeRow()
                }
                }
                Spacer(Modifier.height(20.dp))
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 30.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ToggleIcon(
                        Icons.Rounded.FormatQuote, tr("Lyrics", "Sözler"), mode == PanelMode.Lyrics, topColor,
                        dimmed = !lyricsLoading && lyrics == null,
                    ) { mode = if (mode == PanelMode.Lyrics) PanelMode.Artwork else PanelMode.Lyrics }
                    OutputButton(topColor)
                    ToggleIcon(
                        Icons.AutoMirrored.Rounded.QueueMusic, tr("Playing Next", "Sıradaki"), mode == PanelMode.Queue, topColor,
                    ) { mode = if (mode == PanelMode.Queue) PanelMode.Artwork else PanelMode.Queue }
                }
                Spacer(Modifier.height(8.dp))
            }
            }
        }
    }
}

/**
 * iOS 26/27 full-bleed artwork with a truly progressive blur: one pre-rendered image
 * (see [ProgressiveArtTransformation]) whose blur grows row by row, with a sharp
 * high-resolution cover on top that melts into it where the blur is still faint.
 */
@Composable
private fun FullBleedArtwork(
    url: String?,
    palette: ArtworkPalette,
    sharp: Boolean,
    @Suppress("UNUSED_PARAMETER") isPlaying: Boolean,
    artModifier: Modifier,
) {
    val sharpAlpha by animateFloatAsState(if (sharp) 1f else 0f, tween(420), label = "sharp")
    val context = androidx.compose.ui.platform.LocalContext.current
    val backdrop = remember(url) {
        ImageRequest.Builder(context)
            .data(url)
            .size(544)
            .crossfade(380)   // melt between songs instead of a hard pop on next/prev/gapless
            .transformations(ProgressiveArtTransformation(CoverAspect))
            .build()
    }
    // The sharp cover is cropped taller than square, so it gets zoomed in. Pull a much
    // larger source than the 544px list art so that zoom stays crisp instead of mushy.
    val sharpCover = remember(url) {
        ImageRequest.Builder(context)
            .data(url?.let { com.enes.innertube.hiResThumbnail(it, 1200) })
            .crossfade(380)
            .build()
    }

    Box(Modifier.fillMaxSize().background(palette.bottom)) {
        // 1. The progressive-blur backdrop, filling the sheet from the top.
        AsyncImage(
            model = backdrop,
            contentDescription = null,
            contentScale = ContentScale.FillWidth,
            alignment = Alignment.TopCenter,
            filterQuality = androidx.compose.ui.graphics.FilterQuality.High,
            modifier = Modifier.fillMaxSize(),
        )

        // 2. The sharp cover (full resolution) over the top part; it dissolves into the
        //    backdrop where the backdrop's blur is still barely there, so no edge shows.
        Box(
            artModifier
                .fillMaxWidth()
                .aspectRatio(CoverAspect)
                .graphicsLayer {
                    alpha = sharpAlpha
                    compositingStrategy = CompositingStrategy.Offscreen
                }
                .drawWithContent {
                    drawContent()
                    drawRect(
                        Brush.verticalGradient(
                            0f to Color.Black,
                            0.82f to Color.Black,
                            0.9f to Color.Black.copy(alpha = 0.65f),
                            0.96f to Color.Black.copy(alpha = 0.2f),
                            1f to Color.Transparent,
                        ),
                        blendMode = BlendMode.DstIn,
                    )
                },
        ) {
            AsyncImage(
                model = sharpCover,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                filterQuality = androidx.compose.ui.graphics.FilterQuality.High,
                modifier = Modifier.fillMaxSize(),
            )
        }

        // 3. A shade toward the cover's colour low down, for the controls. Bright covers
        //    get darkened more, so white text always reads (Apple does the same).
        val bright = maxOf(palette.bottom.luminance(), palette.top.luminance()).coerceIn(0f, 1f)
        val dim = 0.18f + 0.5f * bright
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to Color.Transparent,
                        0.42f to Color.Transparent,
                        0.56f to Color.Black.copy(alpha = dim * 0.7f),
                        1f to Color.Black.copy(alpha = dim),
                    )
                )
                .background(
                    Brush.verticalGradient(
                        0f to Color.Transparent,
                        0.5f to Color.Transparent,
                        0.75f to palette.bottom.copy(alpha = 0.22f * (1f - bright)),
                        1f to palette.bottom.copy(alpha = 0.5f * (1f - bright)),
                    )
                ),
        )

        // 4. Lyrics / queue: a fully blurred, deeper backing so text reads crisply.
        if (sharpAlpha < 1f) {
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = 1f - sharpAlpha }) {
                com.enes.liquidtube.ui.components.BlurredImage(url, Modifier.fillMaxSize()) {
                    scaleX = 1.3f
                    scaleY = 1.3f
                }
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0f to palette.bottom.copy(alpha = 0.5f),
                                0.5f to palette.bottom.copy(alpha = 0.6f),
                                1f to palette.bottom.copy(alpha = 0.85f),
                            )
                        ),
                )
            }
        }
    }
}

/**
 * Cover box aspect. Like Apple Music, the art is cropped taller than square (losing a
 * little at the sides) so it reaches down to the title before the blur takes over.
 * Kept gentle (nearer square) so a square cover is only lightly zoomed and stays sharp.
 */
private const val CoverAspect = 0.84f

@Composable
private fun SongMoreMenu(song: SongItem, connection: PlayerConnection, onCollapse: () -> Unit, big: Boolean = false) {
    val menus = com.enes.liquidtube.ui.components.LocalMenus.current ?: return
    val overlay = com.enes.liquidtube.ui.components.LocalOverlay.current
    var coords by remember { mutableStateOf<androidx.compose.ui.layout.LayoutCoordinates?>(null) }
    val sleepAt by connection.sleepAtMs.collectAsStateWithLifecycle()
    val speed by connection.speed.collectAsStateWithLifecycle()
    val eq by connection.settings.eqPreset.collectAsStateWithLifecycle()
    val soundCheck by connection.settings.soundCheck.collectAsStateWithLifecycle()
    val noSkip by connection.settings.noSkipSongs.collectAsStateWithLifecycle()
    // Tap opens the menu; hold opens it too and lets you steer it like a joystick.
    CircleButton(
        Icons.Rounded.MoreHoriz, tr("More", "Daha Fazla"),
        size = if (big) 54.dp else 40.dp,
        modifier = Modifier.onGloballyPositioned { coords = it }.menuButton(Offset(0f, 40f)) {
            val at = coords?.localToRoot(Offset(0f, 40f)) ?: Offset.Zero

            val sleepLabel = when {
                sleepAt == null -> tr("Sleep Timer", "Uyku Zamanlayıcısı")
                sleepAt == -1L -> tr("Sleep Timer: End of Song", "Uyku Zamanlayıcısı: Şarkı Sonu")
                else -> tr("Sleep Timer", "Uyku Zamanlayıcısı") + ": ${((sleepAt!! - System.currentTimeMillis()) / 60_000L + 1).coerceAtLeast(1)} " + tr("min", "dk")
            }
            val extra = listOf(
                MenuAction(sleepLabel, Icons.Rounded.Bedtime) {
                    overlay.showMenu(
                        com.enes.liquidtube.ui.components.MenuSpec(
                            title = tr("Sleep Timer", "Uyku Zamanlayıcısı"),
                            subtitle = tr("Pause playback after", "Şu süre sonra durdur"),
                            groups = listOf(
                                listOf(15, 30, 45, 60).map { m -> MenuAction(tr("%s minutes", "%1\$s dakika").format(m), Icons.Rounded.Timer) { connection.setSleepTimer(m) } } +
                                    MenuAction(tr("End of This Song", "Bu Şarkının Sonu"), Icons.Rounded.MusicNote) { connection.setSleepTimer(0) },
                            ) + if (sleepAt != null) listOf(listOf(MenuAction(tr("Turn Off", "Kapat"), Icons.Rounded.TimerOff, destructive = true) { connection.setSleepTimer(null) })) else emptyList(),
                        ),
                        at,
                    )
                },
MenuAction(
                    tr("Equalizer", "Ekolayzır") + ": " + (com.enes.liquidtube.playback.AudioFx.PRESETS.firstOrNull { it.id == eq }?.label ?: tr("Off", "Kapalı")),
                    Icons.Rounded.GraphicEq,
                ) {
                    overlay.showMenu(
                        com.enes.liquidtube.ui.components.MenuSpec(
                            title = tr("Equalizer", "Ekolayzır"),
                            subtitle = if (soundCheck) tr("Sound Check is on", "Ses Dengeleme açık") else null,
                            groups = listOf(
                                com.enes.liquidtube.playback.AudioFx.PRESETS.map { p ->
                                    MenuAction(if (p.id == eq) "${p.label}  ✓" else p.label, Icons.Rounded.GraphicEq) {
                                        connection.settings.setEqPreset(p.id)
                                    }
                                },
                                listOf(
                                    MenuAction(if (soundCheck) tr("Sound Check  ✓", "Ses Dengeleme  ✓") else tr("Sound Check", "Ses Dengeleme"), Icons.Rounded.Equalizer) {
                                        connection.settings.setSoundCheck(!soundCheck)
                                    },
                                ),
                            ),
                        ),
                        at,
                    )
                },
                MenuAction(if (speed == 1f) tr("Playback Speed", "Çalma Hızı") else tr("Playback Speed: %s×", "Çalma Hızı: %1\$s×").format(speed), Icons.Rounded.Speed) {
                    overlay.showMenu(
                        com.enes.liquidtube.ui.components.MenuSpec(
                            title = tr("Playback Speed", "Çalma Hızı"),
                            groups = listOf(
                                listOf(0.75f, 1f, 1.25f, 1.5f, 2f).map { v ->
                                    MenuAction(if (v == speed) "${v}×  ✓" else "${v}×", Icons.Rounded.Speed) { connection.setSpeed(v) }
                                },
                            ),
                        ),
                        at,
                    )
                },
                MenuAction(
                    if (song.id in noSkip) tr("Don’t Auto-Skip This Song  ✓", "Bu Şarkıda Atlama  ✓") else tr("Don’t Auto-Skip This Song", "Bu Şarkıda Atlama"),
                    Icons.Rounded.MusicNote,
                ) { connection.settings.toggleNoSkip(song.id) },
            )
            menus.song(song, extra = extra, onNavigate = onCollapse)
        },
        onClick = null,
    )
}

/**
 * "Play On": this phone's output, your web players and Cast speakers in one menu.
 * Lit up while the music (or the control) is somewhere else.
 */
@Composable
private fun OutputButton(accent: Color) {
    val context = LocalContext.current
    val castingTo by com.enes.liquidtube.playback.cast.Cast.castingTo.collectAsStateWithLifecycle()
    val controlled = com.enes.liquidtube.sync.controlledDevice()
    val elsewhere = castingTo ?: controlled?.name
    var sheet by remember { mutableStateOf(false) }
    androidx.compose.foundation.layout.Box {
    ToggleIcon(
        Icons.Rounded.Devices,
        elsewhere?.let { tr("Playing on %s", "%1\$s üzerinde çalıyor").format(it) } ?: tr("Play On", "Şurada Çal"),
        elsewhere != null, accent,
    ) { sheet = true }
    if (sheet) PlayOnSheet(currentId = com.enes.liquidtube.playback.LocalPlayerConnection.current?.current?.collectAsStateWithLifecycle()?.value?.id, onDismiss = { sheet = false }, openPhoneOutputs = { openOutputSwitcher(context) })
    }
}

/** Android's system output picker (speaker / Bluetooth / cast), our AirPlay. */
internal fun openOutputSwitcher(context: android.content.Context) {
    if (Build.VERSION.SDK_INT >= 34) {
        val shown = runCatching { MediaRouter2.getInstance(context).showSystemOutputSwitcher() }.getOrDefault(false)
        if (shown) return
    }
    runCatching {
        context.sendBroadcast(
            Intent("com.android.systemui.action.LAUNCH_MEDIA_OUTPUT_DIALOG")
                .setPackage("com.android.systemui")
                .putExtra("package_name", context.packageName)
        )
    }.onFailure {
        context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

// ------------------------------------------------------------------ pieces

/** Landscape backdrop: the cover blurred across the whole screen, toned for white text. */
@Composable
private fun LandscapeBackdrop(url: String?, palette: ArtworkPalette) {
    val bright = maxOf(palette.bottom.luminance(), palette.top.luminance()).coerceIn(0f, 1f)
    Box(Modifier.fillMaxSize().background(palette.bottom)) {
        com.enes.liquidtube.ui.components.BlurredImage(url, Modifier.fillMaxSize()) {
            scaleX = 1.25f
            scaleY = 1.25f
        }
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        0f to palette.bottom.copy(alpha = 0.3f),
                        1f to palette.bottom.copy(alpha = 0.62f),
                    )
                )
                .background(Color.Black.copy(alpha = 0.12f + 0.4f * bright)),
        )
    }
}

/**
 * Landscape left side: room for the cover (drawn by [LandscapeFlyingCover], which reports
 * here through [onSlot]) as big as the height allows, with the title under it.
 */
@Composable
private fun LandscapeCover(
    song: SongItem,
    isFavorite: Boolean,
    onArtist: (() -> Unit)?,
    onFavorite: () -> Unit,
    onSlot: (androidx.compose.ui.layout.LayoutCoordinates) -> Unit,
    more: @Composable () -> Unit,
) {
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val side = minOf(maxWidth, maxHeight - 72.dp).coerceAtLeast(120.dp)
        Column(Modifier.width(side)) {
            Box(Modifier.size(side).onPlaced(onSlot))
            Spacer(Modifier.height(14.dp))
            TitleRow(song, isFavorite, onArtist, onFavorite, trailing = more)
        }
    }
}

/** Landscape, lyrics/queue open: the song above the controls; the cover lands in the gap. */
@Composable
private fun LandscapeHeader(
    song: SongItem,
    isFavorite: Boolean,
    onFavorite: () -> Unit,
    onSlot: (androidx.compose.ui.layout.LayoutCoordinates) -> Unit,
    extra: @Composable () -> Unit,
    big: Boolean = false,
) {
    // Tablets get a far bigger cover and title here, so the song doesn't shrink to a
    // tiny strip when lyrics or the queue take the other side.
    val coverSize = if (big) 150.dp else 52.dp
    val titleStyle = if (big) AppTheme.type.title1 else AppTheme.type.headline
    val artistStyle = if (big) AppTheme.type.title3 else AppTheme.type.subhead
    Row(Modifier.fillMaxWidth().padding(bottom = if (big) 0.dp else 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(coverSize).onPlaced(onSlot))
        Spacer(Modifier.width(if (big) 20.dp else 14.dp))
        Column(Modifier.weight(1f)) {
            Text(song.title, style = titleStyle, color = Color.White, maxLines = 1, modifier = Modifier.basicMarquee(initialDelayMillis = 2500))
            Text(song.artists, style = artistStyle, color = Dim, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(12.dp))
        extra()
        CircleButton(if (isFavorite) Icons.Rounded.Star else Icons.Rounded.StarOutline, tr("Favorite", "Favori"), onClick = onFavorite)
    }
}

/** The landscape cover image itself, wherever it currently is. */
@Composable
private fun LandscapeFlyingCover(url: String?, modifier: Modifier, artModifier: Modifier, corner: Dp, shadow: Dp) {
    val context = LocalContext.current
    // A fixed request size: during the open animation the cover has no settled size yet,
    // and a size-dependent request could stall on the placeholder.
    val request = remember(url) { ImageRequest.Builder(context).data(url).size(720).build() }
    val shape = RoundedCornerShape(corner)
    Box(
        modifier.shadow(shadow, shape, ambientColor = Color.Black.copy(alpha = 0.5f), spotColor = Color.Black.copy(alpha = 0.6f)),
    ) {
        Box(artModifier.fillMaxSize().clip(shape).background(Color.White.copy(alpha = 0.08f))) {
            AsyncImage(
                model = request,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun BigArtwork(url: String?, isPlaying: Boolean, modifier: Modifier, artModifier: Modifier) {
    // Apple's signature: artwork shrinks back when paused, springs forward on play.
    val scale by animateFloatAsState(
        if (isPlaying) 1f else 0.78f,
        spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessLow),
        label = "artScale",
    )
    androidx.compose.foundation.layout.BoxWithConstraints(
        modifier.fillMaxWidth().padding(vertical = 20.dp),
        contentAlignment = Alignment.Center,
    ) {
        // Fit the square to whichever is smaller, so it never overflows a short screen.
        val full = minOf(maxWidth, maxHeight).coerceAtLeast(120.dp)
        // The paused-shrink is folded into the real size (not a draw-time scale): the shared
        // element that flies in from the mini player follows the layout bounds, so when paused
        // it lands already small instead of arriving full size and then snapping smaller.
        val side = full * scale
        Box(
            Modifier
                .size(side)
                .shadow(
                    elevation = 28.dp,
                    shape = RoundedCornerShape(12.dp),
                    ambientColor = Color.Black.copy(alpha = 0.5f),
                    spotColor = Color.Black.copy(alpha = 0.6f),
                ),
        ) {
            Artwork(url, artModifier.fillMaxSize(), corner = 12.dp, crossfadeMs = 380)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TitleRow(
    song: SongItem,
    isFavorite: Boolean,
    onArtist: (() -> Unit)?,
    onFavorite: () -> Unit,
    big: Boolean = false,
    trailing: @Composable () -> Unit,
) {
    val titleSize = if (big) 28.sp else 22.sp
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(
                song.title,
                style = AppTheme.type.title3.copy(fontWeight = FontWeight.Bold, fontSize = titleSize),
                color = Color.White,
                maxLines = 1,
                modifier = Modifier.basicMarquee(initialDelayMillis = 2500),
            )
            Text(
                song.artists,
                style = AppTheme.type.title3.copy(fontWeight = FontWeight.Normal, fontSize = titleSize),
                color = LocalTint.current,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = if (onArtist != null) Modifier.clickable(onClick = onArtist) else Modifier,
            )
        }
        Spacer(Modifier.width(12.dp))
        CircleButton(
            if (isFavorite) Icons.Rounded.Star else Icons.Rounded.StarOutline, tr("Favorite", "Favori"),
            size = if (big) 54.dp else 40.dp, onClick = onFavorite,
        )
        Spacer(Modifier.width(12.dp))
        trailing()
    }
}

@Composable
private fun CompactHeader(
    song: SongItem,
    isFavorite: Boolean,
    onFavorite: () -> Unit,
    artModifier: Modifier,
    big: Boolean = false,
    extra: @Composable () -> Unit = {},
) {
    // On a tablet the header cover, title and buttons are much larger, and the whole row
    // takes more vertical room so the lyrics/queue below it don't dominate the screen.
    val coverSize = if (big) 104.dp else 64.dp
    val titleStyle = if (big) AppTheme.type.title2 else AppTheme.type.headline
    val artistStyle = if (big) AppTheme.type.headline else AppTheme.type.subhead
    Row(
        Modifier.fillMaxWidth().padding(top = if (big) 34.dp else 20.dp, bottom = if (big) 22.dp else 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Artwork(com.enes.liquidtube.playback.rememberCover(song), artModifier.size(coverSize), corner = if (big) 12.dp else 8.dp)
        Spacer(Modifier.width(if (big) 20.dp else 14.dp))
        Column(Modifier.weight(1f)) {
            Text(song.title, style = titleStyle, color = Color.White, maxLines = 1, modifier = Modifier.basicMarquee(initialDelayMillis = 2500))
            Text(song.artists, style = artistStyle, color = Dim, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(12.dp))
        extra()
        CircleButton(
            if (isFavorite) Icons.Rounded.Star else Icons.Rounded.StarOutline, tr("Favorite", "Favori"),
            size = if (big) 52.dp else 40.dp, onClick = onFavorite,
        )
    }
}

@Composable
private fun CircleButton(icon: ImageVector, description: String, modifier: Modifier = Modifier, size: Dp = 40.dp, onClick: (() -> Unit)?) {
    Box(
        modifier
            .size(size)
            .then(if (onClick != null) Modifier.bounceClick(pressedScale = 0.85f, onClick = onClick) else Modifier)
            .glassChip(tint = Color.White.copy(alpha = 0.18f), rim = 0.6f),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, description, tint = Color.White, modifier = Modifier.size(size * 0.55f))
    }
}

@Composable
private fun Scrubber(positionMs: Long, durationMs: Long, onSeek: (Long) -> Unit, badge: String? = null) {
    // A live radio station has no position and no end: no times, a bar that keeps sweeping left to right.
    val liveConnection = com.enes.liquidtube.playback.LocalPlayerConnection.current
    val liveSong by (liveConnection?.current ?: remember { kotlinx.coroutines.flow.MutableStateFlow<com.enes.innertube.models.SongItem?>(null) }).collectAsStateWithLifecycle()
    if (liveSong?.id?.let(com.enes.liquidtube.data.RadioLive::isLive) == true) {
        Spacer(Modifier.height(14.dp))
        LiveBar()
        Spacer(Modifier.height(4.dp))
        Text(tr("LIVE", "CANLI"), style = AppTheme.type.footnote.copy(fontWeight = FontWeight.Bold, letterSpacing = 1.sp), color = Dim, modifier = Modifier.fillMaxWidth(), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        return
    }
    var preview by remember { mutableStateOf<Long?>(null) }
    val duration = durationMs.coerceAtLeast(1L)
    val shown = (preview ?: positionMs).coerceIn(0L, duration)

    // Breathing room under the artist's name, which the skip pill also lives in.
    Spacer(Modifier.height(14.dp))
    // The pill floats just above the bar's left end, under the artist's name. It takes no
    // height of its own, so nothing moves when it comes and goes.
    Box(Modifier.fillMaxWidth().height(0.dp).zIndex(1f)) {
        SkipPill(Modifier.wrapContentHeight(Alignment.Top, unbounded = true).offset(y = (-28).dp))
    }
    PillSlider(
        value = shown.toFloat() / duration,
        onValueChange = { preview = (it * duration).toLong() },
        onValueChangeFinished = {
            onSeek((it * duration).toLong())
            preview = null
        },
    )
    Spacer(Modifier.height(4.dp))
    val timeStyle = AppTheme.type.footnote.copy(fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum")
    Box(Modifier.fillMaxWidth()) {
        Text(formatMs(shown), style = timeStyle, color = Dim, modifier = Modifier.align(Alignment.CenterStart))
        // Like Apple's "Lossless" badge: shows when the stream is Premium quality.
        androidx.compose.animation.AnimatedVisibility(
            visible = badge != null,
            modifier = Modifier.align(Alignment.Center),
            enter = androidx.compose.animation.fadeIn(),
            exit = androidx.compose.animation.fadeOut(),
        ) {
            Row(
                Modifier
                    .glassChip(tint = Color.White.copy(alpha = 0.14f), rim = 0.3f)
                    .padding(horizontal = 8.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.GraphicEq, null, tint = Dim, modifier = Modifier.size(12.dp))
                Spacer(Modifier.width(4.dp))
                Text(badge.orEmpty(), style = AppTheme.type.caption2.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold), color = Dim)
            }
        }
        Text(
            if (durationMs > 0) "-" + formatMs(durationMs - shown) else "--:--",
            style = timeStyle, color = Dim, modifier = Modifier.align(Alignment.CenterEnd),
        )
    }
}

/** The bar of a live stream: the same pill track, with a lit stretch that keeps running from the left to the right. */
@Composable
private fun LiveBar() {
    val tint = LocalTint.current
    val sweep = androidx.compose.animation.core.rememberInfiniteTransition(label = "live")
    val x by sweep.animateFloat(
        0f, 1f,
        androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(1700, easing = androidx.compose.animation.core.LinearEasing)),
        label = "liveSweep",
    )
    Box(Modifier.fillMaxWidth().height(28.dp), contentAlignment = Alignment.Center) {
        Box(
            Modifier.fillMaxWidth().height(7.dp).clip(CircleShape).background(tint.copy(alpha = 0.28f)).drawBehind {
                val w = size.width * 0.3f
                drawRoundRect(tint, topLeft = androidx.compose.ui.geometry.Offset((size.width + w) * x - w, 0f), size = androidx.compose.ui.geometry.Size(w, size.height), cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height / 2))
            },
        )
    }
}

/** Apple-style thin slider: a pill track that thickens while you drag it. */
@Composable
private fun SkipPill(modifier: Modifier) {
    val kind by com.enes.liquidtube.playback.SkipOffer.kind.collectAsStateWithLifecycle()
    val label = when (kind) {
        com.enes.liquidtube.playback.SkipOffer.Kind.INTRO -> tr("Skip Intro", "Girişi Atla")
        com.enes.liquidtube.playback.SkipOffer.Kind.BREAK -> tr("Skip Break", "Arayı Atla")
        com.enes.liquidtube.playback.SkipOffer.Kind.SILENCE -> tr("Skip Silence", "Sessizliği Atla")
        com.enes.liquidtube.playback.SkipOffer.Kind.SPONSOR -> tr("Skip Sponsor", "Reklamı Atla")
        null -> return
    }
    // The same glass (and press bounce) as the favorite and menu buttons.
    Box(
        modifier
            .height(28.dp)
            .bounceClick(pressedScale = 0.9f, onClick = com.enes.liquidtube.playback.SkipOffer::skip)
            .glassChip(tint = Color.White.copy(alpha = 0.18f), rim = 0.6f)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = AppTheme.type.footnote.copy(fontWeight = FontWeight.SemiBold), color = Color.White)
    }
}

@Composable
private fun PillSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    var dragging by remember { mutableStateOf(false) }
    var dragValue by remember { mutableFloatStateOf(value) }
    val change by rememberUpdatedState(onValueChange)
    val finish by rememberUpdatedState(onValueChangeFinished)
    val shown = if (dragging) dragValue else value
    val trackHeight by animateDpAsState(if (dragging) 12.dp else 7.dp, label = "track")
    val tint = LocalTint.current

    Box(
        modifier
            .fillMaxWidth()
            .height(28.dp)
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { o ->
                        dragging = true
                        dragValue = (o.x / size.width).coerceIn(0f, 1f)
                        change(dragValue)
                    },
                    onDragEnd = {
                        dragging = false
                        finish(dragValue)
                    },
                    onDragCancel = { dragging = false },
                ) { pointer, amount ->
                    pointer.consume()
                    dragValue = (dragValue + amount / size.width).coerceIn(0f, 1f)
                    change(dragValue)
                }
            }
            .pointerInput(Unit) {
                detectTapGestures { o ->
                    val v = (o.x / size.width).coerceIn(0f, 1f)
                    change(v)
                    finish(v)
                }
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(trackHeight)
                .clip(CircleShape)
                .background(tint.copy(alpha = 0.24f)),
        ) {
            Box(
                Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(shown.coerceIn(0f, 1f))
                    .background(if (dragging) Color.White else tint.copy(alpha = 0.92f)),
            )
        }
    }
}

@Composable
private fun Transport(
    isPlaying: Boolean,
    onPrevious: () -> Unit,
    onToggle: () -> Unit,
    onNext: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Landscape uses a smaller set, in proportion with the row of icons under it.
        val compact = LocalCompactControls.current
        val side = if (compact) 42.dp else 54.dp
        val main = if (compact) 56.dp else 74.dp
        // In a podcast the side buttons move within the episode.
        val connection = com.enes.liquidtube.playback.LocalPlayerConnection.current
        val episode = connection?.current?.collectAsStateWithLifecycle()?.value?.episode == true
        val group by com.enes.liquidtube.sync.rememberServerSync().group.collectAsStateWithLifecycle()
        androidx.compose.runtime.key(episode) {
            if (episode) TransportButton(Icons.Rounded.Replay, tr("Back 15 seconds", "15 saniye geri"), side, { connection?.skipBy(-15_000) }, badge = "15")
            else TransportButton(Icons.Rounded.FastRewind, tr("Previous", "Önceki"), side, onPrevious)
        }
        TransportButton(
            if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
            if (isPlaying) tr("Pause", "Duraklat") else tr("Play", "Çal"),
            main,
            onToggle,
        )
        androidx.compose.runtime.key(episode) {
            if (episode) TransportButton(Icons.Rounded.Replay, tr("Forward 30 seconds", "30 saniye ileri"), side, { connection?.skipBy(30_000) }, badge = "30", mirrored = true)
            else if (group != null && group?.status != "left") {
                // Members can't skip: the spot becomes the quick way to add a song to the host's queue.
                TransportButton(Icons.AutoMirrored.Rounded.PlaylistAdd, tr("Add songs to the queue", "Sıraya şarkı ekle"), side, {
                    PendingNav.partyTab.value = 2
                    PendingNav.link.value = "party" to (group?.code ?: "")
                })
            } else TransportButton(Icons.Rounded.FastForward, tr("Next", "Sonraki"), side, onNext)
        }
    }
}

@Composable
private fun TransportButton(icon: ImageVector, description: String, size: Dp, onClick: () -> Unit, badge: String? = null, mirrored: Boolean = false) {
    var pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (pressed) 0.82f else 1f, label = "tp")
    val bg by animateColorAsState(if (pressed) Color.White.copy(alpha = 0.12f) else Color.Transparent, label = "tpbg")
    Box(
        Modifier
            .size(size + if (LocalCompactControls.current) 18.dp else 26.dp)
            .clip(CircleShape)
            .background(bg)
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = {
                        pressed = true
                        tryAwaitRelease()
                        pressed = false
                    },
                    onTap = { onClick() },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon, description, tint = Color.White,
            modifier = Modifier.size(size).graphicsLayer { scaleX = if (mirrored) -scale else scale; scaleY = scale },
        )
        // The seconds, inside the circle of the arrow.
        if (badge != null) {
            androidx.compose.material3.Text(
                badge, color = Color.White, fontSize = (size.value * 0.22f).sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(top = size * 0.07f).graphicsLayer { scaleX = scale; scaleY = scale },
            )
        }
    }
}

@Composable
private fun VolumeRow() {
    val context = LocalContext.current
    val audio = remember { context.getSystemService(AudioManager::class.java) }
    val max = remember { audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) }
    val castingTo by com.enes.liquidtube.playback.cast.Cast.castingTo.collectAsStateWithLifecycle()
    var volume by remember { mutableFloatStateOf(audio.getStreamVolume(AudioManager.STREAM_MUSIC) / max.toFloat()) }

    // Keep in sync with hardware volume keys (or the speaker's volume while casting).
    LaunchedEffect(castingTo) {
        while (true) {
            volume = if (castingTo != null) com.enes.liquidtube.playback.cast.Cast.volume() ?: volume
                else audio.getStreamVolume(AudioManager.STREAM_MUSIC) / max.toFloat()
            delay(500)
        }
    }

    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.AutoMirrored.Rounded.VolumeDown, null, tint = Dim, modifier = Modifier.size(24.dp))
        Spacer(Modifier.width(8.dp))
        PillSlider(
            value = volume,
            onValueChange = {
                volume = it
                if (castingTo != null) com.enes.liquidtube.playback.cast.Cast.setVolume(it)
                else audio.setStreamVolume(AudioManager.STREAM_MUSIC, (it * max).roundToInt(), 0)
            },
            onValueChangeFinished = {},
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(8.dp))
        Icon(Icons.AutoMirrored.Rounded.VolumeUp, null, tint = Dim, modifier = Modifier.size(24.dp))
    }
}

@Composable
private fun ToggleIcon(
    icon: ImageVector,
    description: String,
    active: Boolean,
    accent: Color,
    dimmed: Boolean = false,
    onClick: () -> Unit,
) {
    val bg by animateColorAsState(if (active) Color.White.copy(alpha = 0.9f) else Color.Transparent, label = "tbg")
    val tint by animateColorAsState(
        when {
            active -> accent
            dimmed -> LocalTint.current.copy(alpha = 0.3f)
            else -> LocalTint.current.copy(alpha = 0.9f)
        },
        label = "ttint",
    )
    val compact = LocalCompactControls.current
    Box(
        Modifier
            .size(if (compact) 44.dp else 50.dp)
            .bounceClick(pressedScale = 0.85f, onClick = onClick)
            .then(if (active) Modifier.glassChip(tint = bg, rim = 0.5f) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, description, tint = tint, modifier = Modifier.size(if (compact) 24.dp else 27.dp))
    }
}

// ------------------------------------------------------------------- queue

/** Now Playing's own queue, for the party host's screen: the same rows, drag to reorder, swipe away. */
@Composable
internal fun PartyQueuePanel(connection: PlayerConnection, accent: Color, header: (@Composable () -> Unit)? = null, defaultBy: String? = null) {
    val upNext by connection.upNext.collectAsStateWithLifecycle()
    val shuffle by connection.shuffle.collectAsStateWithLifecycle()
    val repeatMode by connection.repeatMode.collectAsStateWithLifecycle()
    CompositionLocalProvider(LocalTint provides Color.White) {
        QueuePanel(upNext = upNext, connection = connection, shuffle = shuffle, repeatMode = repeatMode, accent = accent, header = header, defaultBy = defaultBy)
    }
}

@Composable
private fun QueuePanel(
    upNext: List<QueueEntry>,
    connection: PlayerConnection,
    shuffle: Boolean,
    repeatMode: Int,
    accent: Color,
    /** A page's own top (a party's cover and Play row): the queue then scrolls under it as one page. */
    header: (@Composable () -> Unit)? = null,
    /** Who to say added a song nobody was named for (the host's own picks in a party). */
    defaultBy: String? = null,
) {
    val autoplay by connection.settings.autoplay.collectAsStateWithLifecycle()
    val history by connection.history.collectAsStateWithLifecycle()
    var showHistory by rememberSaveable { mutableStateOf(false) }
    // The last song swiped away, offered back for a few seconds.
    var undo by remember { mutableStateOf<QueueEntry?>(null) }
    LaunchedEffect(undo) {
        if (undo != null) {
            delay(5_000)
            undo = null
        }
    }
    val haptic = LocalHapticFeedback.current
    // Tablets get taller queue rows with bigger art and text.
    val tablet = com.enes.liquidtube.ui.components.isTablet()
    val rowHeight = if (tablet) 78.dp else QueueRowHeight
    val rowPx = with(LocalDensity.current) { rowHeight.toPx() }

    // Drag-to-reorder state (positions within the up-next list).
    var dragFrom by remember { mutableIntStateOf(-1) }
    var dragOffset by remember { mutableFloatStateOf(0f) }
    // After a drop the row stays where it was let go until the queue itself has changed, so the
    // rows never snap back to the old order for a moment and then jump to the new one.
    var dropping by remember { mutableStateOf(false) }
    var dropTo by remember { mutableIntStateOf(-1) }
    var dropBefore by remember { mutableStateOf<List<QueueEntry>?>(null) }
    val latestUpNext by rememberUpdatedState(upNext)
    val listState = rememberLazyListState()
    // Where the dragged row started (in the list's viewport) and how far the list has
    // scrolled under it since, so dragging near an edge can scroll the list.
    var dragStartTop by remember { mutableFloatStateOf(0f) }
    var scrolledSince by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(dragFrom >= 0) {
        if (dragFrom < 0) return@LaunchedEffect
        // Edge auto-scroll. It eases in the longer you hold near an edge and is paced by real
        // frame time, so it is calm at first and never outruns the rows (and their artwork)
        // that have to appear under it.
        var lastFrame = 0L
        var heldMs = 0f
        while (true) {
            val frame = androidx.compose.runtime.withFrameNanos { it }
            val dt = if (lastFrame == 0L) 16f else ((frame - lastFrame) / 1_000_000f).coerceIn(1f, 50f)
            lastFrame = frame
            val viewport = listState.layoutInfo.viewportSize.height.toFloat()
            if (viewport <= 0f || dropping) continue
            val top = dragStartTop - scrolledSince + dragOffset
            val edge = rowPx * 1.2f
            val depth = when {
                top < edge -> -((edge - top) / edge).coerceIn(0f, 1f)
                top + rowPx > viewport - edge -> ((top + rowPx - (viewport - edge)) / edge).coerceIn(0f, 1f)
                else -> 0f
            }
            if (depth == 0f) { heldMs = 0f; continue }
            heldMs += dt
            val ramp = (0.35f + heldMs / 900f).coerceAtMost(1f)
            // At most ~5 rows a second, reached after about a second at the edge.
            val perMs = rowPx * 5f / 1000f
            val step = depth * ramp * perMs * dt
            val moved = listState.scrollBy(step)
            // Keep the row under the finger while the list moves beneath it.
            scrolledSince += moved
            dragOffset += moved
        }
    }
    // Settle after the finger lifts: glide into the slot, wait for the queue to reflect the move.
    LaunchedEffect(dropping) {
        if (!dropping) return@LaunchedEffect
        androidx.compose.animation.core.animate(dragOffset, (dropTo - dragFrom) * rowPx, animationSpec = tween(120)) { v, _ -> dragOffset = v }
        val before = dropBefore
        if (before != null) {
            kotlinx.coroutines.withTimeoutOrNull(800) { snapshotFlow { latestUpNext }.first { it != before } }
        }
        dragFrom = -1; dragOffset = 0f; dropping = false; dropTo = -1; dropBefore = null
    }
    // The queue changed under a drop: from this very frame nothing is "being dragged" any more.
    val activeFrom = if (dragFrom >= 0 && dropBefore != null && upNext != dropBefore) -1 else dragFrom
    // Only changes when the row crosses into another slot, so the rows don't all redraw on every
    // pixel of the drag (they read this, not the raw offset).
    val dragTarget by remember {
        derivedStateOf {
            if (dragFrom < 0) -1
            else (dragFrom + (dragOffset / rowPx).roundToInt()).coerceIn(0, (latestUpNext.size - 1).coerceAtLeast(0))
        }
    }

    val togglesRow: @Composable () -> Unit = {
        // iOS 26: three glass capsules.
        Row(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            QueueToggle(Icons.Rounded.Shuffle, tr("Shuffle", "Karıştır"), shuffle, accent, Modifier.weight(1f)) { connection.toggleShuffle() }
            QueueToggle(
                if (repeatMode == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                tr("Repeat", "Tekrarla"), repeatMode != Player.REPEAT_MODE_OFF, accent, Modifier.weight(1f),
            ) { connection.cycleRepeat() }
            QueueToggle(Icons.Rounded.AllInclusive, tr("Autoplay", "Otomatik Oynat"), autoplay, accent, Modifier.weight(1f)) { connection.toggleAutoplay() }
        }
    }
    val titleRow: @Composable () -> Unit = {
        Row(verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                Text(tr("Playing Next", "Sıradaki"), style = AppTheme.type.headline, color = Color.White)
                Text(
                    when {
                        upNext.isEmpty() && autoplay -> tr("Autoplay will keep the music going", "Otomatik Oynatma müziği sürdürecek")
                        upNext.isEmpty() -> tr("Nothing queued", "Sırada bir şey yok")
                        else -> tr("%s songs", "%1\$s şarkı").format(upNext.size)
                    },
                    style = AppTheme.type.footnote, color = Dim,
                )
            }
            if (upNext.isNotEmpty()) {
                Text(
                    tr("Clear", "Temizle"),
                    style = AppTheme.type.subhead.copy(fontWeight = FontWeight.SemiBold),
                    color = LocalTint.current,
                    modifier = Modifier.clip(CircleShape).clickable {
                        com.enes.liquidtube.ui.components.Confirm.ask(tr("Clear the queue?", "Sıra temizlensin mi?"), tr("Every song after this one is taken out of Playing Next.", "Bundan sonraki tüm şarkılar Sıradakiler'den çıkarılır."), tr("Clear", "Temizle")) { connection.clearUpNext() }
                    }.padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }
        }
        Spacer(Modifier.height(8.dp))
    }
    Column(Modifier.fillMaxSize()) {
        if (header == null) { togglesRow(); titleRow() }
        Box(Modifier.weight(1f)) {
            LazyColumn(Modifier.fillMaxSize().then(if (header == null) Modifier.fadingEdges() else Modifier), state = listState, contentPadding = PaddingValues(bottom = 24.dp)) {
                if (header != null) {
                    item(key = "party-header") { header() }
                    item(key = "party-toggles") { togglesRow() }
                    item(key = "party-title") { titleRow() }
                }
                itemsIndexed(upNext, key = { _, e -> "${e.index}-${e.song.id}" }) { pos, entry ->
                    val isDragged = pos == activeFrom
                    // The dragged row stays alive even when its original spot scrolls out of view.
                    val pinnable = androidx.compose.ui.layout.LocalPinnableContainer.current
                    DisposableEffect(isDragged) {
                        val handle = if (isDragged) pinnable?.pin() else null
                        onDispose { handle?.release() }
                    }
                    val shift = when {
                        activeFrom < 0 || isDragged -> 0f
                        pos in (activeFrom + 1)..dragTarget -> -rowPx
                        pos in dragTarget until activeFrom -> rowPx
                        else -> 0f
                    }
                    val animatedShift by animateFloatAsState(shift, spring(dampingRatio = 0.85f, stiffness = 600f), label = "shift")
                    SwipeToRemove(
                        enabled = dragFrom < 0 && !dropping,
                        onRemove = {
                            connection.removeQueueItem(entry.index)
                            undo = entry
                        },
                        // Moved from out here: the wrapper clips what is inside it, so a row
                        // shifted a whole row height from within would slide out of its own
                        // clip box and vanish (the rows "disappearing" while dragging).
                        modifier = Modifier
                            .zIndex(if (isDragged) 1f else 0f)
                            .graphicsLayer { translationY = if (isDragged) dragOffset else animatedShift },
                    ) {
                        QueueRow(
                            song = entry.song,
                            modifier = Modifier.graphicsLayer {
                                // While dragged, the floating copy above the list is what you see.
                                alpha = if (isDragged) 0f else 1f
                            },
                            onClick = { connection.playAt(entry.index) },
                            rowHeight = rowHeight,
                            big = tablet,
                            defaultBy = if (entry.auto) null else defaultBy,
                            handle = Modifier.pointerInput(entry.index, upNext.size) {
                                detectDragGestures(
                                    onDragStart = {
                                        if (dropping) return@detectDragGestures
                                        val rowKey = "${entry.index}-${entry.song.id}"
                                        dragStartTop = listState.layoutInfo.visibleItemsInfo
                                            .firstOrNull { it.key == rowKey }?.offset?.toFloat() ?: 0f
                                        scrolledSince = 0f
                                        dragFrom = pos
                                        dragOffset = 0f
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    },
                                    onDragEnd = {
                                        // Worked out now, from the live drag state: values captured when
                                        // this gesture handler was created would be stale.
                                        val list = latestUpNext
                                        val to = if (dragFrom < 0) -1
                                            else (dragFrom + (dragOffset / rowPx).roundToInt()).coerceIn(0, (list.size - 1).coerceAtLeast(0))
                                        if (dragFrom < 0) return@detectDragGestures
                                        if (to >= 0 && to != dragFrom && to < list.size) {
                                            dropBefore = list
                                            dropTo = to
                                            connection.moveQueueItem(entry.index, list[to].index)
                                        } else {
                                            dropBefore = null
                                            dropTo = dragFrom
                                        }
                                        dropping = true
                                    },
                                    onDragCancel = { dropBefore = null; dropTo = dragFrom; dropping = true },
                                ) { change, amount ->
                                    change.consume()
                                    if (dropping) return@detectDragGestures
                                    dragOffset += amount.y
                                }
                            },
                        )
                    }
                }
                // History: what already played in this queue, tap to go back to it. Its own section after Playing Next's songs
                // (it used to sit between the "Playing Next" title and its list).
                if (history.isNotEmpty()) {
                    item(key = "history-toggle") {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .animateItem()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { showHistory = !showHistory }
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Rounded.History, null, tint = Dim, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(tr("History", "Geçmiş"), style = AppTheme.type.subhead.copy(fontWeight = FontWeight.SemiBold), color = Color.White)
                            Spacer(Modifier.width(6.dp))
                            Text("${history.size}", style = AppTheme.type.subhead, color = Dim, modifier = Modifier.weight(1f))
                            Text(if (showHistory) tr("Hide", "Gizle") else tr("Show", "Göster"), style = AppTheme.type.subhead.copy(fontWeight = FontWeight.SemiBold), color = LocalTint.current)
                        }
                    }
                    if (showHistory) {
                        items(history, key = { "h-${it.index}-${it.song.id}" }) { entry ->
                            QueueRow(
                                song = entry.song,
                                modifier = Modifier.animateItem().graphicsLayer { alpha = 0.6f },
                                onClick = { connection.playAt(entry.index) },
                                handle = Modifier,
                                showHandle = false,
                                rowHeight = rowHeight,
                                big = tablet,
                            )
                        }
                        item(key = "history-end") {
                            Box(Modifier.animateItem().fillMaxWidth().padding(vertical = 6.dp).height(0.5.dp).background(Color.White.copy(alpha = 0.18f)))
                        }
                    }
                }
            }
            // The dragged row, floating under your finger above the list (the list may scroll
            // its original spot out of view while you drag toward an edge).
            upNext.getOrNull(activeFrom)?.let { dragged ->
                QueueRow(
                    song = dragged.song,
                    defaultBy = if (dragged.auto) null else defaultBy,
                    modifier = Modifier
                        .graphicsLayer {
                            translationY = dragStartTop - scrolledSince + dragOffset
                            scaleX = 1.03f
                            scaleY = 1.03f
                            shadowElevation = 18f
                            shape = RoundedCornerShape(14.dp)
                            clip = true
                        }
                        // A frosted backing so it reads as lifted above the rows it passes over.
                        .background(Color.White.copy(alpha = 0.14f))
                        .padding(horizontal = 6.dp),
                    onClick = {},
                    handle = Modifier,
                    rowHeight = rowHeight,
                    big = tablet,
                )
            }
            // "Removed · Undo", floating at the bottom for a few seconds.
            androidx.compose.animation.AnimatedVisibility(
                visible = undo != null,
                enter = fadeIn() + androidx.compose.animation.slideInVertically { it / 2 },
                exit = fadeOut() + androidx.compose.animation.slideOutVertically { it / 2 },
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp),
            ) {
                var last by remember { mutableStateOf<QueueEntry?>(null) }
                undo?.let { last = it }
                val gone = last ?: return@AnimatedVisibility
                // The whole pill is the Undo button (and it never lets a tap through to the
                // song row underneath).
                Row(
                    Modifier
                        .clip(CircleShape)
                        .clickable {
                            connection.insertQueueItem(gone.index, gone.song)
                            undo = null
                        }
                        .glassChip(tint = Color.Black.copy(alpha = 0.45f), rim = 0.4f)
                        .padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        tr("Removed \u201C%s\u201D", "“%1\$s” kaldırıldı").format(gone.song.title),
                        style = AppTheme.type.subhead, color = Color.White,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.widthIn(max = 200.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        tr("Undo", "Geri Al"),
                        style = AppTheme.type.subhead.copy(fontWeight = FontWeight.Bold),
                        color = LocalTint.current,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                }
            }
        }
    }
}

private val QueueRowHeight = 62.dp

@Composable
private fun QueueToggle(icon: ImageVector, label: String, active: Boolean, accent: Color, modifier: Modifier, onClick: () -> Unit) {
    val bg by animateColorAsState(if (active) Color.White.copy(alpha = 0.92f) else Color.White.copy(alpha = 0.12f), label = "qbg")
    val tint by animateColorAsState(if (active) accent.darkenTo(0.2f) else Color.White, label = "qtint")
    Box(
        modifier
            .height(44.dp)
            .bounceClick(pressedScale = 0.92f, onClick = onClick)
            .glassChip(tint = bg, rim = if (active) 0.3f else 0.45f),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, label, tint = tint, modifier = Modifier.size(22.dp))
    }
}

/**
 * iOS-style swipe to remove: the row slides left and a red Remove button grows in
 * the space it leaves. A partial swipe parks the button (tap it); a long swipe removes.
 */
@Composable
private fun SwipeToRemove(enabled: Boolean, onRemove: () -> Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val scope = rememberCoroutineScope()
    val offset = remember { Animatable(0f) }
    val collapse = remember { Animatable(1f) }   // 1 = full height, 0 = closed away
    val density = LocalDensity.current
    val revealPx = with(density) { 92.dp.toPx() }
    var widthPx by remember { mutableFloatStateOf(1f) }
    val remove by rememberUpdatedState(onRemove)

    fun commitRemove() {
        scope.launch {
            // Slide the row out, then collapse its height so the list closes the gap
            // smoothly instead of the row just vanishing.
            offset.animateTo(-widthPx, tween(150))
            collapse.animateTo(0f, tween(210))
            remove()
            offset.snapTo(0f)
            collapse.snapTo(1f)
        }
    }

    Box(
        modifier
            .fillMaxWidth()
            .clipToBounds()
            .layout { measurable, constraints ->
                val placeable = measurable.measure(constraints)
                val h = (placeable.height * collapse.value).roundToInt().coerceAtLeast(0)
                layout(placeable.width, h) { placeable.place(0, 0) }
            }
            .onSizeChanged { widthPx = it.width.toFloat().coerceAtLeast(1f) }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectHorizontalDragGestures(
                    onDragEnd = {
                        val dx = -offset.value
                        when {
                            dx > widthPx * 0.5f -> commitRemove()
                            dx > revealPx * 0.5f -> scope.launch { offset.animateTo(-revealPx, spring(dampingRatio = 0.8f)) }
                            else -> scope.launch { offset.animateTo(0f, spring(dampingRatio = 0.8f)) }
                        }
                    },
                    onDragCancel = { scope.launch { offset.animateTo(0f) } },
                ) { change, dragAmount ->
                    change.consume()
                    scope.launch { offset.snapTo((offset.value + dragAmount).coerceIn(-widthPx, 0f)) }
                }
            },
    ) {
        val revealed = -offset.value
        if (revealed > 0.5f) {
            // matchParentSize pins this layer to the row's real height (the list measures
            // rows with unbounded height, so a bare fillMaxHeight would collapse to a sliver).
            Box(Modifier.matchParentSize()) {
                Box(
                    Modifier
                        .align(Alignment.CenterEnd)
                        .fillMaxHeight()
                        .width(with(density) { revealed.toDp() })
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFFFF453A))
                        .clickable { commitRemove() },
                    contentAlignment = Alignment.Center,
                ) {
                    if (revealed > revealPx * 0.6f) {
                        Text(tr("Remove", "Kaldır"), style = AppTheme.type.subhead.copy(fontWeight = FontWeight.SemiBold), color = Color.White, maxLines = 1)
                    }
                }
            }
        }
        Box(Modifier.offset { IntOffset(offset.value.roundToInt(), 0) }) { content() }
    }
}

@Composable
private fun QueueRow(
    song: SongItem,
    modifier: Modifier,
    onClick: () -> Unit,
    handle: Modifier,
    showHandle: Boolean = true,
    rowHeight: Dp = QueueRowHeight,
    big: Boolean = false,
    defaultBy: String? = null,
) {
    val menus = com.enes.liquidtube.ui.components.LocalMenus.current
    // The song (tap to play, hold for its menu) and the grabber (drag to reorder) are
    // separate touch areas, so reordering never opens the menu.
    Row(
        modifier
            .fillMaxWidth()
            .height(rowHeight),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier
                .weight(1f)
                .fillMaxHeight()
                .pressMenu(onClick = onClick, menu = { menus?.song(song) }, highlight = true),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Artwork(com.enes.liquidtube.playback.rememberCover(song), Modifier.size(if (big) 58.dp else 46.dp), corner = if (big) 9.dp else 7.dp)
            Spacer(Modifier.width(if (big) 16.dp else 12.dp))
            Column(Modifier.weight(1f)) {
                Text(song.title, style = (if (big) AppTheme.type.body else AppTheme.type.subhead).copy(fontWeight = FontWeight.Medium), color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val by = (song.addedBy ?: defaultBy)?.let { tr("Added by", "Ekleyen") + " " + it.ifBlank { tr("Guest", "Misafir") } }
                Text(listOfNotNull(by, song.artists).joinToString(" · "), style = if (big) AppTheme.type.subhead else AppTheme.type.footnote, color = Dim, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (showHandle) Box(handle.size(width = if (big) 60.dp else 52.dp, height = rowHeight), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.DragHandle, tr("Reorder", "Sırala"), tint = Dim, modifier = Modifier.size(if (big) 28.dp else 24.dp))
        }
    }
}

// ------------------------------------------------------------------ lyrics

private val TranslationStyle = TextStyle(
    fontFamily = InterDisplay,
    fontWeight = FontWeight.SemiBold,
    fontSize = 17.sp,
    lineHeight = 22.sp,
    letterSpacing = (-0.2).sp,
)

private val LyricStyle = TextStyle(
    fontFamily = InterDisplay,
    fontWeight = FontWeight.Bold,
    fontSize = 30.sp,
    lineHeight = 37.sp,
    letterSpacing = (-0.6).sp,
)

@Composable
private fun LyricsPanel(
    lyrics: Lyrics?,
    loading: Boolean,
    positionMs: Long,
    onSeek: (Long) -> Unit,
    full: Boolean,
    onToggleFull: () -> Unit,
    onShare: (List<String>, Long?) -> Unit,
    translations: List<String>? = null,
) {
    LaunchedEffect(Unit) { com.enes.liquidtube.data.Usage.feature("lyrics") }
    val synced = lyrics?.synced
    val plainSize = if (com.enes.liquidtube.ui.components.isTablet()) 30.sp else 24.sp
    val plainStyle = LyricStyle.copy(fontSize = plainSize, lineHeight = plainSize * 1.33f)
    Box(Modifier.fillMaxSize()) {
    when {
        loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = Dim, strokeWidth = 2.dp, modifier = Modifier.size(28.dp))
        }
        lyrics == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(tr("Lyrics aren’t available for this song.", "Bu şarkının sözleri yok."), style = AppTheme.type.body, color = Dim)
        }
        synced != null -> SyncedLyrics(synced, positionMs, onSeek, lyrics.source, onShare, translations)
        else -> LazyColumn(Modifier.fillMaxSize().fadingEdges()) {
            item {
                val plainLines = lyrics.plain.orEmpty().lines()
                if (translations != null && translations.size == plainLines.size) {
                    // Each line with its translation under it.
                    Column(Modifier.padding(vertical = 16.dp)) {
                        plainLines.forEachIndexed { i, l ->
                            Text(l, style = plainStyle, color = Color.White.copy(alpha = 0.9f))
                            if (translations[i].isNotBlank()) {
                                Text(translations[i], style = TranslationStyle, color = Color.White.copy(alpha = 0.55f), modifier = Modifier.padding(bottom = 10.dp))
                            }
                        }
                    }
                } else {
                    Text(
                        lyrics.plain.orEmpty(),
                        style = plainStyle,
                        color = Color.White.copy(alpha = 0.9f),
                        modifier = Modifier.padding(vertical = 16.dp),
                    )
                }
            }
            item { LyricsSource(lyrics.source) }
        }
    }
    }
}

@Composable
private fun SyncedLyrics(lines: List<LyricLine>, positionMs: Long, onSeek: (Long) -> Unit, source: String, onShare: (List<String>, Long?) -> Unit, translations: List<String>? = null) {
    // Tablets get larger lyrics with more air between lines, so they don't read as a cramped block.
    val tablet = com.enes.liquidtube.ui.components.isTablet()
    val lyricStyle = if (tablet) LyricStyle.copy(fontSize = 38.sp, lineHeight = 47.sp) else LyricStyle
    val active = lines.indexOfLast { it.timeMs <= positionMs + 300 }
    // Positions arrive every 250ms; advance smoothly between them for word-by-word fill.
    var smoothPos by remember { mutableLongStateOf(positionMs) }
    val anchor = remember(positionMs) { positionMs to android.os.SystemClock.uptimeMillis() }
    LaunchedEffect(anchor) {
        // Up to the next position report (at most 400 ms ahead); paused, it stops there instead of asking for frames forever.
        while (true) {
            androidx.compose.runtime.withFrameMillis { }
            val elapsed = (android.os.SystemClock.uptimeMillis() - anchor.second).coerceAtMost(400)
            smoothPos = anchor.first + elapsed
            if (elapsed >= 400) break
        }
    }
    val listState = rememberLazyListState()
    val dragged by listState.interactionSource.collectIsDraggedAsState()
    var lastUserScroll by remember { mutableLongStateOf(0L) }
    LaunchedEffect(dragged) { if (dragged) lastUserScroll = System.currentTimeMillis() }

    LaunchedEffect(active) {
        if (active >= 0 && System.currentTimeMillis() - lastUserScroll > 3000) {
            val viewport = listState.layoutInfo.viewportSize.height
            listState.animateScrollToItem(active, scrollOffset = -(viewport * 0.22f).toInt())
        }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize().fadingEdges(),
        contentPadding = PaddingValues(top = 24.dp, bottom = 280.dp),
    ) {
        itemsIndexed(lines, key = { i, l -> "$i-${l.timeMs}" }) { i, line ->
            val isActive = i == active
            val alpha by animateFloatAsState(
                when {
                    isActive -> 1f
                    i < active -> 0.3f
                    else -> 0.42f
                },
                tween(350), label = "la",
            )
            val scale by animateFloatAsState(
                if (isActive) 1f else 0.95f,
                spring(stiffness = Spring.StiffnessLow), label = "ls",
            )
            val end = lines.getOrNull(i + 1)?.timeMs ?: (line.timeMs + 5000)
            val translated = translations?.getOrNull(i)?.takeIf { it.isNotBlank() && it != line.text.trim() }
            Column(
                Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        transformOrigin = TransformOrigin(0f, 0.5f)
                    }
                    .pointerInput(i) {
                        detectTapGestures(
                            onTap = { onSeek(line.timeMs) },
                            // Hold a line to share it (with the next one) as a lyrics card.
                            onLongPress = {
                                onShare(lines.drop(i).take(2).map { it.text }.filter { it.isNotBlank() }, line.timeMs)
                            },
                        )
                    }
                    .padding(vertical = if (tablet) 15.dp else 10.dp),
            ) {
            if (isActive && line.text.isNotBlank()) {
                // The sung line: laid out once; the word-by-word fill is drawn each frame (no recomposition, no re-layout).
                KaraokeText(line.text, line.timeMs, end, { smoothPos }, lyricStyle)
            } else Text(
                line.text.ifBlank { "• • •" },
                style = lyricStyle,
                color = Color.White.copy(alpha = alpha),
                modifier = Modifier.fillMaxWidth(),
            )
            // The translation, smaller and softer, right under the line.
            if (translated != null) {
                Text(
                    translated,
                    style = TranslationStyle,
                    color = Color.White.copy(alpha = alpha * 0.62f),
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                )
            }
            }
        }
        item { LyricsSource(source) }
    }
}

/**
 * The current line with its word-by-word fill, the same look as [karaoke]: every word dim (0.42), and over it each word
 * drawn again in white at its fill (0..1), which gives 0.42 + 0.58 × fill exactly. The text is laid out once; only the
 * draw phase reads [pos], so a frame costs a few clipped text draws instead of a new paragraph.
 */
@Composable
private fun KaraokeText(text: String, start: Long, end: Long, pos: () -> Long, style: androidx.compose.ui.text.TextStyle) {
    var layout by remember { mutableStateOf<androidx.compose.ui.text.TextLayoutResult?>(null) }
    val words = remember(text) { Regex("""\S+\s*""").findAll(text).map { it.range.first to it.range.last + 1 }.toList() }
    val fills = remember(text, start, end) { KaraokeFill(text, start, end) }
    Text(
        text,
        style = style,
        color = Color.White.copy(alpha = 0.42f),
        onTextLayout = { layout = it },
        modifier = Modifier.fillMaxWidth().drawWithContent {
            drawContent()
            val l = layout ?: return@drawWithContent
            val f = fills.at(pos())
            for ((i, w) in words.withIndex()) {
                val a = f.getOrElse(i) { 0f }
                if (a <= 0f) continue
                val trimmedEnd = (w.first + text.substring(w.first, w.second).trimEnd().length).coerceAtLeast(w.first + 1)
                clipPath(l.getPathForRange(w.first, trimmedEnd)) {
                    drawText(l, color = Color.White, alpha = a)
                }
            }
        },
    )
}

/** Each word's fill (0..1) at a position, the same timing as [karaoke]. */
internal class KaraokeFill(text: String, private val start: Long, end: Long) {
    private val lengths = Regex("""\S+\s*""").findAll(text).map { it.value.trim().length.coerceAtLeast(1) }.toList()
    private val total = lengths.sum().coerceAtLeast(1)
    private val singMs = ((end - start) * 0.85f).coerceIn(600f, 9000f)

    fun at(pos: Long): FloatArray {
        val t = ((pos - start) / singMs).coerceIn(0f, 1f) * total
        var acc = 0f
        return FloatArray(lengths.size) { i -> val len = lengths[i]; ((t - acc) / len).coerceIn(0f, 1f).also { acc += len } }
    }
}

/**
 * Word-by-word fill for the current line (Apple's "karaoke" lyrics). Word timings aren't
 * in the lyrics data, so each word gets a share of the line's time by its length; sung
 * words light up fully, the current word brightens as it's sung, the rest stay dim.
 */
internal fun karaoke(text: String, start: Long, end: Long, pos: Long): androidx.compose.ui.text.AnnotatedString {
    val words = Regex("""\S+\s*""").findAll(text).map { it.value }.toList()
    val total = words.sumOf { it.trim().length.coerceAtLeast(1) }.coerceAtLeast(1)
    // Lines often end with a pause; sing the words over ~85% of the gap.
    val singMs = ((end - start) * 0.85f).coerceIn(600f, 9000f)
    val t = ((pos - start) / singMs).coerceIn(0f, 1f) * total
    return androidx.compose.ui.text.buildAnnotatedString {
        var acc = 0f
        for (w in words) {
            val len = w.trim().length.coerceAtLeast(1)
            val f = ((t - acc) / len).coerceIn(0f, 1f)
            acc += len
            val alpha = 0.42f + 0.58f * f
            pushStyle(androidx.compose.ui.text.SpanStyle(color = Color.White.copy(alpha = alpha)))
            append(w)
            pop()
        }
    }
}

@Composable
private fun LyricsSource(source: String) {
    Text(
        tr("Lyrics from %s", "Sözler: %1\$s").format(source),
        style = AppTheme.type.footnote,
        color = Dim,
        modifier = Modifier.padding(top = 24.dp),
    )
}

/** Fades list content out at the top and bottom edges, like Apple's lyrics view. */
private fun Modifier.fadingEdges(): Modifier = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        drawRect(
            brush = Brush.verticalGradient(
                0f to Color.Transparent,
                0.06f to Color.Black,
                0.82f to Color.Black,
                1f to Color.Transparent,
            ),
            blendMode = BlendMode.DstIn,
        )
    }

// ----------------------------------------------------------------- helpers

@Immutable
private data class ArtworkPalette(
    val top: Color,
    val bottom: Color,
    val blobA: Color,
    val blobB: Color,
    val blobC: Color,
    val tint: Color = Color.White,
)

private val DefaultPalette = ArtworkPalette(
    Color(0xFF3A3A3C), Color(0xFF111113), Color(0xFF4A4A4E), Color(0xFF2A2A2E), Color(0xFF38383C),
)

/** Colors pulled from the artwork and darkened so white text stays legible. */
@Composable
private fun rememberArtworkPalette(url: String?): ArtworkPalette {
    val context = LocalContext.current
    var target by remember { mutableStateOf(DefaultPalette) }

    LaunchedEffect(url) {
        if (url == null) return@LaunchedEffect
        val bitmap = withContext(Dispatchers.IO) {
            runCatching {
                val request = ImageRequest.Builder(context)
                    .data(url)
                    .size(96)
                    .allowHardware(false)
                    .build()
                (SingletonImageLoader.get(context).execute(request) as? SuccessResult)?.image?.toBitmap()
            }.getOrNull()
        } ?: return@LaunchedEffect
        val p = withContext(Dispatchers.Default) { Palette.from(bitmap).maximumColorCount(16).generate() }
        val dominant = Color(p.getDominantColor(0xFF3A3A3C.toInt()))
        val vibrant = Color(p.getVibrantColor(p.getLightVibrantColor(dominant.toArgb())))
        val muted = Color(p.getMutedColor(dominant.toArgb()))
        val deep = Color(p.getDarkMutedColor(p.getDarkVibrantColor(0xFF111113.toInt())))
        target = ArtworkPalette(
            top = dominant.darkenTo(0.36f),
            bottom = deep.darkenTo(0.10f),
            blobA = vibrant.darkenTo(0.42f),
            blobB = muted.darkenTo(0.30f),
            blobC = dominant.darkenTo(0.26f),
            tint = lerp(vibrant, Color.White, 0.6f),
        )
    }

    val spec = tween<Color>(900)
    val top by animateColorAsState(target.top, spec, label = "top")
    val bottom by animateColorAsState(target.bottom, spec, label = "bottom")
    val a by animateColorAsState(target.blobA, spec, label = "a")
    val b by animateColorAsState(target.blobB, spec, label = "b")
    val cc by animateColorAsState(target.blobC, spec, label = "c")
    val tint by animateColorAsState(target.tint, spec, label = "tint")
    return ArtworkPalette(top, bottom, a, b, cc, tint)
}

/** iOS-style living background: soft color blobs drifting slowly over a gradient. */
@Composable
private fun MeshBackground(palette: ArtworkPalette) {
    val transition = rememberInfiniteTransition(label = "mesh")
    val t by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(24_000, easing = LinearEasing)),
        label = "t",
    )
    // The blobs move about a pixel per 60th of a second: redrawn at that rate (not at 120 Hz), the drift looks the
    // same and three full-screen gradients are painted half as often.
    val steps = 24 * 60
    val tick by remember { derivedStateOf { (t / (2 * PI).toFloat() * steps).toInt() } }
    Canvas(Modifier.fillMaxSize()) {
        val t = tick * (2 * PI).toFloat() / steps
        drawRect(Brush.verticalGradient(listOf(palette.top, palette.bottom)))
        val w = size.width
        val h = size.height
        fun blob(color: Color, cx: Float, cy: Float, r: Float) {
            drawCircle(
                Brush.radialGradient(listOf(color.copy(alpha = 0.85f), color.copy(alpha = 0f)), center = Offset(cx, cy), radius = r),
                radius = r,
                center = Offset(cx, cy),
            )
        }
        blob(palette.blobA, w * (0.25f + 0.18f * cos(t)), h * (0.22f + 0.08f * sin(t * 2)), w * 0.95f)
        blob(palette.blobB, w * (0.8f + 0.15f * sin(t)), h * (0.45f + 0.10f * cos(t)), w * 0.85f)
        blob(palette.blobC, w * (0.4f + 0.2f * sin(t + 1.3f)), h * (0.78f + 0.06f * cos(t * 1.5f)), w * 1.05f)
        // Gentle vignette keeps controls readable.
        drawRect(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.05f), Color.Black.copy(alpha = 0.35f))))
    }
}

private fun Color.darkenTo(maxLuminance: Float): Color {
    var c = this
    var i = 0
    while (c.luminance() > maxLuminance && i < 16) {
        c = lerp(c, Color.Black, 0.12f)
        i++
    }
    return c
}

/** Now Playing is always dark, so force light status/nav bar icons while it's open. */
@Composable
private fun ForceLightSystemBars() {
    val view = LocalView.current
    val isDarkTheme = AppTheme.colors.isDark
    DisposableEffect(Unit) {
        val window = (view.context as? Activity)?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        controller?.isAppearanceLightStatusBars = false
        controller?.isAppearanceLightNavigationBars = false
        onDispose {
            controller?.isAppearanceLightStatusBars = !isDarkTheme
            controller?.isAppearanceLightNavigationBars = !isDarkTheme
        }
    }
}

/** Reads the playback position in its own small scope: only [content] recomposes when it moves. */
@Composable
private fun WithPosition(connection: PlayerConnection, content: @Composable (Long) -> Unit) {
    val positionMs by connection.positionMs.collectAsStateWithLifecycle()
    content(positionMs)
}

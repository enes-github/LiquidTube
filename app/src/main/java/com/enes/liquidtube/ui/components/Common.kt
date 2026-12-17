package com.enes.liquidtube.ui.components

import com.enes.liquidtube.ui.theme.tr
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.enes.liquidtube.playback.LocalPlayerConnection
import com.enes.liquidtube.ui.theme.AppTheme
import com.enes.liquidtube.ui.glass.glassChip
import androidx.compose.animation.core.animateFloat
import com.enes.innertube.models.SongItem

/** Standard horizontal margin, the same as iOS's readable content inset. */
val Gutter = 20.dp

/** Height of the floating chrome (tab bar + mini-player) that content must clear. */
val LocalBottomInset = compositionLocalOf { 0.dp }

/** True when the screen is wider than tall: the side rail and two-column layouts take over. */
@Composable
fun isLandscape(): Boolean {
    val config = androidx.compose.ui.platform.LocalConfiguration.current
    return config.screenWidthDp > config.screenHeightDp
}

/**
 * True on tablets: the shortest screen edge is at least 600dp (Android's sw600dp cut-off).
 * Orientation-independent on purpose, so a phone held sideways is never mistaken for a tablet
 * and keeps its phone layout.
 */
@Composable
fun isTablet(): Boolean {
    val config = androidx.compose.ui.platform.LocalConfiguration.current
    return config.smallestScreenWidthDp >= 600
}

/**
 * The width card sizes are based on. On a wide screen cards keep their phone size, so more
 * of them fit across instead of each one growing huge.
 */
fun phoneWidth(width: Dp): Dp = when {
    width > 600.dp -> LandscapeCards // a phone on its side: the screen is short, keep cards compact
    width > PhoneWidth -> PhoneWidth
    else -> width
}
private val LandscapeCards = 370.dp
val PhoneWidth = 430.dp

fun formatMs(ms: Long): String {
    if (ms <= 0) return "0:00"
    val totalSec = ms / 1000
    val h = totalSec / 3600
    val m = (totalSec % 3600) / 60
    val s = totalSec % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

/** Press-to-shrink feedback instead of Material ripples, like UIKit buttons. */
fun Modifier.bounceClick(pressedScale: Float = 0.96f, onClick: () -> Unit): Modifier = composed {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) pressedScale else 1f, label = "press")
    this
        .graphicsLayer { scaleX = scale; scaleY = scale }
        .clickable(interactionSource = source, indication = null, onClick = onClick)
}

@Composable
fun Artwork(url: String?, modifier: Modifier = Modifier, corner: Dp = 8.dp, small: Boolean = false, crossfadeMs: Int = 0) {
    // Small thumbnails (rows, menus) ask YouTube for a 226px image instead of 544px:
    // a quarter of the bytes, so long lists fill in much faster.
    val src = if (small && url != null) remember(url) { com.enes.innertube.hiResThumbnail(url, 226) } else url
    // Opt-in crossfade (the Now Playing cover) so a song change melts instead of popping.
    val context = androidx.compose.ui.platform.LocalContext.current
    val model: Any? = if (crossfadeMs > 0 && src != null) {
        remember(src) { ImageRequest.Builder(context).data(src).crossfade(crossfadeMs).build() }
    } else src
    val c = AppTheme.colors
    val shape = RoundedCornerShape(corner)
    Box(
        modifier
            .clip(shape)
            .background(c.elevated)
            .border(0.5.dp, c.separator.copy(alpha = 0.35f), shape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            Icons.Rounded.MusicNote, null,
            tint = c.tertiaryLabel,
            modifier = Modifier.fillMaxSize(0.38f),
        )
        AsyncImage(
            model = model,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

@Composable
fun LargeTitle(
    text: String,
    modifier: Modifier = Modifier,
    withStatusBar: Boolean = true,
    trailing: (@Composable RowScope.() -> Unit)? = null,
    /** A pushed page: the title sits on the back button's row, to its right and centred with it. */
    besideBack: Boolean = false,
) {
    Row(
        modifier
            .fillMaxWidth()
            .then(if (withStatusBar) Modifier.statusBarsPadding() else Modifier)
            // The title's box starts at the first row (beside a back button: centred with it).
            .padding(start = if (besideBack) BackTitleInset else Gutter, end = Gutter, top = if (besideBack) FirstRowTop + 1.dp else FirstRowTop, bottom = 8.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        Text(
            text,
            style = AppTheme.type.largeTitle,
            color = AppTheme.colors.label,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        trailing?.invoke(this)
    }
}

/** Where a title beside the back button starts: the button (14 dp in, 44 dp wide) and a gap. */
val BackTitleInset = 68.dp

/**
 * The room between the status bar and a page's first row (back button and title, a large title), the same on every
 * page: Home, Library, Radio, Podcasts, settings, Friends, What's New. Defined once so they all match.
 */
val PageTopGap = 30.dp

/**
 * The top of every page's first row under the status bar: the back button (and the title beside it), a tab's large
 * title, a hero page's buttons. One value, so a pushed page and a tab start at the same height.
 */
val FirstRowTop = 4.dp + PageTopGap

/** Where the back button sits under the status bar (and the small title's row with it). */
val BackButtonTop = FirstRowTop

/**
 * Where a hero page's content (cover, title) starts under the status bar: below the floating button row (back, share,
 * •••, 44 dp tall) with the same small gap as before, so the buttons never sit on the cover and everything moved down
 * together with the shared top gap.
 */
val HeroTop = BackButtonTop + 44.dp + 11.dp

/** The part of a hero page the floating buttons' frosted bar covers (for when the cover has scrolled under it). */
val HeroBarHeight = HeroTop - 8.dp

@Composable
fun SectionHeader(title: String, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    Row(
        modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(start = Gutter, end = Gutter, top = 26.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = AppTheme.type.title2, color = AppTheme.colors.label)
        if (onClick != null) {
            Icon(
                Icons.Rounded.ChevronRight, null,
                tint = AppTheme.colors.secondaryLabel,
                modifier = Modifier.size(26.dp),
            )
        }
    }
}

/** Vertical list row — artwork, title, artist, hairline divider. */
@Composable
fun SongRow(
    song: SongItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    showDivider: Boolean = true,
    showDuration: Boolean = false,
    leading: (@Composable () -> Unit)? = null,
    menuExtra: List<MenuAction> = emptyList(),
    /** Replaces the ••• button (e.g. an add button in Add Songs). */
    trailing: (@Composable () -> Unit)? = null,
    /** Not on the phone yet ("Downloading 40%", "Waiting for Wi-Fi"): the row is greyed out. */
    status: String? = null,
    /** Said under the title instead of the artist (an episode's date and length). */
    line: String? = null,
) {
    val c = AppTheme.colors
    val menus = LocalMenus.current
    val connection = LocalPlayerConnection.current
    val shared = LocalRowStates.current
    val isCurrent: Boolean
    val unavailable: Boolean
    if (shared != null) {
        // Each row recomposes only when ITS answer changes (it became / stopped being the song playing, it went on or
        // off the phone), not on every change anywhere in the app.
        val current by remember(song.id, shared) { androidx.compose.runtime.derivedStateOf { shared.currentId.value == song.id } }
        val away by remember(song.id, shared, status) { androidx.compose.runtime.derivedStateOf { (!shared.online.value && song.id !in shared.onPhone.value) || status != null } }
        isCurrent = current; unavailable = away
    } else {
        val current = connection?.current?.collectAsStateWithLifecycle()?.value
        isCurrent = current?.id == song.id
        val online = connection?.network?.online?.collectAsStateWithLifecycle()?.value ?: true
        val cachedIds = connection?.playCache?.cachedIds?.collectAsStateWithLifecycle()?.value.orEmpty()
        val downloaded = connection?.downloads?.downloads?.collectAsStateWithLifecycle()?.value?.get(song.id)?.isDone == true ||
            song.id in cachedIds
        unavailable = (!online && !downloaded) || status != null
    }

    Row(
        modifier
            .fillMaxWidth()
            .graphicsLayer { alpha = when { status != null -> 0.55f; unavailable -> 0.38f; else -> 1f } }
            .pressMenu(onClick = onClick, menu = { menus?.song(song, menuExtra) }, highlight = true)
            .padding(start = Gutter),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) leading() else Artwork(com.enes.liquidtube.playback.knownCover(song), Modifier.size(46.dp), corner = 6.dp, small = true)
        Spacer(Modifier.width(13.dp))
        Box(Modifier.weight(1f).height(if (leading != null) 50.dp else 60.dp)) {
            Row(
                Modifier.fillMaxSize().padding(end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        song.title,
                        style = AppTheme.type.callout,
                        color = if (isCurrent) c.accent else c.label,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(1.dp))
                    Text(
                        if (status != null) "${song.artists} · $status" else line ?: song.artists,
                        style = AppTheme.type.subhead.copy(fontSize = 14.sp),
                        color = c.secondaryLabel,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.width(10.dp))
                val downloadInfo = connection?.downloads?.downloads?.collectAsStateWithLifecycle()?.value?.get(song.id)
                if (downloadInfo != null) {
                    DownloadBadge(downloadInfo)
                    Spacer(Modifier.width(6.dp))
                }
                if (isCurrent) {
                    val playing = connection?.isPlaying?.collectAsStateWithLifecycle()?.value == true
                    Equalizer(playing, c.accent, Modifier.size(width = 16.dp, height = 14.dp))
                } else if (showDuration) {
                    song.durationText?.let {
                        Text(it, style = AppTheme.type.footnote, color = c.tertiaryLabel)
                    }
                }
                if (trailing != null) trailing() else SongMenuButton(song, extra = menuExtra)
            }
            if (showDivider) {
                HorizontalDivider(
                    Modifier.align(Alignment.BottomStart),
                    thickness = 0.5.dp,
                    color = c.separator.copy(alpha = if (c.isDark) 0.55f else 0.7f),
                )
            }
        }
    }
}

/** Square artwork card used in horizontal shelves and grids. */
@Composable
fun SongCard(song: SongItem, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val menus = LocalMenus.current
    Column(modifier.pressMenu(onClick = onClick, menu = { menus?.song(song) })) {
        Box {
            Artwork(com.enes.liquidtube.playback.knownCover(song), Modifier.fillMaxWidth().aspectRatio(1f), corner = 10.dp)
            NowPlayingBadge(song.id, Modifier.align(Alignment.BottomStart).padding(8.dp))
        }
        Spacer(Modifier.height(7.dp))
        Text(
            song.title,
            style = AppTheme.type.footnote.copy(fontWeight = FontWeight.Medium),
            color = AppTheme.colors.label,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            song.artists,
            style = AppTheme.type.footnote,
            color = AppTheme.colors.secondaryLabel,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Header + horizontal row of cards; ~2.2 cards visible so the next one peeks. */
@Composable
fun SongShelf(
    title: String,
    songs: List<SongItem>,
    onPlay: (List<SongItem>, Int) -> Unit,
    onHeaderClick: (() -> Unit)? = null,
) {
    Column {
        SectionHeader(title, onClick = onHeaderClick)
        ListWidthBox(Modifier.fillMaxWidth()) { maxWidth ->
            val cardWidth = (phoneWidth(maxWidth) - Gutter - 12.dp * 2) / 2.2f
            val state = rememberLazyListState()
            // A song added at the front (Recently Played) would otherwise leave the row anchored
            // on the old first card, half scrolled. If you were at the start, stay at the start.
            val first = songs.firstOrNull()?.id
            LaunchedEffect(first) {
                if (state.firstVisibleItemIndex <= 1) state.scrollToItem(0)
            }
            LazyRow(
                state = state,
                contentPadding = PaddingValues(horizontal = Gutter),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                flingBehavior = rememberSnapFlingBehavior(state, SnapPosition.Start),
            ) {
                val songKeys = songs.uniqueKeys { it.id }
                itemsIndexed(songs, key = { i, _ -> songKeys[i] }) { i, song ->
                    SongCard(song, Modifier.width(cardWidth)) { onPlay(songs, i) }
                }
            }
        }
    }
}

/** Big featured cards ("Top Picks" style): artwork with a caption over a scrim. */
@Composable
fun HeroShelf(
    title: String,
    songs: List<SongItem>,
    onPlay: (List<SongItem>, Int) -> Unit,
) {
    Column {
        SectionHeader(title)
        ListWidthBox(Modifier.fillMaxWidth()) { maxWidth ->
            val cardWidth = phoneWidth(maxWidth) - Gutter * 2 - 36.dp
            val state = rememberLazyListState()
            LazyRow(
                state = state,
                contentPadding = PaddingValues(horizontal = Gutter),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                flingBehavior = rememberSnapFlingBehavior(state, SnapPosition.Start),
            ) {
                val songKeys = songs.uniqueKeys { it.id }
                itemsIndexed(songs, key = { i, _ -> songKeys[i] }) { i, song ->
                    HeroCard(song, Modifier.width(cardWidth)) { onPlay(songs, i) }
                }
            }
        }
    }
}

@Composable
private fun HeroCard(song: SongItem, modifier: Modifier, onClick: () -> Unit) {
    val menus = LocalMenus.current
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier
            .aspectRatio(1f)
            .pressMenu(onClick = onClick, menu = { menus?.song(song) })
            .clip(shape)
            .background(AppTheme.colors.elevated),
    ) {
        AsyncImage(
            model = song.thumbnailUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        Box(
            Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.5f)
                .align(Alignment.BottomCenter)
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f)))),
        )
        NowPlayingBadge(song.id, Modifier.align(Alignment.TopEnd).padding(12.dp))
        Column(Modifier.align(Alignment.BottomStart).padding(16.dp)) {
            Text(
                song.title,
                style = AppTheme.type.title3,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                song.artists,
                style = AppTheme.type.subhead,
                color = Color.White.copy(alpha = 0.75f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun PlayShuffleButtons(onPlay: () -> Unit, onShuffle: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().padding(horizontal = Gutter),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        PillButton(Icons.Rounded.PlayArrow, tr("Play", "Çal"), onPlay, Modifier.weight(1f))
        PillButton(Icons.Rounded.Shuffle, tr("Shuffle", "Karıştır"), onShuffle, Modifier.weight(1f))
    }
}

@Composable
private fun PillButton(icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier) {
    val c = AppTheme.colors
    Row(
        modifier
            .height(48.dp)
            .bounceClick(onClick = onClick)
            .clip(androidx.compose.foundation.shape.CircleShape)
            .background(if (c.isDark) Color.White.copy(alpha = 0.11f) else Color.Black.copy(alpha = 0.055f)),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = c.accent, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(6.dp))
        Text(label, style = AppTheme.type.headline, color = c.accent)
    }
}

@Composable
fun LoadingBox(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().padding(vertical = 80.dp), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(
            color = AppTheme.colors.secondaryLabel,
            strokeWidth = 2.5.dp,
            modifier = Modifier.size(28.dp),
        )
    }
}

@Composable
fun EmptyState(
    icon: ImageVector,
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    action: Pair<String, () -> Unit>? = null,
) {
    val c = AppTheme.colors
    Column(
        modifier.fillMaxWidth().padding(horizontal = 40.dp, vertical = 64.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, tint = c.tertiaryLabel, modifier = Modifier.size(56.dp))
        Spacer(Modifier.height(14.dp))
        Text(title, style = AppTheme.type.title3, color = c.label, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text(message, style = AppTheme.type.subhead, color = c.secondaryLabel, textAlign = TextAlign.Center)
        if (action != null) {
            Spacer(Modifier.height(18.dp))
            Text(
                action.first,
                style = AppTheme.type.headline,
                color = c.accent,
                modifier = Modifier.clickable(onClick = action.second).padding(8.dp),
            )
        }
    }
}

@Composable
fun DownloadBadge(info: com.enes.liquidtube.download.DownloadInfo) {
    val c = AppTheme.colors
    if (info.isDone) {
        Icon(
            androidx.compose.material.icons.Icons.Rounded.DownloadDone, tr("Downloaded", "İndirildi"),
            tint = c.secondaryLabel, modifier = Modifier.size(16.dp),
        )
    } else {
        androidx.compose.material3.CircularProgressIndicator(
            progress = { (info.percent.coerceAtLeast(0f) / 100f) },
            color = c.accent,
            trackColor = c.fill,
            strokeWidth = 2.dp,
            modifier = Modifier.size(16.dp),
        )
    }
}

/**
 * False for content that is composed but not seen: a tab page beside the open one, the pages under Now Playing. Endless
 * animations there stand still, so a still screen asks for no frames (and the glass over it is not re-blurred).
 */
val LocalPageActive = androidx.compose.runtime.compositionLocalOf { true }

/** Whether an endless animation here may run: its page is the one on screen and the app is in front. */
@Composable
fun animationsAllowed(): Boolean {
    val active = LocalPageActive.current
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    val state by lifecycle.currentStateFlow.collectAsStateWithLifecycle()
    return active && !com.enes.liquidtube.ui.theme.Motion.reduced && state.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)
}

/** The bars' resting heights (paused, or not on screen). */
internal val EqualizerStill = listOf(0.45f, 0.8f, 0.6f)

/** Apple's animated "now playing" bars. They move only while playing on a page that is on screen. */
@Composable
fun Equalizer(playing: Boolean, color: androidx.compose.ui.graphics.Color, modifier: Modifier = Modifier) {
    if (playing && animationsAllowed()) MovingEqualizer(color, modifier)
    else Box(modifier.drawBehind { drawBars(color) { EqualizerStill[it] } })
}

@Composable
private fun MovingEqualizer(color: androidx.compose.ui.graphics.Color, modifier: Modifier) {
    val transition = androidx.compose.animation.core.rememberInfiniteTransition(label = "eq")
    val heights = listOf(520, 380, 610).mapIndexed { i, ms ->
        transition.animateFloat(
            initialValue = 0.25f,
            targetValue = 1f,
            animationSpec = androidx.compose.animation.core.infiniteRepeatable(
                androidx.compose.animation.core.tween(ms, delayMillis = i * 90),
                androidx.compose.animation.core.RepeatMode.Reverse,
            ),
            label = "bar$i",
        )
    }
    // Drawn, not laid out: the bars move every frame, and reading them only while drawing means no recomposition or
    // layout of the row around them (three bars, 2 dp apart, rounded 1.5 dp, from the bottom: the same as before).
    Box(modifier.drawBehind { drawBars(color) { heights[it].value } })
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawBars(color: androidx.compose.ui.graphics.Color, height: (Int) -> Float) {
    val gap = 2.dp.toPx()
    val w = (size.width - gap * 2) / 3f
    val corner = androidx.compose.ui.geometry.CornerRadius(1.5.dp.toPx())
    for (i in 0 until 3) {
        val h = size.height * height(i)
        drawRoundRect(color, topLeft = androidx.compose.ui.geometry.Offset(i * (w + gap), size.height - h), size = androidx.compose.ui.geometry.Size(w, h), cornerRadius = corner)
    }
}

/** Red equalizer chip shown on artwork of the song that's playing. */
@Composable
fun NowPlayingBadge(songId: String, modifier: Modifier = Modifier) {
    val connection = LocalPlayerConnection.current ?: return
    val shared = LocalRowStates.current
    // Every card on Home has one of these: with the shared state only the card of the song playing recomposes.
    val isCurrent = if (shared != null) remember(songId, shared) { androidx.compose.runtime.derivedStateOf { shared.currentId.value == songId } }.value
        else connection.current.collectAsStateWithLifecycle().value?.id == songId
    if (!isCurrent) return
    val playing by connection.isPlaying.collectAsStateWithLifecycle()
    Box(
        modifier
            .size(26.dp)
            .clip(androidx.compose.foundation.shape.CircleShape)
            .background(AppTheme.colors.accent),
        contentAlignment = Alignment.Center,
    ) {
        Equalizer(playing, androidx.compose.ui.graphics.Color.White, Modifier.size(width = 12.dp, height = 11.dp))
    }
}

/**
 * Lazy-list keys for [this]: the first copy of a key is used as is, a repeat gets "#2", "#3"…
 * Compose crashes on a repeated key, and playlists and queues can legitimately hold a song twice.
 */
fun <T> List<T>.uniqueKeys(key: (T) -> String): List<String> {
    val seen = HashMap<String, Int>()
    return map { item ->
        val k = key(item)
        val n = seen.merge(k, 1, Int::plus)!!
        if (n == 1) k else "$k#$n"
    }
}

/**
 * Size and spacing for [count] round swatches in [width]: 34 dp apart by 12 dp when there is room, else smaller (down to
 * 26 dp) and closer (down to 6 dp) so the last one is never cut at the card's edge.
 */
fun swatchFit(width: androidx.compose.ui.unit.Dp, count: Int): Pair<androidx.compose.ui.unit.Dp, androidx.compose.ui.unit.Dp> {
    if (count <= 1) return 34.dp to 12.dp
    val n = count.toFloat()
    val w = width.value.coerceAtLeast(0f)
    if (34f * n + 12f * (n - 1) <= w) return 34.dp to 12.dp
    val gap = ((w - 34f * n) / (n - 1)).coerceIn(6f, 12f)
    val size = ((w - gap * (n - 1)) / n).coerceIn(26f, 34f)
    return size.dp to gap.dp
}

/** A switch that is on shows the accent colour (the same in LiquidTube and LiquidSurf), with a white thumb. */
@Composable
fun accentSwitchColors() = androidx.compose.material3.SwitchDefaults.colors(
    checkedTrackColor = AppTheme.colors.accent, checkedThumbColor = androidx.compose.ui.graphics.Color.White,
)

/** The width of the list a shelf sits in, measured once per screen (see ScreenScaffold); null outside one. */
val LocalListWidth = androidx.compose.runtime.compositionLocalOf<Dp?> { null }

/**
 * A full-width box that knows its width. Inside a [ScreenScaffold] list it takes the width measured once for the whole
 * screen: a BoxWithConstraints per shelf composed each shelf in the layout pass as it scrolled in (subcomposition), a
 * cost paid in the frames of a fast scroll. Elsewhere it measures itself as before.
 */
@Composable
fun ListWidthBox(modifier: Modifier = Modifier, content: @Composable androidx.compose.foundation.layout.BoxScope.(Dp) -> Unit) {
    val known = LocalListWidth.current
    if (known != null) Box(modifier) { content(known) }
    else BoxWithConstraints(modifier) { content(maxWidth) }
}

/**
 * What every song row asks (the song playing, online, which songs are on the phone), collected once for the whole app
 * instead of four collectors per row. Download progress no longer recomposes rows: only the set of finished songs is
 * passed on, and only when it changes.
 */
class RowStates(val currentId: androidx.compose.runtime.State<String?>, val online: androidx.compose.runtime.State<Boolean>, val onPhone: androidx.compose.runtime.State<Set<String>>)

val LocalRowStates = androidx.compose.runtime.staticCompositionLocalOf<RowStates?> { null }

/** The ids that play without the network: finished downloads and songs saved while playing. */
fun onPhoneIds(downloads: Map<String, com.enes.liquidtube.download.DownloadInfo>, cached: Set<String>): Set<String> =
    if (downloads.isEmpty()) cached else downloads.entries.filter { it.value.isDone }.mapTo(HashSet(cached)) { it.key }

@Composable
fun rememberRowStates(connection: com.enes.liquidtube.playback.PlayerConnection): RowStates {
    val currentId = remember(connection) { connection.current.map { it?.id }.distinctUntilChanged() }.collectAsStateWithLifecycle(connection.current.value?.id)
    val online = connection.network.online.collectAsStateWithLifecycle()
    val onPhone = remember(connection) {
        kotlinx.coroutines.flow.combine(connection.downloads.downloads, connection.playCache.cachedIds, ::onPhoneIds).distinctUntilChanged()
    }.collectAsStateWithLifecycle(onPhoneIds(connection.downloads.downloads.value, connection.playCache.cachedIds.value))
    return remember(connection) { RowStates(currentId, online, onPhone) }
}

package com.enes.liquidtube.sync

import androidx.compose.animation.togetherWith
import com.enes.liquidtube.ui.theme.upperInApp
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.offset
import com.enes.liquidtube.ui.navigation.pageBackground
import com.enes.liquidtube.ui.glass.rememberGlassBackdrop
import com.enes.liquidtube.ui.glass.liquidGlass
import com.enes.liquidtube.ui.glass.glassSource
import com.enes.liquidtube.ui.glass.GlassBackdrop
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.enes.liquidtube.ui.components.TintedBackdrop
import com.enes.liquidtube.ui.components.bounceClick
import com.enes.liquidtube.ui.theme.AppTheme

// The look of the friend, party and group screens: the page takes its colour from the artwork of what is playing,
// and every block on it is frosted glass. These are the pieces; the screens just use them.

/** The artwork the page behind the glass is tinted with; a screen says which by calling [SocialArt]. */
internal val LocalSocialArt = compositionLocalOf<MutableState<String?>?> { null }

@Composable
internal fun SocialArt(url: String?) {
    val holder = LocalSocialArt.current
    LaunchedEffect(url) { holder?.value = url }
}

/** Which page of a screen is showing (a tab, Add Friend, the requests): when it changes, the page arrives again. */
internal val LocalSocialPage = compositionLocalOf<MutableState<Any?>?> { null }

@Composable
internal fun SocialPage(key: Any) {
    val holder = LocalSocialPage.current
    androidx.compose.runtime.SideEffect { holder?.value = key }
}

/** The first row's distance below the frame's own top padding (8 dp), so it lands where other pages' back button does. */
internal val SocialTop = com.enes.liquidtube.ui.components.BackButtonTop - 8.dp

/** The app's page motion (the same curve and length as opening a page), used by every move on these screens. */
internal val SocialEasing = com.enes.liquidtube.ui.theme.Motion.PushEasing
internal const val SocialMillis = com.enes.liquidtube.ui.theme.Motion.PAGE

/** Moves between pages sideways by their order: a page further right comes in from the right. Nothing fades or flashes. */
@OptIn(androidx.compose.animation.ExperimentalAnimationApi::class)
internal fun <T> slideByOrder(order: (T) -> Int): androidx.compose.animation.AnimatedContentTransitionScope<T>.() -> androidx.compose.animation.ContentTransform = {
    val dir = if (order(targetState) >= order(initialState)) 1 else -1
    val spec = androidx.compose.animation.core.tween<androidx.compose.ui.unit.IntOffset>(SocialMillis, easing = SocialEasing)
    (androidx.compose.animation.slideInHorizontally(spec) { it * dir } togetherWith androidx.compose.animation.slideOutHorizontally(spec) { -it * dir })
        .using(androidx.compose.animation.SizeTransform(clip = true))
}

/**
 * Pages one above another (Friends, then Add Friend): a deeper page comes in from the right over the one before, which
 * moves a quarter to the left; going back is the reverse, the page underneath kept below. The app's NavHost motion.
 */
internal fun <T> pageByOrder(order: (T) -> Int): androidx.compose.animation.AnimatedContentTransitionScope<T>.() -> androidx.compose.animation.ContentTransform = {
    val spec = androidx.compose.animation.core.tween<androidx.compose.ui.unit.IntOffset>(SocialMillis, easing = SocialEasing)
    if (order(targetState) >= order(initialState)) androidx.compose.animation.slideInHorizontally(spec) { it } togetherWith androidx.compose.animation.slideOutHorizontally(spec) { -it / 4 }
    else (androidx.compose.animation.slideInHorizontally(spec) { -it / 4 } togetherWith androidx.compose.animation.slideOutHorizontally(spec) { it }).apply { targetContentZIndex = -1f }
}

/** What the frosted blocks of the screen blur: the page behind them (not the blocks themselves), recorded like the tab bar's. */
internal val LocalSocialBackdrop = compositionLocalOf<GlassBackdrop?> { null }

/** Where the screen's own background is drawn (its place and size), so a page sliding inside it can paint the same one. */
internal class SocialFrameArea(val themeBackground: Boolean) {
    var coords: androidx.compose.ui.layout.LayoutCoordinates? = null
}
internal val LocalSocialFrame = compositionLocalOf<SocialFrameArea?> { null }

/**
 * A page that slides inside a social screen (Friends' Add Friend and requests): opaque, with the screen's own background
 * behind it, lined up with the screen's so it shows no seam, and moving with the page. Without it a page sliding over the
 * one underneath is see-through and the two pages' text is drawn on top of each other. [area] is where the sliding area
 * sits in the screen (see [rememberSlideArea]).
 */
@Composable
internal fun SocialSlidePage(area: androidx.compose.runtime.State<androidx.compose.ui.unit.IntOffset>, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    val frame = LocalSocialFrame.current
    val c = AppTheme.colors
    Box(Modifier.fillMaxSize().clipToBounds()) {
        Box(
            Modifier
                .layout { m, cons ->
                    val size = frame?.coords?.takeIf { it.isAttached }?.size
                    val b = SocialBack.pageBackdrop(size?.width ?: 0, size?.height ?: 0, area.value.x, area.value.y, cons.maxWidth, cons.maxHeight)
                    val p = m.measure(androidx.compose.ui.unit.Constraints.fixed(b.width, b.height))
                    layout(cons.maxWidth, cons.maxHeight) { p.place(b.x, b.y) }
                }
                .then(if (frame?.themeBackground != false) Modifier.pageBackground() else Modifier.background(c.background)),
        )
        Column(Modifier.fillMaxSize()) { content() }
    }
}

/** Where a sliding area sits in its social screen, kept up to date by the returned modifier (put it on the area). */
@Composable
internal fun rememberSlideArea(): Pair<androidx.compose.runtime.State<androidx.compose.ui.unit.IntOffset>, Modifier> {
    val frame = LocalSocialFrame.current
    val at = remember { mutableStateOf(androidx.compose.ui.unit.IntOffset.Zero) }
    val mod = Modifier.onPlaced { coords ->
        val f = frame?.coords?.takeIf { it.isAttached } ?: return@onPlaced
        val o = f.localPositionOf(coords, androidx.compose.ui.geometry.Offset.Zero)
        val r = androidx.compose.ui.unit.IntOffset(o.x.toInt(), o.y.toInt())
        if (r != at.value) at.value = r
    }
    return at to mod
}

/**
 * Full-screen page, then the content below the status bar. The backdrop is the artwork's colour, or with [themeBackground]
 * the app's own background (the colour and wash chosen in Appearance), like the other pages.
 */
@Composable
internal fun SocialFrame(themeBackground: Boolean = true, bottomInset: Dp = 0.dp, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    val art = remember { mutableStateOf<String?>(null) }
    val c = AppTheme.colors
    val backdrop = rememberGlassBackdrop()
    val page = remember { mutableStateOf<Any?>(null) }
    val area = remember(themeBackground) { SocialFrameArea(themeBackground) }
    CompositionLocalProvider(LocalSocialArt provides art, LocalSocialBackdrop provides backdrop, LocalSocialPage provides page, LocalSocialFrame provides area) {
        Box(Modifier.fillMaxSize().onPlaced { area.coords = it }) {
            // Only the background is recorded for the glass, so a block never blurs its own text.
            Box(Modifier.fillMaxSize().glassSource(backdrop, c.background).then(if (themeBackground) Modifier.pageBackground() else Modifier.background(c.background))) {
                if (!themeBackground) {
                    TintedBackdrop(art.value, glow = false)
                    // A colour that fades into the page, so it is never flat black: the artwork's own when there is one, else the accent with a cool second colour.
                    Box(
                        Modifier.fillMaxSize().background(
                            if (art.value == null) Brush.linearGradient(listOf(c.accent.copy(alpha = 0.36f), Color(0xFF3B5BDB).copy(alpha = 0.30f)), start = androidx.compose.ui.geometry.Offset(0f, 0f), end = androidx.compose.ui.geometry.Offset(1200f, 1500f))
                            else Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent)),
                        ),
                    )
                    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color.Transparent, 0.34f to c.background.copy(alpha = 0.6f), 0.72f to c.background)))
                }
            }
            Column(
                Modifier.fillMaxSize().statusBarsPadding().imePadding().navigationBarsPadding().padding(top = 8.dp, bottom = bottomInset + 20.dp),
            ) { content() }
        }
    }
}

/** A rounded panel for dialogs: opaque, so it reads on any page, with the same blurred glass inside it. */
@Composable
internal fun GlassPanel(modifier: Modifier = Modifier, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    val c = AppTheme.colors
    val backdrop = rememberGlassBackdrop()
    val shape = RoundedCornerShape(28.dp)
    // Appears like the app's own dialogs: a quick fade while it settles from a little larger.
    val appear = remember { androidx.compose.animation.core.MutableTransitionState(false).apply { targetState = true } }
    androidx.compose.animation.AnimatedVisibility(
        visibleState = appear,
        enter = androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(150)) +
            androidx.compose.animation.scaleIn(androidx.compose.animation.core.spring(dampingRatio = 0.7f, stiffness = 600f), initialScale = 1.15f),
    ) {
        Box(modifier.clip(shape).background(c.background).border(1.dp, Color.White.copy(alpha = 0.14f), shape)) {
            Box(Modifier.matchParentSize().glassSource(backdrop, c.background).background(Brush.verticalGradient(listOf(c.accent.copy(alpha = 0.32f), c.background, c.background))))
            CompositionLocalProvider(LocalSocialBackdrop provides backdrop) { Column(Modifier.padding(vertical = 20.dp)) { content() } }
        }
    }
}

/**
 * Frosted glass, the tab bar's material: the page behind it blurred, a light tint and a rim lit from above. Without a page to
 * blur (a screen that did not set one) it is an opaque lifted surface, never see-through text on a busy picture.
 */
@Composable
internal fun Modifier.frosted(shape: Shape = RoundedCornerShape(22.dp), strong: Boolean = false, corner: Dp = 22.dp): Modifier {
    val c = AppTheme.colors
    val backdrop = LocalSocialBackdrop.current
    val radius = if (shape == CircleShape) 1000.dp else corner
    if (backdrop != null) {
        // Blur and nothing else: the page behind it, softened, with a light lift. No dark tint, rim, shine or edge line.
        val base = com.enes.liquidtube.ui.theme.menuGlass(c.isDark)
        val lift = if (c.isDark) Color.White.copy(alpha = if (strong) 0.13f else 0.08f) else Color.White.copy(alpha = if (strong) 0.62f else 0.48f)
        val style = base.copy(blur = 30.dp, refraction = 0.dp, band = 4.dp, chroma = 0f, sheen = 0f, rim = 0f, edge = Color.Transparent, tint = lift)
        return this.clip(shape).liquidGlass(backdrop, style, radius)
    }
    val lift = if (c.isDark) Color.White.copy(alpha = if (strong) 0.16f else 0.10f) else Color.Black.copy(alpha = if (strong) 0.09f else 0.05f)
    val rim = if (c.isDark) Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.30f), Color.White.copy(alpha = 0.08f)))
    else Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.95f), Color.Black.copy(alpha = 0.06f)))
    return this.clip(shape).background(c.background).background(lift).border(1.2.dp, rim, shape)
}

/** A block of content on the page. */
@Composable
internal fun FrostedCard(modifier: Modifier = Modifier, padding: Dp = 14.dp, content: @Composable () -> Unit) {
    Column(modifier.padding(horizontal = 20.dp, vertical = 6.dp).fillMaxWidth().frosted().padding(padding)) { content() }
}

/** The red button: the one thing to press. Lit from above, with a rim. */
@Composable
internal fun Modifier.accentCapsule(): Modifier {
    val c = AppTheme.colors
    return this.clip(CircleShape).background(c.accent)
}

/** A small round button of glass with a symbol in it. */
/** The app's back button (same look, size and place as on every other page), on the social pages' glass. */
@Composable
internal fun SocialBackButton(onClick: () -> Unit) {
    val backdrop = LocalSocialBackdrop.current ?: com.enes.liquidtube.ui.glass.rememberGlassBackdrop()
    com.enes.liquidtube.ui.components.GlassIconButton(backdrop, androidx.compose.material.icons.Icons.Rounded.ChevronLeft, com.enes.liquidtube.ui.theme.tr("Back", "Geri"), onClick)
}

@Composable
internal fun GlassRound(icon: ImageVector, description: String, size: Dp = 46.dp, tint: Color? = null, onClick: () -> Unit) {
    Box(Modifier.size(size).bounceClick(onClick = onClick).frosted(CircleShape, strong = true), contentAlignment = Alignment.Center) {
        Icon(icon, description, tint = tint ?: AppTheme.colors.label, modifier = Modifier.size(size * 0.5f))
    }
}

/** Tabs in a frosted capsule; the one you are on is lit, and the light slides from tab to tab. */
@Composable
internal fun GlassTabs(labels: List<String>, selected: Int, modifier: Modifier = Modifier, onSelect: (Int) -> Unit) {
    val c = AppTheme.colors
    val n = labels.size.coerceAtLeast(1)
    // Moves exactly with the page under it: same length, same curve.
    val slide by androidx.compose.animation.core.animateFloatAsState(selected.toFloat(), androidx.compose.animation.core.tween(SocialMillis, easing = SocialEasing), label = "tabSlide")
    androidx.compose.foundation.layout.BoxWithConstraints(modifier.padding(horizontal = 20.dp, vertical = 10.dp).fillMaxWidth().frosted(CircleShape)) {
        val inner = maxWidth - 8.dp
        Box(
            Modifier.padding(4.dp).offset(x = inner / n * slide).width(inner / n).height(44.dp).clip(CircleShape)
                .background(if (c.isDark) Color.White.copy(alpha = 0.20f) else Color.Black.copy(alpha = 0.10f)),
        )
        Row(Modifier.padding(4.dp)) {
            labels.forEachIndexed { i, label ->
                Box(Modifier.weight(1f).height(44.dp).clip(CircleShape).bounceClick { onSelect(i) }, contentAlignment = Alignment.Center) {
                    Text(label, style = AppTheme.type.subhead.copy(fontWeight = FontWeight.SemiBold), color = if (i == selected) c.label else c.secondaryLabel, maxLines = 1)
                }
            }
        }
    }
}

/** The pill at the bottom of a session screen, like the app's own tab bar. */
@Composable
internal fun GlassTabPill(items: List<Pair<ImageVector, String>>, selected: Int, onSelect: (Int) -> Unit) {
    val c = AppTheme.colors
    Row(
        Modifier.navigationBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp).fillMaxWidth().frosted(CircleShape, strong = true).padding(horizontal = 6.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
    ) {
        items.forEachIndexed { i, (icon, label) ->
            val on = i == selected
            Column(
                Modifier.weight(1f).clip(CircleShape).then(if (on) Modifier.background(if (c.isDark) Color.White.copy(alpha = 0.16f) else Color.Black.copy(alpha = 0.08f)) else Modifier)
                    .bounceClick { onSelect(i) }.padding(vertical = 7.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(icon, label, tint = if (on) c.accent else c.secondaryLabel, modifier = Modifier.size(22.dp))
                Spacer(Modifier.height(2.dp))
                Text(label, style = AppTheme.type.caption.copy(fontWeight = FontWeight.SemiBold), color = if (on) c.accent else c.secondaryLabel, maxLines = 1)
            }
        }
    }
}

/** The top of a session screen: back, a small centred label, close. */
@Composable
internal fun SessionBar(label: String, onBack: () -> Unit, onClose: () -> Unit) {
    val c = AppTheme.colors
    Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 20.dp, top = SocialTop, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        SocialBackButton(onBack)
        Text(
            label.upperInApp(), style = AppTheme.type.caption.copy(fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp), color = c.secondaryLabel,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
        )
        GlassRound(androidx.compose.material.icons.Icons.Rounded.Close, com.enes.liquidtube.ui.theme.tr("Close", "Kapat"), onClick = onClose)
    }
}

@file:OptIn(ExperimentalSharedTransitionApi::class)

package com.enes.liquidtube.ui.navigation

import androidx.compose.foundation.layout.requiredSize
import androidx.compose.material.icons.rounded.Podcasts
import androidx.activity.OnBackPressedDispatcher
import androidx.activity.OnBackPressedDispatcherOwner
import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitTouchSlopOrCancellation
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.zIndex
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.enes.liquidtube.playback.LocalPlayerConnection
import com.enes.liquidtube.playback.PlayerConnection
import com.enes.liquidtube.ui.account.AccountScreen
import com.enes.liquidtube.ui.account.LoginScreen
import com.enes.liquidtube.ui.browse.BrowseScreen
import com.enes.liquidtube.ui.collection.CollectionScreen
import com.enes.liquidtube.ui.components.LocalBottomInset
import com.enes.liquidtube.ui.components.LocalMenus
import com.enes.liquidtube.ui.components.LocalNavActions
import com.enes.liquidtube.ui.components.LocalOverlay
import com.enes.liquidtube.ui.components.MenuFactory
import com.enes.liquidtube.ui.components.MiniPlayer
import com.enes.liquidtube.ui.components.NavActions
import com.enes.liquidtube.ui.components.OverlayController
import com.enes.liquidtube.ui.components.OverlayHost
import com.enes.liquidtube.ui.components.bounceClick
import com.enes.liquidtube.ui.components.isLandscape
import com.enes.liquidtube.ui.components.isTablet
import com.enes.liquidtube.ui.glass.GlassBackdrop
import com.enes.liquidtube.ui.glass.glassSource
import com.enes.liquidtube.ui.glass.liquidGlass
import com.enes.liquidtube.ui.glass.rememberGlassBackdrop
import com.enes.liquidtube.ui.home.HomeScreen
import com.enes.liquidtube.ui.library.LibraryGridScreen
import com.enes.liquidtube.ui.library.LibraryScreen
import com.enes.liquidtube.ui.library.SongListScreen
import com.enes.liquidtube.ui.player.NowPlayingScreen
import com.enes.liquidtube.ui.radio.RadioScreen
import com.enes.liquidtube.ui.search.SearchScreen
import com.enes.liquidtube.ui.theme.AppTheme
import com.enes.liquidtube.ui.theme.chromeGlass
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first
import kotlin.math.abs
import com.enes.liquidtube.ui.theme.tr
import kotlin.math.roundToInt

private enum class Tab(val icon: ImageVector) {
    Home(Icons.Rounded.Home),
    New(Icons.Rounded.GridView),
    Radio(Icons.Rounded.Sensors),
    Podcasts(Icons.Rounded.Podcasts),
    Library(Icons.Rounded.LibraryMusic),
    Search(Icons.Rounded.Search);

        fun label(): String = when (this) {
        Home -> tr("Home", "Anasayfa")   // one word fits its slot in the tab bar
        New -> tr("New", "Yeni")
        Radio -> tr("Radio", "Radyo")
        Podcasts -> tr("Podcasts", "Podcast")
        Library -> tr("Library", "Kitaplık")
        Search -> tr("Search", "Ara")
    }
}

/**
 * Whether every tab name fits on one line in [room]. If any doesn't (a small screen, large text,
 * a long language) the bar shows icons only: all names or none, never broken or shrunk.
 */
@Composable
private fun labelsFit(room: androidx.compose.ui.unit.Dp, size: Float): Boolean {
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val style = AppTheme.type.caption2.copy(fontSize = size.sp, fontWeight = FontWeight.SemiBold)
    val density = androidx.compose.ui.platform.LocalDensity.current
    val names = BAR_TABS.map { it.label() }
    return remember(room, style, density, names) {
        val most = with(density) { (room - 2.dp).toPx() }
        names.all { measurer.measure(it, style, softWrap = false, maxLines = 1).size.width <= most }
    }
}

/** Tabs shown inside the capsule; Search has its own round button. */
private val BAR_TABS = Tab.entries.filter { it != Tab.Search }
private const val ROOT = "root"

private val BarHeight = 66.dp      // expanded tab bar / search button
private val CompactHeight = 56.dp  // minimized row: tab circle, mini-player, search
private val MiniHeight = 60.dp     // mini-player above the expanded bar
private val ChromeGap = 10.dp
private val ChromeMargin = 18.dp

private val RailWidth = 68.dp       // landscape: vertical tab rail / search button
private val RailItem = 58.dp        // one tab in the rail
private val RailMargin = 14.dp
private val LandMiniHeight = 58.dp

/** Sizes of the landscape rail for the height there is: [item] per tab, the Search button and the gap between. */
internal data class RailFit(val item: Dp, val search: Dp, val gap: Dp)

internal fun railFit(height: Dp, tabs: Int): RailFit {
    val full = RailItem * tabs + 8.dp + ChromeGap + RailWidth
    if (height >= full) return RailFit(RailItem, RailWidth, ChromeGap)
    val gap = 8.dp
    val search = 52.dp.coerceAtLeast(minOf(RailWidth, height * 0.17f))
    val item = ((height - search - gap - 8.dp) / tabs).coerceIn(36.dp, RailItem)
    return RailFit(item, search, gap)
}

// Tablets in portrait: the mini-player + tab bar would otherwise stretch the whole width and
// look stranded. Cap them to this and let the parent center them, like a phone-sized island.
private val TabletChromeWidth = 540.dp

private val PushEasing = com.enes.liquidtube.ui.theme.Motion.PushEasing
/** How long after Home has drawn the other tabs are built (see AppScaffold). */
internal const val TAB_WARM_DELAY_MS = 400L
private val TabSpring = spring<Float>(dampingRatio = 0.94f, stiffness = 340f)

@Composable
fun AppScaffold(connection: PlayerConnection) {
    val backdrop = rememberGlassBackdrop()
    val screenBackdrop = rememberGlassBackdrop() // everything, for menus and sheets
    val current by connection.current.collectAsStateWithLifecycle()
    var nowPlayingOpen by rememberSaveable { mutableStateOf(false) }
    var minimized by remember { mutableStateOf(false) }
    val c = AppTheme.colors
    val scope = rememberCoroutineScope()

    // Each tab is a page with its own navigation stack, like iOS.
    val pagerState = rememberPagerState { Tab.entries.size }
    // Cold start: only the open tab is built first. The other tabs are built once Home has drawn (or after a few
    // seconds at most) and the main thread has had a moment, so switching tabs stays instant afterwards.
    var beyondPages by rememberSaveable { mutableStateOf(0) }
    LaunchedEffect(Unit) {
        if (beyondPages > 0) return@LaunchedEffect
        androidx.compose.runtime.withFrameNanos { }
        androidx.compose.runtime.withFrameNanos { }
        kotlinx.coroutines.withTimeoutOrNull(4_000) { com.enes.liquidtube.ui.launch.Startup.home.first { it } }
        kotlinx.coroutines.delay(TAB_WARM_DELAY_MS)
        beyondPages = Tab.entries.size
    }
    val controllers = Tab.entries.map { rememberNavController() }
    val currentController = controllers[pagerState.currentPage]
    val currentEntry by currentController.currentBackStackEntryAsState()
    val atRoot = currentEntry == null || currentEntry?.destination?.route == ROOT

    LaunchedEffect(pagerState) { snapshotFlow { pagerState.currentPage }.collect { minimized = false } }
    LaunchedEffect(current) { if (current == null) minimized = false }

    fun selectTab(index: Int) {
        if (index == pagerState.currentPage) {
            controllers[index].popBackStack(ROOT, inclusive = false)
        } else {
            scope.launch {
                // A critically-damped spring sweeps through the tabs in between, so the
                // direction always reads right; long jumps travel faster, not longer.
                pagerState.animateScrollToPage(index, animationSpec = TabSpring)
            }
        }
    }

    val scrollConnection = remember(current) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (current == null) {
                    minimized = false
                    return Offset.Zero
                }
                if (available.y < -8f) minimized = true
                else if (available.y > 8f) minimized = false
                return Offset.Zero
            }
        }
    }

    val navInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val statusInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val hasSong = (current != null) || com.enes.liquidtube.sync.controlledDevice() != null
    val landscape = isLandscape()
    // Landscape: the tabs move to a vertical rail on the left; the mini-player floats bottom-right.
    val sideInsets = WindowInsets.displayCutout.union(WindowInsets.navigationBars).asPaddingValues()
    val startInset = sideInsets.calculateStartPadding(LayoutDirection.Ltr)
    val endInset = sideInsets.calculateEndPadding(LayoutDirection.Ltr)
    val railSpace = startInset + RailMargin + RailWidth + 4.dp
    val bottomInset = if (landscape) {
        navInset + (if (hasSong) LandMiniHeight + 10.dp else 0.dp) + 28.dp
    } else {
        navInset + 8.dp + BarHeight + (if (hasSong) MiniHeight + ChromeGap else 0.dp) + 40.dp
    }

    val navActions = remember(controllers) {
        NavActions(
            openCollection = { id -> controllers[pagerState.currentPage].navigate("collection/$id") },
            openAccount = { controllers[pagerState.currentPage].navigate("account") { launchSingleTop = true } },
            openSection = { ref, title ->
                val e = { v: String -> android.net.Uri.encode(v) }
                controllers[pagerState.currentPage].navigate("section/${e(ref.browseId)}?params=${e(ref.params.orEmpty())}&title=${e(title)}")
            },
            openAddSongs = { id, title ->
                val e = { v: String -> android.net.Uri.encode(v) }
                controllers[pagerState.currentPage].navigate("playlist-add/${e(id.removePrefix("VL"))}?title=${e(title)}")
            },
        )
    }
    // Opened from a notification: go to that album/single.
    LaunchedEffect(Unit) {
        PendingNav.collection.collect { id ->
            if (id != null) {
                nowPlayingOpen = false
                navActions.openCollection(id)
                PendingNav.collection.value = null
            }
        }
    }
    // A page of Settings asked for from outside the app's pages (the Friends dialog's Sign In): opened in the open tab.
    LaunchedEffect(Unit) {
        PendingNav.settings.collect { route ->
            if (route != null) {
                nowPlayingOpen = false
                controllers[pagerState.currentPage].navigate(route) { launchSingleTop = true }
                PendingNav.settings.value = null
            }
        }
    }
    // A shared playlist (from a link, or opened from the Library) is a page of its own.
    LaunchedEffect(Unit) {
        PendingNav.link.collect { link ->
            if (link != null && link.first == "together") {
                nowPlayingOpen = false
                controllers[pagerState.currentPage].navigate("liquid-playlist/${android.net.Uri.encode(link.second)}")
                PendingNav.link.value = null
            }
            // A radio station or a list of them is a page too, so the bottom pills stay under it.
            if (link != null && (link.first == "station" || link.first == "stations")) {
                nowPlayingOpen = false
                controllers[pagerState.currentPage].navigate((if (link.first == "station") "radio-station/" else "radio-stations/") + android.net.Uri.encode(link.second))
                PendingNav.link.value = null
            }
        }
    }
    // A "Play in LiquidTube" link of a kind this version doesn't know: the app's Home.
    LaunchedEffect(Unit) {
        PendingNav.openHome.collect { go ->
            if (go) {
                nowPlayingOpen = false
                pagerState.animateScrollToPage(Tab.Home.ordinal, animationSpec = TabSpring)
                PendingNav.openHome.value = false
            }
        }
    }
    // App-icon shortcut: jump to the Search tab.
    LaunchedEffect(Unit) {
        PendingNav.openSearch.collect { go ->
            if (go) {
                nowPlayingOpen = false
                pagerState.animateScrollToPage(Tab.Search.ordinal, animationSpec = TabSpring)
                PendingNav.openSearch.value = false
            }
        }
    }
    val overlay = remember { OverlayController() }
    val account = com.enes.liquidtube.sync.rememberServerSync()
    val menus = remember(navActions, overlay) { MenuFactory(connection, navActions, overlay) { account.status.value.signedIn } }

    // "Play in LiquidTube" (a link from LiquidSurf): songs and episodes play now, a station plays live,
    // the rest open their page. Waits here from a cold start until the app is up.
    val linkContext = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(Unit) {
        PendingNav.play.collect { link ->
            if (link == null) return@collect
            PendingNav.play.value = null
            val page = link.browseId
            if (page != null) {
                nowPlayingOpen = false
                navActions.openCollection(page)
                return@collect
            }
            val start = {
                scope.launch {
                    val ok = when (link.kind) {
                        com.enes.liquidtube.data.PlayLink.Kind.STATION -> {
                            val station = com.enes.liquidtube.data.RadioLive.favorites.value.firstOrNull { it.id == link.id }
                                ?: com.enes.liquidtube.data.RadioApi.station(link.id)
                            station?.let { connection.playLive(it) } != null
                        }
                        else -> {
                            val song = connection.songForLink(link.id, episode = link.kind == com.enes.liquidtube.data.PlayLink.Kind.EPISODE)
                            song?.let { connection.playNow(it) } != null
                        }
                    }
                    android.widget.Toast.makeText(
                        linkContext,
                        if (ok) tr("Playing from LiquidSurf", "LiquidSurf'ten çalınıyor")
                        else tr("Couldn't play this link", "Bu bağlantı çalınamadı"),
                        android.widget.Toast.LENGTH_SHORT,
                    ).show()
                }
                Unit
            }
            // Never take someone out of a group session they follow without asking.
            if (account.group.value?.status == "following") {
                com.enes.liquidtube.ui.components.Confirm.ask(
                    tr("Leave the group session?", "Grup oturumundan ayrılınsın mı?"),
                    tr("Leave the group session to play this?", "Bunu çalmak için grup oturumundan ayrılınsın mı?"),
                    tr("Leave and Play", "Ayrıl ve Çal"),
                ) { start() }
            } else start()
        }
    }

    // Each tab's NavHost gets its own back dispatcher. The system back gesture is forwarded
    // (with its progress) to the visible tab only, so the page follows your finger.
    val lifecycleOwner = LocalLifecycleOwner.current
    val tabBack = remember(lifecycleOwner) {
        Tab.entries.map {
            object : OnBackPressedDispatcherOwner {
                override val onBackPressedDispatcher = OnBackPressedDispatcher()
                override val lifecycle: Lifecycle get() = lifecycleOwner.lifecycle
            }
        }
    }

    CompositionLocalProvider(
        LocalPlayerConnection provides connection,
        LocalBottomInset provides bottomInset,
        LocalNavActions provides navActions,
        com.enes.liquidtube.ui.components.LocalRowStates provides com.enes.liquidtube.ui.components.rememberRowStates(connection),
        LocalOverlay provides overlay,
        LocalMenus provides menus,
    ) {
        SharedTransitionLayout(Modifier.fillMaxSize()) {
          Box(Modifier.fillMaxSize().pageBackground()) {
            // "Update available" sheet; shows itself when a newer LiquidTube is out.
            com.enes.liquidtube.ui.components.UpdateSheet()
            // "Send a report?" after a crash.
            com.enes.liquidtube.ui.components.CrashReportSheet()
            // First-launch walkthrough, over everything else, once per install.
            val onboardingSeen by connection.settings.onboardingSeen.collectAsStateWithLifecycle()
            // Once, after an update: what's new (after the welcome tour, if that shows too).
            if (onboardingSeen) {
                val newsContext = androidx.compose.ui.platform.LocalContext.current
                androidx.compose.runtime.LaunchedEffect(Unit) { com.enes.liquidtube.ui.help.WhatsNew.check(newsContext) }
                if (com.enes.liquidtube.ui.help.WhatsNew.show) {
                    Box(Modifier.fillMaxSize().zIndex(49f)) { com.enes.liquidtube.ui.help.WhatsNewScreen() }
                }
            }
            if (!onboardingSeen) {
                Box(Modifier.fillMaxSize().zIndex(50f)) {
                    com.enes.liquidtube.ui.onboarding.OnboardingFlow(onDone = { connection.settings.setOnboardingSeen() })
                }
            }
            // The whole screen is recorded for menus/sheets to blur only while one is open:
            // drawing through a recorded layer degrades Now Playing's progressive blur.
            Box(
                Modifier
                    .fillMaxSize()
                    .then(if (overlay.isActive) Modifier.glassSource(screenBackdrop, c.background) else Modifier),
            ) {
                // Each tab page. Upright the pages slide sideways; in landscape they move up and
                // down, the same direction as the tab rail.
                val tabPage: @Composable androidx.compose.foundation.pager.PagerScope.(Int) -> Unit = { page ->
                    Box(
                        Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                // Tab switch: pages travel side by side (stacked in landscape,
                                // following the rail) as rounded cards that shrink and dim
                                // slightly in flight, then settle full-bleed.
                                val offset = (pagerState.currentPage - page) + pagerState.currentPageOffsetFraction
                                val d = abs(offset).coerceAtMost(1f)
                                val inFlight = (d * 2f).coerceAtMost(1f) * (1f - (d - 0.5f).coerceAtLeast(0f))
                                val s = 1f - 0.07f * (d * 2f).coerceAtMost(1f)
                                scaleX = s
                                scaleY = s
                                alpha = 1f - 0.4f * d
                                if (d > 0.001f) {
                                    shape = RoundedCornerShape((34f * inFlight.coerceAtLeast(0.6f)).dp)
                                    clip = true
                                } else {
                                    clip = false
                                }
                            },
                    ) {
                        // Only the open tab, and only while Now Playing does not cover it, runs endless animations: a page beside
                        // it (kept composed for instant switching) would otherwise redraw unseen, and the glass with it.
                        val pageActive by remember(page) { androidx.compose.runtime.derivedStateOf { pagerState.currentPage == page && !nowPlayingOpen } }
                        CompositionLocalProvider(LocalOnBackPressedDispatcherOwner provides tabBack[page], com.enes.liquidtube.ui.components.LocalPageActive provides pageActive) {
                            TabNavHost(Tab.entries[page], controllers[page])
                        }
                    }
                }
                if (landscape) {
                    androidx.compose.foundation.pager.VerticalPager(
                    state = pagerState,
                    userScrollEnabled = false,
                    beyondViewportPageCount = beyondPages,
                    key = { it },
                    modifier = Modifier
                        .fillMaxSize()
                        // Under a social page (the link dialog) the pages sit a quarter to the left, as under any page.
                        .graphicsLayer { translationX = com.enes.liquidtube.sync.SocialBack.underShift(size.width, com.enes.liquidtube.sync.SocialBack.under.floatValue) }
                        .then(if (landscape) Modifier.padding(start = railSpace, end = endInset) else Modifier)
                        .nestedScroll(scrollConnection)
                        .glassSource(backdrop, c.background),
                        pageContent = tabPage,
                    )
                } else {
                    HorizontalPager(
                    state = pagerState,
                    userScrollEnabled = false,
                    beyondViewportPageCount = beyondPages,
                    key = { it },
                    modifier = Modifier
                        .fillMaxSize()
                        // Under a social page (the link dialog) the pages sit a quarter to the left, as under any page.
                        .graphicsLayer { translationX = com.enes.liquidtube.sync.SocialBack.underShift(size.width, com.enes.liquidtube.sync.SocialBack.under.floatValue) }
                        .then(if (landscape) Modifier.padding(start = railSpace, end = endInset) else Modifier)
                        .nestedScroll(scrollConnection)
                        .glassSource(backdrop, c.background),
                        pageContent = tabPage,
                    )
                }

                // Scroll-edge effects: content dissolves under the status bar and behind the chrome.
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(statusInset + 22.dp)
                        .background(Brush.verticalGradient(listOf(c.background, c.background.copy(alpha = 0.85f), Color.Transparent))),
                )
                Box(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(navInset + if (landscape) 70.dp else 110.dp)
                        .background(Brush.verticalGradient(listOf(Color.Transparent, c.background.copy(alpha = 0.35f), c.background.copy(alpha = 0.6f)))),
                )

                AnimatedContent(
                    targetState = nowPlayingOpen && hasSong,
                    modifier = Modifier.fillMaxSize(),
                    transitionSpec = { fadeIn(tween(260)) togetherWith fadeOut(tween(260)) },
                    label = "nowPlaying",
                ) { open ->
                    // A finite morph on the app's page timing: a spring this soft kept the shared transition running for most of a
                    // second after opening, and while it ran the cover was drawn in the overlay, apart from a swipe on the sheet.
                    val boundsSpec = tween<Rect>(400, easing = PushEasing)
                    val container = Modifier.sharedBounds(
                        rememberSharedContentState("np-container"),
                        animatedVisibilityScope = this@AnimatedContent,
                        boundsTransform = { _, _ -> boundsSpec },
                        clipInOverlayDuringTransition = OverlayClip(RoundedCornerShape(30.dp)),
                    )
                    val art = Modifier.sharedElement(
                        rememberSharedContentState("np-art"),
                        animatedVisibilityScope = this@AnimatedContent,
                        boundsTransform = { _, _ -> boundsSpec },
                    )
                    if (open) {
                        NowPlayingScreen(
                            connection = connection,
                            onCollapse = { nowPlayingOpen = false },
                            containerModifier = container,
                            artModifier = art,
                            shown = this@AnimatedContent.transition.targetState == androidx.compose.animation.EnterExitState.Visible,
                        )
                    } else if (landscape) {
                        SideChrome(
                            pagerState = pagerState,
                            backdrop = backdrop,
                            connection = connection,
                            hasSong = hasSong,
                            minimized = minimized,
                            onSelect = ::selectTab,
                            onPreview = { index ->
                                scope.launch { pagerState.animateScrollToPage(index, animationSpec = TabSpring) }
                            },
                            onOpenPlayer = { nowPlayingOpen = true },
                            miniModifier = container,
                            miniArtModifier = art,
                        )
                    } else {
                        BottomChrome(
                            pagerState = pagerState,
                            backdrop = backdrop,
                            connection = connection,
                            hasSong = hasSong,
                            minimized = minimized,
                            onSelect = ::selectTab,
                            onPreview = { index ->
                                scope.launch { pagerState.animateScrollToPage(index, animationSpec = TabSpring) }
                            },
                            onExpandBar = { minimized = false },
                            onOpenPlayer = { nowPlayingOpen = true },
                            miniModifier = container,
                            miniArtModifier = art,
                        )
                    }
                }
            }

            OverlayHost(overlay, connection, screenBackdrop)
          }
        }
    }

    // Menus, sheets and dialogs take back first (their own handlers live in OverlayHost).
    val free = !nowPlayingOpen && !overlay.isActive
    BackHandler(enabled = nowPlayingOpen && !overlay.isActive) { nowPlayingOpen = false }
    BackHandler(enabled = free && atRoot && pagerState.currentPage != 0) { selectTab(0) }
    PredictiveBackHandler(enabled = free && !atRoot) { progress ->
        val dispatcher = tabBack[pagerState.currentPage].onBackPressedDispatcher
        var started = false
        try {
            progress.collect { event ->
                if (!started) {
                    dispatcher.dispatchOnBackStarted(event)
                    started = true
                } else {
                    dispatcher.dispatchOnBackProgressed(event)
                }
            }
            dispatcher.onBackPressed()
        } catch (e: kotlinx.coroutines.CancellationException) {
            if (started) dispatcher.dispatchOnBackCancelled()
            throw e
        }
    }
}

// --------------------------------------------------------------- per-tab nav

@Composable
private fun TabNavHost(tab: Tab, controller: NavHostController) {
    NavHost(
        navController = controller,
        startDestination = ROOT,
        modifier = Modifier.fillMaxSize(),
        enterTransition = { slideInHorizontally(tween(400, easing = PushEasing)) { it } },
        // No fading of the page underneath: half see-through it looked washed out while a back swipe
        // held it there, then snapped to full strength on release.
        exitTransition = { slideOutHorizontally(tween(400, easing = PushEasing)) { -it / 4 } },
        popEnterTransition = { slideInHorizontally(tween(400, easing = PushEasing)) { -it / 4 } },
        popExitTransition = { slideOutHorizontally(tween(400, easing = PushEasing)) { it } },
    ) {
        composable(ROOT) {
          Page {
            when (tab) {
                Tab.Home -> HomeScreen()
                Tab.New -> BrowseScreen()
                Tab.Radio -> RadioScreen()
                Tab.Podcasts -> com.enes.liquidtube.ui.library.PodcastsScreen()
                Tab.Library -> LibraryScreen(
                    onOpenList = { kind -> controller.navigate(if (kind == "replay") "replay" else "library/songs/$kind") },
                    onOpenLibrary = { kind -> controller.navigate("library/grid/$kind") },
                )
                Tab.Search -> SearchScreen(onShowMoreHistory = { controller.navigate("search/history") })
            }
          }
        }
        composable("search/history") {
            Page {
                com.enes.liquidtube.ui.search.SearchHistoryScreen(
                    onBack = { controller.popBackStack() },
                    onRun = { controller.popBackStack() },
                )
            }
        }
        composable("library/songs/{kind}") { entry ->
            Page { SongListScreen(kind = entry.arguments?.getString("kind") ?: "recents", onBack = { controller.popBackStack() }) }
        }
        composable("replay") {
            Page { com.enes.liquidtube.ui.library.ReplayScreen(onBack = { controller.popBackStack() }) }
        }
        composable("library/grid/{kind}") {
            Page { LibraryGridScreen(onBack = { controller.popBackStack() }) }
        }
        composable(
            "section/{browseId}?params={params}&title={title}",
            arguments = listOf(
                androidx.navigation.navArgument("params") { defaultValue = "" },
                androidx.navigation.navArgument("title") { defaultValue = "" },
            ),
        ) {
            Page { com.enes.liquidtube.ui.collection.SectionScreen(onBack = { controller.popBackStack() }) }
        }
        composable(
            "playlist-add/{playlistId}?title={title}",
            arguments = listOf(androidx.navigation.navArgument("title") { defaultValue = "" }),
        ) {
            Page { com.enes.liquidtube.ui.collection.AddSongsScreen(onBack = { controller.popBackStack() }) }
        }
        composable("radio-station/{id}") { entry ->
            val id = entry.arguments?.getString("id").orEmpty()
            val connection = com.enes.liquidtube.playback.LocalPlayerConnection.current
            if (connection != null) Page { com.enes.liquidtube.ui.radio.StationPage(id, connection) { controller.popBackStack() } }
        }
        composable("radio-stations/{kind}") { entry ->
            val kind = entry.arguments?.getString("kind").orEmpty()
            val connection = com.enes.liquidtube.playback.LocalPlayerConnection.current
            if (connection != null) Page { com.enes.liquidtube.ui.radio.StationList(kind, connection) { controller.popBackStack() } }
        }
        composable("liquid-playlist/{id}") { entry ->
            val id = entry.arguments?.getString("id").orEmpty()
            Page { com.enes.liquidtube.ui.collection.LiquidPlaylistScreen(id) { controller.popBackStack() } }
        }
        composable("collection/{browseId}") { entry ->
            val id = entry.arguments?.getString("browseId").orEmpty()
            Page {
                if (id.startsWith("MPSP")) com.enes.liquidtube.ui.collection.PodcastScreen(id) { controller.popBackStack() }
                else CollectionScreen(onBack = { controller.popBackStack() })
            }
        }
        composable("account") {
            Page {
                com.enes.liquidtube.ui.account.AccountScreen(
                    onBack = { controller.popBackStack() },
                    onSignIn = { controller.navigate("login") },
                    onOpen = { route -> controller.navigate(route) },
                )
            }
        }
        composable(com.enes.liquidtube.ui.account.SettingsRoute.ACCOUNT) {
            Page { com.enes.liquidtube.ui.account.LiquidAccountScreen(onBack = { controller.popBackStack() }) }
        }
        composable(com.enes.liquidtube.ui.account.SettingsRoute.YOUTUBE) {
            Page {
                com.enes.liquidtube.ui.account.YouTubeAccountScreen(
                    onBack = { controller.popBackStack() }, onSignIn = { controller.navigate("login") },
                )
            }
        }
        composable(com.enes.liquidtube.ui.account.SettingsRoute.HELP) {
            Page {
                com.enes.liquidtube.ui.account.HelpScreen(
                    onBack = { controller.popBackStack() },
                    onGuide = { controller.navigate(com.enes.liquidtube.ui.account.SettingsRoute.GUIDE) },
                )
            }
        }
        composable(com.enes.liquidtube.ui.account.SettingsRoute.GUIDE) {
            Page { com.enes.liquidtube.ui.account.GestureGuideScreen(onBack = { controller.popBackStack() }) }
        }
        composable(com.enes.liquidtube.ui.account.SettingsRoute.PLAYBACK) {
            Page { com.enes.liquidtube.ui.account.PlaybackSettingsScreen(onBack = { controller.popBackStack() }) }
        }
        composable(com.enes.liquidtube.ui.account.SettingsRoute.LYRICS) {
            Page { com.enes.liquidtube.ui.account.LyricsSettingsScreen(onBack = { controller.popBackStack() }) }
        }
        composable(com.enes.liquidtube.ui.account.SettingsRoute.DOWNLOADS) {
            Page { com.enes.liquidtube.ui.account.DownloadsSettingsScreen(onBack = { controller.popBackStack() }) }
        }
        composable(com.enes.liquidtube.ui.account.SettingsRoute.APPEARANCE) {
            Page { com.enes.liquidtube.ui.account.AppearanceSettingsScreen(onBack = { controller.popBackStack() }) }
        }
        composable(com.enes.liquidtube.ui.account.SettingsRoute.GENERAL) {
            Page { com.enes.liquidtube.ui.account.GeneralSettingsScreen(onBack = { controller.popBackStack() }) }
        }
        composable(com.enes.liquidtube.ui.account.SettingsRoute.LANGUAGE) {
            Page { com.enes.liquidtube.ui.account.LanguageSettingsScreen(onBack = { controller.popBackStack() }) }
        }
        composable(com.enes.liquidtube.ui.account.SettingsRoute.ABOUT) {
            Page { com.enes.liquidtube.ui.account.AboutSettingsScreen(onBack = { controller.popBackStack() }) }
        }
        composable(com.enes.liquidtube.ui.account.SettingsRoute.BACKUP) {
            Page { com.enes.liquidtube.ui.account.BackupSettingsScreen(onBack = { controller.popBackStack() }) }
        }
        composable(com.enes.liquidtube.ui.account.SettingsRoute.IMPORT) {
            Page {
                com.enes.liquidtube.ui.account.ImportScreen(
                    onBack = { controller.popBackStack() },
                    onOpenCollection = { id -> controller.navigate("collection/$id") },
                    onSignIn = { controller.navigate("login") },
                )
            }
        }
        composable("login") {
            Page { LoginScreen(onDone = { controller.popBackStack() }) }
        }
    }
}

/**
 * Every navigation destination is opaque: while a page slides away (back swipe), the
 * page underneath must not show through it.
 */
@Composable
private fun Page(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().pageBackground()) { content() }
}

/** The theme's background with the account's wash on it. Still opaque. */
@Composable
internal fun Modifier.pageBackground(): Modifier {
    val c = AppTheme.colors
    val id = com.enes.liquidtube.ui.theme.LocalWash.current
    val fade = com.enes.liquidtube.ui.theme.LocalWashFade.current
    val bg = c.background
    val accent = c.accent
    fun find(wid: String?) = com.enes.liquidtube.ui.theme.Backgrounds.list.firstOrNull { it.id == wid }
    val target = find(fade?.to ?: id)
    val before = find(fade?.from)
    // Judged by the background itself, so it follows whichever theme is showing.
    val dark = bg.red + bg.green + bg.blue < 1.5f
    fun androidx.compose.ui.graphics.drawscope.DrawScope.wash(w: com.enes.liquidtube.ui.theme.Wash?) {
        drawRect(w?.let { com.enes.liquidtube.ui.theme.Backgrounds.base(it, bg, dark) } ?: bg)
        if (w != null) with(com.enes.liquidtube.ui.theme.Backgrounds) { paint(w, accent, dark) }
    }
    // Cut off at the page's own edges: the glows are circles bigger than the screen, and a page sliding away
    // (a back swipe) is drawn on top of the one under it, so its glow would wash over the whole screen until it left.
    // A new background crossfades in over the old one (progress read while drawing: no recomposition per frame).
    return drawBehind {
        clipRect {
            val p = fade?.progress?.invoke() ?: 1f
            if (p >= 1f || fade == null) wash(target)
            else {
                wash(before)
                drawContext.canvas.saveLayer(androidx.compose.ui.geometry.Rect(Offset.Zero, size), androidx.compose.ui.graphics.Paint().apply { alpha = p })
                wash(target)
                drawContext.canvas.restore()
            }
        }
    }
}

// ----------------------------------------------------------------- chrome

@Composable
private fun BottomChrome(
    pagerState: PagerState,
    backdrop: GlassBackdrop,
    connection: PlayerConnection,
    hasSong: Boolean,
    minimized: Boolean,
    onSelect: (Int) -> Unit,
    onPreview: (Int) -> Unit,
    onExpandBar: () -> Unit,
    onOpenPlayer: () -> Unit,
    miniModifier: Modifier,
    miniArtModifier: Modifier,
) {
    val tablet = isTablet()
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        BoxWithConstraints(
            Modifier
                // widthIn must come before fillMaxWidth, or fillMaxWidth pins the width to the
                // full screen first and the cap never takes effect.
                .then(if (tablet) Modifier.widthIn(max = TabletChromeWidth) else Modifier)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(start = ChromeMargin, end = ChromeMargin, bottom = 6.dp),
        ) {
            val width = maxWidth
            val spring = spring<Dp>(dampingRatio = 0.8f, stiffness = 420f)
            val rowHeight by animateDpAsState(if (minimized) CompactHeight else BarHeight, spring, label = "rowH")
            val tabWidth by animateDpAsState(if (minimized) CompactHeight else width - BarHeight - ChromeGap, spring, label = "tabW")
            val miniX by animateDpAsState(if (minimized) CompactHeight + ChromeGap else 0.dp, spring, label = "miniX")
            val miniW by animateDpAsState(if (minimized) width - (CompactHeight + ChromeGap) * 2 else width, spring, label = "miniW")
            val miniH by animateDpAsState(if (minimized) CompactHeight else MiniHeight, spring, label = "miniH")
            val totalHeight = BarHeight + if (hasSong) MiniHeight + ChromeGap else 0.dp
            val miniY by animateDpAsState(if (minimized) totalHeight - CompactHeight else 0.dp, spring, label = "miniY")

            Box(Modifier.fillMaxWidth().height(totalHeight)) {
                AnimatedVisibility(
                    visible = hasSong,
                    enter = fadeIn() + scaleIn(initialScale = 0.9f),
                    exit = fadeOut() + scaleOut(targetScale = 0.9f),
                    // The chrome's sizes and places are read while laying out, not composing: the minimize spring then
                    // moves things every frame without recomposing the whole bar.
                    modifier = Modifier.offset { IntOffset(miniX.roundToPx(), miniY.roundToPx()) },
                ) {
                    MiniPlayer(
                        connection = connection,
                        backdrop = backdrop,
                        onExpand = onOpenPlayer,
                        modifier = miniModifier.animatedSize({ miniW }, { miniH }),
                        artModifier = miniArtModifier,
                        compact = minimized,
                    )
                }

                GlassTabBar(
                    backdrop = backdrop,
                    pagerState = pagerState,
                    compact = minimized,
                    onSelect = onSelect,
                    onPreview = onPreview,
                    onExpand = onExpandBar,
                    modifier = Modifier.align(Alignment.BottomStart).animatedSize({ tabWidth }, { rowHeight }),
                )

                GlassCircleButton(
                    backdrop = backdrop,
                    icon = Icons.Rounded.Search,
                    description = "Search",
                    selected = pagerState.targetPage == Tab.Search.ordinal,
                    onClick = { onSelect(Tab.Search.ordinal) },
                    modifier = Modifier.align(Alignment.BottomEnd).animatedSize({ rowHeight }, { rowHeight }),
                )
            }
        }
    }
}

@Composable
private fun GlassTabBar(
    backdrop: GlassBackdrop,
    pagerState: PagerState,
    compact: Boolean,
    onSelect: (Int) -> Unit,
    onPreview: (Int) -> Unit,
    onExpand: () -> Unit,
    modifier: Modifier,
) {
    val c = AppTheme.colors
    var lift by remember { mutableFloatStateOf(0f) }
    Box(
        modifier
            .graphicsLayer {
                val s = 1f + 0.035f * lift
                scaleX = s
                scaleY = s
            }
            .shadow(24.dp, CircleShape, ambientColor = Color.Black.copy(alpha = 0.3f), spotColor = Color.Black.copy(alpha = 0.35f), clip = false)
            .liquidGlass(backdrop, chromeGlass(c.isDark)),
    ) {
        Crossfade(compact, animationSpec = tween(180), label = "tabCompact") { isCompact ->
            if (isCompact) {
                val tab = BAR_TABS.getOrNull(pagerState.currentPage) ?: Tab.Home
                Box(
                    Modifier.fillMaxSize().bounceClick(pressedScale = 0.88f, onClick = onExpand),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        tab.icon, tab.label(),
                        tint = if (pagerState.currentPage < BAR_TABS.size) c.accent else c.label,
                        modifier = Modifier.size(27.dp),
                    )
                }
            } else {
                TabRow(pagerState, onSelect, onPreview) { lift = it }
            }
        }
    }
}

/**
 * Tab row with the iOS 26 lens: tap to switch; press-and-hold (or swipe) lifts a
 * magnifying glass bubble you can slide across the tabs, and the pages follow live.
 */
@Composable
private fun TabRow(
    pagerState: PagerState,
    onSelect: (Int) -> Unit,
    onPreview: (Int) -> Unit,
    onLift: (Float) -> Unit,
) {
    val c = AppTheme.colors
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val select by rememberUpdatedState(onSelect)
    val preview by rememberUpdatedState(onPreview)

    BoxWithConstraints(Modifier.fillMaxSize().padding(4.dp)) {
        val count = BAR_TABS.size
        val itemWidth = maxWidth / count
        val itemPx = with(density) { itemWidth.toPx() }
        val named = labelsFit(itemWidth, 11f)
        val maxHeightHere = maxHeight
        val widthPx = itemPx * count

        var dragging by remember { mutableStateOf(false) }
        var dragX by remember { mutableFloatStateOf(0f) }
        var hovered by remember { mutableIntStateOf(-1) }

        val lift by animateFloatAsState(if (dragging) 1f else 0f, spring(dampingRatio = 0.55f, stiffness = 520f), label = "lift")
        LaunchedEffect(lift) { onLift(lift) }

        // The indicator rides the pager itself, so tabs, bar and pages move as one.
        val pagePos = pagerState.currentPage + pagerState.currentPageOffsetFraction
        val restCenter = (pagePos.coerceIn(0f, count - 1f) + 0.5f) * itemPx
        val center = if (dragging) dragX else restCenter
        val indicatorAlpha = if (dragging) 1f else (1f - (pagePos - (count - 1)).coerceIn(0f, 1f))

        fun indexAt(x: Float) = (x / itemPx).toInt().coerceIn(0, count - 1)

        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(count, itemPx) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val tapped = indexAt(down.position.x)
                        val outcome = withTimeoutOrNull(170L) {
                            awaitTouchSlopOrCancellation(down.id) { change, _ -> change.consume() } ?: TapUp
                        }
                        if (outcome === TapUp) {
                            select(tapped)
                            return@awaitEachGesture
                        }
                        // Lens mode: long press or swipe.
                        dragging = true
                        dragX = down.position.x.coerceIn(itemPx / 2, widthPx - itemPx / 2)
                        hovered = tapped
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        drag(down.id) { change ->
                            change.consume()
                            dragX = change.position.x.coerceIn(itemPx / 2, widthPx - itemPx / 2)
                            val idx = indexAt(change.position.x)
                            if (idx != hovered) {
                                hovered = idx
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                preview(idx)
                            }
                        }
                        val target = hovered
                        dragging = false
                        hovered = -1
                        select(target)
                    }
                },
        ) {
            // Glass lens / selection mark: always a true circle, reaching a little into the bar's
            // padding so a tab's name still sits inside it.
            val round = minOf(itemWidth, maxHeightHere) + 4.dp
            val lensPx = with(density) { round.toPx() }
            val dropPx = with(density) { ((maxHeightHere - round) / 2).toPx() }
            Box(
                Modifier
                    .offset { IntOffset((center - lensPx / 2).roundToInt(), dropPx.roundToInt()) }
                    // requiredSize: the circle may be taller than the row it rides on.
                    .requiredSize(round)
                    .graphicsLayer {
                        alpha = indicatorAlpha
                        scaleX = 1f + 0.27f * lift
                        scaleY = 1f + 0.27f * lift
                    }
                    .shadow((10 * lift).dp, CircleShape, ambientColor = Color.Black.copy(alpha = 0.3f), spotColor = Color.Black.copy(alpha = 0.3f))
                    .clip(CircleShape)
                    .background(
                        // A little stronger than before: over coloured pages (Radio's red) the accent label on a faint
                        // highlight was hard to read.
                        if (c.isDark) Color.White.copy(alpha = 0.22f + 0.08f * lift)
                        else Color.Black.copy(alpha = 0.11f - 0.04f * lift)
                    )
                    .border((0.8f * lift).dp, Color.White.copy(alpha = 0.6f * lift), CircleShape),
            )

            Row(Modifier.fillMaxSize()) {
                BAR_TABS.forEachIndexed { i, tab ->
                    val itemCenter = (i + 0.5f) * itemPx
                    val closeness = (1f - abs(center - itemCenter) / itemPx).coerceIn(0f, 1f)
                    val selected = if (dragging) i == hovered else abs(pagePos - i) < 0.5f
                    val tint = if (selected) c.accent else c.label
                    val magnify = 1f + 0.28f * lift * closeness
                    Column(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .graphicsLayer { scaleX = magnify; scaleY = magnify },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(tab.icon, tab.label(), tint = tint, modifier = Modifier.size(27.dp))
                        if (named) {
                            Spacer(Modifier.height(2.dp))
                            Text(tab.label(), style = AppTheme.type.caption2.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold), color = tint, maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        }
    }
}

private val TapUp = Any()

@Composable
private fun GlassCircleButton(
    backdrop: GlassBackdrop,
    icon: ImageVector,
    description: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier,
) {
    val c = AppTheme.colors
    Box(
        modifier
            .shadow(24.dp, CircleShape, ambientColor = Color.Black.copy(alpha = 0.3f), spotColor = Color.Black.copy(alpha = 0.35f))
            .liquidGlass(backdrop, chromeGlass(c.isDark))
            .bounceClick(pressedScale = 0.86f, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, description, tint = if (selected) c.accent else c.label, modifier = Modifier.size(28.dp))
    }
}

// ------------------------------------------------------------ landscape chrome

/**
 * Landscape chrome: the tab bar stands up as a glass rail on the left with Search under it,
 * and the mini-player floats in the bottom-right corner, so the content gets the full height.
 */
@Composable
private fun SideChrome(
    pagerState: PagerState,
    backdrop: GlassBackdrop,
    connection: PlayerConnection,
    hasSong: Boolean,
    minimized: Boolean,
    onSelect: (Int) -> Unit,
    onPreview: (Int) -> Unit,
    onOpenPlayer: () -> Unit,
    miniModifier: Modifier,
    miniArtModifier: Modifier,
) {
    Box(Modifier.fillMaxSize()) {
        BoxWithConstraints(
            Modifier
                .fillMaxHeight()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Start + WindowInsetsSides.Vertical))
                .padding(start = RailMargin, top = 8.dp, bottom = 8.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            // Short landscape screens (most phones) can't fit the rail at its full size: the tabs and the
            // Search button shrink together to the height there is, instead of being squeezed out of shape.
            val fit = railFit(maxHeight, BAR_TABS.size)
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(fit.gap),
            ) {
                GlassTabRail(
                    backdrop = backdrop,
                    pagerState = pagerState,
                    onSelect = onSelect,
                    onPreview = onPreview,
                    modifier = Modifier.width(RailWidth).height(fit.item * BAR_TABS.size + 8.dp),
                )
                GlassCircleButton(
                    backdrop = backdrop,
                    icon = Icons.Rounded.Search,
                    description = "Search",
                    selected = pagerState.targetPage == Tab.Search.ordinal,
                    onClick = { onSelect(Tab.Search.ordinal) },
                    modifier = Modifier.size(fit.search),
                )
            }
        }

        AnimatedVisibility(
            visible = hasSong,
            enter = fadeIn() + scaleIn(initialScale = 0.9f),
            exit = fadeOut() + scaleOut(targetScale = 0.9f),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.End + WindowInsetsSides.Bottom))
                .padding(end = 18.dp, bottom = 8.dp),
        ) {
            val spring = spring<Dp>(dampingRatio = 0.8f, stiffness = 420f)
            val width by animateDpAsState(if (minimized) 250.dp else 380.dp, spring, label = "landMiniW")
            MiniPlayer(
                connection = connection,
                backdrop = backdrop,
                onExpand = onOpenPlayer,
                modifier = miniModifier.width(width).height(LandMiniHeight),
                artModifier = miniArtModifier,
                compact = minimized,
            )
        }
    }
}

/** The tab bar stood on its side: same lens (press-and-hold, then slide), moving vertically. */
@Composable
private fun GlassTabRail(
    backdrop: GlassBackdrop,
    pagerState: PagerState,
    onSelect: (Int) -> Unit,
    onPreview: (Int) -> Unit,
    modifier: Modifier,
) {
    val c = AppTheme.colors
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val select by rememberUpdatedState(onSelect)
    val preview by rememberUpdatedState(onPreview)

    var dragging by remember { mutableStateOf(false) }
    val lift by animateFloatAsState(if (dragging) 1f else 0f, spring(dampingRatio = 0.55f, stiffness = 520f), label = "railLift")

    Box(
        modifier
            .graphicsLayer {
                val s = 1f + 0.035f * lift
                scaleX = s
                scaleY = s
            }
            .shadow(24.dp, CircleShape, ambientColor = Color.Black.copy(alpha = 0.3f), spotColor = Color.Black.copy(alpha = 0.35f), clip = false)
            .liquidGlass(backdrop, chromeGlass(c.isDark)),
    ) {
        BoxWithConstraints(Modifier.fillMaxSize().padding(4.dp)) {
            val count = BAR_TABS.size
            val itemHeight = maxHeight / count
            val itemPx = with(density) { itemHeight.toPx() }
            // Labels need room under the icon: on a short rail it shows icons only.
            val named = labelsFit(RailWidth - 8.dp, 10f) && itemHeight >= 46.dp
            val railWidthHere = maxWidth
            val heightPx = itemPx * count

            var dragY by remember { mutableFloatStateOf(0f) }
            var hovered by remember { mutableIntStateOf(-1) }

            val pagePos = pagerState.currentPage + pagerState.currentPageOffsetFraction
            val restCenter = (pagePos.coerceIn(0f, count - 1f) + 0.5f) * itemPx
            val center = if (dragging) dragY else restCenter
            val indicatorAlpha = if (dragging) 1f else (1f - (pagePos - (count - 1)).coerceIn(0f, 1f))

            fun indexAt(y: Float) = (y / itemPx).toInt().coerceIn(0, count - 1)

            Box(
                Modifier
                    .fillMaxSize()
                    .pointerInput(count, itemPx) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val tapped = indexAt(down.position.y)
                            val outcome = withTimeoutOrNull(170L) {
                                awaitTouchSlopOrCancellation(down.id) { change, _ -> change.consume() } ?: TapUp
                            }
                            if (outcome === TapUp) {
                                select(tapped)
                                return@awaitEachGesture
                            }
                            dragging = true
                            dragY = down.position.y.coerceIn(itemPx / 2, heightPx - itemPx / 2)
                            hovered = tapped
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            drag(down.id) { change ->
                                change.consume()
                                dragY = change.position.y.coerceIn(itemPx / 2, heightPx - itemPx / 2)
                                val idx = indexAt(change.position.y)
                                if (idx != hovered) {
                                    hovered = idx
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    preview(idx)
                                }
                            }
                            val target = hovered
                            dragging = false
                            hovered = -1
                            select(target)
                        }
                    },
            ) {
                // Glass lens: always a true circle. With labels it is as wide as the rail (so a long one like
                // "Anasayfa" sits inside it) even when the rail had to shrink its tabs to fit a short screen;
                // it may then reach a little past its tab, but never past the rail's own rounded ends.
                val round = if (named) railWidthHere else minOf(railWidthHere, itemHeight)
                val lensPx = with(density) { round.toPx() }
                val insetPx = with(density) { ((railWidthHere - round) / 2).toPx() }
                val edgePx = with(density) { 3.dp.toPx() }
                val lensCenter = center.coerceIn(lensPx / 2 - edgePx, heightPx - lensPx / 2 + edgePx)
                Box(
                    Modifier
                        .offset { IntOffset(insetPx.roundToInt(), (lensCenter - lensPx / 2).roundToInt()) }
                        .size(round)
                        .graphicsLayer {
                            alpha = indicatorAlpha
                            scaleX = 1f + 0.27f * lift
                            scaleY = 1f + 0.27f * lift
                        }
                        .shadow((10 * lift).dp, CircleShape, ambientColor = Color.Black.copy(alpha = 0.3f), spotColor = Color.Black.copy(alpha = 0.3f))
                        .clip(CircleShape)
                        .background(
                            if (c.isDark) Color.White.copy(alpha = 0.16f + 0.08f * lift)
                            else Color.Black.copy(alpha = 0.08f - 0.04f * lift)
                        )
                        .border((0.8f * lift).dp, Color.White.copy(alpha = 0.6f * lift), CircleShape),
                )

                Column(Modifier.fillMaxSize()) {
                    BAR_TABS.forEachIndexed { i, tab ->
                        val itemCenter = (i + 0.5f) * itemPx
                        val closeness = (1f - abs(center - itemCenter) / itemPx).coerceIn(0f, 1f)
                        val selected = if (dragging) i == hovered else abs(pagePos - i) < 0.5f
                        val tint = if (selected) c.accent else c.label
                        val magnify = 1f + 0.28f * lift * closeness
                        Column(
                            Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .graphicsLayer { scaleX = magnify; scaleY = magnify },
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Icon(tab.icon, tab.label(), tint = tint, modifier = Modifier.size(25.dp))
                            if (named) {
                                Spacer(Modifier.height(1.dp))
                                Text(tab.label(), style = AppTheme.type.caption2.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold), color = tint, maxLines = 1, softWrap = false)
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Navigation requested from outside the UI (a notification tap). */
object PendingNav {
    val collection = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)
    /** A "Play in LiquidTube" link this version can't use (an unknown kind): go to Home. */
    val openHome = kotlinx.coroutines.flow.MutableStateFlow(false)
    /** App-icon shortcut asked to open Search. */
    val openSearch = kotlinx.coroutines.flow.MutableStateFlow(false)
    /** The "Show more" history page asked the Search tab to run something. */
    val search = kotlinx.coroutines.flow.MutableStateFlow<PendingSearch?>(null)
    /** A party or shared playlist link that opened the app: "party" or "share", and its code. */
    val link = kotlinx.coroutines.flow.MutableStateFlow<Pair<String, String>?>(null)
    /** A "Play in LiquidTube" link (from LiquidSurf): plays or opens once the app is up. */
    val play = kotlinx.coroutines.flow.MutableStateFlow<com.enes.liquidtube.data.PlayLink.Link?>(null)
    /** A playlist that was just made shared: its page opens with the invite sheet (link and friends) up. */
    val invite = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)
    /** The song Party Mode was opened from (it plays next when the party starts). */
    val partySong = kotlinx.coroutines.flow.MutableStateFlow<com.enes.innertube.models.SongItem?>(null)
    /** A screen inside the link dialog that can step back on its own first (Friends' Add Friend page); true when it did. */
    var innerBack: (() -> Boolean)? = null
    /** A Settings route to open (e.g. the YılanSoft account page), once. */
    val settings = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)
    /** Which tab of the guest screen to open on (2 = Add songs), once. */
    val partyTab = kotlinx.coroutines.flow.MutableStateFlow<Int?>(null)
}

/** [remember] = false for genre tiles, which record themselves rather than as a typed search. */
data class PendingSearch(val query: String, val remember: Boolean = true)

/** A fixed size given by lambdas read during layout (for animated sizes: no recomposition per frame). */
private fun Modifier.animatedSize(width: () -> Dp, height: () -> Dp): Modifier = layout { measurable, _ ->
    val w = width().roundToPx().coerceAtLeast(0)
    val h = height().roundToPx().coerceAtLeast(0)
    val placeable = measurable.measure(androidx.compose.ui.unit.Constraints.fixed(w, h))
    layout(w, h) { placeable.place(0, 0) }
}

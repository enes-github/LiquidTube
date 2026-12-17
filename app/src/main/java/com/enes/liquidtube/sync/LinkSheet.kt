package com.enes.liquidtube.sync

import com.enes.liquidtube.data.runSuspendCatching
import androidx.compose.animation.togetherWith
import com.enes.liquidtube.ui.theme.upperInApp
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import com.enes.liquidtube.ui.components.SongRow
import com.enes.liquidtube.ui.components.PlaylistCover
import com.enes.liquidtube.ui.collection.SideAction
import com.enes.liquidtube.ui.collection.PlayActionRow
import com.enes.liquidtube.ui.collection.PlaylistPill
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material.icons.rounded.Check
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.unit.sp
import androidx.compose.ui.draw.shadow
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.automirrored.rounded.ExitToApp
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Celebration
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.booleanOrNull
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.enes.innertube.InnerTube
import com.enes.innertube.models.SongItem
import com.enes.liquidtube.playback.PlayerConnection
import com.enes.liquidtube.ui.components.Artwork
import com.enes.liquidtube.ui.components.bounceClick
import com.enes.liquidtube.ui.navigation.PendingNav
import com.enes.liquidtube.ui.theme.AppTheme
import com.enes.liquidtube.ui.theme.tr
import com.enes.liquidtube.ui.radio.StationList
import com.enes.liquidtube.ui.radio.StationPage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What a party or shared playlist link opens. */
@Composable
fun LinkSheet(connection: PlayerConnection, bottomInset: androidx.compose.ui.unit.Dp = 0.dp) {
    val link by PendingNav.link.collectAsStateWithLifecycle()
    // Where each screen came from: a party opened from Friends goes back to Friends, not to the Library under it.
    val came = remember { mutableListOf<Pair<String, String>>() }
    val last = remember { arrayOfNulls<Pair<String, String>>(1) }
    val popping = remember { booleanArrayOf(false) }
    LaunchedEffect(link) {
        val now = link
        val before = last[0]
        if (popping[0]) popping[0] = false
        else if (now == null) came.clear()
        else if (before != null && before != now) came.add(before)
        last[0] = now
    }
    // Stations and shared playlists are pages of their own, in the app's navigation.
    val social = link?.takeIf { it.first != "station" && it.first != "stations" && it.first != "together" }
    // Kept a moment after it closes, so the screen slides away like a page instead of vanishing.
    var lastShown by remember { mutableStateOf(social) }
    if (social != null) lastShown = social
    val open = remember { androidx.compose.animation.core.MutableTransitionState(false) }
    open.targetState = social != null
    val shown = lastShown ?: return
    if (!open.currentState && !open.targetState) return
    val close = { popping[0] = true; PendingNav.link.value = came.removeLastOrNull() }
    // The app's page motion: opening comes in from the right, going back slides away to the right and the page
    // underneath moves back into place from a quarter to the left.
    val push = androidx.compose.animation.core.tween<androidx.compose.ui.unit.IntOffset>(SocialMillis, easing = SocialEasing)
    // The pages as a transition a back gesture can seek (the previous page shows underneath while it is held).
    val pages = remember { androidx.compose.animation.core.SeekableTransitionState(shown) }
    LaunchedEffect(shown) { if (pages.currentState != shown || pages.targetState != shown) pages.animateTo(shown) }
    // Closing with the gesture: the dialog's page follows the finger off to the right; once gone it closes at once.
    val drag = remember { androidx.compose.animation.core.Animatable(0f) }
    var instantExit by remember { mutableStateOf(false) }
    LaunchedEffect(open.targetState) {
        if (open.targetState) { instantExit = false; drag.snapTo(0f) }
        // The app underneath moves a quarter to the left as a page covers it, and back, like the app's own pages.
        if (!instantExit) androidx.compose.animation.core.animate(SocialBack.under.floatValue, if (open.targetState) 1f else 0f, animationSpec = androidx.compose.animation.core.tween(SocialMillis, easing = SocialEasing)) { v, _ -> SocialBack.under.floatValue = v }
    }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { SocialBack.under.floatValue = 0f } }
    suspend fun dragClose(progress: kotlinx.coroutines.flow.Flow<androidx.activity.BackEventCompat>) {
        var last = 0f
        try {
            progress.collect { e -> last = e.progress; val m = SocialBack.follow(e.progress); drag.snapTo(m); SocialBack.under.floatValue = 1f - m }
            val ms = SocialBack.remainingMs(drag.value)
            kotlinx.coroutines.coroutineScope {
                launch { drag.animateTo(1f, androidx.compose.animation.core.tween(ms, easing = SocialEasing)) }
                androidx.compose.animation.core.animate(SocialBack.under.floatValue, 0f, animationSpec = androidx.compose.animation.core.tween(ms, easing = SocialEasing)) { v, _ -> SocialBack.under.floatValue = v }
            }
            instantExit = true
            close()
        } catch (e: kotlinx.coroutines.CancellationException) {
            kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
                val ms = SocialBack.remainingMs(drag.value, back = true)
                launch { drag.animateTo(0f, androidx.compose.animation.core.tween(ms, easing = SocialEasing)) }
                androidx.compose.animation.core.animate(SocialBack.under.floatValue, 1f, animationSpec = androidx.compose.animation.core.tween(ms, easing = SocialEasing)) { v, _ -> SocialBack.under.floatValue = v }
            }
            throw e
        }
    }
    Dialog(
        onDismissRequest = { if (PendingNav.innerBack?.invoke() != true) close() },
        // Back is ours (the gesture below follows the finger); the dialog must not take it first.
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false, dismissOnBackPress = false),
    ) {
        // No grey veil over the app while the page slides over it: it is a page, not a pop-up.
        val dialogWindow = (androidx.compose.ui.platform.LocalView.current.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window
        androidx.compose.runtime.SideEffect { dialogWindow?.setDimAmount(0f); dialogWindow?.setWindowAnimations(0) }   // the page slides, the window must not fade on top
        // Confirmations asked while this dialog is up show inside it (above the pages), not under it in the app.
        androidx.compose.runtime.DisposableEffect(Unit) { com.enes.liquidtube.ui.components.Confirm.inDialog = true; onDispose { com.enes.liquidtube.ui.components.Confirm.inDialog = false } }
        androidx.activity.compose.PredictiveBackHandler(enabled = open.targetState && com.enes.liquidtube.ui.components.Confirm.spec == null) { progress ->
            val previous = came.lastOrNull()
            when (SocialBack.route(SocialBack.inner != null, previous != null)) {
                SocialBack.Route.Inner -> SocialBack.inner?.invoke(progress)
                SocialBack.Route.Previous -> seekBack(progress, pages, previous!!, before = { popping[0] = true }, cancelled = { popping[0] = false }) { close() }
                SocialBack.Route.Close -> dragClose(progress)
            }
        }
        androidx.compose.animation.AnimatedVisibility(
            visibleState = open,
            enter = androidx.compose.animation.slideInHorizontally(push) { it },
            exit = if (instantExit) androidx.compose.animation.ExitTransition.None else androidx.compose.animation.slideOutHorizontally(push) { it },
            modifier = Modifier.graphicsLayer { translationX = drag.value * size.width },
        ) {
            androidx.compose.animation.core.rememberTransition(pages, label = "pages").AnimatedContent(
                transitionSpec = {
                    if (popping[0]) (androidx.compose.animation.slideInHorizontally(push) { -it / 4 } togetherWith androidx.compose.animation.slideOutHorizontally(push) { it }).apply { targetContentZIndex = -1f }
                    else androidx.compose.animation.slideInHorizontally(push) { it } togetherWith androidx.compose.animation.slideOutHorizontally(push) { -it / 4 }
                },
            ) { (kind, code) ->
                SocialFrame {
                    when (kind) {
                        "party" -> PartyGuest(code, close)
                        "friends" -> FriendsPage(connection, close)
                        "partyhost" -> PartyHost(connection, close)
                        "grouphost" -> PartyHost(connection, close, group = true)
                        else -> SharedList(code, connection, close)
                    }
                }
            }
        }
        com.enes.liquidtube.ui.components.ConfirmHost(dialog = true)
    }
}

@Composable
internal fun Header(title: String, subtitle: String, close: () -> Unit) {
    val c = AppTheme.colors
    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = SocialTop + 4.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = AppTheme.type.largeTitle, color = c.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle.isNotEmpty()) Text(subtitle, style = AppTheme.type.subhead, color = c.secondaryLabel, maxLines = 2)
        }
        Spacer(Modifier.width(12.dp))
        GlassRound(Icons.Rounded.Close, tr("Close", "Kapat"), onClick = close)
    }
}

/** A small button, like the app's dialog buttons: the main one red, the others grey. */
@Composable
internal fun Action(label: String, strong: Boolean = true, onClick: () -> Unit) {
    val c = AppTheme.colors
    Box(
        Modifier.height(38.dp).widthIn(min = 76.dp).clip(CircleShape).background(if (strong) c.accent else c.fill).bounceClick(onClick = onClick).padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center,
    ) { Text(label, style = AppTheme.type.subhead.copy(fontWeight = FontWeight.SemiBold), color = if (strong) Color.White else c.label, maxLines = 1) }
}

/** The main button of a screen: full width, like the dialog's capsules. */
@Composable
internal fun BigAction(label: String, strong: Boolean = true, onClick: () -> Unit) {
    val c = AppTheme.colors
    Box(
        Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(24.dp)).background(if (strong) c.accent else c.fill).bounceClick(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(label, style = AppTheme.type.headline, color = if (strong) Color.White else c.label) }
}

/** A card that says what this screen is: an icon, a title and a line under it, and one small action. */
@Composable
internal fun StatusBanner(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, subtitle: String, actionLabel: String, onAction: () -> Unit) {
    val c = AppTheme.colors
    Row(
        Modifier.padding(horizontal = 20.dp, vertical = 6.dp).fillMaxWidth().frosted().padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(42.dp).clip(CircleShape).background(c.accent.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = c.accent, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = AppTheme.type.headline, color = c.label, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(subtitle, style = AppTheme.type.footnote, color = c.secondaryLabel, maxLines = 4, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(10.dp))
        Action(actionLabel, strong = false, onClick = onAction)
    }
}

@Composable
internal fun Line(song: SongItem, onClick: (() -> Unit)? = null, trailing: @Composable () -> Unit = {}) {
    val c = AppTheme.colors
    Row(
        Modifier.fillMaxWidth().then(if (onClick != null) Modifier.bounceClick(onClick = onClick) else Modifier).padding(horizontal = 20.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Artwork(com.enes.liquidtube.playback.knownCover(song), Modifier.size(48.dp), corner = 7.dp, small = true)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(song.title, style = AppTheme.type.body, color = c.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(song.artists, style = AppTheme.type.footnote, color = c.secondaryLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        trailing()
    }
}

@Composable
internal fun Status(text: String) =
    Text(text, style = AppTheme.type.subhead, color = AppTheme.colors.secondaryLabel, modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp))

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun PartyGuest(code: String, close: () -> Unit) {
    val sync = rememberServerSync()
    val scope = rememberCoroutineScope()
    val c = AppTheme.colors
    var info by remember(code) { mutableStateOf<kotlinx.serialization.json.JsonObject?>(null) }
    var problem by remember(code) { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    var found by remember { mutableStateOf(emptyList<SongItem>()) }
    var added by remember { mutableStateOf(emptySet<String>()) }
    var tab by remember { mutableStateOf(PendingNav.partyTab.value ?: 0) }
    LaunchedEffect(Unit) { PendingNav.partyTab.value = null }

    fun message(e: Throwable) = when ((e as? ServerApi.HttpError)?.code) {
        404 -> tr("This party has ended", "Bu parti sona erdi")
        401 -> tr("Sign in to LiquidTube to join a party", "Partiye katılmak için LiquidTube'da oturum açın")
        403 -> tr("The host has to say yes first", "Önce ev sahibi onaylamalı")
        409 -> tr("The host's player is offline", "Ev sahibinin oynatıcısı çevrimdışı")
        429 -> tr("Slow down a little", "Biraz yavaşlayın")
        else -> tr("Couldn't reach the server", "Sunucuya ulaşılamadı")
    }
    suspend fun load() {
        runSuspendCatching { sync.partyInfo(code) }.onSuccess { info = it; problem = null }.onFailure {
            if (info == null) problem = message(it)
            // It ended while you were in it.
            if ((it as? ServerApi.HttpError)?.code == 404) { sync.leftParty(); PartyState.toast(tr("The party has ended", "Parti sona erdi")) }
        }
    }
    // The queue and the answer to "ask to join" arrive by themselves.
    LaunchedEffect(code) { while (true) { load(); kotlinx.coroutines.delay(5_000) } }
    fun search() {
        if (query.isBlank()) return
        scope.launch {
            runSuspendCatching { withContext(Dispatchers.IO) { InnerTube.searchSongs(query) } }
                .onSuccess { found = it; problem = null }.onFailure {
                    android.util.Log.w("LiquidTube", "party search", it)
                    problem = tr("Couldn't load songs", "Şarkılar yüklenemedi")
                }
        }
    }

    val party = info
    val host = party?.get("host")?.jsonPrimitive?.contentOrNull.orEmpty()
    val nowSong = (party?.get("now") as? kotlinx.serialization.json.JsonObject)?.get("song")?.let { it as? kotlinx.serialization.json.JsonObject }?.song()
    val nowCover = com.enes.liquidtube.playback.knownCover(nowSong)
    SocialArt(nowCover)
    Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 20.dp, top = SocialTop), verticalAlignment = Alignment.CenterVertically) {
        SocialBackButton(close)
    }
    // Nothing to show once the party is gone.
    if (party == null) {
        // Until the party answers: shapes of the page (no blank, then a pop); a problem replaces them.
        androidx.compose.animation.Crossfade(problem, animationSpec = androidx.compose.animation.core.tween(400, easing = SocialEasing), label = "guestLoading") { p ->
            if (p != null) Status(p)
            else Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                HostCardPlaceholder()
                Column(Modifier.padding(horizontal = 20.dp, vertical = 6.dp).fillMaxWidth().frosted().padding(vertical = 4.dp)) { repeat(4) { PersonPlaceholder() } }
            }
        }
        return
    }

    val you = party["you"]?.jsonPrimitive?.contentOrNull.orEmpty()
    // In it as a guest: any song menu in the app can now add to its queue.
    val isGroup = party["mode"]?.jsonPrimitive?.contentOrNull == "group"
    LaunchedEffect(you, party["name"], isGroup) {
        val name = party["name"]?.jsonPrimitive?.contentOrNull?.ifBlank { host } ?: host
        // A group session: from here this phone plays what the host plays.
        if (you == "member" && isGroup) sync.joinGroup(code, name, host)
        else if (you == "member") sync.joinedParty(code, name)
    }
    val approve = party["approve"]?.jsonPrimitive?.booleanOrNull == true
    val mayAdd = !approve || you == "host" || you == "member"
    fun songOf(o: kotlinx.serialization.json.JsonObject) = SongItem(
        id = o["id"]?.jsonPrimitive?.contentOrNull.orEmpty(), title = o["title"]?.jsonPrimitive?.contentOrNull.orEmpty(),
        artists = o["artists"]?.jsonPrimitive?.contentOrNull.orEmpty(), thumbnailUrl = o["thumbnailUrl"]?.jsonPrimitive?.contentOrNull,
        addedBy = o["by"]?.jsonPrimitive?.contentOrNull,
    )
    val queue = (party["queue"] as? kotlinx.serialization.json.JsonArray).orEmpty().mapNotNull { it as? kotlinx.serialization.json.JsonObject }
    val playlist = (party["playlist"] as? kotlinx.serialization.json.JsonArray).orEmpty().mapNotNull { (it as? kotlinx.serialization.json.JsonObject)?.song() }
    val members = (party["members"] as? kotlinx.serialization.json.JsonArray).orEmpty().mapNotNull { it.jsonPrimitive.contentOrNull }
    val sessionName = party["name"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: if (isGroup) tr("Group Session", "Grup Oturumu") else tr("Party Mode", "Parti Modu")
    val along by sync.along.collectAsStateWithLifecycle()
    val songs = rememberPartySongs(code, sync, scope)
    LaunchedEffect(code, tab) { if (tab == 2) songs.loadSuggestions() }
    // 0 the queue, 1 the party's playlist (read-only), 2 add songs.
    if (!mayAdd && tab == 2) tab = 0

    // The queue as one list of songs, the playing one first; who added each is said on its row, not as headings.
    val queued = remember(nowSong, queue) {
        buildList {
            nowSong?.let { add(it) }
            addAll(queue.filter { it["auto"]?.jsonPrimitive?.booleanOrNull != true }.map(::songOf))
            addAll(queue.filter { it["auto"]?.jsonPrimitive?.booleanOrNull == true }.map(::songOf))
        }
    }
    // The last few are autoplay: what the app adds by itself when the picked songs run out. Guests see them, only the host changes them.
    val autoCount = remember(queue) { queue.count { it["auto"]?.jsonPrimitive?.booleanOrNull == true } }
    val people = listOf(host) + members

    SocialPage(tab)
    // The top: the name, the cover of what is playing, who is in, and round buttons. Below it, the songs as in any shared playlist.
    LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 72.dp)) {
        item(key = "head") {
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp), horizontalAlignment = Alignment.Start) {
                Text(sessionName, style = AppTheme.type.largeTitle, color = c.label, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 10.dp))
                Spacer(Modifier.height(14.dp))
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    val shape = RoundedCornerShape(22.dp)
                    Box(
                        Modifier.size(190.dp).clip(shape)
                            .background(Brush.linearGradient(if (isGroup) listOf(Color(0xFF7B61FF), Color(0xFF3EC6FF)) else listOf(Color(0xFFFF6A88), Color(0xFFFA2D48)))),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (nowCover != null) Artwork(nowCover, Modifier.fillMaxSize(), corner = 0.dp)
                        else Icon(if (isGroup) Icons.Rounded.Group else Icons.Rounded.Celebration, null, tint = Color.White, modifier = Modifier.size(72.dp))
                    }
                }
                Spacer(Modifier.height(14.dp))
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text((if (isGroup) tr("Group session", "Grup oturumu") else tr("Party", "Parti")).upperInApp() + " · " + tr("Hosted by", "Ev sahibi:").upperInApp() + " " + host.uppercase(),
                            style = AppTheme.type.caption.copy(fontWeight = FontWeight.SemiBold, letterSpacing = 0.4.sp), color = c.secondaryLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Spacer(Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            com.enes.liquidtube.ui.components.AvatarStack(people, 28.dp, c.background, max = 4)
                            Spacer(Modifier.width(10.dp))
                            Text(people.size.toString() + " " + (if (isGroup) tr("in sync", "eşzamanlı") else tr("listening", "dinliyor")), style = AppTheme.type.subhead, color = c.secondaryLabel)
                        }
                    }
                }
            }
        }
        // Playlist, add songs, leave: round buttons, the big white one for the thing you most want to do.
        item(key = "actions") {
            Row(Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 6.dp), verticalAlignment = Alignment.Top) {
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    if (!isGroup) LabeledRound(Icons.Rounded.MusicNote, if (tab == 1) tr("Queue", "Sıra") else tr("Playlist", "Liste"), selected = tab == 1) { tab = if (tab == 1) 0 else 1 }
                }
                Column(Modifier.width(80.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        Modifier.size(64.dp).bounceClick {
                            if (mayAdd) tab = if (tab == 2) 0 else 2
                            else if (you != "requested") scope.launch { runSuspendCatching { sync.partyAsk(code) }.onFailure { problem = message(it) }; load() }
                        }.clip(CircleShape).background(if (tab == 2) c.accent else Color.White),
                        contentAlignment = Alignment.Center,
                    ) { Icon(if (mayAdd) Icons.Rounded.Add else Icons.Rounded.PersonAdd, tr("Add songs", "Şarkı ekle"), tint = if (tab == 2) Color.White else Color.Black, modifier = Modifier.size(30.dp)) }
                    Spacer(Modifier.height(5.dp))
                    Text(if (mayAdd) tr("Add songs", "Şarkı ekle") else if (you == "requested") tr("Waiting…", "Bekleniyor…") else if (you == "invited") tr("Join", "Katıl") else tr("Ask to join", "Katılma isteği"), style = AppTheme.type.caption, color = c.secondaryLabel, maxLines = 1)
                }
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    if (you == "member") LabeledRound(Icons.AutoMirrored.Rounded.ExitToApp, tr("Leave", "Ayrıl"), danger = true) {
                        com.enes.liquidtube.ui.components.Confirm.leaveSession(isGroup) {
                            scope.launch {
                                if (isGroup) sync.endGroupFollowing() else { sync.leaveParty(code); PartyState.toast(tr("You left the party", "Partiden ayrıldınız")) }
                                close()
                            }
                        }
                    } else LabeledRound(Icons.Rounded.Close, tr("Close", "Kapat")) { close() }
                }
            }
            // A party is not played on this phone, but you can listen along.
            if (!isGroup && you == "member") Box(Modifier.fillMaxWidth().padding(top = 8.dp), contentAlignment = Alignment.Center) {
                Action(if (along == code) tr("Stop Listening Along", "Birlikte Dinlemeyi Bırak") else tr("Listen Along", "Birlikte Dinle"), strong = along != code) {
                    if (along == code) sync.stopAlong() else sync.listenAlong(code)
                }
            }
            problem?.let { Status(it) }
            Spacer(Modifier.height(10.dp))
        }
        when (tab) {
            1 -> {
                item(key = "pl-note") { Status(tr("The party's playlist. Only the host can change it.", "Partinin listesi. Yalnızca ev sahibi değiştirebilir.")) }
                itemsIndexed(playlist, key = { i, s -> "pl-$i-" + s.id }) { i, song -> SongRow(song, onClick = { }, showDivider = i != playlist.lastIndex) }
            }
            2 -> partySongItems(songs, { song ->
                runSuspendCatching { sync.partyAdd(code, song) }.onFailure { problem = message(it) }.isSuccess
            }, scope)
            else -> {
                if (queued.isEmpty()) item(key = "nothing") { Status(tr("Nothing queued yet.", "Sırada henüz bir şey yok.")) }
                val seen = HashMap<String, Int>()
                val keys = queued.map { s -> "${s.id}#${seen.merge(s.id, 1, Int::plus)}" }
                itemsIndexed(queued, key = { i, _ -> keys[i] }) { i, song ->
                    val isAuto = autoCount > 0 && i >= queued.size - autoCount
                    val by = if (isAuto) null else song.addedBy
                    Column {
                        if (isAuto && i == queued.size - autoCount) SectionLabel(tr("Autoplay", "Otomatik oynatma") + " · " + autoCount)
                        SongRow(
                            song, onClick = { }, showDivider = i != queued.lastIndex,
                            line = listOf(song.artists, if (!by.isNullOrBlank()) tr("Added by %s", "Ekleyen: %s").format(by) else "").filter { it.isNotBlank() }.joinToString(" · "),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SharedList(id: String, connection: PlayerConnection, close: () -> Unit) {
    val sync = rememberServerSync()
    var list by remember(id) { mutableStateOf<Triple<String, String, List<SongItem>>?>(null) }
    var failed by remember(id) { mutableStateOf(false) }
    LaunchedEffect(id) { runSuspendCatching { sync.shared(id) }.onSuccess { list = it }.onFailure { failed = true } }

    val (title, by, songs) = list ?: Triple(tr("Playlist", "Liste"), "", emptyList())
    Header(title, if (by.isEmpty()) "" else tr("Shared by", "Paylaşan") + " " + by, close)
    if (failed) Status(tr("This link doesn't work any more.", "Bu bağlantı artık çalışmıyor."))
    if (songs.isEmpty()) return
    Row(Modifier.padding(horizontal = 20.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Action(tr("Play", "Çal")) { connection.play(songs); close() }
        Action(tr("Shuffle", "Karıştır"), strong = false) { connection.shufflePlay(songs); close() }
    }
    LazyColumn(Modifier.fillMaxSize()) {
        items(songs.size) { i -> Line(songs[i], onClick = { connection.play(songs, i); close() }) }
    }
}

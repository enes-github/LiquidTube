package com.enes.liquidtube.sync

import com.enes.liquidtube.data.runSuspendCatching
import androidx.compose.material.icons.rounded.Sensors
import com.enes.liquidtube.ui.theme.upperInApp
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Add
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.draw.shadow
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import com.enes.liquidtube.ui.components.bounceClick
import androidx.compose.ui.graphics.Brush
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Celebration
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.animation.animateContentSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.enes.innertube.models.SongItem
import com.enes.liquidtube.playback.PlayerConnection
import com.enes.liquidtube.ui.components.Avatar
import com.enes.liquidtube.ui.navigation.PendingNav
import com.enes.liquidtube.ui.theme.AppTheme
import com.enes.liquidtube.ui.theme.tr
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

/** What the host sees of their own party: who is in, who asked, who was invited. */
private data class Mine(val code: String, val name: String, val members: List<String>, val invited: List<String>, val requests: List<String>, val playlist: List<SongItem> = emptyList(), val group: Boolean = false)

private fun JsonObject.names(key: String) = (this[key] as? JsonArray).orEmpty().mapNotNull { it.jsonPrimitive.contentOrNull }

/**
 * Party Mode, the host's side: before it starts, friends to invite; after, the people who asked to join (approve or
 * deny), the invitations, and the link and QR code for guests who are not friends.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun PartyHost(connection: PlayerConnection, close: () -> Unit, group: Boolean = false) {
    val sync = rememberServerSync()
    val scope = rememberCoroutineScope()
    val c = AppTheme.colors
    val seed by PendingNav.partySong.collectAsStateWithLifecycle()
    val bump by sync.together.collectAsStateWithLifecycle()
    val context = androidx.compose.ui.platform.LocalContext.current
    fun mineOf(it: JsonObject, list: List<SongItem>) = Mine(it["code"]!!.jsonPrimitive.content, it["name"]?.jsonPrimitive?.contentOrNull.orEmpty(), it.names("members"), it.names("invited"), it.names("requests"), list, it["mode"]?.jsonPrimitive?.contentOrNull == "group")
    // Known before the first frame: what this phone hosts now, or the saved answer (with its saved playlist); only a
    // first visit waits for the server, behind placeholders.
    val firstGuess = remember { firstPartyGuess(sync.hostingParty, sync.hostingGroup, FriendsCache.party(context)) }
    var playlist by remember {
        mutableStateOf((firstGuess as? PartyGuess.Hosting)?.party?.get("code")?.jsonPrimitive?.contentOrNull?.let { FriendsCache.playlist(context, it) }
            ?.let { info -> (info["playlist"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonObject)?.song() } }.orEmpty())
    }
    var mine by remember { mutableStateOf((firstGuess as? PartyGuess.Hosting)?.party?.let { mineOf(it, playlist) }) }
    var loaded by remember { mutableStateOf(firstGuess != PartyGuess.Unknown) }
    val savedFriends = remember { FriendsCache.friends(context)?.friends?.map { it.name } }
    var friends by remember { mutableStateOf(savedFriends.orEmpty()) }
    var friendsLoaded by remember { mutableStateOf(savedFriends != null) }
    var picked by remember { mutableStateOf(emptySet<String>()) }
    var tab by remember { mutableStateOf(0) }
    var problem by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val upNext by connection.upNext.collectAsStateWithLifecycle()
    val nowPlaying by connection.current.collectAsStateWithLifecycle()
    val songs = rememberPartySongs(mine?.code ?: "", sync, scope)
    LaunchedEffect(mine?.code) { if (mine != null) songs.loadSuggestions() }

    suspend fun refresh() {
        val asked = runSuspendCatching { sync.partyMine() }
        // No answer (offline): keep what is shown rather than flip to "start".
        if (asked.isFailure && loaded) return
        val m = asked.getOrNull()
        // The playlist guests read, as the server has it.
        if (m != null) runCatching { sync.partyInfo(m["code"]!!.jsonPrimitive.content) }.onSuccess { info ->
            FriendsCache.savePlaylist(context, m["code"]!!.jsonPrimitive.content, info)
            playlist = (info["playlist"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonObject)?.song() }
        }
        mine = m?.let { mineOf(it, playlist) }
        loaded = true
    }
    LaunchedEffect(bump) { refresh() }
    LaunchedEffect(Unit) {
        runCatching { sync.friendsRaw() }.onSuccess { raw -> FriendsCache.saveFriends(context, raw); friends = parseFriends(raw).friends.map { it.name } }
        friendsLoaded = true
    }
    // The answers and the people who join arrive by themselves while this is open.
    LaunchedEffect(Unit) { while (true) { delay(10_000); refresh() } }

    // A group session is the same invite and answer flow, with everyone's phone playing the host's music.
    val isGroup = mine?.group ?: group
    val nowCover = com.enes.liquidtube.playback.knownCover(nowPlaying)
    SocialArt(nowCover)
    val party = mine
    SessionBar(
        when {
            party == null && isGroup -> tr("Group session", "Grup oturumu")
            party == null -> tr("Party", "Parti")
            isGroup -> tr("Your group session", "Grup oturumunuz")
            else -> tr("Your party", "Partiniz")
        },
        close, close,
    )
    // A first visit: the tabs' place and rows shaped like the page, until the server answers.
    if (!loaded) {
        Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
            HostCardPlaceholder()
            Column(Modifier.padding(horizontal = 20.dp, vertical = 6.dp).fillMaxWidth().frosted().padding(vertical = 4.dp)) { repeat(3) { PersonPlaceholder() } }
            Box(Modifier.padding(horizontal = 20.dp, vertical = 6.dp).fillMaxWidth().frosted().padding(vertical = 22.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.padding(14.dp)) { QrPlaceholder(200.dp) }
            }
        }
        return
    }
    val itemFade = androidx.compose.animation.core.tween<Float>(400, easing = SocialEasing)
    val itemMove = androidx.compose.animation.core.tween<androidx.compose.ui.unit.IntOffset>(400, easing = SocialEasing)

    // The tabs by number: 0 invite (friends, then the link and QR), 2 songs, 3 the playlist and queue.
    val ids = listOfNotNull(0, if (party != null) 2 else null, if (party != null) 3 else null)
    val labels = ids.map { when (it) { 0 -> tr("Invite", "Davet"); 2 -> tr("Songs", "Şarkılar"); else -> tr("Playlist", "Liste") } }
    GlassTabs(labels, ids.indexOf(tab).coerceAtLeast(0)) { tab = ids[it] }

    // The tab pages slide sideways by the tabs' order; the tab light slides with them.
    androidx.compose.animation.AnimatedContent(
        targetState = tab,
        transitionSpec = slideByOrder { t: Int -> ids.indexOf(t).coerceAtLeast(0) },
        modifier = Modifier.fillMaxSize(),
        label = "hostTabs",
    ) { shown ->
        // The playlist page, as for a playlist made with friends: the cover, who is in it and the Play row, and under them the
        // queue of Now Playing (drag, swipe, tap), which also says who added each song.
        if (shown == 3 && party != null) {
            val queueNow by connection.upNext.collectAsStateWithLifecycle()
            val context = androidx.compose.ui.platform.LocalContext.current
            val me = sync.status.value.account
            val people = (listOf(me) + party.members).filter { it.isNotBlank() }
            val everything = listOfNotNull(nowPlaying) + queueNow.map { it.song }
            androidx.compose.foundation.layout.Box(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
                com.enes.liquidtube.ui.player.PartyQueuePanel(
                    connection, c.accent, defaultBy = tr("you", "siz"),
                    header = {
                        Column(Modifier.fillMaxWidth().padding(bottom = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            val shape = RoundedCornerShape(22.dp)
                            Box(
                                Modifier.size(190.dp).clip(shape)
                                    .background(Brush.linearGradient(if (isGroup) listOf(Color(0xFF7B61FF), Color(0xFF3EC6FF)) else listOf(Color(0xFFFF6A88), Color(0xFFFA2D48)))),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (nowCover != null) com.enes.liquidtube.ui.components.Artwork(nowCover, Modifier.fillMaxSize(), corner = 0.dp)
                                else Icon(if (isGroup) Icons.Rounded.Group else Icons.Rounded.Celebration, null, tint = Color.White, modifier = Modifier.size(72.dp))
                            }
                            Spacer(Modifier.height(14.dp))
                            Text((if (isGroup) tr("Group session", "Grup oturumu") else tr("Party", "Parti")).upperInApp() + " · " + tr("Hosted by", "Ev sahibi:").upperInApp() + " " + tr("you", "siz").uppercase(),
                                style = AppTheme.type.caption.copy(fontWeight = FontWeight.SemiBold, letterSpacing = 0.4.sp), color = c.secondaryLabel, maxLines = 1)
                            Spacer(Modifier.height(8.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                com.enes.liquidtube.ui.components.AvatarStack(people, 28.dp, c.background, max = 4)
                                Spacer(Modifier.width(10.dp))
                                Text(people.size.toString() + " " + (if (isGroup) tr("in sync", "eşzamanlı") else tr("listening", "dinliyor")), style = AppTheme.type.subhead, color = c.secondaryLabel)
                            }
                            // Add songs in the middle, end on the right: the Invite tab above already has the friends, the link and the code.
                            Row(Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 12.dp), verticalAlignment = Alignment.Top) {
                                Box(Modifier.weight(1f))
                                Column(Modifier.width(80.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                    Box(Modifier.size(64.dp).bounceClick { tab = 2 }.clip(CircleShape).background(Color.White), contentAlignment = Alignment.Center) {
                                        Icon(Icons.Rounded.Add, tr("Add songs", "Şarkı ekle"), tint = Color.Black, modifier = Modifier.size(30.dp))
                                    }
                                    Spacer(Modifier.height(5.dp))
                                    Text(tr("Add songs", "Şarkı ekle"), style = AppTheme.type.caption, color = c.secondaryLabel, maxLines = 1)
                                }
                                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                                    LabeledRound(Icons.Rounded.PowerSettingsNew, tr("End", "Bitir"), danger = true) { com.enes.liquidtube.ui.components.Confirm.endSession(isGroup) { scope.launch { sync.endParty(); mine = null; picked = emptySet(); tab = 0 } } }
                                }
                            }
                        }
                    },
                )
            }
            return@AnimatedContent
        }
        // A radio station (or On Air) is not a song: a party or group session cannot start over one.
        val onAirNow by connection.onAir.collectAsStateWithLifecycle()
        val nowSong by connection.current.collectAsStateWithLifecycle()
        val radioNow = onAirNow != null || nowSong?.id?.startsWith("radio:") == true
        LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 72.dp)) {
            // People asking to come in: answered right here.
            if (party != null && party.requests.isNotEmpty()) item(key = "asking") {
                Column(Modifier.padding(horizontal = 20.dp, vertical = 6.dp).fillMaxWidth().clip(RoundedCornerShape(22.dp))
                    .background(Brush.verticalGradient(listOf(c.accent.copy(alpha = 0.22f), c.accent.copy(alpha = 0.08f)))).border(1.dp, c.accent.copy(alpha = 0.4f), RoundedCornerShape(22.dp)).padding(vertical = 6.dp)) {
                    Row(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(8.dp).clip(CircleShape).background(c.accent))
                        Spacer(Modifier.width(10.dp))
                        Text(party.requests.size.toString() + " " + tr("want to join", "katılmak istiyor"), style = AppTheme.type.headline, color = c.label)
                    }
                    party.requests.forEach { who ->
                        PersonRow(who, tr("Asked to join", "Katılmak istedi")) { AnswerButtons({ com.enes.liquidtube.ui.components.Confirm.ask(tr("Turn %s away?", "%1\$s geri çevrilsin mi?").format(who), tr("They are not let in. They can ask again.", "İçeri alınmaz. Yeniden isteyebilir."), tr("Turn Away", "Geri Çevir")) { scope.launch { runCatching { sync.partyAnswer(party.code, who, false) }; refresh() } } }, { scope.launch { runCatching { sync.partyAnswer(party.code, who, true) }; refresh() } }) }
                    }
                }
            }
            if (shown == 2 && party != null) {
                item(key = "rename") {
                    var name by remember(party.name) { mutableStateOf(party.name) }
                    Row(Modifier.padding(horizontal = 20.dp, vertical = 6.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        androidx.compose.foundation.text.BasicTextField(
                            value = name, onValueChange = { name = it.take(60) }, singleLine = true,
                            textStyle = AppTheme.type.body.copy(color = c.label), cursorBrush = androidx.compose.ui.graphics.SolidColor(c.accent),
                            modifier = Modifier.weight(1f).frosted(CircleShape).padding(horizontal = 18.dp, vertical = 14.dp),
                            decorationBox = { inner -> if (name.isEmpty()) Text(if (isGroup) tr("Name your session", "Oturuma ad verin") else tr("Name your party", "Partiye ad verin"), style = AppTheme.type.body, color = c.secondaryLabel); inner() },
                        )
                        Spacer(Modifier.width(8.dp))
                        Action(tr("Save", "Kaydet"), strong = name.isNotBlank() && name != party.name) { scope.launch { runCatching { sync.partyRename(name) }; refresh() } }
                    }
                }
                // The host's own picks join the party playlist and play next in the queue.
                partySongItems(songs, { song ->
                    runCatching { sync.partyPlaylist(add = song) }.isSuccess.also { ok -> if (ok) { connection.addToQueue(song); refresh() } }
                }, scope)
                item(key = "pl-head") { SectionLabel(tr("Party playlist", "Parti listesi") + " · " + playlist.size) }
                items(playlist, key = { "pl-" + it.id }) { song ->
                    Box(Modifier.animateItem(itemFade, itemMove, itemFade)) { Line(song) {
                        Spacer(Modifier.width(8.dp))
                        Text("✕", style = AppTheme.type.headline, color = c.secondaryLabel, modifier = Modifier.bounceClick { com.enes.liquidtube.ui.components.Confirm.removeFromPlaylist(song.title) { scope.launch { runCatching { sync.partyPlaylist(remove = song.id) }; refresh() } } }.padding(8.dp))
                    } }
                }
            } else if (shown == 0) {
                if (!friendsLoaded) item(key = "friends-loading") {
                    Column(Modifier.animateItem(itemFade, itemMove, itemFade).padding(horizontal = 20.dp, vertical = 6.dp).fillMaxWidth().frosted().padding(vertical = 4.dp)) { repeat(3) { PersonPlaceholder() } }
                }
                if (friendsLoaded && friends.isEmpty()) item(key = "no-friends") { Box(Modifier.animateItem(itemFade, itemMove, itemFade)) { Status(tr("Add friends first, then they can be invited here.", "Önce arkadaş ekleyin; sonra buradan çağırabilirsiniz.")) } }
                if (friends.isNotEmpty()) item(key = "friends-card") {
                    Column(Modifier.animateItem(itemFade, itemMove, itemFade).then(Modifier.animateContentSize(androidx.compose.animation.core.tween(400, easing = SocialEasing))).padding(horizontal = 20.dp, vertical = 6.dp).fillMaxWidth().frosted().padding(vertical = 4.dp)) {
                        friends.forEachIndexed { i, name ->
                            val inParty = party?.members?.any { it.equals(name, true) } == true
                            val invited = inParty || party?.invited?.any { it.equals(name, true) } == true || (party == null && name in picked)
                            PersonRow(name, if (inParty) tr("In your party", "Partinizde") else "") {
                                if (inParty) Icon(Icons.Rounded.Check, null, tint = c.accent)
                                else Action(if (invited) tr("Invited ✓", "Davet edildi ✓") else tr("Invite", "Davet et"), strong = !invited) {
                                    if (party == null) picked = if (name in picked) picked - name else picked + name
                                    else if (!invited) scope.launch { runCatching { sync.partyInvite(party.code, name) }; refresh() }
                                }
                            }
                            if (i != friends.lastIndex) androidx.compose.material3.HorizontalDivider(Modifier.padding(horizontal = 16.dp), thickness = 0.5.dp, color = Color.White.copy(alpha = 0.12f))
                        }
                    }
                }
                if (party != null && party.members.isNotEmpty()) {
                    item(key = "in-head") { Box(Modifier.animateItem(itemFade, itemMove, itemFade)) { SectionLabel(tr("In your party", "Partinizde") + " · " + party.members.size) } }
                    item(key = "in-card") {
                        Column(Modifier.animateItem(itemFade, itemMove, itemFade).padding(horizontal = 20.dp, vertical = 6.dp).fillMaxWidth().frosted().padding(vertical = 4.dp)) { party.members.forEach { who -> PersonRow(who, "") { } } }
                    }
                }
                // Under the friends: the code to scan, on white so any camera reads it, in a card of glass.
                item(key = "qr") {
                    Box(Modifier.animateItem(itemFade, itemMove, itemFade)) {
                    if (party == null) Status(if (isGroup) tr("The link and the QR code appear when the session starts.", "Bağlantı ve QR kod oturum başlayınca görünür.") else tr("The link and the QR code appear when the party starts.", "Bağlantı ve QR kod parti başlayınca görünür."))
                    else Column(Modifier.padding(horizontal = 20.dp, vertical = 6.dp).fillMaxWidth().frosted().padding(horizontal = 16.dp, vertical = 22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.clip(RoundedCornerShape(22.dp)).background(Color.White).padding(14.dp)) { QrCode(sync.partyLink(party.code), 200.dp) }
                        Spacer(Modifier.height(16.dp))
                        Text(
                            tr("Friends you invite walk straight in. Anyone else with this code or link asks to join, and you say yes.", "Davet ettiğiniz arkadaşlar doğrudan girer. Bu kod veya bağlantıyla gelen diğer kişiler katılma isteği gönderir, siz onaylarsınız."),
                            style = AppTheme.type.subhead, color = c.secondaryLabel, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.padding(horizontal = 8.dp),
                        )
                    }
                    }
                }
                if (party != null) item(key = "qr-actions") {
                    Column(Modifier.animateItem(itemFade, itemMove, itemFade)) {
                        Row(Modifier.padding(horizontal = 20.dp, vertical = 8.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.weight(1f)) { BigAction(tr("Share Link", "Bağlantıyı Paylaş")) { shareText(context, sync.partyLink(party.code)) } }
                            Spacer(Modifier.width(12.dp))
                            GlassRound(Icons.Rounded.PowerSettingsNew, if (isGroup) tr("End Session", "Oturumu Bitir") else tr("End Party", "Partiyi Bitir"), size = 52.dp, tint = c.accent) {
                                com.enes.liquidtube.ui.components.Confirm.endSession(isGroup) { scope.launch { sync.endParty(); mine = null; picked = emptySet(); tab = 0 } }
                            }
                        }
                        // Who is in, and who is waiting at the door.
                        Row(Modifier.padding(horizontal = 20.dp, vertical = 6.dp).fillMaxWidth().frosted().padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (party.members.isNotEmpty()) { com.enes.liquidtube.ui.components.AvatarStack(party.members, 30.dp, c.background, max = 3); Spacer(Modifier.width(12.dp)) }
                            Column(Modifier.weight(1f)) {
                                Text((party.members.size + 1).toString() + " " + tr("listening", "dinliyor"), style = AppTheme.type.subhead.copy(fontWeight = FontWeight.Bold), color = c.label)
                                Text(
                                    if (party.requests.isNotEmpty()) party.requests.size.toString() + " " + tr("asking to join", "katılmak istiyor") else tr("No one is waiting", "Bekleyen yok"),
                                    style = AppTheme.type.footnote, color = if (party.requests.isNotEmpty()) c.accent else c.secondaryLabel,
                                )
                            }
                            if (party.requests.isNotEmpty()) Action(tr("Review", "Gözden geçir"), strong = false) { tab = 0 }
                        }
                    }
                }
            }
            problem?.let { item { Status(it) } }
            // A radio station (or On Air) is not a song to share: a party or group session plays songs, so it cannot start over one
            // (unless it was opened from a song, which then takes the station's place).
            if (party == null && shown == 0 && radioNow && seed == null) item(key = "radio-block") {
                StatusBanner(
                Icons.Rounded.Sensors,
                tr("A radio station is playing", "Bir radyo istasyonu çalıyor"),
                if (isGroup) tr("A group session plays songs, not a station. Stop the radio to start one.", "Grup oturumu istasyon değil şarkı çalar. Başlatmak için radyoyu durdurun.")
                else tr("A party plays songs, not a station. Stop the radio to start one.", "Parti istasyon değil şarkı çalar. Başlatmak için radyoyu durdurun."),
                tr("Stop Radio", "Radyoyu Durdur"),
            ) { connection.stopRadio() }
            }
            if (party == null && shown == 0 && (!radioNow || seed != null)) item(key = "start") {
                Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 32.dp)) {
                    BigAction(if (busy) tr("Starting…", "Başlıyor…") else (if (isGroup) tr("Start Group Session", "Grup Oturumunu Başlat") else tr("Start Party", "Partiyi Başlat")) + if (picked.isNotEmpty()) " · " + picked.size else "") {
                        if (busy) return@BigAction
                        busy = true
                        scope.launch {
                            // The song it was opened from plays next (or first, if nothing is playing).
                            seed?.let { if (connection.current.value == null || radioNow) connection.playSong(it) else connection.playNext(it) }
                            val songs = listOfNotNull(connection.current.value) + connection.upNext.value.filterNot { it.auto }.map { it.song }   // the autoplay songs are not the party's picks
                            val code = sync.beginParty(songs.distinctBy { it.id }, picked.toList(), group = isGroup)
                            busy = false
                            if (code == null) problem = tr("Couldn't start the party", "Parti başlatılamadı") else { problem = null; picked = emptySet(); tab = 3; refresh() }
                        }
                    }
                }
            }
        }
    }
}

/** A round glass button with its name under it. */
@Composable
internal fun LabeledRound(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, selected: Boolean = false, danger: Boolean = false, onClick: () -> Unit) {
    val c = AppTheme.colors
    Column(Modifier.width(68.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(54.dp).bounceClick(onClick = onClick).frosted(CircleShape, strong = true)
                .then(if (selected) Modifier.border(1.6.dp, c.accent, CircleShape) else if (danger) Modifier.border(1.dp, c.accent.copy(alpha = 0.5f), CircleShape) else Modifier),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, label, tint = if (selected || danger) c.accent else c.label, modifier = Modifier.size(25.dp)) }
        Spacer(Modifier.height(5.dp))
        Text(label, style = AppTheme.type.caption, color = if (selected) c.accent else c.secondaryLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
internal fun SectionLabel(text: String) {
    Text(text.upperInApp(), style = AppTheme.type.footnote.copy(fontWeight = FontWeight.SemiBold), color = AppTheme.colors.secondaryLabel,
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 6.dp))
}

@Composable
private fun PersonRow(name: String, note: String, actions: @Composable () -> Unit) {
    val c = AppTheme.colors
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Avatar(name, 42.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(name, style = AppTheme.type.headline, color = c.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (note.isNotBlank()) Text(note, style = AppTheme.type.footnote, color = c.secondaryLabel)
        }
        actions()
    }
}

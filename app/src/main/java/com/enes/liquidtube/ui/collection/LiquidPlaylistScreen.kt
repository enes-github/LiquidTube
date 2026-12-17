package com.enes.liquidtube.ui.collection

import com.enes.liquidtube.data.runSuspendCatching
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.border
import com.enes.liquidtube.sync.accentCapsule
import com.enes.liquidtube.sync.frosted
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.lazy.LazyRow
import com.enes.liquidtube.sync.setCover
import com.enes.liquidtube.sync.invite
import com.enes.liquidtube.sync.friends
import com.enes.liquidtube.ui.components.Artwork
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowCircleDown
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.enes.innertube.models.SongItem
import com.enes.liquidtube.playback.LocalPlayerConnection
import com.enes.liquidtube.sync.MINE
import com.enes.liquidtube.sync.SharedCache
import com.enes.liquidtube.sync.ServerApi
import com.enes.liquidtube.sync.SharedPlaylist
import com.enes.liquidtube.sync.SyncedPlaylists
import com.enes.liquidtube.sync.addSongsTo
import com.enes.liquidtube.sync.failed
import com.enes.liquidtube.sync.createShared
import com.enes.liquidtube.sync.rememberServerSync
import com.enes.liquidtube.sync.setPrivate
import com.enes.liquidtube.sync.sharedAction
import com.enes.liquidtube.sync.sharedPlaylist
import com.enes.liquidtube.sync.shareLink
import com.enes.liquidtube.ui.components.Avatar
import com.enes.liquidtube.ui.components.GlassIconButton
import com.enes.liquidtube.ui.components.InlineTitleBar
import com.enes.liquidtube.ui.components.LocalBottomInset
import com.enes.liquidtube.ui.components.LocalOverlay
import com.enes.liquidtube.ui.components.MenuAction
import com.enes.liquidtube.ui.components.MenuSpec
import com.enes.liquidtube.ui.components.NavBarHeight
import com.enes.liquidtube.ui.components.PlaylistCover
import com.enes.liquidtube.ui.components.PromptSpec
import com.enes.liquidtube.ui.components.SongRow
import com.enes.liquidtube.ui.components.TintedBackdrop
import com.enes.liquidtube.ui.components.bounceClick
import com.enes.liquidtube.ui.glass.glassSource
import com.enes.liquidtube.ui.glass.rememberGlassBackdrop
import com.enes.liquidtube.ui.library.FindField
import com.enes.liquidtube.ui.theme.AppTheme
import com.enes.liquidtube.ui.theme.tr
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * A LiquidTube playlist, built like a YouTube Music one: cover, title, Play and Shuffle, who is in it, then the songs
 * (with who added each) and suggestions from YouTube Music. Share and a ••• menu sit top right; Edit removes songs.
 * It is one of the account's own playlists ("mine:…", private to you) or one shared with friends.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LiquidPlaylistScreen(id: String, onBack: () -> Unit) {
    val connection = LocalPlayerConnection.current ?: return
    val sync = rememberServerSync()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val c = AppTheme.colors
    val overlay = LocalOverlay.current
    val status by sync.status.collectAsStateWithLifecycle()
    val bump by sync.together.collectAsStateWithLifecycle()
    val backdrop = rememberGlassBackdrop()
    val listState = rememberLazyListState()
    var list by remember(id) { mutableStateOf<SharedPlaylist?>(null) }
    var gone by remember(id) { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }
    var adding by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var found by remember { mutableStateOf<List<SongItem>?>(null) }
    var suggestions by remember(id) { mutableStateOf<List<SongItem>?>(null) }

    val mineKey = id.takeIf { it.startsWith(MINE) }?.removePrefix(MINE)
    val accountLists = SyncedPlaylists.accounts
    // Reading doesn't count as a change, so our own changes bump `together` and land here too.
    LaunchedEffect(id, bump, status.signedIn, accountLists) {
        if (mineKey != null) {
            // The account's own playlist: it is right here, and goes to the web player and the other phones by itself.
            val own = accountLists.firstOrNull { it.id == mineKey }
            if (own == null) gone = true
            else { list = SharedPlaylist(own.title, status.account, true, true, emptyList(), own.songs.map { it to status.account }, false, own.cover); gone = false; problem = null }
        } else {
            runSuspendCatching { sync.sharedPlaylist(id) }.onSuccess { list = it; gone = false; problem = null; SharedCache.savePlaylist(context, id, it) }
                .onFailure {
                    if ((it as? ServerApi.HttpError)?.code == 404) gone = true
                    // No connection: the copy from the last visit, with the songs that aren't downloaded greyed out.
                    else SharedCache.playlist(context, id)?.let { cached -> if (list == null) list = cached } ?: run { problem = failed(it) }
                }
        }
    }
    fun act(then: () -> Unit = {}, work: suspend () -> Unit) {
        scope.launch { runSuspendCatching { work() }.onSuccess { problem = null; then() }.onFailure { problem = failed(it) } }
    }
    fun toast(text: String) = android.widget.Toast.makeText(context, text, android.widget.Toast.LENGTH_LONG).show()

    val shown = list
    val songs = shown?.songs?.map { it.first }.orEmpty()
    val downloads by connection.downloads.downloads.collectAsStateWithLifecycle()
    val allDownloaded = songs.isNotEmpty() && songs.all { downloads[it.id]?.isDone == true }
    val downloading = songs.any { downloads[it.id]?.isActive == true }
    val isPrivate = mineKey != null || shown?.private == true

    // Suggestions come from YouTube Music and follow what is in the playlist.
    val songKey = songs.joinToString(",") { it.id }
    LaunchedEffect(shown?.title, songKey) {
        if (shown != null) suggestions = runCatching { connection.suggestForPlaylist(shown.title, songs) }.getOrDefault(emptyList())
    }
    // Searching while Add Songs is open.
    LaunchedEffect(query) {
        if (query.isBlank()) { found = null; return@LaunchedEffect }
        delay(350)
        found = connection.searchSongs(query).getOrDefault(emptyList())
    }

    // Inviting: a playlist made with friends opens the invite sheet (its link, and your friends to add straight in).
    // One on your own account is made shared first, with the same songs and cover; it stays among your playlists.
    var inviteSheet by remember(id) { mutableStateOf(false) }
    var coverSheet by remember(id) { mutableStateOf(false) }
    LaunchedEffect(id, shown != null) {
        if (shown != null && com.enes.liquidtube.ui.navigation.PendingNav.invite.value == id) {
            com.enes.liquidtube.ui.navigation.PendingNav.invite.value = null
            inviteSheet = true
        }
    }
    val collaborate = {
        val now = shown
        if (now != null) {
            when {
                mineKey == null && now.private && !now.mine -> toast(tr("It is private. Only the owner can invite people.", "Özel. Yalnızca sahibi davet edebilir."))
                mineKey == null -> inviteSheet = true
                else -> overlay.prompt(PromptSpec(
                    title = tr("Make Public", "Herkese Açık Yap"),
                    message = tr("Friends can open and add to a playlist once it is shared. This one becomes a shared playlist with the same songs and cover. You can invite friends or send a link, and make it private again later.", "Arkadaşlar, liste paylaşıldıktan sonra açıp ekleme yapabilir. Bu liste aynı şarkılar ve kapakla paylaşılan bir listeye dönüşür. Arkadaşları davet edebilir veya bağlantı gönderebilirsiniz; sonra yeniden özel yapabilirsiniz."),
                    initial = now.title, placeholder = now.title, confirm = tr("Make Public", "Herkese Açık Yap"),
                    onConfirm = { name ->
                        act {
                            val made = sync.createShared(name.ifBlank { now.title }, songs)
                            now.cover?.let { sync.setCover(made, it) }
                            sync.deleteAccountPlaylist(mineKey)
                            com.enes.liquidtube.ui.navigation.PendingNav.invite.value = made
                            com.enes.liquidtube.ui.navigation.PendingNav.link.value = "together" to made
                            onBack()
                        }
                    },
                ))
            }
        }
    }
    // A new cover: from the song art, a photo from the phone (shrunk to a small square), or back to the collage.
    val applyCover = { cover: String? ->
        act { if (mineKey != null) sync.changeAccountPlaylist(mineKey) { it.copy(cover = cover) } else sync.setCover(id, cover) }
    }
    val rename = {
        val now = shown
        if (now != null && now.mine) overlay.prompt(PromptSpec(
            title = tr("Rename Playlist", "Çalma Listesini Yeniden Adlandır"), initial = now.title, placeholder = now.title, confirm = tr("Rename", "Yeniden Adlandır"),
            onConfirm = { name ->
                if (name.isNotBlank()) act {
                    if (mineKey != null) sync.changeAccountPlaylist(mineKey) { it.copy(title = name) } else sync.sharedAction(id, "rename", buildJsonObject { put("title", name) })
                }
            },
        ))
    }
    val delete = {
        overlay.prompt(PromptSpec(
            title = tr("Delete Playlist?", "Liste Silinsin mi?"),
            message = if (mineKey != null) tr("It is deleted from your account, on every device.", "Hesabınızdan, tüm cihazlarda silinir.") else tr("It is deleted for everyone in it.", "Listedeki herkes için silinir."),
            confirm = tr("Delete", "Sil"), destructive = true,
            onConfirm = { act(then = onBack) { if (mineKey != null) sync.deleteAccountPlaylist(mineKey) else sync.sharedAction(id, "delete") } },
        ))
    }
    val menu: () -> MenuSpec? = {
        val now = shown
        if (now == null) null else MenuSpec(
            title = now.title,
            subtitle = if (mineKey != null) tr("Private to you", "Yalnızca size özel") else if (now.private) tr("Private", "Özel") else tr("With friends", "Arkadaşlarla"),
            groups = listOf(
                buildList {
                    if (status.signedIn) add(MenuAction(tr("Add Songs", "Şarkı Ekle"), Icons.Rounded.Add) { adding = true; editing = false })
                    add(MenuAction(if (editing) tr("Done Editing", "Düzenlemeyi Bitir") else tr("Edit", "Düzenle"), if (editing) Icons.Rounded.Check else Icons.Rounded.Edit) { editing = !editing; adding = false })
                },
                buildList {
                    if (songs.isNotEmpty()) add(MenuAction(tr("Add to Queue", "Sıraya Ekle"), Icons.AutoMirrored.Rounded.PlaylistAdd) { songs.forEach(connection::addToQueue) })
                    if (songs.isNotEmpty()) add(MenuAction(tr("Download", "İndir"), Icons.Rounded.ArrowCircleDown) { connection.downloads.download(songs) })
                    if (mineKey != null) add(MenuAction(tr("Make Public", "Herkese Açık Yap"), Icons.Rounded.Public) { collaborate() })
                    add(MenuAction(tr("Collaborate", "İşbirliği Yap"), Icons.Rounded.PersonAdd) { collaborate() })
                    if (mineKey == null && now.mine) add(
                        MenuAction(
                            if (now.private) tr("Allow Invites", "Davetlere İzin Ver") else tr("Make Private", "Özel Yap"),
                            if (now.private) Icons.Rounded.LockOpen else Icons.Rounded.Lock,
                        ) { act { sync.setPrivate(id, !now.private) } },
                    )
                },
                buildList {
                    if (now.mine) add(MenuAction(tr("Delete Playlist", "Listeyi Sil"), Icons.Rounded.Delete, destructive = true) { delete() })
                    else if (now.member) add(MenuAction(tr("Leave Playlist", "Listeden Ayrıl"), Icons.Rounded.RemoveCircleOutline, destructive = true) { com.enes.liquidtube.ui.components.Confirm.leavePlaylist(now.title) { act(then = onBack) { sync.sharedAction(id, "leave") } } })
                },
            ).filter { it.isNotEmpty() },
        )
    }

    val collapsed by remember { derivedStateOf { listState.firstVisibleItemIndex > 1 } }
    val scrolled by remember { derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 4 } }

    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().glassSource(backdrop, c.background)) {
            TintedBackdrop(songs.firstOrNull()?.thumbnailUrl) {
                if (listState.firstVisibleItemIndex == 0) listState.firstVisibleItemScrollOffset.toFloat() else 2000f
            }
            when {
                gone -> Text(tr("This playlist isn't available any more.", "Bu liste artık mevcut değil."), style = AppTheme.type.subhead, color = c.secondaryLabel,
                    modifier = Modifier.statusBarsPadding().padding(top = com.enes.liquidtube.ui.components.HeroTop + 16.dp, start = 24.dp, end = 24.dp))
                shown == null -> Text(problem ?: tr("Loading…", "Yükleniyor…"), style = AppTheme.type.subhead, color = c.secondaryLabel,
                    modifier = Modifier.statusBarsPadding().padding(top = com.enes.liquidtube.ui.components.HeroTop + 16.dp, start = 24.dp, end = 24.dp))
                else -> LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(bottom = LocalBottomInset.current + 40.dp)) {
                    // The cover starts below the floating buttons, which moved down with the shared top gap.
                    item(key = "top-space") { Spacer(Modifier.statusBarsPadding().height(com.enes.liquidtube.ui.components.HeroTop)) }
                    item(key = "header") {
                        val people = listOf(shown.by) + shown.members
                        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(contentAlignment = Alignment.BottomEnd) {
                                PlaylistCover(
                                    shown.cover?.let { listOf(it) } ?: songs.mapNotNull { it.thumbnailUrl }.distinct().take(4),
                                    Modifier.size(210.dp).shadow(30.dp, RoundedCornerShape(14.dp), ambientColor = Color.Black.copy(0.35f), spotColor = Color.Black.copy(0.5f))
                                        .then(if (editing && shown.mine) Modifier.clickable { coverSheet = true } else Modifier),
                                )
                                // Editing: the cover darkens, with a "+ Change" over it.
                                if (editing && shown.mine) Box(
                                    Modifier.size(210.dp).clip(RoundedCornerShape(14.dp)).background(Color.Black.copy(alpha = 0.5f)).clickable { coverSheet = true },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clip(CircleShape).background(Color.White.copy(alpha = 0.22f)).padding(horizontal = 16.dp, vertical = 9.dp)) {
                                        Icon(Icons.Rounded.Add, null, tint = Color.White, modifier = Modifier.size(20.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(tr("Change", "Değiştir"), style = AppTheme.type.headline, color = Color.White)
                                    }
                                }
                            }
                            Spacer(Modifier.height(20.dp))
                            Text(shown.title, style = AppTheme.type.title1.copy(fontSize = 26.sp, lineHeight = 31.sp), color = c.label, textAlign = TextAlign.Center, maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 28.dp))
                            Text(
                                if (people.size > 1) tr("With %s", "%s ile").format(people.take(3).joinToString(", ")) else tr("By %s", "%s'in").format(shown.by),
                                style = AppTheme.type.title3.copy(fontWeight = FontWeight.Medium), color = c.accent, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 28.dp, vertical = 3.dp),
                            )
                            // Who can get in: private ones are only for you, or the people already in it.
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(if (isPrivate) Icons.Rounded.Lock else Icons.Rounded.Public, null, tint = c.secondaryLabel, modifier = Modifier.size(13.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    (if (mineKey != null) tr("PRIVATE · ONLY YOU", "ÖZEL · YALNIZCA SİZ") else if (shown.private) tr("PRIVATE · ONLY PEOPLE IN IT", "ÖZEL · YALNIZCA İÇİNDEKİLER") else tr("ANYONE WITH THE LINK CAN ADD", "BAĞLANTISI OLAN HERKES EKLEYEBİLİR")) +
                                        " · " + tr("%d SONGS", "%d ŞARKI").format(songs.size),
                                    style = AppTheme.type.caption.copy(fontWeight = FontWeight.SemiBold, letterSpacing = 0.4.sp), color = c.secondaryLabel,
                                )
                            }
                            Spacer(Modifier.height(14.dp))
                            PlayActionRow(
                                onPlay = if (songs.isNotEmpty()) ({ connection.play(songs) }) else null,
                                left = SideAction(Icons.Rounded.Shuffle, tr("Shuffle", "Karıştır"), enabled = songs.isNotEmpty()) { connection.shufflePlay(songs) },
                                right = SideAction(
                                    if (allDownloaded) Icons.Rounded.DownloadDone else Icons.Rounded.ArrowCircleDown,
                                    when { allDownloaded -> tr("Downloaded", "İndirildi"); downloading -> tr("Downloading", "İndiriliyor"); else -> tr("Download", "İndir") },
                                    enabled = songs.isNotEmpty() && !allDownloaded && !downloading, active = allDownloaded || downloading,
                                ) { connection.downloads.download(songs) },
                            )
                            // Who is in it, right under Play.
                            Row(
                                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
                            ) {
                                people.forEach { who ->
                                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(62.dp)) {
                                        Avatar(who, 46.dp)
                                        Text(who, style = AppTheme.type.caption, color = c.secondaryLabel, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
                                    }
                                }
                                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(62.dp).bounceClick { collaborate() }) {
                                    Box(Modifier.size(46.dp).clip(CircleShape).background(c.fill), contentAlignment = Alignment.Center) {
                                        Icon(Icons.Rounded.PersonAdd, tr("Invite", "Davet Et"), tint = c.accent, modifier = Modifier.size(22.dp))
                                    }
                                    Text(tr("Invite", "Davet Et"), style = AppTheme.type.caption, color = c.accent, maxLines = 1, modifier = Modifier.padding(top = 4.dp))
                                }
                            }
                            Spacer(Modifier.height(14.dp))
                            FlowRow(
                                Modifier.padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                if (status.signedIn) PlaylistPill(if (adding) Icons.Rounded.Check else Icons.Rounded.Add, if (adding) tr("Done", "Bitti") else tr("Add Songs", "Şarkı Ekle"), accent = !adding, active = adding) { adding = !adding; if (adding) editing = false }
                                PlaylistPill(if (editing) Icons.Rounded.Check else Icons.Rounded.Edit, if (editing) tr("Done", "Bitti") else tr("Edit", "Düzenle"), active = editing) { editing = !editing; if (editing) adding = false }
                                if (editing && shown.mine) PlaylistPill(Icons.Rounded.Edit, tr("Rename", "Yeniden Adlandır")) { rename() }
                                if (status.signedIn && !shown.member) PlaylistPill(Icons.Rounded.Add, tr("Save to Library", "Kitaplığa Kaydet")) { act { sync.sharedAction(id, "join") } }
                            }
                            problem?.let { Text(it, style = AppTheme.type.subhead, color = c.secondaryLabel, modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)) }
                            if (!status.signedIn) Text(tr("Sign in to YılanSoft to add songs.", "Şarkı eklemek için YılanSoft hesabına giriş yapın."), style = AppTheme.type.subhead, color = c.secondaryLabel, modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp))
                            Spacer(Modifier.height(22.dp))
                        }
                    }
                    if (adding) {
                        // Add Songs: search, and before you type, suggestions that change as songs are added.
                        item(key = "search") { FindField(query, tr("Search for songs", "Şarkı ara")) { query = it } }
                        val there = songs.map { it.id }.toSet()
                        val results = found
                        if (query.isBlank()) {
                            item(key = "suggested-for") {
                                Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 6.dp)) {
                                    Text(tr("Suggested for “%s”", "“%s” için öneriler").format(shown.title), style = AppTheme.type.title3.copy(fontWeight = FontWeight.Bold), color = c.label)
                                    Text(tr("These change as you add songs. From YouTube Music.", "Bunlar siz şarkı ekledikçe değişir. YouTube Music'ten."), style = AppTheme.type.footnote, color = c.secondaryLabel)
                                }
                            }
                            val offer = suggestions
                            if (offer == null) item(key = "suggested-loading") { Text(tr("Loading…", "Yükleniyor…"), style = AppTheme.type.subhead, color = c.secondaryLabel, modifier = Modifier.padding(20.dp)) }
                            else items(offer.take(20), key = { "a-" + it.id }) { song ->
                                SongRow(song, onClick = { connection.play(listOf(song), 0) }, trailing = { AddCircle(song.id in there) { if (song.id !in there) act { sync.addSongsTo(id, listOf(song)) } } })
                            }
                        } else if (results == null) {
                            item(key = "searching") { Text(tr("Searching…", "Aranıyor…"), style = AppTheme.type.subhead, color = c.secondaryLabel, modifier = Modifier.padding(20.dp)) }
                        } else if (results.isEmpty()) {
                            item(key = "none") { Text(tr("No songs found", "Şarkı bulunamadı"), style = AppTheme.type.subhead, color = c.secondaryLabel, modifier = Modifier.padding(20.dp)) }
                        } else items(results, key = { "r-" + it.id }) { song ->
                            SongRow(song, onClick = { connection.play(listOf(song), 0) }, trailing = { AddCircle(song.id in there) { if (song.id !in there) act { sync.addSongsTo(id, listOf(song)) } } })
                        }
                        item(key = "adding-end") { Spacer(Modifier.height(20.dp)) }
                    } else {
                        if (songs.isEmpty()) item(key = "empty") {
                            Text(tr("No songs yet. Add some, or pick from the suggestions below.", "Henüz şarkı yok. Ekleyin veya aşağıdaki önerilerden seçin."), style = AppTheme.type.subhead, color = c.secondaryLabel, modifier = Modifier.padding(horizontal = 24.dp, vertical = 10.dp))
                        }
                        val seen = HashMap<String, Int>()
                        val keys = shown.songs.map { (s, _) -> "${s.id}#${seen.merge(s.id, 1, Int::plus)}" }
                        itemsIndexed(shown.songs, key = { i, _ -> keys[i] }) { i, (song, addedBy) ->
                            val mayRemove = shown.mine || (status.signedIn && addedBy == status.account)
                            val removeIt = {
                                act {
                                    if (mineKey != null) sync.changeAccountPlaylist(mineKey) { it.copy(songs = it.songs.filterNot { s -> s.id == song.id }) }
                                    else sync.sharedAction(id, "remove", buildJsonObject { put("songId", song.id) })
                                }
                            }
                            SongRow(
                                song, onClick = { connection.play(songs, i) }, showDivider = i != shown.songs.lastIndex,
                                line = listOf(song.artists, if (addedBy.isNotBlank() && !(mineKey != null)) tr("Added by %s", "Ekleyen: %s").format(addedBy) else "").filter { it.isNotBlank() }.joinToString(" · "),
                                menuExtra = if (mayRemove) listOf(MenuAction(tr("Remove from Playlist", "Çalma Listesinden Kaldır"), Icons.Rounded.RemoveCircleOutline, destructive = true) { com.enes.liquidtube.ui.components.Confirm.removeFromPlaylist(song.title) { removeIt() } }) else emptyList(),
                                // Edit mode: a red minus removes the song, as on a YouTube Music playlist.
                                leading = if (editing && mayRemove) {
                                    {
                                        Box(Modifier.size(46.dp).clip(CircleShape).clickable { com.enes.liquidtube.ui.components.Confirm.removeFromPlaylist(song.title) { removeIt() } }, contentAlignment = Alignment.Center) {
                                            Box(Modifier.size(24.dp).clip(CircleShape).background(Color(0xFFFF3B30)), contentAlignment = Alignment.Center) {
                                                Box(Modifier.size(width = 11.dp, height = 2.5.dp).clip(RoundedCornerShape(2.dp)).background(Color.White))
                                            }
                                        }
                                    }
                                } else null,
                            )
                        }
                        if (status.signedIn) {
                            item(key = "suggest-header") {
                                Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 24.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(tr("Suggested Songs", "Önerilen Şarkılar"), style = AppTheme.type.title3.copy(fontWeight = FontWeight.Bold), color = c.label)
                                        Text(
                                            if (songs.isEmpty()) tr("Based on the name and what you listen to", "Ada ve dinlediklerinize göre") else tr("From YouTube Music, based on what's in it", "YouTube Music'ten, içindekilere göre"),
                                            style = AppTheme.type.footnote, color = c.secondaryLabel,
                                        )
                                    }
                                    Box(Modifier.size(40.dp).clip(CircleShape).clickable { scope.launch { suggestions = null; suggestions = runCatching { connection.suggestForPlaylist(shown.title, songs) }.getOrDefault(emptyList()).shuffled() } }, contentAlignment = Alignment.Center) {
                                        Icon(Icons.Rounded.Refresh, tr("More Suggestions", "Daha Fazla Öneri"), tint = c.accent, modifier = Modifier.size(22.dp))
                                    }
                                }
                            }
                            val offer = suggestions
                            if (offer == null) item(key = "suggest-loading") { Text(tr("Loading…", "Yükleniyor…"), style = AppTheme.type.subhead, color = c.secondaryLabel, modifier = Modifier.padding(20.dp)) }
                            else items(offer.take(10), key = { "s-" + it.id }) { song ->
                                SongRow(song, onClick = { connection.play(listOf(song), 0) }, trailing = {
                                    AddCircle { act { sync.addSongsTo(id, listOf(song)); suggestions = suggestions?.filterNot { it.id == song.id } } }
                                })
                            }
                        }
                    }
                }
            }
        }
        if (coverSheet && shown != null) CoverDialog(songs, hasCover = shown.cover != null, onPick = { applyCover(it); coverSheet = false }, close = { coverSheet = false })
        if (inviteSheet && shown != null) InviteDialog(id, shown.title, shown.members + shown.by, close = { inviteSheet = false })
        InlineTitleBar(
            shown?.title.orEmpty(), visible = collapsed, backdrop = backdrop, scrolled = scrolled,
            tint = AppTheme.colors.background.copy(alpha = 0.3f), buttons = PaddingValues(start = 70.dp, end = 130.dp),
        )
        GlassIconButton(backdrop, Icons.Rounded.ChevronLeft, tr("Back", "Geri"), onBack, Modifier.statusBarsPadding().padding(start = 14.dp, top = com.enes.liquidtube.ui.components.BackButtonTop))
        Box(Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(end = 14.dp, top = com.enes.liquidtube.ui.components.BackButtonTop)) {
            GlassActionsCapsule(backdrop, c.label, onShare = { collaborate() }, menu = menu)
        }
    }
}

/** A photo from the phone, cropped to a square and shrunk to a small JPEG as a data address (it travels with the playlist). */
private suspend fun photoCover(context: android.content.Context, uri: android.net.Uri): String? = withContext(Dispatchers.IO) {
    runCatching {
        val source = context.contentResolver.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it) } ?: return@runCatching null
        val side = minOf(source.width, source.height)
        val square = android.graphics.Bitmap.createBitmap(source, (source.width - side) / 2, (source.height - side) / 2, side, side)
        for (size in intArrayOf(360, 300, 240)) for (quality in intArrayOf(80, 65, 50)) {
            val scaled = android.graphics.Bitmap.createScaledBitmap(square, size, size, true)
            val bytes = java.io.ByteArrayOutputStream().also { scaled.compress(android.graphics.Bitmap.CompressFormat.JPEG, quality, it) }.toByteArray()
            if (bytes.size <= 40_000) return@runCatching "data:image/jpeg;base64," + android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)
        }
        null
    }.getOrNull()
}

/** Edit › cover: a photo, the art of one of its songs, or back to the automatic collage. */
@Composable
private fun CoverDialog(songs: List<SongItem>, hasCover: Boolean, onPick: (String?) -> Unit, close: () -> Unit) {
    val c = AppTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var problem by remember { mutableStateOf<String?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch { photoCover(context, uri)?.let(onPick) ?: run { problem = tr("That picture couldn't be used.", "Bu resim kullanılamadı.") } }
    }
    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        com.enes.liquidtube.sync.GlassPanel(Modifier.padding(horizontal = 20.dp).fillMaxWidth()) {
          Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(tr("Change Cover", "Kapağı Değiştir"), style = AppTheme.type.title2.copy(fontWeight = FontWeight.ExtraBold), color = c.label, modifier = Modifier.padding(horizontal = 20.dp))
            Row(Modifier.padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PlaylistPill(Icons.Rounded.PhotoCamera, tr("Choose a Photo", "Fotoğraf Seç"), accent = true) {
                    picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }
                if (hasCover) PlaylistPill(Icons.Rounded.Refresh, tr("Automatic", "Otomatik")) { onPick(null) }
            }
            problem?.let { Text(it, style = AppTheme.type.footnote, color = c.secondaryLabel, modifier = Modifier.padding(horizontal = 20.dp)) }
            if (songs.isNotEmpty()) {
                Text(tr("Or use a song's cover", "Veya bir şarkının kapağını kullanın"), style = AppTheme.type.subhead.copy(fontWeight = FontWeight.SemiBold), color = c.secondaryLabel, modifier = Modifier.padding(horizontal = 20.dp))
                LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(songs.mapNotNull { it.thumbnailUrl }.distinct().take(40)) { url ->
                        Artwork(url, Modifier.size(84.dp).bounceClick { onPick(com.enes.innertube.hiResThumbnail(url, 544)) }, corner = 10.dp)
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), horizontalArrangement = Arrangement.End) {
                Text(tr("Cancel", "İptal"), style = AppTheme.type.headline.copy(fontWeight = FontWeight.Bold), color = c.accent, modifier = Modifier.bounceClick(onClick = close).padding(8.dp))
            }
          }
        }
    }
}

/** Collaborate: send the link, or add friends from your friend list straight into the playlist. */
@Composable
private fun InviteDialog(id: String, title: String, inIt: List<String>, close: () -> Unit) {
    val c = AppTheme.colors
    val context = LocalContext.current
    val sync = rememberServerSync()
    val scope = rememberCoroutineScope()
    val bump by sync.together.collectAsStateWithLifecycle()
    var friends by remember { mutableStateOf<List<String>?>(null) }
    var added by remember { mutableStateOf(setOf<String>()) }
    var problem by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(bump) { friends = runCatching { sync.friends().friends.map { it.name } }.getOrDefault(friends ?: emptyList()) }
    val there = inIt.map { it.lowercase() }.toSet() + added.map { it.lowercase() }
    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        com.enes.liquidtube.sync.GlassPanel(Modifier.padding(horizontal = 20.dp).fillMaxWidth()) {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(tr("Invite to “%s”", "“%s” için davet").format(title), style = AppTheme.type.title2.copy(fontWeight = FontWeight.ExtraBold), color = c.label, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 20.dp))
            // The link, as a glass card with the red capsule.
            Row(
                Modifier.padding(horizontal = 16.dp).fillMaxWidth().frosted().padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(42.dp).clip(CircleShape).background(c.accent.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Public, null, tint = c.accent, modifier = Modifier.size(22.dp)) }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(tr("Share a Link", "Bağlantı Paylaş"), style = AppTheme.type.headline.copy(fontWeight = FontWeight.Bold), color = c.label)
                    Text(tr("Anyone with it can open and add songs", "Bağlantıya sahip herkes açıp şarkı ekleyebilir"), style = AppTheme.type.footnote, color = c.secondaryLabel)
                }
                Text(
                    tr("Share", "Paylaş"), style = AppTheme.type.subhead.copy(fontWeight = FontWeight.Bold), color = Color.White,
                    modifier = Modifier.bounceClick {
                        context.startActivity(android.content.Intent.createChooser(
                            android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT, shareLink(id)), title))
                    }.accentCapsule().padding(horizontal = 18.dp, vertical = 9.dp),
                )
            }
            Text(tr("Or add a friend", "Veya bir arkadaş ekleyin"), style = AppTheme.type.subhead.copy(fontWeight = FontWeight.SemiBold), color = c.secondaryLabel, modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp))
            val list = friends
            when {
                list == null -> Text(tr("Loading…", "Yükleniyor…"), style = AppTheme.type.subhead, color = c.secondaryLabel, modifier = Modifier.padding(horizontal = 24.dp))
                list.isEmpty() -> Text(tr("No friends yet. Add some from the Friends button in Library.", "Henüz arkadaş yok. Kitaplık'taki Arkadaşlar düğmesinden ekleyin."), style = AppTheme.type.subhead, color = c.secondaryLabel, modifier = Modifier.padding(horizontal = 24.dp))
                else -> Column(Modifier.padding(horizontal = 16.dp).fillMaxWidth().frosted().padding(vertical = 4.dp)) {
                    list.forEachIndexed { i, who ->
                        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Avatar(who, 40.dp)
                            Spacer(Modifier.width(12.dp))
                            Text(who, style = AppTheme.type.headline.copy(fontWeight = FontWeight.Bold), color = c.label, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (who.lowercase() in there) Text(tr("In playlist", "Listede"), style = AppTheme.type.subhead, color = c.secondaryLabel)
                            else Text(
                                tr("Add", "Ekle"), style = AppTheme.type.subhead.copy(fontWeight = FontWeight.Bold), color = Color.White,
                                modifier = Modifier.bounceClick {
                                    scope.launch { runSuspendCatching { sync.invite(id, who) }.onSuccess { added = added + who; problem = null }.onFailure { problem = failed(it) } }
                                }.accentCapsule().padding(horizontal = 18.dp, vertical = 8.dp),
                            )
                        }
                        if (i != list.lastIndex) androidx.compose.material3.HorizontalDivider(Modifier.padding(horizontal = 14.dp), thickness = 0.5.dp, color = Color.White.copy(alpha = 0.12f))
                    }
                }
            }
            problem?.let { Text(it, style = AppTheme.type.footnote, color = c.secondaryLabel, modifier = Modifier.padding(horizontal = 24.dp)) }
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), horizontalArrangement = Arrangement.End) {
                Text(tr("Done", "Bitti"), style = AppTheme.type.headline.copy(fontWeight = FontWeight.Bold), color = c.accent, modifier = Modifier.bounceClick(onClick = close).padding(8.dp))
            }
          }
        }
    }
}

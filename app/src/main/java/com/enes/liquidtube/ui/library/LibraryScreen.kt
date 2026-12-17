package com.enes.liquidtube.ui.library

import com.enes.liquidtube.ui.components.alphabetRoom
import androidx.compose.material.icons.rounded.PhoneAndroid
import com.enes.liquidtube.ui.theme.upperInApp
import com.enes.liquidtube.sync.createShared
import androidx.compose.material.icons.rounded.Group
import com.enes.liquidtube.ui.components.uniqueKeys
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.unit.Dp
import com.enes.liquidtube.ui.components.isLandscape
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MicExternalOn
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.enes.liquidtube.data.MusicRepository
import com.enes.liquidtube.playback.LocalPlayerConnection
import com.enes.liquidtube.ui.components.CollectionCard
import com.enes.liquidtube.ui.components.EmptyState
import com.enes.liquidtube.ui.components.Gutter
import com.enes.liquidtube.ui.components.LargeTitle
import com.enes.liquidtube.ui.components.LoadingBox
import com.enes.liquidtube.ui.components.LocalBottomInset
import com.enes.liquidtube.ui.components.LocalNavActions
import com.enes.liquidtube.ui.components.PlayShuffleButtons
import com.enes.liquidtube.ui.components.SectionHeader
import com.enes.liquidtube.ui.components.SongCard
import com.enes.liquidtube.ui.components.SongRow
import com.enes.liquidtube.ui.home.AccountButton
import com.enes.liquidtube.ui.theme.AppTheme
import com.enes.liquidtube.ui.components.ScreenScaffold
import com.enes.liquidtube.ui.components.appear
import com.enes.liquidtube.ui.components.LocalOverlay
import com.enes.liquidtube.ui.components.MenuAction
import com.enes.liquidtube.ui.components.PromptSpec
import com.enes.liquidtube.ui.components.bounceClick
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import com.enes.innertube.models.CollectionItem
import com.enes.innertube.models.CollectionType
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.offset
import com.enes.liquidtube.sync.friends
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import com.enes.liquidtube.ui.components.LocalMenus
import com.enes.liquidtube.ui.components.Artwork
import com.enes.liquidtube.ui.components.pressMenu
import com.enes.liquidtube.ui.components.FilterChips
import com.enes.liquidtube.ui.components.CollectionRow
import com.enes.liquidtube.ui.components.GlassGroup
import com.enes.liquidtube.ui.components.GlassGroupRow
import com.enes.liquidtube.ui.components.SongShelf
import com.enes.innertube.models.SongItem
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.ArrowCircleDown
import com.enes.liquidtube.ui.glass.glassChip
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Insights
import coil3.compose.AsyncImage
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.Brush
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

import com.enes.liquidtube.ui.components.SongAlphabet
import com.enes.liquidtube.ui.theme.tr

/** Library list kinds backed by YouTube Music (signed in). */
enum class LibraryKind(val route: String, val browseId: String) {
    Playlists("playlists", "FEmusic_liked_playlists"),
    Albums("albums", "FEmusic_liked_albums"),
    Artists("artists", "FEmusic_library_corpus_track_artists");

        fun title(): String = when (this) {
        Playlists -> tr("Playlists", "Çalma Listeleri")
        Albums -> tr("Albums", "Albümler")
        Artists -> tr("Artists", "Sanatçılar")
    }
}

@Composable
fun LibraryScreen(onOpenList: (String) -> Unit, onOpenLibrary: (String) -> Unit) {
    val connection = LocalPlayerConnection.current ?: return
    val nav = LocalNavActions.current
    val c = AppTheme.colors
    val recents by connection.library.recents.collectAsStateWithLifecycle()
    val favorites by connection.library.favorites.collectAsStateWithLifecycle()
    val loggedIn by connection.auth.isLoggedIn.collectAsStateWithLifecycle()
    val downloadMap by connection.downloads.downloads.collectAsStateWithLifecycle()
    val autoIds by connection.downloads.autoIds.collectAsStateWithLifecycle()
    // Everything with the downloaded badge, whether you or the Offline Mix downloaded it.
    val downloaded = downloadMap.values.filter { it.isDone }.map { it.song }
    val cachedSongs by connection.playCache.cached.collectAsStateWithLifecycle()
    val offlineMix = (downloadMap.values.filter { it.isDone && it.song.id in autoIds }.map { it.song } +
        cachedSongs.filter { downloadMap[it.id]?.isDone != true }).distinctBy { it.id }
    val smartOn by connection.settings.smartDownloads.collectAsStateWithLifecycle()
    val mixPlan by connection.smart.mix.collectAsStateWithLifecycle()
    val play: (List<SongItem>, Int) -> Unit = { songs, i -> connection.play(songs, i) }
    val listening by connection.library.listening.collectAsStateWithLifecycle()
    val replayArt = remember(listening) {
        listening.entries.maxByOrNull { it.key }?.value.orEmpty().entries.sortedByDescending { it.value }
            .mapNotNull { connection.library.songFor(it.key)?.thumbnailUrl }.distinct().take(4)
    }

    // Pinned cards: real artwork collages, like Apple Music's pinned items.
    val pins = buildList {
        add(PinCard(tr("Favorite Songs", "Favori Şarkılar"), songCount(favorites.size), favorites.art(), Icons.Rounded.Star, PinRed) { onOpenList("favorites") })
        add(PinCard(tr("Recently Played", "Son Çalınanlar"), songCount(recents.size), recents.art(), Icons.Rounded.History, PinBlue) { onOpenList("recents") })
        add(PinCard(tr("Replay", "Replay"), tr("Your month in music", "Aylık müzik özeti"), replayArt, Icons.Rounded.Insights, PinOrange) { onOpenList("replay") })
        if (loggedIn) add(PinCard(tr("Liked Songs", "Beğenilen Şarkılar"), "YouTube Music", emptyList(), Icons.Rounded.Favorite, PinPink) { nav.openCollection("VLLM") })
        add(PinCard(tr("Downloaded", "İndirilenler"), songCount(downloaded.size), downloaded.art(), Icons.Rounded.DownloadDone, PinGreen) { onOpenList("downloads") })
        add(PinCard(tr("On This Phone", "Bu Telefonda"), tr("Your music files", "Müzik dosyalarınız"), emptyList(), Icons.Rounded.PhoneAndroid, PinBlue) { onOpenList("local") })
        if (smartOn || offlineMix.isNotEmpty()) {
            val planned = (offlineMix + mixPlan).distinctBy { it.id }.size
            add(PinCard(
                tr("Offline Mix", "Çevrimdışı Karışım"),
                if (planned > offlineMix.size) "${offlineMix.size} / ${songCount(planned)} \u00B7 " + tr("Auto", "Otomatik") else "${songCount(offlineMix.size)} \u00B7 " + tr("Auto", "Otomatik"),
                offlineMix.art(), Icons.Rounded.AutoAwesome, PinPurple,
            ) { onOpenList("offline") })
        }
    }

    val across = if (isLandscape()) 6 else 2 // landscape: all the pins in one row
    val sync = com.enes.liquidtube.sync.rememberServerSync()
    val syncStatus by sync.status.collectAsStateWithLifecycle()
    val shared = com.enes.liquidtube.sync.rememberSharedPlaylists()
    val overlay = com.enes.liquidtube.ui.components.LocalOverlay.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    // Friends playing something right now: shown only while there are some, with no heading left over when there are none.
    var activeFriends by remember { mutableStateOf(emptyList<com.enes.liquidtube.sync.Friend>()) }
    val together by sync.together.collectAsStateWithLifecycle()
    LaunchedEffect(syncStatus.signedIn, together) {
        if (!syncStatus.signedIn) { activeFriends = emptyList(); return@LaunchedEffect }
        while (true) {
            activeFriends = runCatching { sync.friends().friends.filter { it.now != null } }.getOrDefault(activeFriends)
            kotlinx.coroutines.delay(45_000)
        }
    }
    ScreenScaffold(tr("Library", "Kitaplık"), trailing = { FriendsButton(); Spacer(Modifier.width(8.dp)); AccountButton() }) {
        itemsIndexed(pins.chunked(across), key = { i, _ -> "pins-$i" }) { row, pair ->
            Row(
                Modifier.fillMaxWidth().padding(horizontal = Gutter).padding(top = if (row == 0) 6.dp else 0.dp, bottom = 14.dp).appear(row),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                pair.forEach { PinnedCard(it, Modifier.weight(1f)) }
                repeat(across - pair.size) { Spacer(Modifier.weight(1f)) }
            }
        }

        if (activeFriends.isNotEmpty()) item(key = "friends-now") {
            Column(Modifier.appear(1)) {
                SectionHeader(tr("Friends Listening Now", "Şu An Dinleyen Arkadaşlar"), onClick = { com.enes.liquidtube.ui.navigation.PendingNav.link.value = "friends" to "" })
                androidx.compose.foundation.lazy.LazyRow(contentPadding = PaddingValues(horizontal = Gutter), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(activeFriends, key = { it.name }) { friend ->
                        val song = friend.now ?: return@items
                        Row(
                            Modifier.width(250.dp).bounceClick { connection.play(listOf(song), 0) }.clip(RoundedCornerShape(18.dp)).background(c.fill).padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Artwork(com.enes.liquidtube.playback.knownCover(song), Modifier.size(56.dp), corner = 10.dp, small = true)
                            Spacer(Modifier.width(11.dp))
                            Column(Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    com.enes.liquidtube.ui.components.Avatar(friend.name, 18.dp)
                                    Spacer(Modifier.width(6.dp))
                                    Text(friend.name, style = AppTheme.type.caption.copy(fontWeight = FontWeight.SemiBold), color = c.accent, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Text(song.title, style = AppTheme.type.subhead.copy(fontWeight = FontWeight.SemiBold), color = c.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(song.artists, style = AppTheme.type.footnote, color = c.secondaryLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
            }
        }

        // Playlists made in LiquidTube: they live on your YılanSoft account, so every device has them, and any of
        // them can be opened up to friends. Their suggestions still come from YouTube Music.
        item(key = "playlists") {
            Column(Modifier.appear(2)) {
                SectionHeader(tr("Playlists", "Çalma Listeleri"), onClick = { onOpenLibrary(LibraryKind.Playlists.route) })
                androidx.compose.foundation.lazy.LazyRow(contentPadding = PaddingValues(horizontal = Gutter), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    item(key = "new") {
                        val untitled = tr("Playlist", "Liste")
                        Column(Modifier.width(150.dp).bounceClick {
                            if (!syncStatus.signedIn) nav.openAccount() else overlay.prompt(
                                com.enes.liquidtube.ui.components.PromptSpec(
                                    title = tr("New Playlist", "Yeni Çalma Listesi"),
                                    message = tr("Saved to your YılanSoft account, so it is on every device and in the web player. Invite friends with Collaborate, whenever you like.", "YılanSoft hesabınıza kaydedilir; tüm cihazlarda ve web oynatıcıda olur. İstediğiniz zaman İşbirliği Yap ile arkadaşlarınızı davet edin."),
                                    placeholder = tr("Playlist Name", "Çalma Listesi Adı"),
                                    confirm = tr("Create", "Oluştur"),
                                    onConfirm = { name ->
                                        scope.launch {
                                            runCatching { sync.createAccountPlaylist(name.ifBlank { untitled }, emptyList()).let { com.enes.liquidtube.sync.MINE + it } }
                                                .onSuccess { com.enes.liquidtube.ui.navigation.PendingNav.link.value = "together" to it }
                                        }
                                    },
                                ),
                            )
                        }) {
                            Box(Modifier.size(150.dp).clip(RoundedCornerShape(14.dp)).background(c.fill), contentAlignment = Alignment.Center) {
                                Icon(Icons.Rounded.Add, null, tint = c.accent, modifier = Modifier.size(44.dp))
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(tr("New Playlist", "Yeni Liste"), style = AppTheme.type.footnote.copy(fontWeight = FontWeight.SemiBold), color = c.accent, maxLines = 1)
                            Text(if (syncStatus.signedIn) tr("Add songs, invite friends", "Şarkı ekleyin, arkadaş davet edin") else tr("Sign in to YılanSoft first", "Önce YılanSoft'a giriş yapın"), style = AppTheme.type.caption, color = c.secondaryLabel, maxLines = 2)
                        }
                    }
                    items(shared.size, key = { shared[it].id }) { i ->
                        val list = shared[i]
                        Column(Modifier.width(150.dp).bounceClick { com.enes.liquidtube.ui.navigation.PendingNav.link.value = "together" to list.id }) {
                            Box(Modifier.size(150.dp)) {
                                com.enes.liquidtube.ui.components.PlaylistCover(list.cover?.let { listOf(it) } ?: list.covers.ifEmpty { listOfNotNull(list.thumbnail) }, Modifier.fillMaxSize())
                                // Who is in it, on the cover: playlists with friends stand out.
                                if (list.members.size > 1) {
                                    com.enes.liquidtube.ui.components.AvatarStack(
                                        list.members, 28.dp, ring = c.background,
                                        modifier = Modifier.align(Alignment.BottomStart).padding(8.dp),
                                    )
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(list.title, style = AppTheme.type.footnote.copy(fontWeight = FontWeight.SemiBold), color = c.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                songCount(list.songs) + if (list.members.size > 1) " · " + tr("With friends", "Arkadaşlarla") else "",
                                style = AppTheme.type.caption, color = c.secondaryLabel, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }

        // Smart playlists: fill themselves from how you listen.
        val smart = com.enes.liquidtube.data.SmartPlaylists.all(connection.library, downloadMap).filter { it.songs.isNotEmpty() }
        if (smart.isNotEmpty()) {
            item(key = "smart") {
                Column(Modifier.appear(2)) {
                    SectionHeader(tr("Smart Playlists", "Akıllı Çalma Listeleri"))
                    androidx.compose.foundation.lazy.LazyRow(
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = Gutter),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(smart.size, key = { smart[it].id }) { i ->
                            val sp = smart[i]
                            Column(Modifier.width(150.dp).bounceClick { onOpenList(sp.id) }) {
                                val shape = RoundedCornerShape(14.dp)
                                Box(Modifier.size(150.dp).clip(shape).background(Brush.linearGradient(smartGradient(sp.id)))) {
                                    CollageArt(sp.songs.art(), Icons.Rounded.AutoAwesome, iconSize = 48.dp)
                                    Box(
                                        Modifier
                                            .align(Alignment.TopStart)
                                            .padding(8.dp)
                                            .size(26.dp)
                                            .clip(androidx.compose.foundation.shape.CircleShape)
                                            .background(Brush.linearGradient(smartGradient(sp.id))),
                                        contentAlignment = Alignment.Center,
                                    ) { Icon(Icons.Rounded.AutoAwesome, null, tint = Color.White, modifier = Modifier.size(15.dp)) }
                                }
                                Spacer(Modifier.height(6.dp))
                                Text(sp.title, style = AppTheme.type.footnote.copy(fontWeight = FontWeight.SemiBold), color = c.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(songCount(sp.songs.size), style = AppTheme.type.caption, color = c.secondaryLabel, maxLines = 1)
                            }
                        }
                    }
                }
            }
        }

        item(key = "list") {
            Column(Modifier.padding(top = 8.dp).appear(2)) {
                LibraryMenuRow(Icons.AutoMirrored.Rounded.QueueMusic, tr("Playlists", "Çalma Listeleri"), showDivider = loggedIn) { onOpenLibrary(LibraryKind.Playlists.route) }
                if (loggedIn) {
                    LibraryMenuRow(Icons.Rounded.MicExternalOn, tr("Artists", "Sanatçılar")) { onOpenLibrary(LibraryKind.Artists.route) }
                    LibraryMenuRow(Icons.Rounded.Album, tr("Albums", "Albümler"), showDivider = false) { onOpenLibrary(LibraryKind.Albums.route) }
                }
            }
        }
        if (!loggedIn) {
            item {
                Text(
                    tr("Sign in with Google to see your YouTube Music playlists, albums, artists and liked songs.", "YouTube Music çalma listelerinizi, albümlerinizi, sanatçılarınızı ve beğenilen şarkılarınızı görmek için Google ile giriş yapın."),
                    style = AppTheme.type.footnote,
                    color = c.secondaryLabel,
                    modifier = Modifier
                        .clickable(onClick = nav.openAccount)
                        .padding(horizontal = Gutter + 4.dp, vertical = 8.dp),
                )
            }
        }

        if (recents.isEmpty()) {
            item {
                EmptyState(
                    Icons.Rounded.LibraryMusic,
                    tr("Nothing played yet", "Henüz bir şey çalınmadı"),
                    tr("Songs you play and favorite will show up here.", "Çaldığınız ve favorilere eklediğiniz şarkılar burada görünecektir."),
                )
            }
        } else {
            item(key = "recent-shelf") {
                Box(Modifier.appear(3)) {
                    SongShelf(tr("Recently Played", "Son Çalınanlar"), recents.take(15), play, onHeaderClick = { onOpenList("recents") })
                }
            }
        }
    }
}

/** The friends button beside the account button: friends, what they play, and how to add them. */
@Composable
private fun FriendsButton() {
    val c = AppTheme.colors
    val sync = com.enes.liquidtube.sync.rememberServerSync()
    val status by sync.status.collectAsStateWithLifecycle()
    val bump by sync.together.collectAsStateWithLifecycle()
    // Friend requests waiting for an answer: an accent dot, nothing written.
    var waiting by remember { mutableStateOf(0) }
    LaunchedEffect(status.signedIn, bump) {
        if (!status.signedIn) { waiting = 0; return@LaunchedEffect }
        while (true) {
            waiting = runCatching { sync.friends().incoming.size }.getOrDefault(waiting)
            kotlinx.coroutines.delay(60_000)
        }
    }
    Box(
        Modifier
            .size(40.dp)
            .bounceClick(pressedScale = 0.85f) { com.enes.liquidtube.ui.navigation.PendingNav.link.value = "friends" to "" }
            .glassChip(tint = c.fill, rim = if (c.isDark) 0.4f else 0.9f),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Rounded.Group, tr("Friends", "Arkadaşlar"), tint = c.secondaryLabel, modifier = Modifier.size(22.dp))
        if (waiting > 0) Box(
            Modifier.align(Alignment.TopEnd).offset(x = (-3).dp, y = 3.dp).size(11.dp)
                .background(c.background, CircleShape).padding(2.dp).background(c.accent, CircleShape),
        )
    }
}

private val PinRed = listOf(Color(0xFFFF5E62), Color(0xFFD7263D))
internal val PinBlue = listOf(Color(0xFF4FACFE), Color(0xFF2B5BD7))
private val PinPink = listOf(Color(0xFFFF6CAB), Color(0xFFB33AA8))
private val PinGreen = listOf(Color(0xFF43E97B), Color(0xFF1E9E63))
private val PinPurple = listOf(Color(0xFFB27CFF), Color(0xFF5B3CC4))
private val PinOrange = listOf(Color(0xFFFFB347), Color(0xFFE5532D))

private fun smartGradient(id: String) = when (id) {
    com.enes.liquidtube.data.SmartPlaylists.ON_REPEAT -> listOf(Color(0xFFFF7EB3), Color(0xFFFF4E50))
    com.enes.liquidtube.data.SmartPlaylists.MOST_PLAYED -> listOf(Color(0xFFF7B733), Color(0xFFFC4A1A))
    com.enes.liquidtube.data.SmartPlaylists.FORGOTTEN -> listOf(Color(0xFF7F7FD5), Color(0xFF5B6CC4))
    "smart-time-morning" -> listOf(Color(0xFFFFD86F), Color(0xFFFC6262))
    "smart-time-afternoon" -> listOf(Color(0xFF56CCF2), Color(0xFF2F80ED))
    "smart-time-evening" -> listOf(Color(0xFFEE9CA7), Color(0xFF7B4397))
    "smart-time-night" -> listOf(Color(0xFF3A6073), Color(0xFF16222A))
    else -> listOf(Color(0xFF38EF7D), Color(0xFF11998E))
}

/** Up to four distinct covers for a collage. */
internal fun List<SongItem>.art() = mapNotNull { it.thumbnailUrl }.distinct().take(4)

/** A 2×2 collage of the list's covers (one cover if fewer, or the list's icon if none). */
@Composable
private fun androidx.compose.foundation.layout.BoxScope.CollageArt(art: List<String>, icon: ImageVector, iconSize: Dp) {
    when {
        art.size >= 4 -> Column(Modifier.fillMaxSize()) {
            art.take(4).chunked(2).forEach { pair ->
                Row(Modifier.weight(1f).fillMaxWidth()) {
                    pair.forEach { url ->
                        AsyncImage(url, null, contentScale = ContentScale.Crop, modifier = Modifier.weight(1f).fillMaxSize())
                    }
                }
            }
        }
        art.isNotEmpty() -> AsyncImage(art.first(), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        else -> Icon(
            icon, null,
            tint = Color.White.copy(alpha = 0.9f),
            modifier = Modifier.align(Alignment.Center).size(iconSize),
        )
    }
}

/** The big cover at the top of Favorites / Downloaded / Offline Mix / Recently Played. */
@Composable
internal fun ListCover(art: List<String>, icon: ImageVector, gradient: List<Color>, subtitle: String) {
    val c = AppTheme.colors
    Column(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        val shape = RoundedCornerShape(18.dp)
        Box(
            Modifier
                .size(if (isLandscape()) 150.dp else 210.dp)
                .shadow(28.dp, shape, ambientColor = Color.Black.copy(alpha = 0.35f), spotColor = Color.Black.copy(alpha = 0.5f))
                .clip(shape)
                .background(Brush.linearGradient(gradient)),
        ) {
            CollageArt(art, icon, iconSize = 84.dp)
        }
        Spacer(Modifier.height(12.dp))
        Text(subtitle.upperInApp(), style = AppTheme.type.caption.copy(fontWeight = FontWeight.SemiBold, letterSpacing = 0.4.sp), color = c.secondaryLabel)
    }
}

private class PinCard(
    val title: String,
    val subtitle: String,
    val art: List<String>,
    val icon: ImageVector,
    val gradient: List<Color>,
    val onClick: () -> Unit,
)

/**
 * A pinned library item: a square of real artwork (a 2×2 collage when there are four
 * covers, one cover otherwise, a colour gradient when empty), title and count on a
 * soft shade at the bottom, and a small glass badge with the item's symbol.
 */
@Composable
private fun PinnedCard(pin: PinCard, modifier: Modifier) {
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier
            .aspectRatio(1f)
            .bounceClick(pressedScale = 0.96f, onClick = pin.onClick)
            .clip(shape)
            .background(Brush.linearGradient(pin.gradient)),
    ) {
        CollageArt(pin.art, pin.icon, iconSize = 52.dp)
        // Soft shade so the title always reads.
        Box(
            Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(0.45f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.72f))),
        )
        if (pin.art.isNotEmpty()) {
            Box(
                Modifier
                    .padding(10.dp)
                    .size(30.dp)
                    .clip(androidx.compose.foundation.shape.CircleShape)
                    .background(Brush.linearGradient(pin.gradient)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(pin.icon, null, tint = Color.White, modifier = Modifier.size(17.dp))
            }
        }
        Column(Modifier.align(Alignment.BottomStart).padding(horizontal = 12.dp, vertical = 11.dp)) {
            // Narrow cards (six across in landscape) wrap the title instead of cutting it off.
            Text(pin.title, style = AppTheme.type.subhead.copy(fontWeight = FontWeight.Bold, lineHeight = 17.sp), color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(pin.subtitle, style = AppTheme.type.caption, color = Color.White.copy(alpha = 0.75f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Apple Music's library row: red symbol, large label, chevron, inset hairline. */
@Composable
private fun LibraryMenuRow(
    icon: ImageVector,
    label: String,
    showDivider: Boolean = true,
    onClick: () -> Unit,
) {
    val c = AppTheme.colors
    Row(
        Modifier.fillMaxWidth().pressMenu(onClick = onClick, menu = null, highlight = true).padding(start = Gutter),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = c.accent, modifier = Modifier.size(26.dp))
        Spacer(Modifier.width(16.dp))
        Box(Modifier.weight(1f).height(54.dp)) {
            Row(
                Modifier.fillMaxWidth().align(Alignment.CenterStart).padding(end = Gutter - 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    label,
                    style = AppTheme.type.title3.copy(fontWeight = FontWeight.Normal),
                    color = c.label,
                    modifier = Modifier.weight(1f),
                )
                Icon(Icons.Rounded.ChevronRight, null, tint = c.tertiaryLabel, modifier = Modifier.size(24.dp))
            }
            if (showDivider) {
                HorizontalDivider(Modifier.align(Alignment.BottomStart), thickness = 0.5.dp, color = c.separator.copy(alpha = if (c.isDark) 0.55f else 0.7f))
            }
        }
    }
}

/**
 * Round back button for pages without a glass backdrop (Account, sign-in). Matches the
 * Liquid Glass back buttons elsewhere. [label] is used for accessibility only.
 */
@Composable
fun BackRow(label: String, onBack: () -> Unit) {
    val c = AppTheme.colors
    Box(
        Modifier
            .statusBarsPadding()
            .padding(start = 14.dp, top = com.enes.liquidtube.ui.components.BackButtonTop)
            .size(44.dp)
            .bounceClick(pressedScale = 0.86f, onClick = onBack)
            .clip(androidx.compose.foundation.shape.CircleShape)
            .background(if (c.isDark) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.06f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Rounded.ChevronLeft, label, tint = c.label, modifier = Modifier.size(30.dp))
    }
}

/** Recently Played: every device (YouTube Music history) or only this one. */
enum class RecentSource(private val en: String, private val trText: String) {
    All("All Devices", "Tüm Cihazlar"), Device("This Device", "Bu Cihaz");
    val label get() = tr(en, trText)
}

/** Downloaded list: everything, what you downloaded yourself, or what the Offline Mix did. */
enum class DownloadSource(private val en: String, private val trText: String) {
    All("All", "Tümü"), Mine("By You", "Sizin"), Auto("Automatic", "Otomatik");
    val label get() = tr(en, trText)
}

/** Sorting for local song lists. */
@Composable
private fun TogetherRow(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, subtitle: String, art: String?, onClick: () -> Unit) {
    val c = AppTheme.colors
    Row(
        Modifier.fillMaxWidth().bounceClick(onClick = onClick).padding(horizontal = Gutter, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (art != null) com.enes.liquidtube.ui.components.Artwork(art, Modifier.size(48.dp), corner = 8.dp, small = true)
        else Box(Modifier.size(48.dp).clip(RoundedCornerShape(8.dp)).background(c.fill), contentAlignment = Alignment.Center) {
            androidx.compose.material3.Icon(icon, null, tint = c.accent, modifier = Modifier.size(24.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            androidx.compose.material3.Text(title, style = AppTheme.type.body, color = c.label, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            androidx.compose.material3.Text(subtitle, style = AppTheme.type.footnote, color = c.secondaryLabel, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        }
    }
}

/** Favorites / Downloaded / Recently Played, in the same style as the playlist pages. */
@Composable
fun SongListScreen(kind: String, onBack: () -> Unit) {
    if (kind == "local") return LocalSongsScreen(onBack)
    val connection = LocalPlayerConnection.current ?: return
    val favorites by connection.library.favorites.collectAsStateWithLifecycle()
    val recents by connection.library.recents.collectAsStateWithLifecycle()
    val downloadMap by connection.downloads.downloads.collectAsStateWithLifecycle()
    val autoIds by connection.downloads.autoIds.collectAsStateWithLifecycle()
    var source by rememberSaveable { mutableStateOf(DownloadSource.All) }
    val cachedSongs by connection.playCache.cached.collectAsStateWithLifecycle()
    val mixPlan by connection.smart.mix.collectAsStateWithLifecycle()
    val online by connection.network.online.collectAsStateWithLifecycle()
    val onCellularToo by connection.settings.smartOnCellular.collectAsStateWithLifecycle()
    val cachedIds = remember(cachedSongs) { cachedSongs.map { it.id }.toSet() }
    /** Why a song in this list isn't on the phone yet (null = it is). */
    fun pendingStatus(song: SongItem): String? {
        if (kind != "offline" && kind != "downloads") return null
        if (song.id in cachedIds) return null
        val d = downloadMap[song.id]
        return when {
            d?.isDone == true -> null
            d?.state == androidx.media3.exoplayer.offline.Download.STATE_FAILED -> tr("Couldn\u2019t download", "İndirilemedi")
            !online -> tr("Waiting for a connection", "Bağlantı bekleniyor")
            d?.state == androidx.media3.exoplayer.offline.Download.STATE_DOWNLOADING && d.percent > 0f -> tr("Downloading %s%%", "İndiriliyor %%%1\$s").format(d.percent.toInt())
            d?.state == androidx.media3.exoplayer.offline.Download.STATE_DOWNLOADING -> tr("Downloading\u2026", "İndiriliyor…")
            !onCellularToo && kind == "offline" && !connection.network.isUnmetered() -> tr("Waiting for Wi-Fi", "Wi-Fi bekleniyor")
            else -> tr("Waiting to download", "İndirmeyi bekliyor")
        }
    }
    // Recently Played: everywhere (your YouTube Music history) or just this device.
    val loggedIn by connection.auth.isLoggedIn.collectAsStateWithLifecycle()
    var recentSource by rememberSaveable { mutableStateOf(RecentSource.All) }
    val accountHistory by connection.accountHistory.collectAsStateWithLifecycle()
    val lastPlayed by connection.library.lastPlayed.collectAsStateWithLifecycle()
    if (kind == "recents" && loggedIn) {
        androidx.compose.runtime.LaunchedEffect(Unit) { connection.refreshAccountHistory() }
    }
    val here by connection.library.here.collectAsStateWithLifecycle()
    val allRecents = remember(recents, accountHistory, lastPlayed) {
        val remote = accountHistory
        if (remote == null) recents
        else {
            // Played here in the last few minutes may not be in YouTube's list yet: keep those on top.
            // That also covers plays synced from the web player, which YouTube never sees.
            val fresh = System.currentTimeMillis() - 24 * 3_600_000L
            val top = remote.take(20).map { it.id }.toSet()
            (recents.filter { (lastPlayed[it.id] ?: 0L) > fresh && it.id !in top } + remote).distinctBy { it.id }
        }
    }
    val (title, songs) = when (kind) {
        "favorites" -> tr("Favorite Songs", "Favori Şarkılar") to favorites
        // Finished downloads first, then the ones still on their way (shown greyed out).
        "downloads" -> tr("Downloaded", "İndirildi") to downloadMap.values.sortedBy { !it.isDone }.filter { d ->
            (d.isDone || d.isActive || d.state == androidx.media3.exoplayer.offline.Download.STATE_FAILED) && when (source) {
                DownloadSource.All -> true
                DownloadSource.Mine -> d.song.id !in autoIds
                DownloadSource.Auto -> d.song.id in autoIds
            }
        }.map { it.song }
        // The whole mix right away: what's ready first, then what's still downloading.
        "offline" -> tr("Offline Mix", "Çevrimdışı Karışım") to run {
            val ready = (cachedSongs.filter { downloadMap[it.id]?.isDone != true } +
                downloadMap.values.filter { it.isDone && it.song.id in autoIds }.map { it.song }).distinctBy { it.id }
            val readyIds = ready.map { it.id }.toSet()
            ready + mixPlan.filter { it.id !in readyIds }
        }
        else -> if (kind.startsWith("smart-")) {
            com.enes.liquidtube.data.SmartPlaylists.all(connection.library, downloadMap)
                .firstOrNull { it.id == kind }?.let { it.title to it.songs } ?: (tr("Smart Playlist", "Akıllı Liste") to emptyList())
        } else tr("Recently Played", "Son Çalınanlar") to (if (recentSource == RecentSource.Device) here else if (loggedIn) allRecents else recents)
    }
    var query by rememberSaveable { mutableStateOf("") }
    val orders by connection.settings.songOrders.collectAsStateWithLifecycle()
    val sort = com.enes.liquidtube.data.SongOrder.of(orders["library"])
    val shown = remember(songs, query, sort) {
        val q = query.trim()
        val list = if (q.isEmpty()) songs
        // Forgiving, like the main search: typos, accents, any word order; best match first.
        else com.enes.liquidtube.data.FuzzySearch.filter(songs, q) { listOf(it.title, it.artists, it.album) }
        sort.sort(list)
    }
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    val azRoom = com.enes.liquidtube.ui.components.rememberAlphabetRoom()
    val waitingCount = if (kind == "offline" || kind == "downloads") songs.count { pendingStatus(it) != null } else 0
    val done = songs.count { downloadMap[it.id]?.isDone == true }
    val downloading = songs.any { downloadMap[it.id]?.isActive == true }
    val allDownloaded = songs.isNotEmpty() && done == songs.size

    val (coverIcon, coverGradient, coverText) = when (kind) {
        "favorites" -> Triple(Icons.Rounded.Star, PinRed, tr("Your favorites", "Favorileriniz"))
        "downloads" -> Triple(Icons.Rounded.DownloadDone, PinGreen, tr("On this device", "Bu cihazda"))
        "offline" -> Triple(Icons.Rounded.AutoAwesome, PinPurple, tr("Made for offline · Auto", "Çevrimdışı için · Otomatik"))
        else -> if (kind.startsWith("smart-")) Triple(
            Icons.Rounded.AutoAwesome, smartGradient(kind),
            com.enes.liquidtube.data.SmartPlaylists.all(connection.library, downloadMap).firstOrNull { it.id == kind }?.subtitle ?: tr("Smart playlist", "Akıllı liste"),
        ) else Triple(Icons.Rounded.History, PinBlue, tr("Your listening history", "Dinleme geçmişiniz"))
    }
    Box(Modifier.fillMaxSize()) {
    ScreenScaffold(title, onBack = onBack, state = listState, backdropUrl = songs.firstOrNull()?.thumbnailUrl, backdropGlow = true) {
        item(key = "cover") { ListCover(songs.art(), coverIcon, coverGradient, coverText) }
        if (kind == "recents") {
            item(key = "recent-source") {
                FilterChips(
                    options = RecentSource.entries,
                    selected = recentSource,
                    label = { it.label },
                    onSelect = {
                        recentSource = it
                        if (it == RecentSource.All) connection.refreshAccountHistory()
                    },
                    modifier = Modifier.padding(top = 2.dp, bottom = 4.dp),
                )
            }
        }
        if (kind == "downloads" && autoIds.isNotEmpty()) {
            item(key = "source") {
                FilterChips(
                    options = DownloadSource.entries,
                    selected = source,
                    label = { it.label },
                    onSelect = { source = it },
                    modifier = Modifier.padding(top = 2.dp, bottom = 4.dp),
                )
            }
        }
        if (songs.isEmpty()) {
            item {
                EmptyState(
                    when (kind) {
                        "favorites" -> Icons.Rounded.Star
                        "downloads" -> Icons.Rounded.DownloadDone
                        "offline" -> Icons.Rounded.AutoAwesome
                        else -> Icons.Rounded.History
                    },
                    tr("Nothing here yet", "Henüz bir şey yok"),
                    when (kind) {
                        "favorites" -> tr("Tap the star on the player to favorite a song.", "Bir şarkıyı favorilere eklemek için oynatıcıdaki yıldıza dokunun.")
                        "offline" -> tr("Songs you listen to are saved here as they play, plus a smart mix of your favorites, liked and most-played songs downloaded on Wi-Fi.", "Dinlediğiniz şarkılar çalarken buraya kaydedilir; ayrıca Wi-Fi'da indirilen favori, beğenilen ve en çok dinlenenlerden akıllı bir karışım.")
                        "downloads" -> tr("Download songs or whole albums from their ••• menu to listen offline.", "Çevrimdışı dinlemek için şarkıları veya albümleri ••• menüsünden indirin.")
                        else -> tr("Songs you play will show up here.", "Çaldığınız şarkılar burada görünür.")
                    },
                )
            }
            return@ScreenScaffold
        }
        item(key = "actions") {
            com.enes.liquidtube.ui.collection.PlayActionRow(
                onPlay = { connection.play(shown) },
                left = com.enes.liquidtube.ui.collection.SideAction(Icons.Rounded.Shuffle, tr("Shuffle", "Karıştır")) { connection.shufflePlay(shown) },
                right = if (kind == "downloads" || kind == "offline") null else com.enes.liquidtube.ui.collection.SideAction(
                    if (allDownloaded) Icons.Rounded.DownloadDone else Icons.Rounded.ArrowCircleDown,
                    when { allDownloaded -> tr("Downloaded", "İndirildi"); downloading -> tr("Downloading", "İndiriliyor"); else -> tr("Download All", "Tümünü İndir") },
                    enabled = !allDownloaded && !downloading,
                    active = allDownloaded || downloading,
                ) { connection.downloads.download(songs) },
            )
        }
        if (songs.size > 6) {
            item(key = "find") { FindField(query, "Find in $title") { query = it } }
        }
        if (songs.size > 1) {
            item(key = "sort") {
                FilterChips(
                    options = com.enes.liquidtube.data.SongOrder.entries,
                    selected = sort,
                    label = { it.label },
                    onSelect = { connection.settings.setSongOrder("library", it) },
                    modifier = Modifier.padding(top = 4.dp, bottom = 6.dp),
                )
            }
        }
        if (shown.isEmpty()) {
            item { EmptyState(Icons.Rounded.Search, tr("No matches", "Eşleşme yok"), tr("Try another search.", "Başka bir arama deneyin.")) }
        }
        val songKeys = shown.uniqueKeys { it.id }
        itemsIndexed(shown, key = { i, _ -> songKeys[i] }, contentType = { _, _ -> "song" }) { i, song ->
            com.enes.liquidtube.ui.components.SwipeToQueue(song, Modifier.animateItem()) {
                SongRow(
                    song,
                    onClick = { connection.play(shown, i) },
                    // The A–Z strip sits on the right: while it shows, the duration and ••• move clear of it.
                    modifier = Modifier.alphabetRoom(azRoom),
                    showDivider = i != shown.lastIndex,
                    status = pendingStatus(song),
                )
            }
        }
        if (kind == "offline" || kind == "downloads") {
            val waiting = songs.count { pendingStatus(it) != null }
            if (waiting > 0) {
                item(key = "pending-note") {
                    Text(
                        tr("%s of %s ready offline \u00B7 %s still downloading", "%2\$s şarkıdan %1\$s tanesi çevrimdışı hazır \u00B7 %3\$s tanesi indiriliyor").format(songs.size - waiting, songs.size, waiting),
                        style = AppTheme.type.footnote,
                        color = AppTheme.colors.secondaryLabel,
                        modifier = Modifier.padding(horizontal = Gutter).padding(top = 14.dp),
                    )
                }
            }
        }
        item(key = "count") {
            Text(
                songCount(songs.size),
                style = AppTheme.type.footnote,
                color = AppTheme.colors.secondaryLabel,
                modifier = Modifier.padding(horizontal = Gutter, vertical = 18.dp),
            )
        }
    }
    // After the songs: the "still downloading" note (when shown) and the count.
    SongAlphabet(if (query.isBlank()) shown else emptyList(), sort, listState, trailingItems = 1 + if (waitingCount > 0) 1 else 0, room = azRoom)
    }
}

// ------------------------------------------------ YouTube Music library grids

data class LibraryGridState(val items: List<CollectionItem> = emptyList(), val isLoading: Boolean = true, val error: Boolean = false)

@HiltViewModel
class LibraryGridViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val repository: MusicRepository,
) : ViewModel() {
    val kind: LibraryKind = LibraryKind.entries.firstOrNull { it.route == savedState.get<String>("kind") } ?: LibraryKind.Playlists
    private val _state = MutableStateFlow(LibraryGridState())
    val state: StateFlow<LibraryGridState> = _state.asStateFlow()

    init { load() }

    fun load() {
        _state.value = LibraryGridState()
        viewModelScope.launch {
            repository.library(kind.browseId)
                .onSuccess { _state.value = LibraryGridState(items = it, isLoading = false) }
                .onFailure { _state.value = LibraryGridState(isLoading = false, error = true) }
        }
    }
}

@Composable
fun LibraryGridScreen(onBack: () -> Unit, viewModel: LibraryGridViewModel = hiltViewModel()) {
    val nav = LocalNavActions.current
    val overlay = LocalOverlay.current
    val connection = LocalPlayerConnection.current ?: return
    val state by viewModel.state.collectAsStateWithLifecycle()
    val kind = viewModel.kind
    val across = if (isLandscape()) 4 else 2
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf(LibraryFilter.All) }
    val account by connection.auth.account.collectAsStateWithLifecycle()
    val filters = LibraryFilter.forKind(kind)
    val shown = remember(state.items, query, filter, account) {
        val q = query.trim()
        val me = account?.name
        var list = if (q.isEmpty()) state.items
        else com.enes.liquidtube.data.FuzzySearch.filter(state.items, q) { listOf(it.title, it.subtitle) }
        list = when (filter) {
            // Your own playlists show your name first in the subtitle ("Estan · 59 tracks").
            LibraryFilter.ByYou -> list.filter { me != null && it.subtitle?.startsWith(me) == true }
            LibraryFilter.Saved -> list.filter { me == null || it.subtitle?.startsWith(me) != true }
            LibraryFilter.AtoZ -> list.sortedBy { it.title.lowercase() }
            LibraryFilter.All -> list
        }
        list
    }

    // New playlists are LiquidTube's own: they live on your YılanSoft account (no YouTube Music needed) and
    // can be shared with friends. YouTube Music is only where the suggestions come from.
    val sync = com.enes.liquidtube.sync.rememberServerSync()
    val syncStatus by sync.status.collectAsStateWithLifecycle()
    val loggedIn by connection.auth.isLoggedIn.collectAsStateWithLifecycle()
    val mine = if (kind == LibraryKind.Playlists) com.enes.liquidtube.sync.rememberSharedPlaylists() else emptyList()
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val untitled = tr("Playlist", "Liste")
    fun newPlaylist() {
        if (!syncStatus.signedIn) { nav.openAccount(); return }
        overlay.prompt(
            PromptSpec(
                title = tr("New Playlist", "Yeni Çalma Listesi"),
                message = tr("Saved to your YılanSoft account, so it is on every device and in the web player. Invite friends with Collaborate, whenever you like.", "YılanSoft hesabınıza kaydedilir; tüm cihazlarda ve web oynatıcıda olur. İstediğiniz zaman İşbirliği Yap ile arkadaşlarınızı davet edin."),
                placeholder = tr("Playlist Name", "Çalma Listesi Adı"),
                confirm = tr("Create", "Oluştur"),
                onConfirm = { name ->
                    scope.launch {
                        runCatching { sync.createAccountPlaylist(name.ifBlank { untitled }, emptyList()).let { com.enes.liquidtube.sync.MINE + it } }
                            .onSuccess { com.enes.liquidtube.ui.navigation.PendingNav.link.value = "together" to it }
                    }
                },
            )
        )
    }
    val minePlaylists = remember(mine, query) {
        val q = query.trim()
        if (q.isEmpty()) mine else com.enes.liquidtube.data.FuzzySearch.filter(mine, q) { listOf(it.title) }
    }

    fun removeAction(item: CollectionItem) = if (item.type != CollectionType.ARTIST) listOf(
        MenuAction(tr("Remove from Library", "Kitaplıktan Kaldır"), Icons.Rounded.RemoveCircleOutline, destructive = true) {
            com.enes.liquidtube.ui.components.Confirm.ask(tr("Remove “%s” from your library?", "“%1\$s” kitaplığınızdan kaldırılsın mı?").format(item.title), tr("It leaves your YouTube Music library on every device. You can add it again from its page.", "Her cihazda YouTube Music kitaplığınızdan çıkar. Sayfasından yeniden ekleyebilirsiniz."), tr("Remove", "Kaldır")) {
                connection.savePlaylist(item.browseId, save = false)
                viewModel.load()
            }
        },
    ) else emptyList()

    ScreenScaffold(kind.title(), onBack = onBack, backdropUrl = state.items.firstOrNull()?.thumbnailUrl, backdropGlow = true) {
        if (state.items.size > 6) {
            item(key = "find") { FindField(query, tr("Find in %s", "%1\$s içinde ara").format(kind.title())) { query = it } }
        }
        if (state.items.size > 1) {
            item(key = "filters") {
                FilterChips(
                    options = filters,
                    selected = filter,
                    label = { it.label() },
                    onSelect = { filter = it },
                    modifier = Modifier.padding(top = 4.dp, bottom = 6.dp),
                )
            }
        }
        // LiquidTube's own playlists, with who is in them.
        if (kind == LibraryKind.Playlists) {
            if (query.isBlank() && filter == LibraryFilter.All) item(key = "new") { NewPlaylistRow(::newPlaylist) }
            if (filter != LibraryFilter.Saved) itemsIndexed(minePlaylists, key = { _, it -> "lt-" + it.id }) { i, list ->
                LiquidPlaylistRow(list, showDivider = i != minePlaylists.lastIndex || (loggedIn && state.items.isNotEmpty())) {
                    com.enes.liquidtube.ui.navigation.PendingNav.link.value = "together" to list.id
                }
            }
            if (loggedIn && state.items.isNotEmpty()) item(key = "yt-head") { SectionHeader(tr("YouTube Music", "YouTube Music")) }
        }
        when {
            kind == LibraryKind.Playlists && !loggedIn -> Unit
            state.isLoading -> item(key = "skeleton") { com.enes.liquidtube.ui.components.SkeletonRows(8) }
            state.error -> item {
                EmptyState(Icons.Rounded.WifiOff, tr("Couldn't load", "Yüklenemedi"), tr("Check your connection and try again.", "Bağlantınızı kontrol edip tekrar deneyin."),
                    action = tr("Try Again", "Tekrar Dene") to viewModel::load)
            }
            kind == LibraryKind.Albums -> {
                if (shown.isEmpty()) item { EmptyState(Icons.Rounded.Album, tr("No albums", "Albüm yok"), tr("Albums you add on YouTube Music show up here.", "YouTube Music'te eklediğiniz albümler burada görünür.")) }
                itemsIndexed(shown.chunked(across), key = { i, _ -> "row-$i" }) { row, pair ->
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = Gutter).padding(top = 10.dp, bottom = 8.dp).appear(row),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        pair.forEach { item ->
                            CollectionCard(item, Modifier.weight(1f), menuExtra = removeAction(item)) { nav.openCollection(item.browseId) }
                        }
                        repeat(across - pair.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
            else -> {
                if (shown.isEmpty() && kind == LibraryKind.Artists) {
                    item { EmptyState(Icons.Rounded.MicExternalOn, tr("No artists", "Sanatçı yok"), tr("Artists from songs in your library show up here.", "Kitaplığınızdaki şarkıların sanatçıları burada görünür.")) }
                }
                if (shown.isEmpty() && kind == LibraryKind.Playlists && filter != LibraryFilter.All) {
                    item {
                        EmptyState(
                            Icons.AutoMirrored.Rounded.QueueMusic,
                            if (filter == LibraryFilter.ByYou) tr("No playlists by you", "Oluşturduğunuz çalma listesi yok") else tr("No saved playlists", "Kayıtlı çalma listesi yok"),
                            if (filter == LibraryFilter.ByYou) tr("Playlists you create show up here.", "Oluşturduğunuz çalma listeleri burada görünür.") else tr("Playlists you add from others show up here.", "Başkalarından eklediğiniz çalma listeleri burada görünür."),
                        )
                    }
                }
                itemsIndexed(shown, key = { _, it -> it.browseId }) { i, item ->
                    CollectionRow(
                        item,
                        showDivider = i != shown.lastIndex,
                        modifier = Modifier.appear(i.coerceAtMost(8)),
                        menuExtra = removeAction(item),
                    ) { nav.openCollection(item.browseId) }
                }
            }
        }
    }
}

/** A LiquidTube playlist in the list: its cover, who is in it, how many songs. */
@Composable
private fun LiquidPlaylistRow(list: com.enes.liquidtube.sync.SharedSummary, showDivider: Boolean, onClick: () -> Unit) {
    val c = AppTheme.colors
    Row(
        Modifier.fillMaxWidth().pressMenu(onClick = onClick, menu = null, highlight = true).padding(start = Gutter),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        com.enes.liquidtube.ui.components.PlaylistCover(list.cover?.let { listOf(it) } ?: list.covers.ifEmpty { listOfNotNull(list.thumbnail) }, Modifier.size(58.dp), corner = 7.dp)
        Spacer(Modifier.width(14.dp))
        Box(Modifier.weight(1f).height(74.dp), contentAlignment = Alignment.CenterStart) {
            Column {
                Text(list.title, style = AppTheme.type.callout.copy(fontSize = 17.sp), color = c.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    songCount(list.songs) + if (list.members.size > 1) " · " + tr("With friends", "Arkadaşlarla") else "",
                    style = AppTheme.type.footnote, color = c.secondaryLabel, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            if (list.members.size > 1) {
                com.enes.liquidtube.ui.components.AvatarStack(list.members, 26.dp, ring = c.background, modifier = Modifier.align(Alignment.CenterEnd).padding(end = Gutter))
            }
            if (showDivider) HorizontalDivider(Modifier.align(Alignment.BottomStart), thickness = 0.5.dp, color = c.separator.copy(alpha = if (c.isDark) 0.55f else 0.7f))
        }
    }
}

@Composable
private fun NewPlaylistRow(onClick: () -> Unit) {
    val c = AppTheme.colors
    Row(
        Modifier
            .fillMaxWidth()
            .pressMenu(onClick = onClick, menu = null, highlight = true)
            .padding(start = Gutter),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(58.dp).clip(RoundedCornerShape(7.dp)).background(if (c.isDark) Color.White.copy(alpha = 0.09f) else Color.Black.copy(alpha = 0.05f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.Add, null, tint = c.accent, modifier = Modifier.size(30.dp))
        }
        Spacer(Modifier.width(14.dp))
        Box(Modifier.weight(1f).height(74.dp), contentAlignment = Alignment.CenterStart) {
            Text(tr("New Playlist…", "Yeni Çalma Listesi…"), style = AppTheme.type.callout.copy(fontSize = 17.sp), color = c.accent)
            HorizontalDivider(Modifier.align(Alignment.BottomStart), thickness = 0.5.dp, color = c.separator.copy(alpha = if (c.isDark) 0.55f else 0.7f))
        }
    }
}

/** iOS search-in-list field. */
@Composable
fun FindField(value: String, placeholder: String, onChange: (String) -> Unit) {
    val c = AppTheme.colors
    Row(
        Modifier
            .padding(horizontal = Gutter, vertical = 6.dp)
            .fillMaxWidth()
            .height(40.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(if (c.isDark) Color.White.copy(alpha = 0.1f) else Color.Black.copy(alpha = 0.055f))
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Search, null, tint = c.secondaryLabel, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Box(Modifier.weight(1f)) {
            if (value.isEmpty()) Text(placeholder, style = AppTheme.type.body, color = c.secondaryLabel, maxLines = 1)
            androidx.compose.foundation.text.BasicTextField(
                value = value,
                onValueChange = onChange,
                singleLine = true,
                textStyle = AppTheme.type.body.copy(color = c.label),
                cursorBrush = androidx.compose.ui.graphics.SolidColor(c.accent),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (value.isNotEmpty()) {
            Icon(
                Icons.Rounded.Cancel, tr("Clear", "Temizle"),
                tint = c.tertiaryLabel,
                modifier = Modifier.size(20.dp).clickable { onChange("") },
            )
        }
    }
}

/** Filters for library lists: ownership for playlists, sorting for albums and artists. */
enum class LibraryFilter {
    All, ByYou, Saved, AtoZ;

        fun label(): String = when (this) {
        All -> tr("All", "Tümü")
        ByYou -> tr("By You", "Sizin Oluşturduklarınız")
        Saved -> tr("Saved", "Kaydedilenler")
        AtoZ -> tr("A–Z", "A–Z")
    }

    companion object {
        fun forKind(kind: LibraryKind) =
            if (kind == LibraryKind.Playlists) listOf(All, ByYou, Saved, AtoZ) else listOf(All, AtoZ)
    }
}

/** "1 song", "12 songs". */
@Composable
private fun songCount(n: Int) = if (n == 1) tr("1 song", "1 şarkı") else tr("%s songs", "%1\$s şarkı").format(n)

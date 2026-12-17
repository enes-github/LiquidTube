package com.enes.liquidtube.ui.radio

import com.enes.liquidtube.data.runSuspendCatching
import androidx.compose.foundation.background
import com.enes.liquidtube.ui.theme.capitalizedInApp
import com.enes.liquidtube.ui.theme.upperInApp
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import com.enes.liquidtube.ui.library.FindField
import com.enes.liquidtube.ui.components.SongRow
import com.enes.liquidtube.ui.components.SectionHeader
import com.enes.liquidtube.ui.components.ScreenScaffold
import com.enes.liquidtube.ui.components.Gutter
import com.enes.liquidtube.ui.components.EmptyState
import com.enes.liquidtube.ui.collection.SideAction
import com.enes.liquidtube.ui.collection.PlayActionRow
import androidx.compose.ui.draw.shadow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Search
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Piano
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.Celebration
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.enes.liquidtube.data.LiveStation
import com.enes.liquidtube.data.OnAirState
import com.enes.liquidtube.data.RadioApi
import com.enes.liquidtube.data.RadioLive
import com.enes.liquidtube.playback.PlayerConnection
import com.enes.liquidtube.sync.Action
import com.enes.liquidtube.sync.BigAction
import com.enes.liquidtube.sync.Header
import com.enes.liquidtube.ui.components.LocalMenus
import com.enes.liquidtube.ui.components.bounceClick
import com.enes.liquidtube.ui.components.pressMenu
import com.enes.liquidtube.ui.theme.AppTheme
import com.enes.liquidtube.ui.theme.tr
import kotlinx.coroutines.delay

// ------------------------------------------------------------------ On Air

internal data class OnAirLook(val name: String, val tagline: String, val colors: List<Color>, val icon: ImageVector)

/** How a station looks: the server says its name, line, colours and symbol, in this phone's language. */
internal fun onAirLook(state: OnAirState): OnAirLook = OnAirLook(
    state.name.ifBlank { state.id.capitalizedInApp() }, state.tagline,
    state.colors.takeIf { it.size >= 2 }?.map { Color(it) } ?: listOf(Color(0xFF3A3A3C), Color(0xFF8E8E93)),
    when (state.icon) {
        "fire" -> Icons.Rounded.LocalFireDepartment
        "headphones" -> Icons.Rounded.Headphones
        "album" -> Icons.Rounded.Album
        "bolt" -> Icons.Rounded.Bolt
        "note" -> Icons.Rounded.MusicNote
        "party" -> Icons.Rounded.Celebration
        "piano" -> Icons.Rounded.Piano
        "fitness" -> Icons.Rounded.FitnessCenter
        "heart" -> Icons.Rounded.Favorite
        else -> Icons.Rounded.Sensors
    },
)

private fun listening(n: Int) = if (n > 0) "$n ${tr("listening", "dinliyor")}" else ""

/** The big card for the station that fits you: what is on the air this minute, and one tap to join it. */
@Composable
internal fun OnAirHero(state: OnAirState, tuned: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val info = onAirLook(state)
    Box(
        modifier.fillMaxWidth().aspectRatio(1.55f).clip(RoundedCornerShape(20.dp)).background(Brush.linearGradient(info.colors)).pressMenu(onClick = onClick, menu = null),
    ) {
        Icon(info.icon, null, tint = Color.White.copy(alpha = 0.16f), modifier = Modifier.size(190.dp).align(Alignment.CenterEnd).offset(x = 34.dp))
        Row(Modifier.align(Alignment.TopStart).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(Color.White))
            Spacer(Modifier.width(7.dp))
            Text(
                (tr("ON AIR", "CANLI") + listening(state.listeners).let { if (it.isEmpty()) "" else " · $it" }),
                style = AppTheme.type.caption.copy(fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp), color = Color.White,
            )
        }
        Column(Modifier.align(Alignment.BottomStart).padding(18.dp).fillMaxWidth(0.76f)) {
            Text(info.name, style = AppTheme.type.title1.copy(fontSize = 30.sp), color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
            state.song?.let { Text("${it.title} · ${it.artists}", style = AppTheme.type.subhead, color = Color.White.copy(alpha = 0.92f), maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
        Box(Modifier.align(Alignment.BottomEnd).padding(16.dp).size(46.dp).clip(CircleShape).background(Color.White.copy(alpha = if (tuned) 0.9f else 0.25f)), contentAlignment = Alignment.Center) {
            Icon(if (tuned) Icons.Rounded.Sensors else Icons.Rounded.PlayArrow, tr("Tune in", "Dinle"), tint = if (tuned) info.colors.first() else Color.White, modifier = Modifier.size(28.dp))
        }
    }
}

/** A smaller On Air card for the row. */
@Composable
internal fun OnAirCard(state: OnAirState, tuned: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val info = onAirLook(state)
    Column(modifier.pressMenu(onClick = onClick, menu = null)) {
        Box(Modifier.fillMaxWidth().aspectRatio(1.25f).clip(RoundedCornerShape(16.dp)).background(Brush.linearGradient(info.colors))) {
            Icon(info.icon, null, tint = Color.White.copy(alpha = 0.2f), modifier = Modifier.size(96.dp).align(Alignment.BottomEnd).offset(x = 14.dp, y = 14.dp))
            Row(Modifier.align(Alignment.TopStart).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(6.dp).clip(CircleShape).background(Color.White))
                Spacer(Modifier.width(5.dp))
                Text(if (tuned) tr("TUNED IN", "DİNLİYORSUN") else tr("ON AIR", "CANLI"), style = AppTheme.type.caption.copy(fontWeight = FontWeight.Bold, fontSize = 10.sp), color = Color.White)
            }
            Text(info.name, style = AppTheme.type.headline, color = Color.White, maxLines = 2, modifier = Modifier.align(Alignment.BottomStart).padding(12.dp).fillMaxWidth(0.8f))
        }
        Spacer(Modifier.height(6.dp))
        Text(state.song?.title ?: info.tagline, style = AppTheme.type.subhead, color = AppTheme.colors.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(state.song?.artists ?: "", style = AppTheme.type.footnote, color = AppTheme.colors.secondaryLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

// ------------------------------------------------------------------ live stations

private val stationGradients = listOf(
    listOf(Color(0xFF3B5BDB), Color(0xFF5FD4F4)), listOf(Color(0xFF8E2DE2), Color(0xFFFA2D48)), listOf(Color(0xFF1D976C), Color(0xFF93F9B9)),
    listOf(Color(0xFFF7971E), Color(0xFFFFD200)), listOf(Color(0xFF7F00FF), Color(0xFFE100FF)), listOf(Color(0xFF00B4DB), Color(0xFF0083B0)),
)
private fun gradientFor(name: String) = stationGradients[(name.hashCode() and 0x7fffffff) % stationGradients.size]

/** A station's logo, or a plain tile when it has none (many don't). */
@Composable
internal fun StationLogo(station: LiveStation, modifier: Modifier = Modifier, corner: Int = 14) {
    Box(modifier.clip(RoundedCornerShape(corner.dp)).background(Brush.linearGradient(gradientFor(station.name))), contentAlignment = Alignment.Center) {
        Icon(Icons.Rounded.Sensors, null, tint = Color.White.copy(alpha = 0.7f), modifier = Modifier.fillMaxSize(0.4f))
        if (station.favicon.isNotBlank()) {
            Box(Modifier.fillMaxSize().background(Color.White.copy(alpha = 0.92f)).padding(8.dp)) {
                AsyncImage(station.favicon, null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
            }
        }
    }
}

@Composable
internal fun LiveStationCard(station: LiveStation, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val c = AppTheme.colors
    val menus = LocalMenus.current
    Column(modifier.pressMenu(onClick = onClick, menu = { menus?.song(RadioLive.song(station)) })) {
        StationLogo(station, Modifier.fillMaxWidth().aspectRatio(1f))
        Spacer(Modifier.height(6.dp))
        Text(station.name, style = AppTheme.type.subhead.copy(fontWeight = FontWeight.SemiBold), color = c.label, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(station.tags.firstOrNull() ?: station.country, style = AppTheme.type.footnote, color = c.secondaryLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
internal fun GenrePill(label: String, onClick: () -> Unit) {
    val c = AppTheme.colors
    Text(
        label, style = AppTheme.type.subhead.copy(fontWeight = FontWeight.SemiBold), color = c.label,
        modifier = Modifier.bounceClick(onClick = onClick).clip(CircleShape).background(c.fill).padding(horizontal = 16.dp, vertical = 9.dp),
    )
}

/** The kinds of live radio: what is shown, and the tag the directory knows it by. */
@Composable
internal fun liveGenres(): List<Pair<String, String>> = listOf(
    tr("Pop", "Pop") to "pop", tr("Rock", "Rock") to "rock", tr("News", "Haber") to "news", tr("Talk", "Sohbet") to "talk",
    tr("Jazz", "Caz") to "jazz", tr("Classical", "Klasik") to "classical", tr("Electronic", "Elektronik") to "electronic",
    tr("Hip-Hop", "Hip-Hop") to "hip hop", tr("Country", "Country") to "country", tr("Latin", "Latin") to "latin",
    tr("Chillout", "Sakin") to "chillout", tr("Folk", "Halk") to "folk",
)

// ------------------------------------------------------------------ a list of stations, and one station
// Both pages are built like the playlist pages: the artwork blurred into the background, a big cover, the round
// Play row, then the same song rows.

/** The big cover at the top: a station's logo, or a gradient with a symbol for a list of them. */
@Composable
private fun StationCover(station: LiveStation?, icon: ImageVector, gradient: List<Color>, caption: String) {
    val c = AppTheme.colors
    Column(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        val shape = RoundedCornerShape(18.dp)
        Box(
            Modifier
                .size(if (com.enes.liquidtube.ui.components.isLandscape()) 150.dp else 210.dp)
                .shadow(28.dp, shape, ambientColor = Color.Black.copy(alpha = 0.35f), spotColor = Color.Black.copy(alpha = 0.5f))
                .clip(shape)
                .background(Brush.linearGradient(gradient)),
            contentAlignment = Alignment.Center,
        ) {
            if (station != null) StationLogo(station, Modifier.fillMaxSize(), corner = 0)
            else Icon(icon, null, tint = Color.White.copy(alpha = 0.9f), modifier = Modifier.size(84.dp))
        }
        Spacer(Modifier.height(12.dp))
        Text(caption.upperInApp(), style = AppTheme.type.caption.copy(fontWeight = FontWeight.SemiBold, letterSpacing = 0.4.sp), color = c.secondaryLabel, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 24.dp))
    }
}

/** Song menus live in the main window, so inside these pages a row gets its own way to the station's page. */
@Composable
private fun InfoButton(stationId: String) {
    Icon(
        Icons.Rounded.Info, tr("Station Info", "İstasyon Bilgisi"), tint = AppTheme.colors.tertiaryLabel,
        modifier = Modifier.bounceClick { com.enes.liquidtube.ui.navigation.PendingNav.link.value = "station" to stationId }.padding(10.dp).size(24.dp),
    )
}

private fun stationCount(n: Int) = if (n == 1) tr("1 station", "1 istasyon") else tr("%s stations", "%s istasyon").format(n)

/** Stations of one kind (a genre), your saved ones, or the results of a search. */
@Composable
internal fun StationList(kind: String, connection: PlayerConnection, close: () -> Unit) {
    val genres = liveGenres()
    val title = when (kind) {
        "fav" -> tr("Your Stations", "İstasyonlarınız")
        "search" -> tr("Live Radio", "Canlı Radyo")
        else -> genres.firstOrNull { it.second == kind }?.first ?: kind.capitalizedInApp()
    }
    var query by remember { mutableStateOf("") }
    val saved by RadioLive.favorites.collectAsStateWithLifecycle()
    var found by remember(kind) { mutableStateOf<List<LiveStation>?>(null) }
    var failed by remember(kind) { mutableStateOf(false) }
    LaunchedEffect(kind, query) {
        if (kind == "fav") return@LaunchedEffect
        val typed = query.trim().length >= 2
        if (kind == "search" && typed) delay(350)
        failed = false
        found = runSuspendCatching {
            when {
                kind == "search" && typed -> RadioApi.live(near = false, q = query.trim(), limit = 40).second
                kind == "search" -> RadioApi.live(near = true, limit = 50).second      // nothing typed: the stations people listen to, yours first
                else -> RadioApi.live(near = false, tag = kind, limit = 50).second
            }
        }.getOrElse { failed = true; emptyList() }
    }
    val list = if (kind == "fav") saved else found.orEmpty()
    val current by connection.current.collectAsStateWithLifecycle()
    val (icon, gradient) = when (kind) {
        "fav" -> Icons.Rounded.Favorite to listOf(Color(0xFFFA2D48), Color(0xFFFF6477))
        "search" -> Icons.Rounded.Public to listOf(Color(0xFF3B5BDB), Color(0xFF5FD4F4))   // the world's radio, not a search box
        else -> Icons.Rounded.Sensors to gradientFor(title)
    }
    ScreenScaffold(title, onBack = close, backdropUrl = list.firstOrNull { it.favicon.isNotBlank() }?.favicon, backdropGlow = true) {
        item(key = "cover") { StationCover(null, icon, gradient, if (kind == "fav") tr("Saved on this phone", "Bu telefonda kayıtlı") else tr("Live radio from all over the world", "Dünyanın dört bir yanından canlı radyo")) }
        // The buttons' place is kept while the stations load (nothing below jumps), and they grow in once there are some.
        val loading = kind != "fav" && found == null && !failed
        if (list.isNotEmpty() || loading) item(key = "actions") {
            val ready = list.isNotEmpty()
            val shown by androidx.compose.animation.core.animateFloatAsState(
                if (ready) 1f else 0f, androidx.compose.animation.core.tween(400, easing = com.enes.liquidtube.sync.SocialEasing), label = "liveActions",
            )
            Box(Modifier.graphicsLayer { alpha = shown; val s = 0.8f + 0.2f * shown; scaleX = s; scaleY = s }) {
                PlayActionRow(
                    onPlay = if (ready) ({ connection.playLive(list.first(), list) }) else null,
                    left = if (ready) SideAction(Icons.Rounded.Shuffle, tr("Random station", "Rastgele istasyon")) { connection.playLive(list.random(), list) } else null,
                    right = null,
                )
            }
        }
        if (kind == "search") item(key = "find") { FindField(query, tr("Station name", "İstasyon adı")) { query = it.take(60) } }
        if (list.isEmpty()) item(key = "empty") {
            when {
                kind == "fav" -> EmptyState(Icons.Rounded.Favorite, tr("No saved stations yet", "Henüz kayıtlı istasyon yok"), tr("Stations you save appear here.", "Kaydettiğiniz istasyonlar burada görünür."))
                failed -> EmptyState(Icons.Rounded.Sensors, tr("Couldn’t load stations", "İstasyonlar yüklenemedi"), tr("Try again in a moment.", "Biraz sonra tekrar deneyin."))
                found == null -> com.enes.liquidtube.ui.components.SkeletonRows()
                else -> EmptyState(Icons.Rounded.Search, tr("No stations found.", "İstasyon bulunamadı."), "")
            }
        }
        itemsIndexed(list, key = { _, s -> s.id }) { i, s ->
            val song = remember(s.id) { RadioLive.song(s) }
            SongRow(song, onClick = { if (current?.id == song.id) connection.togglePlayPause() else connection.playLive(s, list) }, modifier = Modifier.animateItem(), showDivider = i != list.lastIndex, trailing = { InfoButton(s.id) })
        }
        if (list.isNotEmpty()) item(key = "count") {
            Text(stationCount(list.size), style = AppTheme.type.footnote, color = AppTheme.colors.secondaryLabel, modifier = Modifier.padding(horizontal = Gutter, vertical = 18.dp))
        }
    }
}

@Composable
internal fun StationPage(id: String, connection: PlayerConnection, close: () -> Unit) {
    val c = AppTheme.colors
    val saved by RadioLive.favorites.collectAsStateWithLifecycle()
    var station by remember(id) { mutableStateOf(saved.firstOrNull { it.id == id }) }
    LaunchedEffect(id) { RadioApi.station(id)?.let { station = it } }
    val s = station
    var title by remember(id) { mutableStateOf<String?>(null) }
    LaunchedEffect(id) { while (true) { title = RadioApi.nowPlaying(id); delay(20_000) } }
    var similar by remember(id) { mutableStateOf(emptyList<LiveStation>()) }
    LaunchedEffect(s?.id) {
        val tag = s?.tags?.firstOrNull() ?: return@LaunchedEffect
        similar = runCatching { RadioApi.live(near = false, tag = tag, limit = 12, country = s.countryCode.takeIf { it.length == 2 }).second }.getOrDefault(emptyList()).filter { it.id != id }.take(8)
    }
    val current by connection.current.collectAsStateWithLifecycle()
    val active = current?.id?.let { RadioLive.isLive(it) && RadioLive.stationId(it) == id } == true
    val favorite = saved.any { it.id == id }
    ScreenScaffold(s?.name ?: tr("Station", "İstasyon"), onBack = close, backdropUrl = s?.favicon?.ifBlank { null }, backdropGlow = true) {
        if (s == null) {
            item(key = "loading") { EmptyState(Icons.Rounded.Sensors, tr("Loading…", "Yükleniyor…"), "") }
            return@ScreenScaffold
        }
        item(key = "cover") {
            StationCover(s, Icons.Rounded.Sensors, gradientFor(s.name), listOf(s.country, s.codec.takeIf { it.isNotBlank() }, if (s.bitrate > 0) "${s.bitrate} kbps" else null).filter { !it.isNullOrBlank() }.joinToString(" · ").ifBlank { tr("Live radio", "Canlı radyo") })
        }
        item(key = "now") {
            Column(Modifier.fillMaxWidth().padding(horizontal = 28.dp, vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(7.dp).clip(CircleShape).background(c.accent))
                    Spacer(Modifier.width(6.dp))
                    Text(tr("LIVE", "CANLI"), style = AppTheme.type.caption.copy(fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp), color = c.accent)
                }
                if (title != null) Text(title!!, style = AppTheme.type.headline, color = c.label, maxLines = 3, overflow = TextOverflow.Ellipsis, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.padding(top = 4.dp))
                if (s.tags.isNotEmpty()) Text(s.tags.take(4).joinToString(" · "), style = AppTheme.type.footnote, color = c.secondaryLabel, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.padding(top = 4.dp))
            }
        }
        item(key = "actions") {
            PlayActionRow(
                onPlay = { if (active) connection.togglePlayPause() else connection.playLive(s) },
                left = SideAction(if (favorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, if (favorite) tr("Saved", "Kaydedildi") else tr("Save Station", "İstasyonu Kaydet"), active = favorite) { RadioLive.toggleFavorite(s) },
                right = s.tags.firstOrNull()?.let { tag -> SideAction(Icons.Rounded.Search, tr("More like this", "Benzerleri")) { com.enes.liquidtube.ui.navigation.PendingNav.link.value = "stations" to tag } },
            )
        }
        if (similar.isNotEmpty()) {
            item(key = "similar-head") { SectionHeader(tr("Similar stations", "Benzer istasyonlar")) }
            itemsIndexed(similar, key = { _, o -> "sim-" + o.id }) { i, o ->
                val song = remember(o.id) { RadioLive.song(o) }
                SongRow(song, onClick = { if (current?.id == song.id) connection.togglePlayPause() else connection.playLive(o) }, showDivider = i != similar.lastIndex, trailing = { InfoButton(o.id) })
            }
        }
        item(key = "end") { Spacer(Modifier.height(24.dp)) }
    }
}

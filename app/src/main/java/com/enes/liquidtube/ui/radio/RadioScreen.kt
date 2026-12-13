package com.enes.liquidtube.ui.radio

import androidx.compose.foundation.background
import kotlinx.coroutines.delay
import com.enes.liquidtube.ui.navigation.PendingNav
import com.enes.liquidtube.data.RadioLive
import com.enes.liquidtube.data.RadioApi
import com.enes.liquidtube.data.OnAirState
import com.enes.liquidtube.data.LiveStation
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Celebration
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Piano
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.enes.liquidtube.playback.LocalPlayerConnection
import com.enes.liquidtube.ui.components.Gutter
import com.enes.liquidtube.ui.components.phoneWidth
import com.enes.liquidtube.ui.components.LocalMenus
import com.enes.liquidtube.ui.components.ScreenScaffold
import com.enes.liquidtube.ui.components.SectionHeader
import com.enes.liquidtube.ui.components.appear
import com.enes.liquidtube.ui.components.pressMenu
import com.enes.liquidtube.ui.theme.AppTheme
import com.enes.innertube.models.SongItem
import kotlinx.coroutines.launch

import com.enes.liquidtube.ui.theme.tr

private data class Station(
    val name: String,
    val tagline: String,
    val query: String,
    val colors: List<Color>,
    val icon: ImageVector = Icons.Rounded.Sensors,
    /** Seed used to pull a representative (currently popular) artist portrait for the tile. */
    val artistSeed: String = query,
)

@Composable
private fun featuredStations() = listOf(
    Station(tr("Hits Radio", "Hit Radyo"), tr("The biggest songs right now", "Şu an en popüler şarkılar"), "top hits this week", listOf(Color(0xFFFA2D48), Color(0xFFFF8A3D)), Icons.Rounded.LocalFireDepartment),
    Station(tr("Chill Radio", "Sakin Radyo"), tr("Relax and unwind", "Rahatlatıcı ve dinlendirici"), "chill lofi", listOf(Color(0xFF3B5BDB), Color(0xFF5FD4F4)), Icons.Rounded.Headphones),
    Station(tr("Throwback Radio", "Nostalji Radyosu"), tr("Hits from the 2000s & 2010s", "2000\'ler ve 2010\'ların hitleri"), "2010s throwback hits", listOf(Color(0xFFFF9500), Color(0xFFFFCC00)), Icons.Rounded.Album),
)

@Composable
private fun genreStations() = listOf(
    Station(tr("Pop", "Pop"), "", "pop hits", listOf(Color(0xFFFF2D92), Color(0xFFFF6477)), Icons.Rounded.MusicNote, artistSeed = "pop"),
    Station(tr("Hip-Hop", "Hip-Hop"), "", "hip hop hits", listOf(Color(0xFF8E2DE2), Color(0xFFFA2D48)), Icons.Rounded.Bolt, artistSeed = "rap"),
    Station(tr("Rock", "Rock"), "", "rock classics", listOf(Color(0xFF3A3A3C), Color(0xFF8E8E93)), Icons.Rounded.Album, artistSeed = "rock"),
    Station(tr("Electronic", "Elektronik"), "", "electronic dance hits", listOf(Color(0xFF00B4DB), Color(0xFF0083B0)), Icons.Rounded.Sensors, artistSeed = "edm"),
    Station(tr("R&B", "R&B"), "", "rnb hits", listOf(Color(0xFF7F00FF), Color(0xFFE100FF)), Icons.Rounded.Headphones, artistSeed = "r&b"),
    Station(tr("Jazz", "Caz"), "", "jazz classics", listOf(Color(0xFF1D976C), Color(0xFF93F9B9)), Icons.Rounded.Piano, artistSeed = "jazz"),
    Station(tr("Party", "Parti"), "", "party hits", listOf(Color(0xFFF7971E), Color(0xFFFFD200)), Icons.Rounded.Celebration, artistSeed = "dance pop"),
    Station(tr("Workout", "Spor"), "", "workout motivation", listOf(Color(0xFFED213A), Color(0xFF93291E)), Icons.Rounded.FitnessCenter, artistSeed = "trap"),
)

@Composable
fun RadioScreen() {
    val gridAcross = if (com.enes.liquidtube.ui.components.isLandscape()) 4 else 2
    val connection = LocalPlayerConnection.current ?: return
    val recents by connection.library.recents.collectAsStateWithLifecycle()
    // One personal station per recently played artist.
    val personal = recents.distinctBy { it.artists.substringBefore(",").substringBefore(" & ").trim() }.take(10)
    val featured = featuredStations()
    val genres = genreStations()
    val decades = decadeStations()
    val moods = moodStations()
    val charts = chartStations()
    val liveKinds = liveGenres()

    // Stations on a shared clock, and real stations from all over: both come from the server.
    var onAir by remember { mutableStateOf(emptyList<OnAirState>()) }
    LaunchedEffect(Unit) { while (true) { RadioApi.onAirAll().takeIf { it.isNotEmpty() }?.let { onAir = it }; delay(30_000) } }
    var near by remember { mutableStateOf(emptyList<LiveStation>()) }
    LaunchedEffect(Unit) { near = runCatching { RadioApi.live(limit = 20).second }.getOrDefault(emptyList()) }
    val saved by RadioLive.favorites.collectAsStateWithLifecycle()
    val tuned by connection.onAir.collectAsStateWithLifecycle()
    val favorites by connection.library.favorites.collectAsStateWithLifecycle()
    val openList = { kind: String -> PendingNav.link.value = "stations" to kind }
    // The one made for where you are opens the page, else the biggest hits.
    val hero = onAir.firstOrNull { it.region } ?: onAir.firstOrNull { it.id == "hits" } ?: onAir.firstOrNull()

    // A real, currently-popular artist portrait per genre tile. Fetched in parallel, cached in the
    // connection so revisiting Radio is instant; tiles without a match stay on their plain gradient.
    val artwork = remember { mutableStateMapOf<String, String>() }
    LaunchedEffect(Unit) {
        genres.forEach { station ->
            launch { connection.stationArtwork(station.artistSeed)?.let { artwork[station.name] = it } }
        }
    }

    ScreenScaffold(tr("Radio", "Radyo")) {
        if (hero != null) {
            item(key = "onair-hero") {
                Box(Modifier.fillMaxWidth().padding(horizontal = Gutter).padding(top = 8.dp).appear(0)) {
                    OnAirHero(hero, tuned == hero.id) { connection.tuneInOnAir(hero.id) }
                }
            }
            item(key = "onair-row") {
                Column(Modifier.appear(1)) {
                    SectionHeader(tr("On Air", "Canlı Yayın"))
                    BoxWithConstraints(Modifier.fillMaxWidth()) {
                        val cardWidth = (phoneWidth(maxWidth) - Gutter - 12.dp * 2) / 2.3f
                        LazyRow(contentPadding = PaddingValues(horizontal = Gutter), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            items(onAir, key = { it.id }) { st -> OnAirCard(st, tuned == st.id, Modifier.width(cardWidth)) { connection.tuneInOnAir(st.id) } }
                        }
                    }
                }
            }
        }
        item(key = "featured-header") { Box(Modifier.appear(1)) { SectionHeader(tr("Stations", "İstasyonlar")) } }
        item(key = "featured") {
            BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 8.dp).appear(0)) {
                val cardWidth = phoneWidth(maxWidth) - Gutter * 2 - 20.dp
                LazyRow(
                    contentPadding = PaddingValues(horizontal = Gutter),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(featured, key = { it.name }) { station ->
                        FeaturedStationCard(station, Modifier.width(cardWidth)) {
                            connection.playFromQuery(station.query)
                        }
                    }
                }
            }
        }

        if (saved.isNotEmpty()) {
            item(key = "saved") {
                Column(Modifier.appear(2)) {
                    SectionHeader(tr("Your Stations", "İstasyonlarınız"), onClick = { openList("fav") })
                    StationRow(saved, connection)
                }
            }
        }
        item(key = "live") {
            Column(Modifier.appear(2)) {
                SectionHeader(tr("Live Radio", "Canlı Radyo"), onClick = { openList("search") })
                if (near.isNotEmpty()) StationRow(near, connection)
                LazyRow(contentPadding = PaddingValues(horizontal = Gutter, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(liveKinds, key = { it.second }) { (label, tag) -> GenrePill(label) { openList(tag) } }
                }
            }
        }
        if (favorites.isNotEmpty() || recents.isNotEmpty()) {
            val made = buildList {
                if (favorites.isNotEmpty()) add(Station(tr("Favorites Mix", "Favoriler Karması"), "", "", listOf(Color(0xFFFA2D48), Color(0xFFFF6477)), Icons.Rounded.LocalFireDepartment))
                if (recents.isNotEmpty()) add(Station(tr("Recents Mix", "Son Dinlenenler"), "", "", listOf(Color(0xFF3B5BDB), Color(0xFF5FD4F4)), Icons.Rounded.Headphones))
            }
            item(key = "made-header") { Box(Modifier.appear(3)) { SectionHeader(tr("Made for You", "Sizin İçin")) } }
            tileRows("made", made, gridAcross) { station ->
                if (station.name == made.first().name && favorites.isNotEmpty()) connection.shuffleFavorites() else connection.shufflePlay(recents)
            }
        }

        if (personal.isNotEmpty()) {
            item(key = "personal") {
                Column(Modifier.appear(1)) {
                    SectionHeader(tr("Stations for You", "Sizin İçin Radyolar"))
                    BoxWithConstraints(Modifier.fillMaxWidth()) {
                        val cardWidth = (phoneWidth(maxWidth) - Gutter - 12.dp * 2) / 2.2f
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = Gutter),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            items(personal, key = { it.id }) { song ->
                                PersonalStationCard(song, Modifier.width(cardWidth)) { connection.playSong(song) }
                            }
                        }
                    }
                }
            }
        }

        item(key = "decades-header") { Box(Modifier.appear(3)) { SectionHeader(tr("Decades", "On Yıllar")) } }
        tileRows("decades", decades, gridAcross) { connection.playFromQuery(it.query) }
        item(key = "moods-header") { Box(Modifier.appear(3)) { SectionHeader(tr("Moods", "Ruh Halleri")) } }
        tileRows("moods", moods, gridAcross) { connection.playFromQuery(it.query) }
        item(key = "charts-header") { Box(Modifier.appear(3)) { SectionHeader(tr("Charts", "Listeler")) } }
        tileRows("charts", charts, gridAcross) { connection.playFromQuery(it.query) }
        item(key = "genres-header") { Box(Modifier.appear(2)) { SectionHeader(tr("Genre Stations", "Tür Radyoları")) } }
        genres.chunked(gridAcross).forEachIndexed { row, pair ->
            item(key = "genres-$row") {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Gutter, vertical = 6.dp)
                        .appear(3 + row),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    pair.forEach { station ->
                        com.enes.liquidtube.ui.components.DuotoneTile(
                            station.name, station.colors, station.icon, artwork[station.name], Modifier.weight(1f),
                        ) { connection.playFromQuery(station.query) }
                    }
                }
            }
        }
    }
}

@Composable
private fun FeaturedStationCard(station: Station, modifier: Modifier, onClick: () -> Unit) {
    val c = AppTheme.colors
    Column(modifier.pressMenu(onClick = onClick, menu = null)) {
        Text(
            tr("RADIO STATION", "RADYO İSTASYONU"),
            style = AppTheme.type.caption.copy(fontWeight = FontWeight.SemiBold, letterSpacing = 0.4.sp),
            color = c.secondaryLabel,
        )
        Text(station.name, style = AppTheme.type.title3, color = c.label)
        Text(station.tagline, style = AppTheme.type.subhead, color = c.secondaryLabel)
        Spacer(Modifier.height(10.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1.55f)
                .clip(RoundedCornerShape(16.dp))
                .background(Brush.linearGradient(station.colors)),
        ) {
            Icon(
                station.icon, null,
                tint = Color.White.copy(alpha = 0.18f),
                modifier = Modifier.size(170.dp).align(Alignment.CenterEnd).offset(x = 30.dp),
            )
            Text(
                station.name.removeSuffix(" Radio"),
                style = AppTheme.type.title1.copy(fontSize = 34.sp),
                color = Color.White,
                modifier = Modifier.align(Alignment.BottomStart).padding(18.dp),
            )
            Box(
                Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp)
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.25f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.PlayArrow, tr("Play", "Çal"), tint = Color.White, modifier = Modifier.size(28.dp))
            }
        }
    }
}

/** A station seeded by a song you played: glowing artwork ring on its own blurred art. */
@Composable
private fun PersonalStationCard(song: SongItem, modifier: Modifier, onClick: () -> Unit) {
    val c = AppTheme.colors
    val menus = LocalMenus.current
    val artist = song.artists.substringBefore(",").substringBefore(" & ").trim()
    Column(modifier.pressMenu(onClick = onClick, menu = { menus?.song(song) })) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(14.dp))
                .background(c.elevated),
            contentAlignment = Alignment.Center,
        ) {
            com.enes.liquidtube.ui.components.BlurredImage(song.thumbnailUrl, Modifier.fillMaxSize()) {
                scaleX = 1.4f
                scaleY = 1.4f
            }
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.15f)))
            Box(
                Modifier
                    .fillMaxSize(0.62f)
                    .shadow(18.dp, CircleShape)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.3f))
                    .padding(3.dp)
                    .clip(CircleShape),
            ) {
                AsyncImage(song.thumbnailUrl, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            }
            Icon(
                Icons.Rounded.Sensors, null,
                tint = Color.White,
                modifier = Modifier.align(Alignment.TopStart).padding(10.dp).size(18.dp),
            )
        }
        Spacer(Modifier.height(7.dp))
        Text(
            tr("%s Station", "%1\$s Radyosu").format(artist),
            style = AppTheme.type.footnote.copy(fontWeight = FontWeight.Medium),
            color = c.label,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(tr("Based on “%s”", "“%1\$s” parçasına dayalı").format(song.title), style = AppTheme.type.footnote, color = c.secondaryLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun decadeStations() = listOf(
    Station(tr("The 70s", "70'ler"), "", "70s greatest hits", listOf(Color(0xFF8D6E63), Color(0xFFFFB74D)), Icons.Rounded.Album),
    Station(tr("The 80s", "80'ler"), "", "80s hits", listOf(Color(0xFFFF2D92), Color(0xFF7F00FF)), Icons.Rounded.Album),
    Station(tr("The 90s", "90'lar"), "", "90s hits", listOf(Color(0xFF00B4DB), Color(0xFF7F00FF)), Icons.Rounded.Album),
    Station(tr("The 2000s", "2000'ler"), "", "2000s hits", listOf(Color(0xFFF7971E), Color(0xFFFF2D92)), Icons.Rounded.Album),
    Station(tr("The 2010s", "2010'lar"), "", "2010s hits", listOf(Color(0xFF1D976C), Color(0xFF00B4DB)), Icons.Rounded.Album),
    Station(tr("Today", "Bugün"), "", "new hits this week", listOf(Color(0xFFFA2D48), Color(0xFFF7971E)), Icons.Rounded.LocalFireDepartment),
)

@Composable
private fun moodStations() = listOf(
    Station(tr("Energize", "Enerji"), "", "energize workout hits", listOf(Color(0xFFED213A), Color(0xFFF7971E)), Icons.Rounded.Bolt),
    Station(tr("Relax", "Rahatla"), "", "relax calm music", listOf(Color(0xFF3B5BDB), Color(0xFF5FD4F4)), Icons.Rounded.Headphones),
    Station(tr("Focus", "Odaklan"), "", "focus study instrumental", listOf(Color(0xFF1D976C), Color(0xFF93F9B9)), Icons.Rounded.Sensors),
    Station(tr("Feel Good", "Keyifli"), "", "feel good hits", listOf(Color(0xFFF7971E), Color(0xFFFFD200)), Icons.Rounded.MusicNote),
    Station(tr("Sad Songs", "Hüzünlü"), "", "sad songs", listOf(Color(0xFF485563), Color(0xFF29323C)), Icons.Rounded.Piano),
    Station(tr("Late Night", "Gece"), "", "late night chill", listOf(Color(0xFF232526), Color(0xFF6A5ACD)), Icons.Rounded.Headphones),
)

@Composable
private fun chartStations() = listOf(
    Station(tr("Top 50", "En İyi 50"), "", "global top 50", listOf(Color(0xFFFA2D48), Color(0xFFFF6477)), Icons.Rounded.LocalFireDepartment),
    Station(tr("New Music", "Yeni Müzik"), "", "new music this week", listOf(Color(0xFF00B4DB), Color(0xFF0083B0)), Icons.Rounded.MusicNote),
    Station(tr("Viral Hits", "Viral Hitler"), "", "viral hits tiktok", listOf(Color(0xFF8E2DE2), Color(0xFFFA2D48)), Icons.Rounded.Bolt),
    Station(tr("Türkiye Top", "Türkiye Liste"), "", "türkiye top 50", listOf(Color(0xFFD31027), Color(0xFFEA384D)), Icons.Rounded.Celebration),
)

/** A row of live stations. */
@Composable
private fun StationRow(stations: List<LiveStation>, connection: com.enes.liquidtube.playback.PlayerConnection) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val cardWidth = (phoneWidth(maxWidth) - Gutter - 12.dp * 2) / 3.1f
        LazyRow(contentPadding = PaddingValues(horizontal = Gutter), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(stations, key = { it.id }) { s -> LiveStationCard(s, Modifier.width(cardWidth)) { connection.playLive(s, stations) } }
        }
    }
}

/** Tiles two (or four, sideways) to a row, the way the genre stations are laid out. */
private fun LazyListScope.tileRows(prefix: String, list: List<Station>, across: Int, onClick: (Station) -> Unit) {
    list.chunked(across).forEachIndexed { row, group ->
        item(key = "$prefix-$row") {
            Row(Modifier.fillMaxWidth().padding(horizontal = Gutter, vertical = 6.dp).appear(3 + row), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                group.forEach { station ->
                    com.enes.liquidtube.ui.components.DuotoneTile(station.name, station.colors, station.icon, null, Modifier.weight(1f)) { onClick(station) }
                }
                repeat(across - group.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

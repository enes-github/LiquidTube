package com.enes.liquidtube.ui.library

import com.enes.liquidtube.ui.components.alphabetRoom
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.Icons
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.enes.innertube.models.SongItem
import com.enes.liquidtube.data.LocalMusic
import com.enes.liquidtube.playback.LocalPlayerConnection
import com.enes.liquidtube.ui.components.Gutter
import com.enes.liquidtube.ui.components.ScreenScaffold
import com.enes.liquidtube.ui.components.SongRow
import com.enes.liquidtube.ui.components.bounceClick
import com.enes.liquidtube.ui.theme.AppTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.enes.liquidtube.ui.components.SongAlphabet
import com.enes.liquidtube.ui.theme.tr

/** The music files on this phone. */
@Composable
internal fun LocalSongsScreen(onBack: () -> Unit) {
    val connection = LocalPlayerConnection.current ?: return
    val context = LocalContext.current
    val c = AppTheme.colors
    var allowed by remember { mutableStateOf(LocalMusic.allowed(context)) }
    var songs by remember { mutableStateOf<List<SongItem>?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed = it }
    LaunchedEffect(allowed) { if (allowed) songs = LocalMusic.load(context) }

    val all = songs.orEmpty()
    val orders by connection.settings.songOrders.collectAsStateWithLifecycle()
    val sort = com.enes.liquidtube.data.SongOrder.of(orders["local"])
    val shown = remember(all, query, sort) {
        if (query.isBlank()) sort.sort(all) else com.enes.liquidtube.data.FuzzySearch.filter(all, query.trim()) { listOf(it.title, it.artists, it.album) }
    }
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    val azRoom = com.enes.liquidtube.ui.components.rememberAlphabetRoom()

    @Composable
    fun button(label: String, strong: Boolean, onClick: () -> Unit) = Text(
        label, style = AppTheme.type.subhead.copy(fontWeight = FontWeight.SemiBold), color = if (strong) Color.White else c.accent,
        modifier = Modifier.bounceClick(onClick = onClick).clip(CircleShape).background(if (strong) c.accent else c.accent.copy(alpha = 0.16f))
            .padding(horizontal = 22.dp, vertical = 11.dp),
    )

    @Composable
    fun note(text: String) = Text(text, style = AppTheme.type.subhead, color = c.secondaryLabel, modifier = Modifier.padding(horizontal = Gutter, vertical = 12.dp))

    Box(Modifier.fillMaxSize()) {
    ScreenScaffold(tr("On This Phone", "Bu Telefonda"), onBack = onBack, state = listState, backdropUrl = all.firstOrNull { it.thumbnailUrl != null }?.thumbnailUrl, backdropGlow = true) {
        item(key = "cover") { ListCover(all.art(), Icons.Rounded.PhoneAndroid, PinBlue, tr("Your music files", "Müzik dosyalarınız")) }
        if (!allowed) {
            item { note(tr("Play the music files stored on this phone. LiquidTube only reads them, and nothing about them leaves the phone.", "Bu telefondaki müzik dosyalarını çalın. LiquidTube onları yalnızca okur; hiçbir bilgisi telefondan çıkmaz.")) }
            item { Row(Modifier.padding(horizontal = Gutter)) { button(tr("Allow Access to Music", "Müziğe Erişime İzin Ver"), true) { ask.launch(LocalMusic.permission) } } }
        } else if (songs != null && all.isEmpty()) {
            item { note(tr("No music files found on this phone.", "Bu telefonda müzik dosyası bulunamadı.")) }
        } else if (all.isNotEmpty()) {
            item(key = "actions") {
                com.enes.liquidtube.ui.collection.PlayActionRow(
                    onPlay = { if (shown.isNotEmpty()) connection.play(shown, 0) },
                    left = com.enes.liquidtube.ui.collection.SideAction(Icons.Rounded.Shuffle, tr("Shuffle", "Karıştır")) { if (shown.isNotEmpty()) connection.shufflePlay(shown) },
                    right = null,
                )
            }
            item(key = "find") { FindField(query, tr("Find in Songs", "Şarkılarda Bul")) { query = it } }
            if (all.size > 1) item(key = "sort") {
                com.enes.liquidtube.ui.components.FilterChips(
                    options = com.enes.liquidtube.data.SongOrder.entries,
                    selected = sort,
                    label = { it.label },
                    onSelect = { connection.settings.setSongOrder("local", it) },
                    modifier = Modifier.padding(top = 4.dp, bottom = 6.dp),
                )
            }
            items(shown.size, key = { shown[it].id }, contentType = { "song" }) { i ->
                // Swiped right it joins this phone's queue (a file never goes to a party).
                com.enes.liquidtube.ui.components.SwipeToQueue(shown[i]) {
                    SongRow(shown[i], onClick = { connection.play(shown, i) }, showDuration = true,
                        modifier = Modifier.alphabetRoom(azRoom))
                }
            }
        }
    }
    SongAlphabet(if (query.isBlank()) shown else emptyList(), sort, listState, room = azRoom)
    }
}

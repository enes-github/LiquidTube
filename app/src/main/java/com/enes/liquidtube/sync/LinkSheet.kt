package com.enes.liquidtube.sync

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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What a party or shared playlist link opens. */
@Composable
fun LinkSheet(connection: PlayerConnection) {
    val link by PendingNav.link.collectAsStateWithLifecycle()
    val (kind, code) = link ?: return
    val close = { PendingNav.link.value = null }
    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Column(Modifier.fillMaxSize().background(AppTheme.colors.background).statusBarsPadding().imePadding()) {
            when (kind) {
                "party" -> PartyGuest(code, close)
                "together" -> SharedPlaylistPage(code, connection, close)
                "friends" -> FriendsPage(connection, close)
                else -> SharedList(code, connection, close)
            }
        }
    }
}

@Composable
internal fun Header(title: String, subtitle: String, close: () -> Unit) {
    val c = AppTheme.colors
    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = AppTheme.type.title2, color = c.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle.isNotEmpty()) Text(subtitle, style = AppTheme.type.subhead, color = c.secondaryLabel, maxLines = 2)
        }
        Icon(Icons.Rounded.Close, tr("Close", "Kapat"), tint = c.secondaryLabel, modifier = Modifier.bounceClick(onClick = close).padding(8.dp).size(24.dp))
    }
}

@Composable
internal fun Action(label: String, strong: Boolean = true, onClick: () -> Unit) {
    val c = AppTheme.colors
    // Like the web player's pills: the main action is red, the others a soft grey.
    Text(
        label, style = AppTheme.type.subhead.copy(fontWeight = FontWeight.SemiBold), color = if (strong) Color.White else c.label,
        modifier = Modifier.bounceClick(onClick = onClick).clip(CircleShape).background(if (strong) c.accent else c.fill)
            .padding(horizontal = 16.dp, vertical = 8.dp),
    )
}

@Composable
internal fun Line(song: SongItem, onClick: (() -> Unit)? = null, trailing: @Composable () -> Unit = {}) {
    val c = AppTheme.colors
    Row(
        Modifier.fillMaxWidth().then(if (onClick != null) Modifier.bounceClick(onClick = onClick) else Modifier).padding(horizontal = 20.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Artwork(song.thumbnailUrl, Modifier.size(48.dp), corner = 7.dp, small = true)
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

@Composable
private fun PartyGuest(code: String, close: () -> Unit) {
    val sync = rememberServerSync()
    val scope = rememberCoroutineScope()
    val c = AppTheme.colors
    var host by remember(code) { mutableStateOf<String?>(null) }
    var problem by remember(code) { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    var found by remember { mutableStateOf(emptyList<SongItem>()) }
    var added by remember { mutableStateOf(emptySet<String>()) }

    fun message(e: Throwable) = when ((e as? ServerApi.HttpError)?.code) {
        404 -> tr("This party has ended", "Bu parti sona erdi")
        409 -> tr("The host's player is offline", "Ev sahibinin oynatıcısı çevrimdışı")
        429 -> tr("Slow down a little", "Biraz yavaşlayın")
        else -> tr("Couldn't reach the server", "Sunucuya ulaşılamadı")
    }
    LaunchedEffect(code) { runCatching { sync.partyHost(code) }.onSuccess { host = it }.onFailure { problem = message(it) } }
    fun search() {
        if (query.isBlank()) return
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { InnerTube.searchSongs(query) } }
                .onSuccess { found = it; problem = null }.onFailure {
                    android.util.Log.w("LiquidTube", "party search", it)
                    problem = tr("Couldn't load songs", "Şarkılar yüklenemedi")
                }
        }
    }

    Header(tr("Party Mode", "Parti Modu"), host?.takeIf { it.isNotBlank() }?.let { tr("Add songs to", "Şarkı eklenecek cihaz:") + " " + it }.orEmpty(), close)
    // Nothing to search for once the party is gone.
    if (host == null) {
        problem?.let { Status(it) }
        return
    }
    BasicTextField(
        value = query, onValueChange = { query = it }, singleLine = true,
        textStyle = AppTheme.type.body.copy(color = c.label), cursorBrush = SolidColor(c.accent),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { search() }),
        modifier = Modifier.padding(horizontal = 20.dp).fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(c.fill).padding(14.dp),
        decorationBox = { inner ->
            if (query.isEmpty()) Text(tr("Search for a song", "Şarkı ara"), style = AppTheme.type.body, color = c.secondaryLabel)
            inner()
        },
    )
    problem?.let { Status(it) }
    // Hear what the host hears, at the same moment, on this phone.
    val along by sync.along.collectAsStateWithLifecycle()
    Row(Modifier.padding(horizontal = 20.dp, vertical = 10.dp)) {
        Action(if (along == code) tr("Stop Listening Along", "Birlikte Dinlemeyi Bırak") else tr("Listen Along", "Birlikte Dinle"), strong = along != code) {
            if (along == code) sync.stopAlong() else sync.listenAlong(code)
        }
    }
    if (along == code) Status(tr("Playing what the host plays. Picking a song of your own stops it.", "Ev sahibinin çaldığı çalıyor. Kendi şarkınızı seçerseniz durur."))
    Spacer(Modifier.height(8.dp))
    LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Top) {
        items(found, key = { it.id }) { song ->
            Line(song) {
                Spacer(Modifier.width(8.dp))
                val done = song.id in added
                Action(if (done) tr("Added", "Eklendi") else tr("Add", "Ekle"), strong = !done) {
                    scope.launch {
                        runCatching { sync.partyAdd(code, song) }.onSuccess { added = added + song.id; problem = null }.onFailure { problem = message(it) }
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
    LaunchedEffect(id) { runCatching { sync.shared(id) }.onSuccess { list = it }.onFailure { failed = true } }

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

package com.enes.liquidtube.sync

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.enes.innertube.InnerTube
import com.enes.innertube.models.SongItem
import com.enes.liquidtube.playback.PlayerConnection
import com.enes.liquidtube.ui.components.bounceClick
import com.enes.liquidtube.ui.theme.AppTheme
import com.enes.liquidtube.ui.theme.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

// Shared (collaborative) playlists and friends. The server decides who may do what.

data class SharedSummary(val id: String, val title: String, val by: String, val mine: Boolean, val songs: Int, val thumbnail: String?)
data class SharedPlaylist(val title: String, val by: String, val mine: Boolean, val member: Boolean, val members: List<String>, val songs: List<Pair<SongItem, String>>)
data class Friend(val name: String, val shares: Boolean, val now: SongItem?, val last: SongItem?)
data class Friends(val share: Boolean, val friends: List<Friend>, val incoming: List<String>, val outgoing: List<String>)

private fun JsonObject.text(key: String) = this[key]?.jsonPrimitive?.contentOrNull.orEmpty()
private fun JsonObject.flag(key: String) = this[key]?.jsonPrimitive?.booleanOrNull == true
private fun JsonObject.objects(key: String) = (this[key] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
private fun JsonObject.strings(key: String) = (this[key] as? JsonArray).orEmpty().mapNotNull { it.jsonPrimitive.contentOrNull }

suspend fun ServerSync.sharedPlaylists(): List<SharedSummary> = api("/collab").objects("lists").map {
    SharedSummary(it.text("id"), it.text("title"), it.text("by"), it.flag("mine"), it["songs"]?.jsonPrimitive?.intOrNull ?: 0, it.text("thumbnailUrl").ifEmpty { null })
}

suspend fun ServerSync.sharedPlaylist(id: String): SharedPlaylist {
    val r = api("/collab/$id")
    return SharedPlaylist(
        r.text("title"), r.text("by"), r.flag("mine"), r.flag("member"), r.strings("members"),
        r.objects("songs").mapNotNull { o -> o.song()?.let { it to o.text("addedBy") } },
    )
}

suspend fun ServerSync.createShared(title: String, songs: List<SongItem>): String =
    api("/collab", buildJsonObject {
        put("title", title)
        put("songs", JsonArray(songs.take(500).map { it.json() }))
    }).text("id")

suspend fun ServerSync.sharedAction(id: String, action: String, body: JsonObject = buildJsonObject { }) { api("/collab/$id/$action", body) }
suspend fun ServerSync.addToShared(id: String, song: SongItem) = sharedAction(id, "add", buildJsonObject { put("song", song.json()) })

suspend fun ServerSync.friends(): Friends {
    val r = api("/friends")
    // "now" wraps the song with where it is; "last" is the song itself.
    fun JsonObject.songAt(key: String) = (this[key] as? JsonObject)?.let { (it["song"] as? JsonObject ?: it).song() }
    return Friends(
        r.flag("share"),
        r.objects("friends").map { Friend(it.text("username"), it.flag("shares"), it.songAt("now"), it.songAt("last")) },
        r.strings("incoming"), r.strings("outgoing"),
    )
}

suspend fun ServerSync.friendAction(action: String, username: String) { api("/friends/$action", buildJsonObject { put("username", username) }) }
suspend fun ServerSync.showFriends(on: Boolean) { api("/friends/share", buildJsonObject { put("on", on) }) }
suspend fun ServerSync.friendMix(username: String): List<SongItem> =
    api("/friends/mix/" + java.net.URLEncoder.encode(username, "UTF-8")).objects("songs").mapNotNull { it.song() }

/** The Library's and the add-to-playlist sheet's copy of the shared playlists. */
@Composable
fun rememberSharedPlaylists(): List<SharedSummary> {
    val sync = rememberServerSync()
    val status by sync.status.collectAsStateWithLifecycle()
    val bump by sync.together.collectAsStateWithLifecycle()
    var lists by remember { mutableStateOf(emptyList<SharedSummary>()) }
    LaunchedEffect(status.signedIn, bump) {
        lists = if (status.signedIn) runCatching { sync.sharedPlaylists() }.getOrDefault(lists) else emptyList()
    }
    return lists
}

private fun failed(e: Throwable) = when ((e as? ServerApi.HttpError)?.code) {
    403 -> tr("Only the person who added it, or the owner, can do that.", "Bunu yalnızca ekleyen veya liste sahibi yapabilir.")
    404 -> tr("There is no account with that name", "Bu adda bir hesap yok")
    429 -> tr("Slow down a little", "Biraz yavaşlayın")
    else -> tr("Couldn't reach the server", "Sunucuya ulaşılamadı")
}

private fun share(context: android.content.Context, url: String, title: String) = context.startActivity(
    android.content.Intent.createChooser(
        android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT, url), title,
    ),
)

@Composable
private fun Field(value: String, hint: String, onChange: (String) -> Unit, onDone: () -> Unit, modifier: Modifier = Modifier) {
    val c = AppTheme.colors
    BasicTextField(
        value = value, onValueChange = onChange, singleLine = true,
        textStyle = AppTheme.type.body.copy(color = c.label), cursorBrush = SolidColor(c.accent),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { onDone() }),
        modifier = modifier.clip(RoundedCornerShape(12.dp)).background(c.fill).padding(14.dp),
        decorationBox = { inner ->
            if (value.isEmpty()) Text(hint, style = AppTheme.type.body, color = c.secondaryLabel, maxLines = 1)
            inner()
        },
    )
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun ColumnScope.SharedPlaylistPage(id: String, connection: PlayerConnection, close: () -> Unit) {
    val sync = rememberServerSync()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val status by sync.status.collectAsStateWithLifecycle()
    val bump by sync.together.collectAsStateWithLifecycle()
    var list by remember(id) { mutableStateOf<SharedPlaylist?>(null) }
    var gone by remember(id) { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }
    var adding by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var found by remember { mutableStateOf(emptyList<SongItem>()) }
    // Reading doesn't count as a change, so our own changes bump `together` and land here too.
    LaunchedEffect(id, bump, status.signedIn) {
        runCatching { sync.sharedPlaylist(id) }.onSuccess { list = it; gone = false }
            .onFailure { if ((it as? ServerApi.HttpError)?.code == 404) gone = true else problem = failed(it) }
    }
    fun act(then: () -> Unit = {}, work: suspend () -> Unit) {
        scope.launch { runCatching { work() }.onSuccess { problem = null; then() }.onFailure { problem = failed(it) } }
    }

    val shown = list
    val people = shown?.let { (listOf(it.by) + it.members).take(6).joinToString(", ") }.orEmpty()
    Header(shown?.title ?: tr("Playlist", "Liste"), people, close)
    if (gone) { Status(tr("This link doesn't work any more.", "Bu bağlantı artık çalışmıyor.")); return }
    problem?.let { Status(it) }
    if (shown == null) return
    val songs = shown.songs.map { it.first }
    androidx.compose.foundation.layout.FlowRow(
        Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (songs.isNotEmpty()) {
            Action(tr("Play", "Çal")) { connection.play(songs); close() }
            Action(tr("Shuffle", "Karıştır"), strong = false) { connection.shufflePlay(songs); close() }
        }
        if (status.signedIn) Action(if (adding) tr("Done", "Bitti") else tr("Add Songs", "Şarkı Ekle"), strong = false) { adding = !adding }
        Action(tr("Invite", "Davet Et"), strong = false) { share(context, "https://yilansoft.com/liquidtube/webplayer/together/$id", shown.title) }
        if (status.signedIn && !shown.member) Action(tr("Save to Library", "Kitaplığa Kaydet"), strong = false) { act { sync.sharedAction(id, "join") } }
        if (shown.mine) Action(tr("Delete", "Sil"), strong = false) { act(then = close) { sync.sharedAction(id, "delete") } }
        else if (shown.member) Action(tr("Leave", "Ayrıl"), strong = false) { act(then = close) { sync.sharedAction(id, "leave") } }
    }
    if (!status.signedIn) Status(tr("Sign in to YılanSoft to add songs.", "Şarkı eklemek için YılanSoft hesabına giriş yapın."))

    if (adding) {
        val search = {
            if (query.isNotBlank()) scope.launch {
                runCatching { withContext(Dispatchers.IO) { InnerTube.searchSongs(query) } }.onSuccess { found = it }
                    .onFailure { problem = tr("Couldn't load songs", "Şarkılar yüklenemedi") }
            }
            Unit
        }
        Field(query, tr("Search for a song", "Şarkı ara"), { query = it }, search, Modifier.padding(horizontal = 20.dp).fillMaxWidth())
        val there = songs.map { it.id }.toSet()
        LazyColumn(Modifier.fillMaxSize()) {
            items(found, key = { it.id }) { song ->
                Line(song) {
                    Spacer(Modifier.width(8.dp))
                    val done = song.id in there
                    Action(if (done) tr("Added", "Eklendi") else tr("Add", "Ekle"), strong = !done) { if (!done) act { sync.addToShared(id, song) } }
                }
            }
        }
        return
    }
    if (songs.isEmpty()) { Status(tr("No songs yet", "Henüz şarkı yok")); return }
    LazyColumn(Modifier.fillMaxSize()) {
        items(shown.songs.size, key = { shown.songs[it].first.id }) { i ->
            val (song, addedBy) = shown.songs[i]
            Line(song.copy(artists = listOf(song.artists, addedBy).filter { it.isNotBlank() }.joinToString(" · ")), onClick = { connection.play(songs, i); close() }) {
                if (shown.mine || (status.signedIn && addedBy == status.account)) {
                    Icon(
                        Icons.Rounded.Close, tr("Remove", "Kaldır"), tint = AppTheme.colors.secondaryLabel,
                        modifier = Modifier.bounceClick { act { sync.sharedAction(id, "remove", buildJsonObject { put("songId", song.id) }) } }.padding(8.dp).size(20.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun Heading(text: String) =
    Text(text, style = AppTheme.type.title3, color = AppTheme.colors.label, modifier = Modifier.padding(start = 20.dp, top = 14.dp, bottom = 6.dp))

@Composable
private fun Person(who: String, actions: @Composable () -> Unit) =
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(who, style = AppTheme.type.headline, color = AppTheme.colors.label, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        actions()
    }

@Composable
internal fun ColumnScope.FriendsPage(connection: PlayerConnection, close: () -> Unit) {
    val sync = rememberServerSync()
    val scope = rememberCoroutineScope()
    val c = AppTheme.colors
    val status by sync.status.collectAsStateWithLifecycle()
    val bump by sync.together.collectAsStateWithLifecycle()
    var data by remember { mutableStateOf<Friends?>(null) }
    var name by remember { mutableStateOf("") }
    var note by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(status.signedIn, bump) {
        // Looked at again every little while: what friends play moves on.
        while (status.signedIn) {
            runCatching { sync.friends() }.onSuccess { data = it }.onFailure { note = failed(it) }
            delay(15_000)
        }
    }
    fun act(done: String? = null, work: suspend () -> Unit) {
        scope.launch { runCatching { work() }.onSuccess { note = done }.onFailure { note = failed(it) } }
    }

    Header(tr("Friends", "Arkadaşlar"), "", close)
    if (!status.signedIn) {
        Status(tr("Sign in to YılanSoft in Settings to add friends.", "Arkadaş eklemek için Ayarlar'dan YılanSoft hesabına giriş yapın."))
        return
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(tr("Show friends what I play", "Dinlediklerimi arkadaşlarıma göster"), style = AppTheme.type.body, color = c.label)
            Text(
                tr("Off: they see nothing. On: your current or last song, and mixes with them.", "Kapalı: hiçbir şey görmezler. Açık: çalan veya son şarkınız ve ortak karışımlar."),
                style = AppTheme.type.footnote, color = c.secondaryLabel,
            )
        }
        Spacer(Modifier.width(14.dp))
        Switch(
            checked = data?.share == true, enabled = data != null,
            colors = SwitchDefaults.colors(checkedTrackColor = Color(0xFF34C759), checkedThumbColor = Color.White),
            onCheckedChange = { on -> data = data?.copy(share = on); act { sync.showFriends(on) } },
        )
    }
    val ask = {
        val wanted = name.trim()
        if (wanted.isNotEmpty()) act(tr("Request sent", "İstek gönderildi")) { sync.friendAction("ask", wanted); name = "" }
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Field(name, tr("Their username", "Kullanıcı adı"), { name = it }, ask, Modifier.weight(1f))
        Spacer(Modifier.width(10.dp))
        Action(tr("Add Friend", "Arkadaş Ekle")) { ask() }
    }
    note?.let { Status(it) }
    val shown = data ?: return
    LazyColumn(Modifier.fillMaxSize()) {
        if (shown.incoming.isNotEmpty()) {
            item { Heading(tr("Requests", "İstekler")) }
            items(shown.incoming, key = { "in-$it" }) { who ->
                Person(who) {
                    Action(tr("Accept", "Kabul Et")) { act { sync.friendAction("accept", who) } }
                    Spacer(Modifier.width(8.dp))
                    Action(tr("Decline", "Reddet"), strong = false) { act { sync.friendAction("remove", who) } }
                }
            }
        }
        if (shown.friends.isEmpty()) item { Status(tr("No friends yet. Add someone by their YılanSoft username.", "Henüz arkadaş yok. YılanSoft kullanıcı adıyla birini ekleyin.")) }
        items(shown.friends, key = { it.name }) { friend ->
            val song = friend.now ?: friend.last
            Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                Person(friend.name) {
                    Action(tr("Mix", "Karışım"), strong = false) {
                        scope.launch {
                            runCatching { sync.friendMix(friend.name) }.onSuccess { mix ->
                                if (mix.isEmpty()) note = tr("Nothing to mix yet", "Henüz karıştırılacak bir şey yok") else { connection.play(mix); close() }
                            }.onFailure {
                                note = if ((it as? ServerApi.HttpError)?.code == 409) {
                                    tr("Both of you need “Show friends what I play” on.", "İkinizin de “Dinlediklerimi arkadaşlarıma göster” açık olmalı.")
                                } else failed(it)
                            }
                        }
                    }
                    Spacer(Modifier.width(4.dp))
                    Icon(
                        Icons.Rounded.Close, tr("Remove Friend", "Arkadaşlıktan Çıkar"), tint = c.tertiaryLabel,
                        modifier = Modifier.bounceClick { act { sync.friendAction("remove", friend.name) } }.padding(8.dp).size(20.dp),
                    )
                }
                if (song != null) {
                    val what = if (friend.now != null) tr("Listening now", "Şimdi dinliyor") else tr("Last played", "Son çalınan")
                    Line(song.copy(artists = "$what · ${song.artists}"), onClick = { connection.play(listOf(song), 0); close() })
                } else {
                    Status(if (friend.shares) tr("Nothing yet", "Henüz bir şey yok") else tr("Not sharing", "Paylaşmıyor"))
                }
            }
        }
        if (shown.outgoing.isNotEmpty()) {
            item { Heading(tr("Waiting for an answer", "Yanıt bekleniyor")) }
            items(shown.outgoing, key = { "out-$it" }) { who ->
                Person(who) { Action(tr("Cancel", "İptal"), strong = false) { act { sync.friendAction("remove", who) } } }
            }
        }
        item { Spacer(Modifier.height(40.dp)) }
    }
}

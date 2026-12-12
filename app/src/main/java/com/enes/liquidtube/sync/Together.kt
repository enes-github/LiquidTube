package com.enes.liquidtube.sync

import androidx.compose.foundation.background
import androidx.compose.ui.draw.shadow
import com.enes.liquidtube.ui.collection.AddCircle
import com.enes.liquidtube.ui.collection.PlaylistPill
import com.enes.liquidtube.ui.collection.SideAction
import com.enes.liquidtube.ui.collection.PlayActionRow
import com.enes.liquidtube.ui.components.PromptSpec
import com.enes.liquidtube.ui.components.LocalOverlay
import com.enes.liquidtube.ui.components.MenuAction
import com.enes.liquidtube.ui.components.SongRow
import com.enes.liquidtube.ui.components.TintedBackdrop
import com.enes.liquidtube.ui.components.PlaylistCover
import com.enes.liquidtube.ui.components.Avatar
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ChevronLeft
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
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

// Shared (collaborative) playlists and friends. The server decides who may do what.

@kotlinx.serialization.Serializable
data class SharedSummary(val id: String, val title: String, val by: String, val mine: Boolean, val songs: Int, val thumbnail: String?, val covers: List<String> = emptyList(), val members: List<String> = emptyList(), val private: Boolean = false, val cover: String? = null)
@kotlinx.serialization.Serializable
data class SharedPlaylist(val title: String, val by: String, val mine: Boolean, val member: Boolean, val members: List<String>, val songs: List<Pair<SongItem, String>>, val private: Boolean = false, val cover: String? = null)
data class Friend(val name: String, val shares: Boolean, val now: SongItem?, val last: SongItem?)
data class Friends(val share: Boolean, val friends: List<Friend>, val incoming: List<String>, val outgoing: List<String>)

private fun JsonObject.text(key: String) = this[key]?.jsonPrimitive?.contentOrNull.orEmpty()
private fun JsonObject.flag(key: String) = this[key]?.jsonPrimitive?.booleanOrNull == true
private fun JsonObject.objects(key: String) = (this[key] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
private fun JsonObject.strings(key: String) = (this[key] as? JsonArray).orEmpty().mapNotNull { it.jsonPrimitive.contentOrNull }

suspend fun ServerSync.sharedPlaylists(): List<SharedSummary> = api("/collab").objects("lists").map {
    SharedSummary(it.text("id"), it.text("title"), it.text("by"), it.flag("mine"), it["songs"]?.jsonPrimitive?.intOrNull ?: 0, it.text("thumbnailUrl").ifEmpty { null }, it.strings("covers"), it.strings("members"), it.flag("private"), it.text("cover").ifEmpty { null })
}

suspend fun ServerSync.sharedPlaylist(id: String): SharedPlaylist {
    val r = api("/collab/$id")
    return SharedPlaylist(
        r.text("title"), r.text("by"), r.flag("mine"), r.flag("member"), r.strings("members"),
        r.objects("songs").mapNotNull { o -> o.song()?.let { it to o.text("addedBy") } }, r.flag("private"), r.text("cover").ifEmpty { null },
    )
}

suspend fun ServerSync.createShared(title: String, songs: List<SongItem>): String =
    api("/collab", buildJsonObject {
        put("title", title)
        put("songs", JsonArray(songs.take(500).map { it.json() }))
    }).text("id")

suspend fun ServerSync.sharedAction(id: String, action: String, body: JsonObject = buildJsonObject { }) { api("/collab/$id/$action", body) }
/** The owner turns the invite link off (private) or on again. */
suspend fun ServerSync.setPrivate(id: String, on: Boolean) = sharedAction(id, "privacy", buildJsonObject { put("private", on) })
/** The owner's own picture (a small photo as a data address, or an https address); empty goes back to the collage. */
suspend fun ServerSync.setCover(id: String, cover: String?) = sharedAction(id, "cover", buildJsonObject { put("cover", cover.orEmpty()) })
/** Adds a friend straight into the playlist. */
suspend fun ServerSync.invite(id: String, username: String) = sharedAction(id, "invite", buildJsonObject { put("username", username) })
internal fun shareLink(id: String) = "https://yilansoft.com/liquidtube/webplayer/together/$id"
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
/** Accounts with a name like what was typed, for "did you mean" while adding a friend. */
suspend fun ServerSync.similarAccounts(typed: String): List<String> =
    api("/friends/suggest?q=" + java.net.URLEncoder.encode(typed, "UTF-8")).strings("names")
suspend fun ServerSync.showFriends(on: Boolean) { api("/friends/share", buildJsonObject { put("on", on) }) }
suspend fun ServerSync.friendMix(username: String): List<SongItem> =
    api("/friends/mix/" + java.net.URLEncoder.encode(username, "UTF-8")).objects("songs").mapNotNull { it.song() }

/**
 * The playlists of the Library and the add-to-playlist sheet: the account's own ("mine:…", made here or on the web,
 * private until you collaborate) and the ones made together with friends.
 */
@Composable
fun rememberSharedPlaylists(): List<SharedSummary> {
    val sync = rememberServerSync()
    val context = androidx.compose.ui.platform.LocalContext.current
    val status by sync.status.collectAsStateWithLifecycle()
    val bump by sync.together.collectAsStateWithLifecycle()
    // What was last seen is kept on the phone, so the playlists are still here with no connection.
    var together by remember { mutableStateOf(SharedCache.summaries(context)) }
    LaunchedEffect(status.signedIn, bump) {
        if (!status.signedIn) { together = emptyList(); return@LaunchedEffect }
        runCatching { sync.sharedPlaylists() }.onSuccess { fresh ->
            together = fresh
            SharedCache.saveSummaries(context, fresh)
            // Their songs too, so each one opens offline (the ones not downloaded show greyed out).
            fresh.take(40).filter { SharedCache.playlist(context, it.id) == null }.forEach { s ->
                runCatching { sync.sharedPlaylist(s.id) }.onSuccess { SharedCache.savePlaylist(context, s.id, it) }
            }
        }
    }
    val own = SyncedPlaylists.accounts.map { list ->
        val art = list.songs.mapNotNull { it.thumbnailUrl }.distinct()
        SharedSummary(MINE + list.id, list.title, status.account, true, list.songs.size, art.firstOrNull(), art.take(4), emptyList(), false, list.cover)
    }
    return if (status.signedIn) own + together else own
}

const val MINE = "mine:"

/** The shared playlists as last seen, kept on the phone: they stay visible offline. */
internal object SharedCache {
    private fun prefs(c: android.content.Context) = c.getSharedPreferences("shared_cache", android.content.Context.MODE_PRIVATE)

    fun summaries(c: android.content.Context): List<SharedSummary> =
        prefs(c).getString("summaries", null)?.let { runCatching { syncJson.decodeFromString<List<SharedSummary>>(it) }.getOrNull() }.orEmpty()

    fun saveSummaries(c: android.content.Context, list: List<SharedSummary>) =
        prefs(c).edit().putString("summaries", syncJson.encodeToString(list)).apply()

    fun playlist(c: android.content.Context, id: String): SharedPlaylist? =
        prefs(c).getString("p:$id", null)?.let { runCatching { syncJson.decodeFromString<SharedPlaylist>(it) }.getOrNull() }

    fun savePlaylist(c: android.content.Context, id: String, p: SharedPlaylist) =
        prefs(c).edit().putString("p:$id", syncJson.encodeToString(p)).apply()
}

/** Adds songs to a playlist of either kind. */
suspend fun ServerSync.addSongsTo(id: String, songs: List<SongItem>) {
    if (id.startsWith(MINE)) changeAccountPlaylist(id.removePrefix(MINE)) { it.copy(songs = (it.songs + songs).distinctBy { s -> s.id }) }
    else songs.forEach { addToShared(id, it) }
}

internal fun failed(e: Throwable) = when ((e as? ServerApi.HttpError)?.code) {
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

/**
 * A LiquidTube playlist, built like any other playlist page: cover, title, Play and Shuffle, then who is in it,
 * then the songs (with who added each) and suggestions from YouTube Music. Friends can be invited to add to it.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun ColumnScope.SharedPlaylistPage(id: String, connection: PlayerConnection, close: () -> Unit) {
    val sync = rememberServerSync()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val c = AppTheme.colors
    val overlay = LocalOverlay.current
    val status by sync.status.collectAsStateWithLifecycle()
    val bump by sync.together.collectAsStateWithLifecycle()
    var list by remember(id) { mutableStateOf<SharedPlaylist?>(null) }
    var gone by remember(id) { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }
    var adding by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var found by remember { mutableStateOf(emptyList<SongItem>()) }
    var suggestions by remember(id) { mutableStateOf<List<SongItem>?>(null) }
    // Reading doesn't count as a change, so our own changes bump `together` and land here too.
    val mineKey = id.takeIf { it.startsWith(MINE) }?.removePrefix(MINE)
    val accountLists = SyncedPlaylists.accounts
    LaunchedEffect(id, bump, status.signedIn, accountLists) {
        if (mineKey != null) {
            // The account's own playlist: it is right here, and goes to the web player and the other phones by itself.
            val own = accountLists.firstOrNull { it.id == mineKey }
            if (own == null) gone = true
            else { list = SharedPlaylist(own.title, status.account, true, true, emptyList(), own.songs.map { it to status.account }); gone = false; problem = null }
        } else {
            runCatching { sync.sharedPlaylist(id) }.onSuccess { list = it; gone = false; problem = null }
                .onFailure { if ((it as? ServerApi.HttpError)?.code == 404) gone = true else problem = failed(it) }
        }
    }
    fun act(then: () -> Unit = {}, work: suspend () -> Unit) {
        scope.launch { runCatching { work() }.onSuccess { problem = null; then() }.onFailure { problem = failed(it) } }
    }

    val shown = list
    val songs = shown?.songs?.map { it.first }.orEmpty()
    // Inviting: a playlist made with friends just shares its link. One on your own account is moved into a shared
    // one first (its songs go with it), so friends can add to it; it stays among your playlists, with their pictures.
    val collaborate = {
        val now = shown
        if (now != null) {
            if (mineKey == null) share(context, "https://yilansoft.com/liquidtube/webplayer/together/$id", now.title)
            else overlay.prompt(PromptSpec(
                title = tr("Collaborate", "İşbirliği Yap"),
                message = tr("Friends can add to a playlist once it is shared. This one becomes a shared playlist, with the same songs, and you get its link to send.", "Arkadaşlar, liste paylaşıldıktan sonra ekleme yapabilir. Bu liste aynı şarkılarla paylaşılan bir listeye dönüşür ve göndermeniz için bağlantısı verilir."),
                initial = now.title, placeholder = now.title, confirm = tr("Share", "Paylaş"),
                onConfirm = { name ->
                    act {
                        val made = sync.createShared(name.ifBlank { now.title }, songs)
                        sync.deleteAccountPlaylist(mineKey)
                        com.enes.liquidtube.ui.navigation.PendingNav.link.value = "together" to made
                        share(context, "https://yilansoft.com/liquidtube/webplayer/together/$made", name.ifBlank { now.title })
                    }
                },
            ))
        }
    }
    // Suggestions come from YouTube Music and follow what is in the playlist.
    val songKey = songs.joinToString(",") { it.id }
    LaunchedEffect(shown?.title, songKey) {
        if (shown != null) suggestions = runCatching { connection.suggestForPlaylist(shown.title, songs) }.getOrDefault(emptyList())
    }

    Box(Modifier.weight(1f).fillMaxWidth()) {
        TintedBackdrop(songs.firstOrNull()?.thumbnailUrl)
        when {
            gone -> Status(tr("This link doesn't work any more.", "Bu bağlantı artık çalışmıyor."))
            shown == null -> Status(problem ?: tr("Loading…", "Yükleniyor…"))
            else -> LazyColumn(Modifier.fillMaxSize()) {
                item(key = "header") {
                    val people = listOf(shown.by) + shown.members
                    Column(Modifier.fillMaxWidth().statusBarsPadding().padding(top = 54.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        PlaylistCover(
                            songs.mapNotNull { it.thumbnailUrl }.distinct().take(4),
                            Modifier.size(210.dp).shadow(30.dp, RoundedCornerShape(14.dp), ambientColor = Color.Black.copy(0.35f), spotColor = Color.Black.copy(0.5f)),
                        )
                        Spacer(Modifier.height(20.dp))
                        Text(shown.title, style = AppTheme.type.title1.copy(fontSize = 26.sp, lineHeight = 31.sp), color = c.label, textAlign = TextAlign.Center, maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 28.dp))
                        Text(
                            if (people.size > 1) tr("With %s", "%s ile").format(people.take(3).joinToString(", ")) else tr("By %s", "%s'in").format(shown.by),
                            style = AppTheme.type.title3.copy(fontWeight = FontWeight.Medium), color = c.accent, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 28.dp, vertical = 3.dp),
                        )
                        Text(
                            tr("%d SONGS", "%d ŞARKI").format(songs.size),
                            style = AppTheme.type.caption.copy(fontWeight = FontWeight.SemiBold, letterSpacing = 0.4.sp), color = c.secondaryLabel,
                        )
                        Spacer(Modifier.height(14.dp))
                        PlayActionRow(
                            onPlay = if (songs.isNotEmpty()) ({ connection.play(songs); close() }) else null,
                            left = SideAction(Icons.Rounded.Shuffle, tr("Shuffle", "Karıştır"), enabled = songs.isNotEmpty()) { connection.shufflePlay(songs); close() },
                            right = SideAction(Icons.Rounded.PersonAdd, tr("Collaborate", "İşbirliği Yap")) { collaborate() },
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
                        Spacer(Modifier.height(12.dp))
                        androidx.compose.foundation.layout.FlowRow(
                            Modifier.padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            if (status.signedIn) PlaylistPill(if (adding) Icons.Rounded.Check else Icons.Rounded.Add, if (adding) tr("Done", "Bitti") else tr("Add Songs", "Şarkı Ekle"), accent = !adding, active = adding) { adding = !adding }
                            if (status.signedIn && !shown.member) PlaylistPill(Icons.Rounded.Add, tr("Save to Library", "Kitaplığa Kaydet")) { act { sync.sharedAction(id, "join") } }
                            if (shown.mine) {
                                PlaylistPill(Icons.Rounded.Edit, tr("Rename", "Yeniden Adlandır")) {
                                    overlay.prompt(PromptSpec(
                                        title = tr("Rename Playlist", "Çalma Listesini Yeniden Adlandır"), initial = shown.title, placeholder = shown.title, confirm = tr("Rename", "Yeniden Adlandır"),
                                        onConfirm = { name ->
                                            if (name.isNotBlank()) act {
                                                if (mineKey != null) sync.changeAccountPlaylist(mineKey) { it.copy(title = name) }
                                                else sync.sharedAction(id, "rename", buildJsonObject { put("title", name) })
                                            }
                                        },
                                    ))
                                }
                                PlaylistPill(Icons.Rounded.Delete, tr("Delete", "Sil")) {
                                    overlay.prompt(PromptSpec(
                                        title = tr("Delete Playlist?", "Liste Silinsin mi?"), message = if (mineKey != null) tr("It is deleted from your account, on every device.", "Hesabınızdan, tüm cihazlarda silinir.") else tr("It is deleted for everyone in it.", "Listedeki herkes için silinir."),
                                        confirm = tr("Delete", "Sil"), destructive = true,
                                        onConfirm = { act(then = close) { if (mineKey != null) sync.deleteAccountPlaylist(mineKey) else sync.sharedAction(id, "delete") } },
                                    ))
                                }
                            } else if (shown.member) PlaylistPill(Icons.Rounded.RemoveCircleOutline, tr("Leave", "Ayrıl")) { act(then = close) { sync.sharedAction(id, "leave") } }
                        }
                        problem?.let { Status(it) }
                        if (!status.signedIn) Status(tr("Sign in to YılanSoft to add songs.", "Şarkı eklemek için YılanSoft hesabına giriş yapın."))
                    }
                }
                if (adding) {
                    item(key = "search") {
                        val search = {
                            if (query.isNotBlank()) scope.launch {
                                runCatching { withContext(Dispatchers.IO) { InnerTube.searchSongs(query) } }.onSuccess { found = it }
                                    .onFailure { problem = tr("Couldn't load songs", "Şarkılar yüklenemedi") }
                            }
                            Unit
                        }
                        Field(query, tr("Search for a song", "Şarkı ara"), { query = it }, search, Modifier.padding(horizontal = 20.dp, vertical = 6.dp).fillMaxWidth())
                    }
                    val there = songs.map { it.id }.toSet()
                    items(found, key = { "f-" + it.id }) { song ->
                        SongRow(song, onClick = { connection.play(listOf(song), 0) }, trailing = { AddCircle(song.id in there) { if (song.id !in there) act { sync.addSongsTo(id, listOf(song)) } } })
                    }
                }
                if (songs.isEmpty() && !adding) item(key = "empty") { Status(tr("No songs yet. Add some, or pick from the suggestions below.", "Henüz şarkı yok. Ekleyin veya aşağıdaki önerilerden seçin.")) }
                val seen = HashMap<String, Int>()
                val keys = shown.songs.map { (s, _) -> "${s.id}#${seen.merge(s.id, 1, Int::plus)}" }
                itemsIndexed(shown.songs, key = { i, _ -> keys[i] }) { i, (song, addedBy) ->
                    val mayRemove = shown.mine || (status.signedIn && addedBy == status.account)
                    SongRow(
                        song, onClick = { connection.play(songs, i); close() }, showDivider = i != shown.songs.lastIndex,
                        line = listOf(song.artists, if (addedBy.isNotBlank()) tr("Added by %s", "Ekleyen: %s").format(addedBy) else "").filter { it.isNotBlank() }.joinToString(" · "),
                        menuExtra = if (mayRemove) listOf(MenuAction(tr("Remove from Playlist", "Çalma Listesinden Kaldır"), Icons.Rounded.RemoveCircleOutline, destructive = true) {
                            act {
                                if (mineKey != null) sync.changeAccountPlaylist(mineKey) { it.copy(songs = it.songs.filterNot { s -> s.id == song.id }) }
                                else sync.sharedAction(id, "remove", buildJsonObject { put("songId", song.id) })
                            }
                        }) else emptyList(),
                    )
                }
                if (status.signedIn) {
                    item(key = "suggest-header") {
                        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 18.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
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
                    if (offer == null) item(key = "suggest-loading") { Status(tr("Loading…", "Yükleniyor…")) }
                    else items(offer.take(10), key = { "s-" + it.id }) { song ->
                        SongRow(song, onClick = { connection.play(listOf(song), 0) }, trailing = {
                            AddCircle { act { sync.addSongsTo(id, listOf(song)); suggestions = suggestions?.filterNot { it.id == song.id } } }
                        })
                    }
                }
                item { Spacer(Modifier.height(60.dp)) }
            }
        }
        Box(
            Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(12.dp).size(40.dp).clip(CircleShape).background(c.fill).clickable { close() },
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Rounded.Close, tr("Close", "Kapat"), tint = c.label, modifier = Modifier.size(20.dp)) }
    }
}

@Composable
private fun Heading(text: String) =
    Text(text, style = AppTheme.type.title3, color = AppTheme.colors.label, modifier = Modifier.padding(start = 20.dp, top = 14.dp, bottom = 6.dp))

@Composable
private fun Person(who: String, actions: @Composable () -> Unit) =
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
        Avatar(who, 42.dp)
        Spacer(Modifier.width(12.dp))
        Text(who, style = AppTheme.type.headline, color = AppTheme.colors.label, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        actions()
    }

/** Friends' title row: back on the Add Friend page, the + that opens it, and close. */
@Composable
private fun FriendsBar(title: String, onBack: (() -> Unit)?, onAdd: (() -> Unit)?, close: () -> Unit) {
    val c = AppTheme.colors
    Row(Modifier.fillMaxWidth().padding(start = if (onBack != null) 8.dp else 20.dp, end = 12.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) Icon(Icons.Rounded.ChevronLeft, tr("Back", "Geri"), tint = c.label, modifier = Modifier.bounceClick(onClick = onBack).padding(6.dp).size(28.dp))
        Text(title, style = AppTheme.type.title2, color = c.label, maxLines = 1, modifier = Modifier.weight(1f))
        if (onAdd != null) {
            Box(Modifier.size(40.dp).bounceClick(onClick = onAdd).clip(CircleShape).background(c.accent.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.PersonAdd, tr("Add Friend", "Arkadaş Ekle"), tint = c.accent, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.width(8.dp))
        }
        Icon(Icons.Rounded.Close, tr("Close", "Kapat"), tint = c.secondaryLabel, modifier = Modifier.bounceClick(onClick = close).padding(8.dp).size(24.dp))
    }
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

    val ask = {
        val wanted = name.trim()
        if (wanted.isNotEmpty()) act(tr("Request sent", "İstek gönderildi")) { sync.friendAction("ask", wanted); name = "" }
    }
    var similar by remember { mutableStateOf(emptyList<String>()) }
    LaunchedEffect(name) {
        similar = emptyList()
        if (name.trim().length >= 2) { delay(300); similar = runCatching { sync.similarAccounts(name.trim()) }.getOrDefault(emptyList()) }
    }
    var adding by remember { mutableStateOf(false) }
    var requests by remember { mutableStateOf(false) }
    FriendsBar(
        title = when { adding -> tr("Add Friend", "Arkadaş Ekle"); requests -> tr("Friend Requests", "Arkadaşlık İstekleri"); else -> tr("Friends", "Arkadaşlar") },
        onBack = if (adding || requests) ({ adding = false; requests = false; name = "" }) else null,
        onAdd = if (!adding && !requests && status.signedIn) ({ adding = true; note = null }) else null,
        close = close,
    )
    if (!status.signedIn) {
        Status(tr("Sign in to YılanSoft in Settings to add friends.", "Arkadaş eklemek için Ayarlar'dan YılanSoft hesabına giriş yapın."))
        return
    }
    if (adding) {
        // Its own page: type a name, pick from names that look alike, and read how it works.
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Field(name, tr("Their username", "Kullanıcı adı"), { name = it }, ask, Modifier.weight(1f))
        Spacer(Modifier.width(10.dp))
        Action(tr("Add Friend", "Arkadaş Ekle")) { ask() }
    }
    // Names that look like what is being typed, so a slip in the spelling still finds them.
    if (similar.isNotEmpty()) {
        Text(tr("Did you mean", "Bunu mu demek istediniz"), style = AppTheme.type.footnote, color = c.secondaryLabel, modifier = Modifier.padding(horizontal = 20.dp, vertical = 2.dp))
        similar.forEach { who ->
            Person(who) { Action(tr("Add", "Ekle"), strong = false) { act(tr("Request sent", "İstek gönderildi")) { sync.friendAction("ask", who); name = "" } } }
        }
    }
        Text(tr("How to add a friend", "Arkadaş nasıl eklenir"), style = AppTheme.type.subhead.copy(fontWeight = FontWeight.SemiBold), color = c.accent, modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp))
    run {
        Column(Modifier.padding(horizontal = 20.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(c.fill).padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(tr("1. Ask your friend for their YılanSoft username. It is the name on their account page, not their YouTube name.", "1. Arkadaşınızdan YılanSoft kullanıcı adını isteyin. Hesap sayfasındaki addır, YouTube adı değil."), style = AppTheme.type.footnote, color = c.label)
            Text(tr("2. Type it above and tap Add Friend. If the spelling is a little off, the names that look like it show up to pick from.", "2. Yukarıya yazıp Arkadaş Ekle'ye dokunun. Yazım biraz yanlışsa benzer adlar seçmeniz için çıkar."), style = AppTheme.type.footnote, color = c.label)
            Text(tr("3. They accept in their own Friends page. You become friends once they do.", "3. Onlar kendi Arkadaşlar sayfasında kabul eder. Kabul ettiklerinde arkadaş olursunuz."), style = AppTheme.type.footnote, color = c.label)
            Text(tr("Only people you accept as friends see what you play, and you can turn that off with “Show friends what I play”. Playlists are shared from the playlist's Collaborate button.", "Ne dinlediğinizi yalnızca arkadaş olarak kabul ettiğiniz kişiler görür; “Dinlediklerimi arkadaşlarıma göster” ile kapatabilirsiniz. Listeler, listenin İşbirliği Yap düğmesinden paylaşılır."), style = AppTheme.type.footnote, color = c.secondaryLabel)
        }
    }
        note?.let { Status(it) }
        return
    }
    if (requests) {
        // Every request: accept or decline each one, and cancel the ones you sent.
        val now = data
        LazyColumn(Modifier.fillMaxSize()) {
            if (now == null || (now.incoming.isEmpty() && now.outgoing.isEmpty())) item { Status(tr("No requests right now.", "Şu an istek yok.")) }
            if (now != null && now.incoming.isNotEmpty()) {
                item { Heading(tr("Received", "Gelen")) }
                items(now.incoming, key = { "r-in-$it" }) { who ->
                    Person(who) {
                        Action(tr("Approve", "Onayla")) { act { sync.friendAction("accept", who) } }
                        Spacer(Modifier.width(8.dp))
                        Action(tr("Deny", "Reddet"), strong = false) { act { sync.friendAction("remove", who) } }
                    }
                }
            }
            if (now != null && now.outgoing.isNotEmpty()) {
                item { Heading(tr("Sent", "Gönderilen")) }
                items(now.outgoing, key = { "r-out-$it" }) { who ->
                    Person(who) { Action(tr("Cancel", "İptal"), strong = false) { act { sync.friendAction("remove", who) } } }
                }
            }
            note?.let { item { Status(it) } }
        }
        return
    }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp).clip(RoundedCornerShape(16.dp)).background(c.fill).padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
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
    note?.let { Status(it) }
    val shown = data ?: return
    LazyColumn(Modifier.fillMaxSize()) {
        if (shown.incoming.isNotEmpty() || shown.outgoing.isNotEmpty()) {
            item(key = "requests-row") {
                Row(
                    Modifier.fillMaxWidth().padding(top = 8.dp).clickable { requests = true }.padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(38.dp).clip(CircleShape).background(c.accent.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.PersonAdd, null, tint = c.accent, modifier = Modifier.size(20.dp))
                    }
                    Spacer(Modifier.width(12.dp))
                    Text(tr("Friend Requests", "Arkadaşlık İstekleri"), style = AppTheme.type.headline, color = c.label, modifier = Modifier.weight(1f))
                    if (shown.incoming.isNotEmpty()) {
                        Text(shown.incoming.size.toString(), style = AppTheme.type.subhead.copy(fontWeight = FontWeight.Bold), color = Color.White,
                            modifier = Modifier.clip(CircleShape).background(c.accent).padding(horizontal = 9.dp, vertical = 2.dp))
                        Spacer(Modifier.width(6.dp))
                    }
                    Icon(Icons.Rounded.ChevronRight, null, tint = c.tertiaryLabel, modifier = Modifier.size(22.dp))
                }
            }
            items(shown.incoming.take(2), key = { "in-$it" }) { who ->
                Person(who) {
                    Action(tr("Approve", "Onayla")) { act { sync.friendAction("accept", who) } }
                    Spacer(Modifier.width(8.dp))
                    Action(tr("Deny", "Reddet"), strong = false) { act { sync.friendAction("remove", who) } }
                }
            }
            if (shown.incoming.size > 2 || shown.outgoing.isNotEmpty()) item(key = "requests-all") {
                Text(
                    if (shown.incoming.size > 2) tr("See All (%d)", "Tümünü Gör (%d)").format(shown.incoming.size) else tr("See Sent Requests", "Gönderilenleri Gör"),
                    style = AppTheme.type.subhead.copy(fontWeight = FontWeight.SemiBold), color = c.accent,
                    modifier = Modifier.clickable { requests = true }.padding(horizontal = 20.dp, vertical = 12.dp),
                )
            }
        }
        if (shown.friends.isEmpty()) item { Status(tr("No friends yet. Tap the + at the top to add someone by their YılanSoft username.", "Henüz arkadaş yok. Üstteki + ile YılanSoft kullanıcı adıyla birini ekleyin.")) }
        items(shown.friends, key = { it.name }) { friend ->
            val song = friend.now ?: friend.last
            Column(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 6.dp)) {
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
        item { Spacer(Modifier.height(60.dp)) }
    }
}

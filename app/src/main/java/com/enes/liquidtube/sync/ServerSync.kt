package com.enes.liquidtube.sync

import com.enes.liquidtube.playback.Covers
import com.enes.liquidtube.data.runSuspendCatching
import android.content.Context
import android.media.AudioManager
import android.os.Build
import android.util.Log
import com.enes.innertube.InnerTube
import com.enes.innertube.models.CollectionItem
import com.enes.innertube.models.CollectionType
import com.enes.innertube.models.SectionRef
import com.enes.innertube.models.SongItem
import com.enes.liquidtube.data.AuthStore
import com.enes.liquidtube.data.LibraryStore
import com.enes.liquidtube.data.SearchHistory
import com.enes.liquidtube.data.SettingsStore
import com.enes.liquidtube.playback.PlayerConnection
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.intOrNull
import com.enes.liquidtube.ui.theme.tr
import kotlinx.coroutines.flow.merge as mergeFlows
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.io.File
import java.net.URLEncoder
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
data class RemoteState(
    val song: SongItem, val playing: Boolean = false, val positionMs: Long = 0,
    val durationMs: Long = 0, val volume: Int = 100, val at: Long = 0,
)

@Serializable
data class AccountSession(val id: String, val name: String = "", val kind: String = "web", val seen: Long = 0, val current: Boolean = false)

@Serializable
data class RemoteDevice(
    val id: String, val name: String, val type: String, val state: RemoteState? = null,
    /** When this report arrived here (this phone's clock), to move the position on from. */
    @kotlinx.serialization.Transient val received: Long = 0,
)

data class ContinueFrom(val name: String, val songs: List<SongItem>, val index: Int, val positionMs: Long, val at: Long = 0, val podcast: Boolean = false, val device: String = "")

data class SyncStatus(
    val signedIn: Boolean = false,
    val account: String = "",
    val lastSync: Long = 0,
    val failed: Boolean = false,
    val shareYouTube: Boolean = false,
    /** Just signed in and not yet asked about showing YouTube Music on the web. */
    val askShare: Boolean = false,
    /** Optional, and not verified yet: the server can't send mail for now. */
    val email: String? = null,
    val emailVerified: Boolean = true,
)

/**
 * Optional sync with the LiquidTube server: the library, settings and searches, the live
 * device channel with remote control, and (if switched on) a copy of your YouTube Music
 * pages for the web player. Signed out, none of this runs.
 */
@Singleton
class ServerSync @Inject constructor(
    @ApplicationContext private val context: Context,
    private val library: LibraryStore,
    private val settings: SettingsStore,
    private val searches: SearchHistory,
    private val auth: AuthStore,
    private val player: dagger.Lazy<PlayerConnection>,
    private val podcasts: com.enes.liquidtube.data.PodcastStore,
) {
    private val prefs = context.getSharedPreferences("server_sync", Context.MODE_PRIVATE)
    private val file = File(context.filesDir, "server_sync.json")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val reconciler = SyncReconciler(library, settings, searches, podcasts)
    private val mutex = Mutex()
    private var job: Job? = null

    private val token: String? get() = prefs.getString("token", null)

    private var state: SyncState = load()

    // The account's playlists are known from the saved copy before anything is online.
    init { SyncedPlaylists.update(state) }

    private val _status = MutableStateFlow(
        SyncStatus(
            signedIn = token != null,
            account = prefs.getString("account", "").orEmpty(),
            shareYouTube = prefs.getBoolean("shareYouTube", false),
            askShare = token != null && !prefs.contains("shareYouTube"),
            email = prefs.getString("email", null),
            emailVerified = prefs.getBoolean("emailVerified", true),
        ),
    )
    val status: StateFlow<SyncStatus> = _status.asStateFlow()

    private val _devices = MutableStateFlow<List<RemoteDevice>>(emptyList())
    /** Your other devices that are online right now. */
    val devices: StateFlow<List<RemoteDevice>> = _devices.asStateFlow()

    private val _remote = MutableStateFlow<RemoteDevice?>(null)
    /** The device the mini player is controlling: picked up when it plays and this phone doesn't. */
    val remote: StateFlow<RemoteDevice?> = _remote.asStateFlow()
    private val released = HashSet<String>()

    fun positionOf(device: RemoteDevice): Long {
        val s = device.state ?: return 0
        val moved = if (s.playing) System.currentTimeMillis() - device.received else 0L
        return (s.positionMs + moved).coerceIn(0, if (s.durationMs > 0) s.durationMs else Long.MAX_VALUE)
    }

    private fun follow(localPlaying: Boolean) {
        val list = _devices.value
        released.retainAll(list.filter { it.state?.playing == true }.map { it.id }.toSet())
        _remote.value = if (localPlaying) null else {
            // Stay with the device already being controlled, even while it is paused.
            list.firstOrNull { it.id == _remote.value?.id && it.state != null }
                ?: list.firstOrNull { it.state?.playing == true && it.id !in released }
        }
    }

    /** "×" on the remote mini player: back to this phone's own music. */
    fun release() {
        _remote.value?.let { released += it.id }
        _remote.value = null
    }

    private val deviceName: String
        get() = android.provider.Settings.Global.getString(context.contentResolver, "device_name")?.takeIf { it.isNotBlank() }
            ?: "${android.os.Build.MANUFACTURER.replaceFirstChar { it.uppercase() }} ${android.os.Build.MODEL}"

    private fun load(): SyncState =
        runCatching { syncJson.decodeFromString(SyncState.serializer(), file.readText()) }.getOrNull()
            ?: SyncState(device = "and-" + java.util.UUID.randomUUID().toString().take(8))

    private suspend fun save() {
        // A copy taken here, encoded and written off the main thread: a large library takes a moment.
        val copy = state.copy(
            records = HashMap(state.records), dirty = HashSet(state.dirty), seenSettings = HashMap(state.seenSettings),
        )
        withContext(Dispatchers.IO) {
            val temp = File(file.path + ".tmp")
            temp.writeText(syncJson.encodeToString(SyncState.serializer(), copy))
            temp.renameTo(file)
        }
    }

    // ------------------------------------------------------------ account

    private fun credentials(username: String, password: String) = buildJsonObject {
        put("username", username); put("password", password); put("client", "phone"); put("device_name", "$deviceName · LiquidTube")
    }.toString()

    suspend fun signIn(username: String, password: String) =
        accept(ServerApi.call("/auth/login", body = credentials(username, password)))

    suspend fun register(username: String, password: String) =
        accept(ServerApi.call("/auth/register", body = credentials(username, password)))

    /** Reads a LiquidTube QR code. Null for anything else. */
    fun parseQr(text: String): Pair<Boolean, String>? {
        val link = ServerApi.BASE.removeSuffix("/api/v1") + "/link#"
        if (!text.startsWith(link)) return null
        val part = text.removePrefix(link)
        return when {
            part.startsWith("r=") -> true to part.drop(2)   // a browser asking to be signed in
            part.startsWith("o=") -> false to part.drop(2)  // a browser inviting this phone
            else -> null
        }
    }

    suspend fun browserName(code: String): String =
        ServerApi.call("/pair/info", token, buildJsonObject { put("code", code) }.toString())["name"]!!.jsonPrimitive.content

    suspend fun approveBrowser(code: String) {
        ServerApi.call("/pair/approve", token, buildJsonObject { put("code", code) }.toString())
    }

    /** Trades an invitation for a session; nothing is synced until [accept] is called. */
    suspend fun claim(code: String): JsonObject =
        ServerApi.call("/pair/claim", body = buildJsonObject { put("code", code); put("client", "phone"); put("device_name", "$deviceName · LiquidTube") }.toString())

    private fun rememberEmail(reply: JsonObject) {
        val account = reply["account"] as? JsonObject ?: return
        val email = account["email"]?.prim?.contentOrNull
        val verified = account["emailVerified"]?.prim?.contentOrNull != "false"
        prefs.edit().apply { if (email == null) remove("email") else putString("email", email) }
            .putBoolean("emailVerified", verified).apply()
        _status.value = _status.value.copy(email = email, emailVerified = verified)
    }

    /** The email is changed and confirmed on the website, so ask again on the way back. */
    suspend fun refreshAccount() {
        if (token != null) runCatching { rememberEmail(ServerApi.call("/me", token)) }
    }

    fun accountName(reply: JsonObject): String = reply["account"]!!.jsonObject["username"]!!.jsonPrimitive.content

    fun discard(claimed: JsonObject) {
        val unused = claimed["token"]?.prim?.contentOrNull ?: return
        scope.launch { runCatching { ServerApi.call("/auth/logout", unused, "{}") } }
    }

    fun accept(reply: JsonObject) {
        val username = reply["account"]!!.jsonObject["username"]!!.jsonPrimitive.content
        // A different account must start from nothing, not inherit the last one's server copy.
        if (prefs.getString("owner", username) != username) reset()
        else {
            state = state.copy(cursor = 0)
            state.dirty.addAll(state.records.keys)
        }
        prefs.edit()
            .putString("token", reply["token"]!!.jsonPrimitive.content)
            .putString("account", username)
            .putString("owner", username)
            .putLong("snapshotAt", 0)
            .apply()
        _status.value = _status.value.copy(
            signedIn = true, account = username, failed = false,
            askShare = !prefs.contains("shareYouTube"),
        )
        rememberEmail(reply)
        start()
        scope.launch { sync(); snapshot(force = true) }
    }

    fun signOut() {
        val old = token
        job?.cancel()
        job = null
        prefs.edit().remove("token").remove("account").remove("email").apply()
        _status.value = SyncStatus(shareYouTube = _status.value.shareYouTube)
        _devices.value = emptyList()
        _remote.value = null
        if (old != null) scope.launch { runCatching { ServerApi.call("/auth/logout", old, body = "{}") } }
    }

    /** Forget what the server had, e.g. after restoring a backup: the next sync combines both. */
    fun reset() {
        state = SyncState(device = state.device)
        file.delete()
    }

    fun setShareYouTube(on: Boolean) {
        prefs.edit().putBoolean("shareYouTube", on).putLong("snapshotAt", 0).apply()
        _status.value = _status.value.copy(shareYouTube = on, askShare = false)
        scope.launch {
            if (on) snapshot(force = true) else {
                val now = System.currentTimeMillis()
                (state.live("snapshot") + state.live("action")).forEach {
                    state.put(it.kind, it.key, JsonNull, now, deleted = true)
                }
                sync()
            }
        }
    }

    suspend fun uploadBackup(data: File) = ServerApi.upload("/backup", requireNotNull(token) { "signed out" }, data)
    suspend fun downloadBackup(into: File) = ServerApi.download("/backup", requireNotNull(token) { "signed out" }, into)

    // ------------------------------------------------------------ running

    private var watching = false
    private fun watch() {
        if (watching) return
        watching = true
        val app = context.applicationContext as android.app.Application
        app.registerActivityLifecycleCallbacks(object : android.app.Application.ActivityLifecycleCallbacks {
            override fun onActivityStarted(activity: android.app.Activity) = reconnect()
            override fun onActivityCreated(activity: android.app.Activity, state: android.os.Bundle?) {}
            override fun onActivityResumed(activity: android.app.Activity) {}
            override fun onActivityPaused(activity: android.app.Activity) {}
            override fun onActivityStopped(activity: android.app.Activity) {}
            override fun onActivitySaveInstanceState(activity: android.app.Activity, state: android.os.Bundle) {}
            override fun onActivityDestroyed(activity: android.app.Activity) {}
        })
        runCatching {
            app.getSystemService(android.net.ConnectivityManager::class.java).registerDefaultNetworkCallback(
                object : android.net.ConnectivityManager.NetworkCallback() {
                    override fun onAvailable(network: android.net.Network) = reconnect()
                },
            )
        }
    }

    @OptIn(FlowPreview::class)
    fun start() {
        if (token == null || job?.isActive == true) return
        SyncedPlaylists.update(state)
        watch()
        job = scope.launch {
            launch { live() }
            launch { runCatching { ServerApi.call("/sessions/name", token, buildJsonObject { put("name", "$deviceName · LiquidTube") }.toString()) } }
            launch {
                val p = player.get()
                mergeFlows(p.current, p.isPlaying, p.durationMs).debounce(250).collect {
                    runCatching { report() }
                    follow(p.isPlaying.value)
                }
            }
            // Playlists edited in the app go up right away.
            launch {
                player.get().playlistChanged.debounce(3_000).collect { snapshot(force = true) }
            }
            // So does a like (favoriting a song likes it on YouTube Music).
            launch {
                library.favorites.drop(1).debounce(5_000).collect { refreshList("LM") }
            }
            // A release cover found for a song already sent (it reached us as its video): send the album picture now,
            // not a video frame, to the live state, Continue, Recently Played and friends.
            launch {
                Covers.arrived.collect { id -> if (player.get().current.value?.id == id) runCatching { report(); remember() } }
            }
            launch {
                Covers.arrived.filter { id -> library.recents.value.any { it.id == id } || library.favorites.value.any { it.id == id } }
                    .debounce(2_000).collect { sync() }
            }
            // Signing in to YouTube Music fills the web at once.
            launch {
                auth.isLoggedIn.drop(1).collect { if (it) snapshot(force = true) }
            }
            launch {
                runCatching { rememberEmail(ServerApi.call("/me", token)) }
                sync()
                snapshot()
            }
            // Changes go up a moment after they happen.
            launch {
                mergeFlows(
                    library.favorites, library.recents, podcasts.followed, searches.entries, settings.accent, settings.background, settings.themeMode, settings.appLanguage,
                    settings.translateLyrics, settings.translateTo, settings.autoplay,
                ).debounce(2_000).collect { sync() }
            }
            launch {
                var tick = 0
                while (isActive) {
                    delay(5_000)
                    runCatching { report(); remember() }
                    if (++tick % 12 == 0) {
                        sync()
                        snapshot()
                    }
                }
            }
        }
    }

    suspend fun sync() = mutex.withLock {
        val key = token ?: return@withLock
        try {
            if (state.imported) {
                state = reconciler.collect(state)
            } else {
                // First sync: take what the server has before counting the phone's own history,
                // so a reinstall or restored backup doesn't count the same plays twice.
                do {
                    val reply = ServerApi.call("/sync", key, buildJsonObject { put("cursor", state.cursor); put("changes", buildJsonArray {}) }.toString(), state.device)
                    reply["changes"]!!.jsonArray.map { syncJson.decodeFromJsonElement<SyncRecord>(it) }
                        .forEach { record -> merge(state.records[record.id], record)?.let { state.records[record.id] = it } }
                    state = state.copy(cursor = reply["cursor"]!!.jsonPrimitive.content.toLong())
                } while (reply["hasMore"]?.prim?.booleanOrNull == true)
                state = reconciler.collect(state)
                reconciler.apply(state)
            }
            while (true) {
                val ids = batch()
                val sent = ids.mapNotNull { state.records[it] }
                val body = buildJsonObject {
                    put("cursor", state.cursor)
                    put("changes", syncJson.encodeToJsonElement(sent))
                }.toString()
                val reply = ServerApi.call("/sync", key, body, state.device)
                val incoming = reply["changes"]!!.jsonArray.map { syncJson.decodeFromJsonElement<SyncRecord>(it) }
                // Collect again before merging, so anything done while we waited isn't overwritten.
                ids.forEachIndexed { i, id -> if (state.records[id] === sent.getOrNull(i)) state.dirty -= id }
                state = reconciler.collect(state)
                incoming.forEach { record -> merge(state.records[record.id], record)?.let { state.records[record.id] = it } }
                state = state.copy(cursor = reply["cursor"]!!.jsonPrimitive.content.toLong())
                reconciler.apply(state)
                val more = reply["hasMore"]?.prim?.booleanOrNull == true
                if (!more && state.dirty.isEmpty()) break
            }
            save()
            _status.value = _status.value.copy(lastSync = System.currentTimeMillis(), failed = false)
            if (state.live("action").isNotEmpty()) scope.launch { runActions() }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            com.enes.liquidtube.data.Usage.add("sync_error")
            Log.w("LiquidTube", "Sync failed: ${e.message}")
            if ((e as? ServerApi.HttpError)?.code == 401) signOut()
            else _status.value = _status.value.copy(failed = true)
        }
    }

    /** Up to 500 records or about 3 MB, whichever comes first. */
    private fun batch(): List<String> {
        val out = ArrayList<String>()
        var size = 0
        for (id in state.dirty) {
            val record = state.records[id] ?: continue
            size += if (record.kind == "snapshot") record.value.toString().length else 600
            if (out.isNotEmpty() && (size > 3_000_000 || out.size >= 500)) break
            out += id
        }
        return out
    }

    // ------------------------------------------------------------ live channel

    private var line: java.net.HttpURLConnection? = null
    private val wake = kotlinx.coroutines.channels.Channel<Unit>(kotlinx.coroutines.channels.Channel.CONFLATED)
    private val _connected = MutableStateFlow(false)
    /** Whether the live channel is up; the device list is only meaningful then. */
    val connected: StateFlow<Boolean> = _connected.asStateFlow()

    /** The app came to the front or the network changed: the old line may be silently dead. */
    fun reconnect() {
        val old = line
        wake.trySend(Unit)
        if (old != null) scope.launch(Dispatchers.IO) { runCatching { old.disconnect() } }
    }

    private suspend fun live() {
        var wait = 1_000L
        var failures = 0
        while (true) {
            val key = token ?: return
            val query = "?device=${state.device}&type=phone&name=${URLEncoder.encode(deviceName, "UTF-8")}"
            try {
                ServerApi.listen("/live$query", key, onOpen = { wait = 1_000L; failures = 0; _connected.value = true; lastReport = ""; scope.launch { sync() } }, onConnection = { line = it }) { event ->
                    withContext(Dispatchers.Main) { runSuspendCatching { handle(event) }.onFailure { Log.w("LiquidTube", "Live event", it) } }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.i("LiquidTube", "Live channel: ${e.message}")
            }
            _connected.value = false
            // A short hiccup keeps the list; only a lasting one empties it.
            if (++failures > 2) {
                _devices.value = emptyList()
                _remote.value = null
            }
            if (kotlinx.coroutines.withTimeoutOrNull(wait) { wake.receive() } != null) wait = 1_000L
            else wait = (wait * 2).coerceAtMost(15_000L)
        }
    }

    private fun handle(event: JsonObject) {
        when (event["type"]?.prim?.content) {
            "devices" -> {
                val now = System.currentTimeMillis()
                val before = _devices.value.associateBy { it.id }
                _devices.value = event["devices"]!!.jsonArray
                    .mapNotNull { runCatching { syncJson.decodeFromJsonElement<RemoteDevice>(it) }.onFailure { e -> Log.w("LiquidTube", "Unreadable device report", e) }.getOrNull() }
                    .filter { it.id != state.device }
                    // An unchanged report keeps its arrival time, so the position keeps moving.
                    .map { d -> d.copy(received = before[d.id]?.takeIf { it.state == d.state }?.received ?: now) }
                follow(player.get().isPlaying.value)
            }
            "sync" -> scope.launch { sync() }
            "together" -> _together.value++
            "command" -> run(event["command"]!!.jsonObject)
        }
    }

    private fun run(command: JsonObject) {
        val p = player.get()
        // Tell the controller what happened right away (a seek changes nothing else).
        scope.launch {
            delay(600)
            lastReport = ""
            runCatching { report() }
        }
        val position = command["positionMs"]?.prim?.longOrNull ?: 0L
        when (command["action"]?.prim?.content) {
            "play" -> if (!p.isPlaying.value) p.togglePlayPause()
            "pause" -> if (p.isPlaying.value) p.togglePlayPause()
            "next" -> p.skipNext()
            "previous" -> p.skipPrevious()
            "seek" -> p.seekTo(position)
            "volume" -> command["volume"]?.prim?.content?.toFloatOrNull()?.let { percent ->
                val audio = context.getSystemService(AudioManager::class.java)
                val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                audio.setStreamVolume(AudioManager.STREAM_MUSIC, Math.round(max * percent / 100f), 0)
            }
            "enqueue" -> (command["songs"] as? JsonArray).orEmpty().mapNotNull { it.song() }.forEach { song ->
                if (player.get().current.value == null) player.get().play(listOf(song), 0) else player.get().addForParty(song)
            }
            "load" -> {
                val songs = (command["songs"] as? JsonArray).orEmpty().mapNotNull { it.song() }
                val index = command["index"]?.prim?.content?.toIntOrNull() ?: 0
                if (songs.isNotEmpty()) takeOver(songs, index.coerceIn(songs.indices), position)
            }
        }
    }

    private fun takeOver(songs: List<SongItem>, index: Int, positionMs: Long) {
        val p = player.get()
        p.play(songs, index)
        if (positionMs > 3_000) scope.launch {
            // Seek once the song is actually loading, and again if the first try was too early.
            repeat(2) {
                delay(if (it == 0) 700L else 2_000L)
                if (p.current.value?.id == songs[index].id && p.positionMs.value < positionMs - 4_000) p.seekTo(positionMs + it * 2_000L)
            }
        }
    }

    fun continueFrom(device: RemoteDevice) {
        val s = device.state ?: return
        val position = positionOf(device)
        command(device.id, "pause")
        release()
        // The shared session has the whole queue when it is about this same song.
        val session = elsewhere(null)
        if (session != null && session.songs[session.index].id == s.song.id) takeOver(session.songs, session.index, position)
        else takeOver(listOf(s.song), 0, position)
    }

    fun playOn(device: RemoteDevice) {
        val (songs, index, positionMs) = handover() ?: return
        command(device.id, "load") {
            put("songs", buildJsonArray { songs.forEach { add(it.json()) } })
            put("index", index)
            put("positionMs", positionMs)
        }
        if (player.get().isPlaying.value) player.get().togglePlayPause()
    }

    // ------------------------------------------------------------ devices, links, parties

    private val _together = MutableStateFlow(0)
    /** Counts up when a shared playlist or the friend list changed. */
    val together: StateFlow<Int> = _together.asStateFlow()

    // ------------------------------------------------------------ the account's own playlists

    private suspend fun writePlaylist(id: String, value: JsonElement?, at: Long = System.currentTimeMillis()) {
        state.put("playlist", id, value ?: JsonNull, at, deleted = value == null)
        SyncedPlaylists.update(state)
        _together.value++
        sync()
    }

    /** Makes a playlist on the account (no YouTube Music involved); returns its id. */
    suspend fun createAccountPlaylist(title: String, songs: List<SongItem>): String {
        val id = java.util.UUID.randomUUID().toString()
        writePlaylist(id, accountValue(title, songs, System.currentTimeMillis()))
        return id
    }

    private fun accountValue(title: String, songs: List<SongItem>, createdAt: Long, cover: String? = null) = buildJsonObject {
        put("title", title)
        if (cover != null) put("cover", cover)
        put("songs", JsonArray(Outbound.songs(songs).take(500).map { it.json() }))
        put("createdAt", createdAt)
    }

    suspend fun changeAccountPlaylist(id: String, change: (AccountPlaylist) -> AccountPlaylist) {
        val found = SyncedPlaylists.accounts.firstOrNull { it.id == id } ?: return
        val next = change(found)
        writePlaylist(id, accountValue(next.title, next.songs, found.createdAt, next.cover))
    }

    suspend fun deleteAccountPlaylist(id: String) = writePlaylist(id, null)

    /** A call to the account server; every change we make ourselves also counts. */
    internal suspend fun api(path: String, body: JsonObject? = null): JsonObject =
        ServerApi.call(path, token, body?.toString()).also { if (body != null) _together.value++ }

    // ------------------------------------------------------------ listening along

    private val _along = MutableStateFlow<String?>(null)
    /** The party whose music this phone is following. */
    val along: StateFlow<String?> = _along.asStateFlow()
    private var alongJob: kotlinx.coroutines.Job? = null

    fun stopAlong() {
        alongJob?.cancel()
        _along.value = null
    }

    /** Plays what the host plays, at the same place, until stopped or another song is picked here. */
    fun listenAlong(code: String) {
        stopAlong()
        _along.value = code
        com.enes.liquidtube.data.Usage.feature("listen_along")
        alongJob = scope.launch(Dispatchers.Main) {
            var followed: String? = null
            // A song that was just asked for takes a moment to load.
            var settling = 0
            while (true) {
                val reply = runCatching { ServerApi.call("/party/$code", token) }
                if ((reply.exceptionOrNull() as? ServerApi.HttpError)?.code == 404) break
                val now = reply.getOrNull()?.get("now") as? JsonObject
                val song = (now?.get("song") as? JsonObject)?.song()
                if (now != null && song != null) {
                    val p = player.get()
                    val position = now["positionMs"]?.prim?.longOrNull ?: 0L
                    val playing = now["playing"]?.prim?.content == "true"
                    if (followed != song.id) {
                        followed = song.id
                        settling = 3
                        takeOver(listOf(song), 0, position)
                    } else if (p.current.value?.id == song.id) {
                        settling = 0
                        // Small differences are left alone: correcting them would stutter.
                        if (kotlin.math.abs(p.positionMs.value - position) > 2_500) p.seekTo(position)
                        if (playing != p.isPlaying.value) p.togglePlayPause()
                    } else if (settling-- <= 0) {
                        break // another song was chosen on this phone
                    }
                }
                delay(3_000)
            }
            _along.value = null
        }
    }

    suspend fun sessions(): List<AccountSession> = runCatching {
        ServerApi.call("/sessions", token)["sessions"]!!.jsonArray.map { syncJson.decodeFromJsonElement<AccountSession>(it) }
            .sortedWith(compareByDescending<AccountSession> { it.current }.thenByDescending { it.seen })
    }.getOrDefault(emptyList())

    suspend fun removeSession(id: String) { runCatching { ServerApi.call("/sessions/$id/remove", token, "{}") } }

    private val web = "https://yilansoft.com/liquidtube/webplayer"

    /** A link friends open to add songs to what this phone plays. */
    // ------------------------------------------------------------ opened links

    suspend fun partyHost(code: String): String =
        ServerApi.call("/party/$code", token)["name"]?.prim?.contentOrNull.orEmpty()

    /** Signed in, the host sees your username; signed out, "Guest". */
    suspend fun partyAdd(code: String, song: SongItem) {
        if (com.enes.liquidtube.data.LocalMusic.isLocal(song.id)) return
        com.enes.liquidtube.data.Usage.feature("party_add")
        ServerApi.call("/party/$code", token, buildJsonObject { put("song", song.json()) }.toString())
    }

    /** A shared playlist: its title, who shared it and the songs. */
    suspend fun shared(id: String): Triple<String, String, List<SongItem>> {
        val reply = ServerApi.call("/share/$id")
        return Triple(
            reply["title"]?.prim?.contentOrNull.orEmpty(),
            reply["by"]?.prim?.contentOrNull.orEmpty(),
            (reply["songs"] as? JsonArray).orEmpty().mapNotNull { it.song() },
        )
    }

    // ------------------------------------------------------------ the party you are in as a guest

    private fun savePartyChoice(p: ActiveParty?) {
        prefs.edit().apply { if (p == null) { remove("party_code"); remove("party_name") } else { putString("party_code", p.code); putString("party_name", p.name) } }.apply()
    }
    /** You are in this party now: menus offer "Add to queue in …". */
    fun joinedParty(code: String, name: String) = PartyState.join(ActiveParty(code, name))
    /** You left, or it ended. */
    fun leftParty() = PartyState.leave()
    suspend fun leaveParty(code: String) { runCatching { api("/party/$code/leave", buildJsonObject { }) }; leftParty() }

    init {
        PartyState.init(
            context,
            prefs.getString("party_code", null)?.let { ActiveParty(it, prefs.getString("party_name", "").orEmpty()) },
            ::savePartyChoice,
        ) { code, song -> runCatching { partyAdd(code, song); 200 }.getOrElse { (it as? ServerApi.HttpError)?.code ?: 0 } }
    }

    // ------------------------------------------------------------ hosting a party

    /** The code of the party this phone hosts, or null. While it is set, the queue is shown to the guests. */
    var hostingParty: String? = null
        private set
    /** Whether the party this phone hosts is a group session (everyone's phone plays the host's music). */
    var hostingGroup = false
        private set
    private var partyQueueJob: Job? = null

    /** Starts a party with [songs] as its playlist and asks [invite] (friends) to join. Returns its code. */
    suspend fun beginParty(songs: List<SongItem>, invite: List<String>, group: Boolean = false): String? = runCatching {
        com.enes.liquidtube.data.Usage.feature("party_start")
        val body = buildJsonObject {
            put("device", state.device); put("name", deviceName); put("approve", true)
            put("songs", syncJson.encodeToJsonElement(kotlinx.serialization.builtins.ListSerializer(SongItem.serializer()), songs.filterNot { com.enes.liquidtube.data.LocalMusic.isLocal(it.id) }.take(200).map(Covers::forUpload)))
            put("invite", JsonArray(invite.map { JsonPrimitive(it) }))
            if (group) put("mode", "group")
        }
        val code = api("/party", body)["code"]!!.jsonPrimitive.content
        watchParty(code, group)
        FriendsCache.saveParty(context, buildJsonObject { put("code", code); if (group) put("mode", "group") })
        code
    }.getOrNull()

    /** Called when a party of this phone is known to be running (started now, or found again on the server). */
    fun watchParty(code: String, group: Boolean = false) {
        val same = hostingParty == code && hostingGroup == group
        hostingParty = code; hostingGroup = group
        // Found again (the Friends page asks every little while): a running group report carries on rather than restart.
        if (group) { if (!same || groupReportJob?.isActive != true) reportGroup() } else groupReportJob?.cancel()
        player.get().partyHosting = true
        partyQueueJob?.cancel()
        // The guests see the queue: say so whenever it changes.
        partyQueueJob = scope.launch { player.get().upNext.collect { lastReport = ""; report() } }
    }

    suspend fun endParty() {
        runCatching { api("/party/close", buildJsonObject { }) }
        partyQueueJob?.cancel(); groupReportJob?.cancel(); hostingParty = null; hostingGroup = false; player.get().partyHosting = false
        FriendsCache.saveParty(context, null)
    }

    fun partyLink(code: String) = "$web/party/$code"

    // ------------------------------------------------------------ group session: the host's side

    private var groupReportJob: Job? = null

    /**
     * The host's player, told to the server: the song and the queue after it, whether it plays, and where. Said again
     * whenever any of that changes, when the position jumps (a seek), and every few seconds so the host counts as here.
     */
    private fun reportGroup() {
        groupReportJob?.cancel()
        groupReportJob = scope.launch {
            var lastSignature = ""; var lastPos = -1L; var lastAt = 0L; var lastSent = 0L
            while (isActive) {
                val p = player.get()
                // A file on the phone or a station can't be heard by the others: say nothing (they wait, as when the
                // host is away) rather than tell them the next song is playing.
                if (p.current.value?.let { com.enes.liquidtube.data.LocalMusic.isLocal(it.id) } == true) { delay(700); continue }
                val song = p.current.value
                val songs = (listOfNotNull(song) + p.upNext.value.take(59).map { it.song }).filterNot { com.enes.liquidtube.data.LocalMusic.isLocal(it.id) }
                val playing = p.isPlaying.value
                val pos = p.positionMs.value
                val now = System.currentTimeMillis()
                val signature = songs.joinToString(",") { it.id } + "|" + playing
                // The position should have moved by the time that passed; if not, it was a seek.
                val jumped = lastPos >= 0 && playing && kotlin.math.abs((pos - lastPos) - (now - lastAt)) > 1_500
                if (songs.isNotEmpty() && (signature != lastSignature || jumped || now - lastSent > 8_000)) {
                    runCatching {
                        api("/party/state", buildJsonObject {
                            put("songs", syncJson.encodeToJsonElement(kotlinx.serialization.builtins.ListSerializer(SongItem.serializer()), songs.map(Covers::forUpload)))
                            put("index", 0); put("playing", playing); put("positionMs", pos)
                        })
                    }
                    lastSignature = signature; lastSent = now
                }
                lastPos = pos; lastAt = now
                delay(700)
            }
        }
    }

    // ------------------------------------------------------------ group session: following a host

    /** The group session this phone follows. [status]: following, away (the host's phone is quiet) or left (you started your own music). */
    data class GroupView(val code: String, val name: String, val host: String, val status: String)
    private val _group = MutableStateFlow<GroupView?>(null)
    val group: StateFlow<GroupView?> = _group.asStateFlow()
    private var followJob: Job? = null

    private fun saveGroup(g: GroupView?) {
        prefs.edit().apply { if (g == null) { remove("group_code"); remove("group_name"); remove("group_host"); remove("group_status") } else { putString("group_code", g.code); putString("group_name", g.name); putString("group_host", g.host); putString("group_status", g.status) } }.apply()
    }
    private fun setGroup(g: GroupView?) { _group.value = g; saveGroup(g) }

    /** Starts following [code]: from now this phone plays what the host plays. */
    fun joinGroup(code: String, name: String, host: String) {
        if (_group.value?.code == code && _group.value?.status != "left") return
        setGroup(GroupView(code, name, host, "following"))
        PartyState.join(ActiveParty(code, name))   // the swipe and the menu add to its queue again
        startFollowing()
    }

    /** You started music of your own: you step out, and can step back in from the strip. */
    fun leaveGroupForOwnMusic() {
        val g = _group.value ?: return
        if (g.status == "left") return
        followJob?.cancel(); player.get().groupFollowing = false
        setGroup(g.copy(status = "left"))
        PartyState.leave()   // out of it: the swipe adds to your own queue again
        PartyState.toast(tr("You left the group session", "Grup oturumundan ayrıldınız"))
    }

    /** Back to the host: this phone catches up to where the host is. */
    fun returnToGroup() {
        val g = _group.value ?: return
        setGroup(g.copy(status = "following"))
        startFollowing()
    }

    /** Leave for good. */
    suspend fun endGroupFollowing(tell: Boolean = true) {
        val g = _group.value ?: return
        followJob?.cancel(); player.get().groupFollowing = false
        setGroup(null)
        PartyState.leave()
        if (tell) { runCatching { api("/party/${g.code}/leave", buildJsonObject { }) }; PartyState.toast(tr("You left the group session", "Grup oturumundan ayrıldınız")) }
    }

    /** What a follower does with a song someone adds: it goes to the host's queue. */
    suspend fun addToGroup(song: SongItem) {
        val g = _group.value ?: return
        val code = runCatching { partyAdd(g.code, song); 200 }.getOrElse { (it as? ServerApi.HttpError)?.code ?: 0 }
        PartyState.toast(when (code) {
            200 -> tr("Added to the queue in %s", "%s sırasına eklendi").format(g.name)
            404 -> tr("The group session has ended", "Grup oturumu sona erdi")
            409 -> tr("The host's player is offline", "Ev sahibinin oynatıcısı çevrimdışı")
            403 -> tr("The host has to say yes first", "Önce ev sahibi onaylamalı")
            else -> tr("Couldn't add. Try again.", "Eklenemedi. Tekrar deneyin.")
        })
    }

    private fun startFollowing() {
        val p = player.get()
        p.groupFollowing = true
        p.onGroupLeave = { leaveGroupForOwnMusic() }
        p.onGroupAdd = { song -> scope.launch { addToGroup(song) } }
        followJob?.cancel()
        followJob = scope.launch {
            while (isActive) {
                val g = _group.value ?: break
                if (g.status == "left") break
                val before = _together.value
                val askedAt = System.currentTimeMillis()
                val reply = runCatching { api("/party/${g.code}/sync") }.getOrNull()
                if (reply != null) {
                    if (reply["ended"]?.prim?.booleanOrNull == true) {
                        followJob = null; p.groupFollowing = false; setGroup(null); PartyState.leave()
                        PartyState.toast(tr("The group session ended", "Grup oturumu sona erdi"))
                        break
                    }
                    val away = reply["away"]?.prim?.booleanOrNull == true
                    if (away != (g.status == "away")) setGroup(g.copy(status = if (away) "away" else "following"))
                    val state = reply["state"] as? JsonObject
                    if (away) p.pauseForGroup()
                    else if (state != null) {
                        val songs = (state["songs"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonObject)?.song() }
                        val playing = state["playing"]?.prim?.booleanOrNull == true
                        val at = state["at"]?.prim?.longOrNull ?: 0L
                        val pos = state["positionMs"]?.prim?.longOrNull ?: 0L
                        // The server's clock, as this phone sees it (the answer took about half the round trip to arrive).
                        val serverNow = (reply["now"]?.prim?.longOrNull ?: askedAt) + (System.currentTimeMillis() - askedAt) / 2
                        val target = if (playing) pos + (serverNow - at).coerceAtLeast(0) else pos
                        p.applyGroup(songs, (state["index"]?.prim?.intOrNull ?: 0), playing, target)
                    }
                }
                // A nudge from the server ends the wait early.
                kotlinx.coroutines.withTimeoutOrNull(2_000) { _together.first { it != before } }
            }
        }
    }

    init {
        // A group session that was on when the app closed carries on.
        prefs.getString("group_code", null)?.let { code ->
            val view = GroupView(code, prefs.getString("group_name", "").orEmpty(), prefs.getString("group_host", "").orEmpty(), prefs.getString("group_status", "following").orEmpty())
            _group.value = view
            if (view.status != "left") scope.launch { delay(1_500); startFollowing() }
        }
    }
    suspend fun partyRename(name: String) { api("/party/rename", buildJsonObject { put("name", name) }) }
    /** The party's playlist guests can read: add a song, or remove one by its id. */
    suspend fun partyPlaylist(add: SongItem? = null, remove: String? = null) {
        if (add != null && com.enes.liquidtube.data.LocalMusic.isLocal(add.id)) return
        api("/party/playlist", buildJsonObject { if (add != null) put("add", add.json()); if (remove != null) put("remove", remove) })
    }
    /** What the people in the party like, for picking songs: each with the names of who likes it. */
    suspend fun partySuggest(code: String): List<Pair<SongItem, List<String>>> =
        (api("/party/$code/suggest")["songs"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }.mapNotNull { e ->
            val song = (e["song"] as? JsonObject)?.song() ?: return@mapNotNull null
            song to (e["likedBy"] as? JsonArray).orEmpty().mapNotNull { it.prim?.contentOrNull }
        }
    suspend fun partyInfo(code: String): JsonObject = api("/party/$code")
    // A group session found again stays one: asking as a plain party stopped the host's reports to the guests' phones.
    suspend fun partyMine(): JsonObject? = (api("/party/mine")["party"] as? JsonObject)
        .also { FriendsCache.saveParty(context, it) }
        ?.also { watchParty(it["code"]!!.jsonPrimitive.content, it["mode"]?.prim?.contentOrNull == "group") }
    suspend fun partyInvite(code: String, username: String) { api("/party/$code/invite", buildJsonObject { put("username", username) }) }
    suspend fun partyAnswer(code: String, username: String, accept: Boolean) { api("/party/$code/answer", buildJsonObject { put("username", username); put("accept", accept) }) }
    /** An invited friend walks in; anybody else waits for the host. Returns what you are now: member, requested… */
    suspend fun partyAsk(code: String): String = api("/party/$code/ask", buildJsonObject { })["state"]?.prim?.contentOrNull.orEmpty()

    suspend fun startParty(): String? = runCatching {
        com.enes.liquidtube.data.Usage.feature("party_start")
        val body = buildJsonObject { put("device", state.device); put("name", deviceName) }.toString()
        web + "/party/" + ServerApi.call("/party", token, body)["code"]!!.jsonPrimitive.content
    }.getOrNull()

    /** A link anyone can open, to a copy of these songs. */
    suspend fun shareLink(title: String, songs: List<SongItem>): String? = runCatching {
        val body = buildJsonObject {
            put("title", title)
            put("songs", syncJson.encodeToJsonElement(kotlinx.serialization.builtins.ListSerializer(SongItem.serializer()), Outbound.songs(songs).take(500).map(Covers::forUpload)))
        }.toString()
        web + "/share/" + ServerApi.call("/share", token, body)["id"]!!.jsonPrimitive.content
    }.getOrNull()

    fun command(to: String, action: String, extra: kotlinx.serialization.json.JsonObjectBuilder.() -> Unit = {}) {
        if (action == "play" || action == "load") com.enes.liquidtube.data.Usage.feature("remote")
        val key = token ?: return
        // Show the effect at once; the device's own report follows.
        val target = if (action == "seek") buildJsonObject(extra)["positionMs"]?.prim?.content?.toLongOrNull() else null
        if (action == "play" || action == "pause" || target != null) {
            fun flip(d: RemoteDevice): RemoteDevice = if (d.id != to || d.state == null) d else d.copy(
                state = d.state.copy(
                    playing = if (target != null) d.state.playing else action == "play",
                    positionMs = target ?: positionOf(d),
                ),
                received = System.currentTimeMillis(),
            )
            _devices.value = _devices.value.map(::flip)
            _remote.value = _remote.value?.let(::flip)
        }
        val body = buildJsonObject {
            put("to", to)
            put("command", buildJsonObject { put("action", action); extra() })
        }.toString()
        scope.launch { runCatching { ServerApi.call("/live/command", key, body) } }
    }

    private fun handover(): Triple<List<SongItem>, Int, Long>? {
        val p = player.get()
        val current = p.current.value?.takeUnless { com.enes.liquidtube.data.LocalMusic.isLocal(it.id) } ?: return null
        val before = p.history.value.takeLast(20).map { it.song }.filterNot { com.enes.liquidtube.data.LocalMusic.isLocal(it.id) }
        val songs = before + current + p.upNext.value.take(120).map { it.song }.filterNot { com.enes.liquidtube.data.LocalMusic.isLocal(it.id) }
        return Triple(songs, before.size, p.positionMs.value)
    }

    private var lastReport = ""
    private var lastReportAt = 0L

    private fun report() {
        val key = token ?: return
        val p = player.get()
        val song = p.current.value?.takeUnless { com.enes.liquidtube.data.LocalMusic.isLocal(it.id) }
        val playing = p.isPlaying.value
        val hosting = hostingParty != null
        val queueNow = if (hosting) p.upNext.value.filter { Outbound.allowed(it.song.id) }.take(30) else emptyList()
        val signature = "${song?.id}|${song?.let(Covers::coverFor)}|$playing|${p.durationMs.value / 1000}|" + queueNow.joinToString(",") { it.song.id + (it.song.addedBy ?: "") }
        if (signature == lastReport && System.currentTimeMillis() - lastReportAt < 10_000) return
        lastReport = signature
        lastReportAt = System.currentTimeMillis()
        val audio = context.getSystemService(AudioManager::class.java)
        val volume = audio.getStreamVolume(AudioManager.STREAM_MUSIC) * 100 /
            audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val body = buildJsonObject {
            put("device", state.device)
            if (song == null) put("state", JsonNull)
            else put("state", syncJson.encodeToJsonElement(RemoteState(Covers.forUpload(song), playing, p.positionMs.value, p.durationMs.value, volume)))
            if (hosting && song != null) put("queue", JsonArray(queueNow.map { e ->
                buildJsonObject { put("id", e.song.id); put("title", e.song.title); put("artists", e.song.artists); put("thumbnailUrl", Covers.forUpload(e.song).thumbnailUrl); put("by", e.song.addedBy); put("auto", e.auto) }
            }))
        }.toString()
        scope.launch { runCatching { ServerApi.call("/live/state", key, body) } }
    }

    // ------------------------------------------------------------ continue listening

    private var lastSession = ""
    private var lastSessionAt = 0L
    private var listened = false

    /** Only what is actually being listened to here replaces the shared session. */
    private fun remember() {
        val p = player.get()
        val playing = p.isPlaying.value
        listened = listened || playing
        if (!listened) return
        val song = p.current.value ?: return
        val signature = "${song.id}|${Covers.coverFor(song)}|$playing"
        val now = System.currentTimeMillis()
        if (signature == lastSession && !(playing && now - lastSessionAt > 20_000)) return
        lastSession = signature
        lastSessionAt = now
        val (all, at, positionMs) = handover() ?: return
        // Every device keeps its own place ("music:<device>", "podcast:<device>"), so all can be
        // offered. "current" is the latest music of any device, which older app versions read.
        val songs = all.filter { it.episode == song.episode }
        val index = songs.indexOfFirst { it.id == song.id }
        if (index < 0 || all.getOrNull(at)?.id != song.id) return
        val place = buildJsonObject {
            put("songs", buildJsonArray { songs.forEach { add(it.json()) } })
            put("index", index)
            put("positionMs", positionMs)
            put("device", state.device)
            put("name", deviceName)
        }
        state.put("session", (if (song.episode) "podcast:" else "music:") + state.device, place, now)
        if (!song.episode) state.put("session", "current", place, now)
        scope.launch { sync() }
    }

    private fun place(record: SyncRecord): ContinueFrom? {
        val value = record.value as? JsonObject ?: return null
        val device = value["device"]?.prim?.contentOrNull.orEmpty()
        if (device == state.device) return null
        val songs = (value["songs"] as? JsonArray).orEmpty().mapNotNull { it.song() }
        val index = value["index"]?.prim?.content?.toIntOrNull() ?: return null
        if (index !in songs.indices) return null
        return ContinueFrom(
            value["name"]?.prim?.contentOrNull.orEmpty(), songs, index,
            value["positionMs"]?.prim?.longOrNull ?: 0L,
            record.updatedAt, record.key.startsWith("podcast"), device,
        )
    }

    /** What another device was playing last, if it isn't what's loaded here. */
    fun elsewhere(currentId: String?): ContinueFrom? =
        state.get("session", "current")?.let(::place)?.takeIf { it.songs[it.index].id != currentId }

    /** Every other device's place in music and in podcasts, from the last month. */
    fun others(): List<ContinueFrom> {
        val since = System.currentTimeMillis() - 30L * 86_400_000
        val records = state.live("session").filter { it.updatedAt > since }
        val own = records.filter { it.key.startsWith("music:") }.mapNotNullTo(HashSet()) { place(it)?.device }
        return records.mapNotNull { record ->
            // "current" counts only for a device that doesn't keep its own (an older app).
            place(record)?.takeIf { record.key != "current" || it.device !in own }
        }
    }

    fun resume(from: ContinueFrom) = takeOver(from.songs, from.index, from.positionMs)

    // ------------------------------------------------------------ YouTube Music copy

    private val youtube = Mutex()
    private val canShare get() = token != null && _status.value.shareYouTube && auth.isLoggedIn.value

    private fun items(list: List<Any>) = buildJsonArray {
        list.forEach {
            when (it) {
                is SongItem -> add(it.json())
                is CollectionItem -> add(syncJson.encodeToJsonElement(it))
            }
        }
    }

    private fun put(key: String, value: JsonObject) {
        if (state.get("snapshot", key)?.value != value) state.put("snapshot", key, value, System.currentTimeMillis())
    }

    private fun remove(key: String) = state.put("snapshot", key, JsonNull, System.currentTimeMillis(), deleted = true)

    /** Every item of a library grid, following its pages. */
    private suspend fun allItems(browseId: String): List<Any> = withContext(Dispatchers.IO) {
        var page = InnerTube.section(SectionRef(browseId))
        val out = page.items.toMutableList()
        var token = page.continuation
        var pages = 0
        while (token != null && pages++ < 100) {
            page = InnerTube.sectionMore(token)
            if (page.items.isEmpty()) break
            out.addAll(page.items)
            token = page.continuation
        }
        out
    }

    /** One playlist with all its songs, stored in chunks of 500. */
    private suspend fun uploadList(id: String, fallbackTitle: String, thumbnail: String?, auto: Boolean = false) {
        val (title, editable, songs) = withContext(Dispatchers.IO) {
            val page = InnerTube.browse("VL$id")
            val songs = page.songs.toMutableList()
            var token = page.continuation
            var pages = 0
            while (token != null && pages++ < 200) {
                val (more, next) = InnerTube.browseContinuation(token)
                if (more.isEmpty()) break
                songs += more
                token = next
            }
            Triple(page.title.ifBlank { fallbackTitle }, page.editable && id != "LM", songs.distinctBy { it.id })
        }
        val chunks = songs.chunked(500).ifEmpty { listOf(emptyList()) }
        chunks.forEachIndexed { part, chunk ->
            put("list:$id#$part", buildJsonObject {
                put("title", title)
                put("thumbnailUrl", thumbnail?.let { JsonPrimitive(it) } ?: JsonNull)
                put("editable", editable && !auto)
                if (auto) put("auto", true)
                put("parts", chunks.size)
                put("songs", items(chunk))
            })
        }
        // The list got shorter: drop the chunks that no longer exist.
        state.live("snapshot").map { it.key }.filter { it.startsWith("list:$id#") && it.substringAfter('#').toInt() >= chunks.size }
            .forEach(::remove)
    }

    private suspend fun refreshList(id: String) {
        if (!canShare) return
        youtube.withLock {
            val title = if (id == "LM") "Liked Songs" else ""
            runSuspendCatching { uploadList(id, title, null) }.onFailure { Log.w("LiquidTube", "Upload of a list failed", it) }
        }
        sync()
    }

    /**
     * What only this phone can see (it's signed in to YouTube Music), for the web player: Home,
     * history, albums, artists, liked songs and every playlist with its songs.
     */
    private suspend fun snapshot(force: Boolean = false) {
        if (!canShare) return
        val now = System.currentTimeMillis()
        if (!force && now - prefs.getLong("snapshotAt", 0) < 30 * 60_000L) return
        prefs.edit().putLong("snapshotAt", now).apply()

        youtube.withLock {
            suspend fun shelves(key: String, load: suspend () -> List<Pair<String, List<Any>>>) {
                val found = runCatching { withContext(Dispatchers.IO) { load() } }.getOrNull()?.filter { it.second.isNotEmpty() }
                if (found.isNullOrEmpty()) return
                put(key, buildJsonObject {
                    put("shelves", buildJsonArray {
                        found.forEach { (title, list) -> add(buildJsonObject { put("title", title); put("items", items(list)) }) }
                    })
                })
            }
            // Mixes on Home that only this phone's sign-in can open: the web gets their songs too.
            val homeMixes = mutableListOf<Triple<String, String, String?>>()
            shelves("home") {
                InnerTube.homeFeed(null).shelves.map { shelf ->
                    shelf.items.filterIsInstance<CollectionItem>().filter { it.type == CollectionType.PLAYLIST }
                        .forEach { homeMixes += Triple(it.browseId.removePrefix("VL"), it.title, it.thumbnailUrl) }
                    shelf.title to shelf.items
                }
            }
            shelves("history") { listOf("YouTube Music History" to InnerTube.history()) }
            shelves("library") {
                listOf(
                    "Your Albums" to allItems("FEmusic_liked_albums"),
                    "Your Artists" to allItems("FEmusic_library_corpus_track_artists"),
                )
            }
            sync()

            runSuspendCatching { uploadList("LM", "Liked Songs", null) }.onFailure { Log.w("LiquidTube", "Upload of likes failed", it) }
            val mixes = homeMixes.distinctBy { it.first }.filter { (id, _, _) -> id != "LM" && id != "SE" && !id.startsWith("PL") }.take(15)
            for ((id, title, thumbnail) in mixes) {
                runSuspendCatching { uploadList(id, title, thumbnail, auto = true) }.onFailure { Log.w("LiquidTube", "Upload of a mix failed", it) }
            }
            val playlists = runCatching { allItems("FEmusic_liked_playlists") }.getOrNull()
                ?.filterIsInstance<CollectionItem>()
                ?.map { Triple(it.browseId.removePrefix("VL"), it.title, it.thumbnailUrl) }
                ?.filter { (id, _, _) -> id != "LM" && id != "SE" && id.startsWith("PL") }
                ?: return@withLock
            for ((id, title, thumbnail) in playlists) {
                runSuspendCatching { uploadList(id, title, thumbnail) }.onFailure { Log.w("LiquidTube", "Upload of a playlist failed", it) }
            }
            // Playlists that are gone from YouTube Music disappear from the web too.
            val kept = playlists.mapTo(HashSet()) { it.first } + "LM" + mixes.map { it.first }
            if (playlists.isNotEmpty()) {
                state.live("snapshot").map { it.key }
                    .filter { it.startsWith("list:") && it.substringAfter(':').substringBefore('#') !in kept }
                    .forEach(::remove)
            }
        }
        sync()
    }

    // ------------------------------------------------------------ changes asked for on the web

    private val acting = Mutex()
    private val attempts = HashMap<String, Int>()
    private val lastTry = HashMap<String, Long>()

    /** Likes and playlist edits made on the web, applied to YouTube Music. They wait until this runs. */
    private suspend fun runActions() {
        if (!canShare || !acting.tryLock()) return
        try {
            val waiting = state.live("action").sortedBy { it.value.long("at") }
            val touched = LinkedHashSet<String>()
            var created = false
            for (record in waiting) {
                val action = record.value as? JsonObject ?: continue
                // A failed change waits a minute before the next try.
                if (System.currentTimeMillis() - (lastTry[record.key] ?: 0L) < 60_000) continue
                lastTry[record.key] = System.currentTimeMillis()
                fun field(name: String) = action[name]?.prim?.contentOrNull.orEmpty()
                val video = field("videoId")
                val list = field("playlistId")
                val outcome = runSuspendCatching {
                    withContext(Dispatchers.IO) {
                        when (field("type")) {
                            "like" -> InnerTube.like(video, true)
                            "unlike" -> InnerTube.like(video, false)
                            "add" -> InnerTube.addToPlaylist(list, listOf(video))
                            "remove" -> InnerTube.removeFromPlaylist(list, video, field("setVideoId"))
                            "create" -> {
                                val first = action["song"]?.song()?.id
                                InnerTube.createPlaylist(field("title"), listOfNotNull(first))
                            }
                            "rename" -> InnerTube.renamePlaylist(list, field("title"))
                            "delete" -> InnerTube.deletePlaylist(list)
                        }
                        Unit
                    }
                }.onFailure { Log.w("LiquidTube", "A change from the web failed", it) }
                val done = outcome.isSuccess
                // No connection isn't the change's fault: it keeps waiting.
                if (outcome.exceptionOrNull() is java.io.IOException) continue
                val tries = (attempts[record.key] ?: 0) + 1
                attempts[record.key] = tries
                // Give up after a few tries so one impossible change doesn't wait forever.
                if (!done && tries < 5) continue
                state.put("action", record.key, JsonNull, System.currentTimeMillis(), deleted = true)
                when (field("type")) {
                    "like", "unlike" -> touched += "LM"
                    "create" -> created = true
                    "delete" -> state.live("snapshot").map { it.key }.filter { it.startsWith("list:$list#") }.forEach(::remove)
                    else -> touched += list
                }
            }
            if (touched.isEmpty() && !created && state.dirty.isEmpty()) return
            youtube.withLock {
                touched.forEach { id -> runCatching { uploadList(id, "", null) } }
            }
            if (created) snapshot(force = true) else sync()
        } finally {
            acting.unlock()
        }
    }
}

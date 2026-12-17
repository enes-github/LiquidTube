package com.enes.liquidtube.playback

import com.enes.liquidtube.data.runSuspendCatching
import com.enes.liquidtube.ui.theme.tr
import android.content.ComponentName
import android.content.Context
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.enes.liquidtube.data.AuthStore
import com.enes.liquidtube.data.LibraryStore
import com.enes.liquidtube.data.MusicRepository
import com.enes.innertube.models.SongItem
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/** One entry of the up-next list: its index in the player's queue plus the song. */
data class QueueEntry(val index: Int, val song: SongItem, val auto: Boolean = false)

/**
 * Owns the MediaController bound to [PlaybackService] and exposes player state as
 * flows. The whole UI talks to playback only through this class.
 */
@Singleton
class PlayerConnection @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repository: MusicRepository,
    val podcasts: com.enes.liquidtube.data.PodcastStore,
    val library: LibraryStore,
    val auth: AuthStore,
    val downloads: com.enes.liquidtube.download.DownloadUtil,
    val settings: com.enes.liquidtube.data.SettingsStore,
    val network: com.enes.liquidtube.data.NetworkMonitor,
    val smart: com.enes.liquidtube.download.SmartDownloads,
    val playCache: com.enes.liquidtube.download.PlaybackCache,
    val quality: com.enes.liquidtube.premium.QualityStore,
    val upgrader: com.enes.liquidtube.premium.QualityUpgrader,
) {
    private val scope = CoroutineScope(Dispatchers.Main.immediate + SupervisorJob())
    /** The session's controller in the app; any [Player] in tests (see [attach]). */
    private var controller: Player? = null
    private var connecting = false
    private val pending = ArrayDeque<(Player) -> Unit>()
    private var radioJob: Job? = null

    // ------------------------------------------------- group session (this phone follows a host)

    /** This phone plays what a group session's host plays; the host decides, so most controls wait. */
    @Volatile var groupFollowing = false
    /** True while the follower itself moves the player, so its own moves are not mistaken for the listener's. */
    @Volatile private var groupApplying = false
    /** Called when the listener starts music of their own: they leave the session (and can come back). */
    var onGroupLeave: (() -> Unit)? = null
    /** Called with a song when a follower adds one: it goes to the host's queue, not this phone's. */
    var onGroupAdd: ((SongItem) -> Unit)? = null

    /** True (with a word about why) when this phone follows a group session or a station and the move is not its own to make. */
    private fun memberBlocked(pause: Boolean = false): Boolean {
        if (groupApplying) return false
        if (groupFollowing) { toast(tr("The host controls the group session", "Grup oturumunu ev sahibi yönetir")); return true }
        if (onAirFollowing && !pause) { toast(tr("This is live radio: you can't skip or seek", "Bu canlı radyo: atlayamaz veya sarama yapamazsınız")); return true }
        return false
    }
    private fun leaveGroupForOwnMusic() {
        if (groupFollowing && !groupApplying) onGroupLeave?.invoke()
        if (onAirFollowing && !groupApplying) stopOnAir()
    }

    // ------------------------------------------------- live radio, and On Air stations

    /** The On Air station this phone is tuned to, if any. */
    private val _onAir = MutableStateFlow<String?>(null)
    val onAir: StateFlow<String?> = _onAir.asStateFlow()
    @Volatile var onAirFollowing = false
    private var onAirJob: kotlinx.coroutines.Job? = null
    private val onAirKick = kotlinx.coroutines.channels.Channel<Unit>(kotlinx.coroutines.channels.Channel.CONFLATED)

    /** A real radio station: one song-shaped item with no length and no queue after it. */
    /** The stations around the one playing (the list it was picked from), so Next and Previous change channel. */
    private var liveList: List<com.enes.liquidtube.data.LiveStation> = emptyList()

    fun playLive(station: com.enes.liquidtube.data.LiveStation, among: List<com.enes.liquidtube.data.LiveStation> = emptyList()) {
        if (among.size > 1) liveList = among else if (liveList.none { it.id == station.id }) liveList = emptyList()
        play(listOf(com.enes.liquidtube.data.RadioLive.song(station)), radio = false)
    }

    /** Next or previous channel while a live station plays; false when something else is playing. */
    private fun liveStep(by: Int): Boolean {
        val id = current.value?.id ?: return false
        if (!com.enes.liquidtube.data.RadioLive.isLive(id)) return false
        val sid = com.enes.liquidtube.data.RadioLive.stationId(id)
        fun go(list: List<com.enes.liquidtube.data.LiveStation>) {
            val at = list.indexOfFirst { it.id == sid }
            if (list.size < 2) return
            val next = list[Math.floorMod((if (at < 0) 0 else at) + by, list.size)]
            liveList = list
            play(listOf(com.enes.liquidtube.data.RadioLive.song(next)), radio = false)
        }
        if (liveList.size > 1) go(liveList)
        else scope.launch { runCatching { com.enes.liquidtube.data.RadioApi.live(near = true, limit = 50).second }.getOrNull()?.let(::go) }   // started from elsewhere: the popular stations nearby
        return true
    }

    /** Stops a radio station (live or On Air) and takes it off: nothing endless is left in the queue. */
    fun stopRadio() = withController { c ->
        val id = current.value?.id
        if (onAir.value != null || (id != null && com.enes.liquidtube.data.RadioLive.isLive(id))) { stopOnAir(); c.stop(); c.clearMediaItems() }
    }

    fun stopOnAir() {
        onAirJob?.cancel(); onAirJob = null
        onAirFollowing = false
        _onAir.value = null
    }

    /**
     * Tunes in: plays what the station plays right now, from where it is, and stays with it. When a song ends the
     * next one is already queued; every few seconds the phone checks it has not drifted, and goes back if it has.
     */
    fun tuneInOnAir(id: String) {
        if (_onAir.value == id && onAirFollowing) return
        leaveGroupForOwnMusic()
        stopOnAir()
        _onAir.value = id
        onAirJob = scope.launch {
            var first = true
            while (isActive) {
                val askedAt = System.currentTimeMillis()
                val state = com.enes.liquidtube.data.RadioApi.onAir(id)
                var wait = 15_000L
                val song = state?.song
                if (state != null && song != null) {
                    val trip = System.currentTimeMillis() - askedAt
                    val offset = state.offsetMs + trip / 2
                    val now = _current.value
                    if (first || (_isPlaying.value && (now?.id != song.id || kotlin.math.abs(_positionMs.value - offset) > 4_000))) {
                        applyGroup(listOf(song) + state.upcoming, 0, true, offset)
                        onAirFollowing = true
                        first = false
                    } else if (now?.id == song.id) appendUpcoming(state.upcoming)
                    wait = (state.endsInMs - trip / 2 + 600).coerceIn(2_000L, 20_000L)
                } else if (first) {
                    toast(tr("That station isn't on right now", "Bu istasyon şu an yayında değil"))
                    stopOnAir()
                    return@launch
                }
                kotlinx.coroutines.withTimeoutOrNull(wait) { onAirKick.receive(); kotlinx.coroutines.delay(700) }
            }
        }
    }

    private fun appendUpcoming(songs: List<SongItem>) = withController { c ->
        val have = (0 until c.mediaItemCount).map { c.getMediaItemAt(it).mediaId }.toSet()
        val more = songs.filter { it.id !in have }
        if (more.isNotEmpty() && c.mediaItemCount - c.currentMediaItemIndex - 1 < 4) {
            groupApplying = true
            try { c.addMediaItems(more.map { it.toMediaItem() }) } finally { groupApplying = false }
        }
    }

    /** Puts this phone where the host is: the same songs, the same song, the same moment, playing or paused. */
    fun applyGroup(songs: List<SongItem>, index: Int, playing: Boolean, positionMs: Long) = withController { c ->
        if (songs.isEmpty()) return@withController
        groupApplying = true
        try {
            val ids = songs.map { it.id }
            val same = c.mediaItemCount == ids.size && ids.indices.all { c.getMediaItemAt(it).mediaId == ids[it] }
            val at = index.coerceIn(songs.indices)
            if (!same) {
                _current.value = songs[at]
                c.shuffleModeEnabled = false
                c.setMediaItems(songs.map { it.toMediaItem() }, at, positionMs)
                c.prepare()
            } else if (c.currentMediaItemIndex != at) c.seekTo(at, positionMs)
            else if (kotlin.math.abs(c.currentPosition - positionMs) > 2_000) c.seekTo(positionMs)
            if (playing && !c.playWhenReady) c.play() else if (!playing && c.playWhenReady) c.pause()
        } finally { groupApplying = false }
    }

    /** The host is away: wait. */
    fun pauseForGroup() = withController { c -> groupApplying = true; c.pause(); groupApplying = false }

    /** Set while this phone hosts a party: the host's own additions stay on top of the guests'. */
    @Volatile var partyHosting = false

    /** Songs autoplay put in the queue, as opposed to ones somebody chose. */
    private val autoIds = mutableSetOf<String>()
    private var positionJob: Job? = null

    // ------------------------------------------------- connection-aware queue

    /**
     * What was coming up when the connection dropped, so it can be put back. Non-null
     * while the queue is in offline mode.
     */
    private var onlineUpNext: List<MediaItem>? = null
    /** Songs we added to keep the music going offline (taken out again when back online). */
    private val offlineFill = LinkedHashSet<String>()

    init {
        MusicRepository.onNetworkError = { network.reportFailure() }
        // Plain Main (not immediate): starts after this object is fully built.
        scope.launch(Dispatchers.Main) {
            network.online.collect { online ->
                // Never let a hiccup here (e.g. the queue changing under us while the app is
                // in the background / the phone is dozing) take the whole app down.
                runSuspendCatching {
                    if (online) flushHistory()
                    val c = controller?.takeIf { it.connected } ?: return@runSuspendCatching
                    adaptToConnection(c, online)
                }.onFailure { Log.w(TAG, "Connection change failed", it) }
            }
        }
    }

    /** Says what was skipped automatically (only while you're looking at the app). */
    fun announceSkip(kind: SkipOffer.Kind) = toast(
        when (kind) {
            SkipOffer.Kind.INTRO -> tr("Skipped the intro", "Giriş atlandı")
            SkipOffer.Kind.BREAK -> tr("Skipped an instrumental break", "Enstrümantal ara atlandı")
            SkipOffer.Kind.SILENCE -> tr("Skipping silence", "Sessizlik atlanıyor")
            SkipOffer.Kind.SPONSOR -> tr("Skipped a sponsor", "Reklam atlandı")
        },
    )

    /** Called whenever the app comes on screen. */
    fun onAppForeground() = network.onForeground()

    /** Re-plan the queue for the connection we have, without touching the song playing now. */
    private fun adaptToConnection(c: Player, online: Boolean) {
        if (c.mediaItemCount == 0) return
        if (!online) goOffline(c) else goOnline(c)
    }

    private fun goOffline(c: Player) {
        if (onlineUpNext != null) return
        radioJob?.cancel()
        val cur = c.currentMediaItemIndex.coerceAtLeast(0)
        // The items themselves: they keep whether autoplay added them or somebody picked them.
        val upcoming = (cur + 1 until c.mediaItemCount).map { c.getMediaItemAt(it) }
        onlineUpNext = upcoming

        // Take out what can't play without a connection (from the end, so indices hold).
        var removed = 0
        for (i in c.mediaItemCount - 1 downTo cur + 1) {
            if (!isOffline(c.getMediaItemAt(i).toSong())) {
                c.removeMediaItem(i)
                removed++
            }
        }
        val added = fillOffline(c, target = 25)
        Log.i(TAG, "Offline: queue switched ($removed removed, $added offline songs added)")
        if (removed > 0 || added > 0) toast(tr("You’re offline — playing your downloads next", "Çevrimdışısınız — sırada indirdikleriniz çalacak"))
    }

    private fun goOnline(c: Player) {
        val saved = onlineUpNext ?: return
        onlineUpNext = null
        val cur = c.currentMediaItemIndex.coerceAtLeast(0)
        val currentId = c.currentMediaItem?.mediaId
        // Played already (before, or now playing): don't bring those back.
        val played = (0..cur).map { c.getMediaItemAt(it).mediaId }.toSet()
        val restore = saved.filter { it.mediaId !in played }
        val restoreIds = restore.map { it.mediaId }.toSet()

        // Remove the offline fill-ins and the kept songs (they come back in their old order).
        for (i in c.mediaItemCount - 1 downTo cur + 1) {
            val id = c.getMediaItemAt(i).mediaId
            if (id in offlineFill || id in restoreIds) c.removeMediaItem(i)
        }
        offlineFill.clear()
        if (restore.isNotEmpty()) {
            c.addMediaItems(c.currentMediaItemIndex + 1, restore)
        }
        Log.i(TAG, "Online: queue restored (${restore.size} songs), now playing $currentId")
        if (restore.isNotEmpty()) toast(tr("Back online — your queue is back", "Tekrar çevrimiçi — sıranız geri geldi"))
        maybeExtendQueue()
    }

    /**
     * Tops the queue up to [target] upcoming songs from what's playable offline: the
     * current artist first, then the rest shuffled. Returns how many were added.
     */
    private fun fillOffline(c: Player, target: Int): Int {
        val cur = c.currentMediaItemIndex.coerceAtLeast(0)
        val have = c.mediaItemCount - cur - 1
        if (have >= target) return 0
        val present = (0 until c.mediaItemCount).map { c.getMediaItemAt(it).mediaId }.toSet()
        val artist = c.currentMediaItem?.toSong()?.artists?.split(" & ", ", ")?.firstOrNull()?.trim().orEmpty()
        val pool = offlineSongs().filterNot { it.id in present }
        val (same, rest) = pool.partition { artist.isNotEmpty() && it.artists.contains(artist, ignoreCase = true) }
        val picks = (same.shuffled() + rest.shuffled()).take(target - have)
        if (picks.isEmpty()) return 0
        offlineFill += picks.map { it.id }
        autoIds += picks.map { it.id }
        c.addMediaItems(picks.map { it.toAutoMediaItem() })
        return picks.size
    }

    /** Everything that plays without a connection: downloads and the listening cache. */
    private fun offlineSongs(): List<SongItem> =
        (downloads.downloads.value.values.filter { it.isDone }.map { it.song } + playCache.cached.value)
            .distinctBy { it.id }

    /** Offline and the song can't play: move on to the next one that can, quietly. */
    private fun skipUnplayable(c: Player): Boolean {
        val cur = c.currentMediaItemIndex
        for (i in cur + 1 until c.mediaItemCount) {
            if (isOffline(c.getMediaItemAt(i).toSong())) {
                c.seekTo(i, 0L)
                c.prepare()
                c.play()
                return true
            }
        }
        if (fillOffline(c, target = 25) > 0) {
            c.seekTo(cur + 1, 0L)
            c.prepare()
            c.play()
            return true
        }
        return false
    }

    private val _current = MutableStateFlow<SongItem?>(null)
    val current: StateFlow<SongItem?> = _current.asStateFlow()

    /** True while playback is intended (playing or buffering towards playing). */
    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _isBuffering = MutableStateFlow(false)
    val isBuffering: StateFlow<Boolean> = _isBuffering.asStateFlow()

    private val _positionMs = MutableStateFlow(0L)
    val positionMs: StateFlow<Long> = _positionMs.asStateFlow()

    private val _durationMs = MutableStateFlow(0L)
    val durationMs: StateFlow<Long> = _durationMs.asStateFlow()

    private val _upNext = MutableStateFlow<List<QueueEntry>>(emptyList())
    val upNext: StateFlow<List<QueueEntry>> = _upNext.asStateFlow()

    private val _history = MutableStateFlow<List<QueueEntry>>(emptyList())
    /** What played before the current song in this queue, oldest first. */
    val history: StateFlow<List<QueueEntry>> = _history.asStateFlow()

    private val _shuffle = MutableStateFlow(false)
    val shuffle: StateFlow<Boolean> = _shuffle.asStateFlow()

    private val _repeatMode = MutableStateFlow(Player.REPEAT_MODE_OFF)
    val repeatMode: StateFlow<Int> = _repeatMode.asStateFlow()

    private val _advanceForward = MutableStateFlow(true)
    /** Whether the last song change moved forward (next/autoplay) or back (previous) — so the
     *  Now Playing cover can slide in from the matching side. */
    val advanceForward: StateFlow<Boolean> = _advanceForward.asStateFlow()

    private var lastTransitionIndex = -1
    /** The direction Next or Previous asked for, used by the song change it causes. */
    private var pendingDirection: Boolean? = null
    private var countedId: String? = null
    /** The song restoreSession put back, until its own song change arrives. */
    private var restoredId: String? = null
    /** That song while it sits there paused: it reaches Recently Played (and the counts) only if it plays. */
    private var unplayedRestore: SongItem? = null
    /** When the current song was asked for, to time how long it takes to start. */
    private var askedAt = 0L

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            sync(player)
            // Counted once it is really playing: a queue restored at launch is not a play.
            val song = if (player.isPlaying) player.currentMediaItem?.toSong() else null
            if (song != null && unplayedRestore?.id == song.id) {
                unplayedRestore = null
                library.addRecent(song)
            }
            if (song != null && song.id != countedId) {
                countedId = song.id
                if (askedAt > 0) {
                    val wait = android.os.SystemClock.elapsedRealtime() - askedAt
                    com.enes.liquidtube.data.Usage.add("start." + when { wait < 1000 -> "1"; wait < 3000 -> "3"; wait < 10_000 -> "10"; else -> "more" })
                    askedAt = 0
                }
                if (!song.episode && !com.enes.liquidtube.data.LocalMusic.isLocal(song.id)) {
                    com.enes.liquidtube.data.Usage.songStarted(song.id)
                    if (settings.countPlays.value) com.enes.liquidtube.sync.GuestPlays.played(context, song)
                }
            }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (!isPlaying) {
                keepPlace()
                controller?.let(::keepSlot)
            }
            controller?.let(::saveSession)
            if (!isPlaying) sessionPrefs.edit().putLong(KEY_PAUSED_AT, System.currentTimeMillis()).apply()
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            askedAt = if (controller?.playWhenReady == true) android.os.SystemClock.elapsedRealtime() else 0
            // Songs ending into the next one (autoplay / gapless / crossfade) advance forward.
            // A crossfade (and any other jump the service makes itself) arrives as a SEEK, so
            // judge by where in the queue we went rather than by the reason alone.
            val index = controller?.currentMediaItemIndex ?: -1
            CoverDirection.decide(
                reason, pendingDirection, index, lastTransitionIndex,
                controller?.mediaItemCount ?: 0, controller?.repeatMode == Player.REPEAT_MODE_ALL,
            )?.let { _advanceForward.value = it }
            pendingDirection = null
            lastTransitionIndex = index
            controller?.let(::saveSession)
            mediaItem?.toSong()?.let {
                // An episode carries on where it was left, here or on another device.
                if (it.episode) {
                    val at = podcasts.resumeAt(it.id)
                    val c = controller
                    if (at > 0 && c != null && c.currentPosition < 3_000) c.seekTo(at)
                }
                // The queue put back at launch (paused) isn't a play: it counts once it really plays (onEvents).
                if (restoredId == it.id && reason == Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED) {
                    restoredId = null
                    unplayedRestore = it
                } else {
                    unplayedRestore = null
                    library.addRecent(it)
                }
                if (!com.enes.liquidtube.data.LocalMusic.isLocal(it.id)) playCache.remember(it)
            }
            maybeExtendQueue()
        }

        // Songs moved or removed before the current one shift its place: the next jump is judged from where it is now.
        override fun onTimelineChanged(timeline: androidx.media3.common.Timeline, reason: Int) {
            lastTransitionIndex = controller?.currentMediaItemIndex ?: -1
        }

        override fun onPlayerError(error: PlaybackException) {
            com.enes.liquidtube.data.Usage.add("play_error")
            val c = controller
            val networkError = error.errorCode in NETWORK_ERRORS
            if (networkError) network.reportFailure()
            // Offline (or the connection just died): don't stop, go to the next song that
            // plays without a connection. The connection check then switches the queue.
            if (c != null && (networkError || !network.online.value)) {
                if (!network.online.value && skipUnplayable(c)) return
                if (networkError) {
                    scope.launch {
                        delay(2_500) // give the connection check a moment
                        val now = controller?.takeIf { it.connected } ?: return@launch
                        runSuspendCatching {
                            if (!network.online.value) {
                                adaptToConnection(now, false)
                                if (!skipUnplayable(now)) toast(tr("You’re offline — no downloaded songs to play", "Çevrimdışısınız — çalacak indirilmiş şarkı yok"))
                            } else {
                                // Still online: a hiccup. Try the same song again.
                                now.prepare()
                                now.play()
                            }
                        }.onFailure { Log.w(TAG, "Offline recovery failed", it) }
                    }
                    return
                }
            }
            val title = c?.currentMediaItem?.mediaMetadata?.title ?: "this track"
            toast(tr("Couldn't play “%s”", "“%1\$s” çalınamadı").format(title))
        }
    }

    private val _playbackHealthy = MutableStateFlow(true)
    /** False when a startup self-test couldn't get a stream although we're online. */
    val playbackHealthy: StateFlow<Boolean> = _playbackHealthy.asStateFlow()
    private var healthChecked = false

    /** Runs once per app start, quietly, a few seconds after launch. */
    private fun checkPlaybackHealth() {
        if (healthChecked) return
        healthChecked = true
        scope.launch {
            delay(4000)
            if (!network.online.value) return@launch
            val probe = library.recents.value.firstOrNull()?.id ?: "fJ9rUzIMcZQ"
            val ok = repository.streamHealth(probe) || repository.streamHealth("fJ9rUzIMcZQ")
            _playbackHealthy.value = ok
            if (!ok) Log.w(TAG, "Playback self-test failed: no stream for $probe")
        }
    }

    fun recheckPlayback() {
        healthChecked = false
        _playbackHealthy.value = true
        checkPlaybackHealth()
    }

    // ------------------------------------- resume when headphones or the car connect

    private var deviceWatch = false

    /** Headphones, a Bluetooth speaker or the car appearing as an output: resume. */
    private fun watchAudioDevices() {
        if (deviceWatch) return
        deviceWatch = true
        val audio = context.getSystemService(android.media.AudioManager::class.java) ?: return
        val since = System.currentTimeMillis()
        audio.registerAudioDeviceCallback(object : android.media.AudioDeviceCallback() {
            override fun onAudioDevicesRemoved(removed: Array<out android.media.AudioDeviceInfo>) {
                // Gone again before the resume fired: don't resume.
                if (removed.any { it.type in LISTENING_DEVICES } && !listeningDeviceConnected()) resumeJob?.cancel()
            }

            override fun onAudioDevicesAdded(added: Array<out android.media.AudioDeviceInfo>) {
                // The callback first lists what's already connected: that's not a new arrival.
                if (System.currentTimeMillis() - since < 3_000) return
                if (added.any { it.isSink && it.type in LISTENING_DEVICES }) resumeOnDevice()
            }
        }, android.os.Handler(android.os.Looper.getMainLooper()))
    }

    /**
     * Resume what was playing if it was paused recently (within 4 hours), e.g. you got
     * in the car or put your headphones on. Called by the device watcher and by the
     * Bluetooth receiver when the app wasn't running.
     */
    fun resumeOnDevice() {
        if (!settings.autoResume.value) return
        val pausedAt = sessionPrefs.getLong(KEY_PAUSED_AT, 0L)
        if (System.currentTimeMillis() - pausedAt > 4 * 3_600_000L) return
        // A loose AUX cable or a flaky adapter connects and disconnects many times a
        // second; resuming on each connect fought the "unplugged" pause in a loop. So:
        // wait until the device has stayed connected for a few seconds, and resume at
        // most once per minute.
        resumeJob?.cancel()
        resumeJob = scope.launch {
            delay(3_000)
            if (System.currentTimeMillis() - lastAutoResume < 60_000L) return@launch
            if (!listeningDeviceConnected()) return@launch
            withController { c ->
                if (c.isPlaying || c.mediaItemCount == 0) return@withController
                lastAutoResume = System.currentTimeMillis()
                Log.i(TAG, "Resuming: an audio device connected")
                c.prepare()
                c.play()
            }
        }
    }

    private var resumeJob: Job? = null
    private var lastAutoResume = 0L

    /** Headphones, AUX, Bluetooth audio or a car is connected right now. */
    private fun listeningDeviceConnected(): Boolean {
        val audio = context.getSystemService(android.media.AudioManager::class.java) ?: return false
        return audio.getDevices(android.media.AudioManager.GET_DEVICES_OUTPUTS).any { it.type in LISTENING_DEVICES }
    }

    // ------------------------------------------------- resume where you left off

    private val sessionPrefs = context.getSharedPreferences("session", Context.MODE_PRIVATE)
    private val sessionJson = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }
    private val queueSerializer = kotlinx.serialization.builtins.ListSerializer(SongItem.serializer())
    private var savedQueueSignature = ""
    private var saveTick = 0

    /** Persist the queue, current song and position (cheap: the queue only when it changed). */
    /** What "Continue" brings back: a queue of one kind, where you were in it, and when. */
    @kotlinx.serialization.Serializable
    data class Slot(val songs: List<SongItem>, val index: Int, val positionMs: Long, val at: Long)

    private val slotVersion = MutableStateFlow(0)
    /** Counts up when a remembered queue changes. */
    val slots: StateFlow<Int> = slotVersion.asStateFlow()

    fun slot(podcast: Boolean): Slot? = sessionPrefs.getString(if (podcast) "slot_podcast" else "slot_music", null)
        ?.let { runCatching { sessionJson.decodeFromString(Slot.serializer(), it) }.getOrNull() }
        ?.takeIf { it.index in it.songs.indices }

    /** Music and podcasts are remembered apart, so starting one never loses your place in the other. */
    private fun keepSlot(c: Player) {
        val playing = c.currentMediaItem?.toSong() ?: return
        val from = (c.currentMediaItemIndex - 20).coerceAtLeast(0)
        val to = (c.currentMediaItemIndex + 130).coerceAtMost(c.mediaItemCount)
        val songs = (from until to).map { c.getMediaItemAt(it).toSong() }.filter { it.episode == playing.episode }
        val index = songs.indexOfFirst { it.id == playing.id }
        if (index < 0) return
        val slot = Slot(songs, index, c.currentPosition.coerceAtLeast(0), System.currentTimeMillis())
        sessionPrefs.edit().putString(if (playing.episode) "slot_podcast" else "slot_music", sessionJson.encodeToString(Slot.serializer(), slot)).apply()
        // Only a change of song matters to what is on screen.
        val key = "${playing.episode}:${playing.id}"
        if (key != slotShown) {
            slotShown = key
            slotVersion.value++
        }
    }
    private var slotShown = ""

    private fun saveSession(c: Player) {
        val count = c.mediaItemCount
        if (count == 0) return
        // While it only sits there (the app just reopened), the slot keeps when it was last listened to.
        if (c.isPlaying) keepSlot(c)
        val index = c.currentMediaItemIndex
        // Keep a window around the current song so huge radios stay small.
        val from = (index - 50).coerceAtLeast(0)
        val to = (index + 150).coerceAtMost(count)
        val signature = "$from-$to-$count-${c.getMediaItemAt(from).mediaId}-${c.getMediaItemAt(to - 1).mediaId}"
        val edit = sessionPrefs.edit()
        if (signature != savedQueueSignature) {
            val items = (from until to).map { c.getMediaItemAt(it) }
            edit.putString(KEY_QUEUE, sessionJson.encodeToString(queueSerializer, items.map { it.toSong() }))
                // Which were autoplay's and which were picked, so a restart keeps picks ahead of autoplay.
                .putString(KEY_QUEUE_FLAGS, QueueFlags.encode(items))
            savedQueueSignature = signature
        }
        edit.putInt(KEY_INDEX, index - from)
            .putLong(KEY_POSITION, c.currentPosition.coerceAtLeast(0))
            .putBoolean(KEY_SHUFFLE, c.shuffleModeEnabled)
            .putInt(KEY_REPEAT, c.repeatMode)
            .apply()
    }

    /** After the app (and its player) restarted: put the last session back, paused. */
    private fun restoreSession(c: Player) {
        if (c.mediaItemCount > 0 || pending.isNotEmpty()) return
        // A value of the wrong type (an old version, a hand-edited or damaged backup) must not stop the app at every
        // start: what can't be read is forgotten.
        fun <T> read(get: () -> T, fallback: T): T = runCatching(get).getOrElse { fallback }
        val songs = read({ sessionPrefs.getString(KEY_QUEUE, null) }, null)
            ?.let { runCatching { sessionJson.decodeFromString(queueSerializer, it) }.getOrNull() }
            .orEmpty()
        if (songs.isEmpty()) return
        val index = read({ sessionPrefs.getInt(KEY_INDEX, 0) }, 0).coerceIn(songs.indices)
        val position = read({ sessionPrefs.getLong(KEY_POSITION, 0L) }, 0L).coerceAtLeast(0L)
        val repeat = read({ sessionPrefs.getInt(KEY_REPEAT, Player.REPEAT_MODE_OFF) }, Player.REPEAT_MODE_OFF)
            .takeIf { it in Player.REPEAT_MODE_OFF..Player.REPEAT_MODE_ALL } ?: Player.REPEAT_MODE_OFF
        restoredId = songs[index].id
        c.setMediaItems(QueueFlags.rebuild(songs, read({ sessionPrefs.getString(KEY_QUEUE_FLAGS, null) }, null)), index, position)
        c.shuffleModeEnabled = false // smart shuffle lives in the queue order itself
        c.repeatMode = repeat
        c.playWhenReady = false
        c.prepare()
        _current.value = songs[index]
        _positionMs.value = position
        Log.i(TAG, "Restored session: ${songs[index].title} at ${position / 1000}s (${songs.size} in queue)")
    }

    fun initialize() {
        watchAudioDevices()
        checkPlaybackHealth()
        smart.start()
        upgrader.start { _current.value?.id }
        if (controller?.connected == true || connecting) return
        connecting = true
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        future.addListener({
            connecting = false
            com.enes.liquidtube.ui.launch.Startup.playerReady()
            val c = runCatching { future.get() }.getOrElse {
                Log.e(TAG, "MediaController connection failed", it)
                return@addListener
            }
            attach(c)
        }, ContextCompat.getMainExecutor(context))
    }

    /** Takes [c] as the player: the session's controller once it connects (tests hand in a fake [Player]). */
    @androidx.annotation.VisibleForTesting
    internal fun attach(c: Player) {
        controller = c
        c.addListener(listener)
        restoreSession(c)
        if (!network.online.value) adaptToConnection(c, false)
        sync(c)
        while (pending.isNotEmpty()) pending.removeFirst().invoke(c)
        startPositionLoop()
    }

    /** A controller can lose its session; any other player is always there. */
    private val Player.connected: Boolean get() = (this as? MediaController)?.isConnected ?: true

    private fun withController(block: (Player) -> Unit) {
        val c = controller
        if (c != null && c.connected) {
            block(c)
        } else {
            pending += block
            initialize()
        }
    }

    // ---------------------------------------------------------------- actions

    /**
     * Replace the queue with [songs] and start at [startIndex]. With [radio], a
     * YouTube Music radio for the starting song is appended once it loads, so
     * playback continues like autoplay in the official app.
     */
    fun play(
        songs: List<SongItem>,
        startIndex: Int = 0,
        shuffle: Boolean = false,
        radio: Boolean = false,
    ) {
        if (songs.isEmpty()) return
        leaveGroupForOwnMusic()
        // Offline: only downloaded songs can play; keep the tapped one as the start.
        if (!network.online.value) {
            val tapped = songs.getOrNull(startIndex)
            val playable = songs.filter(::isOffline)
            if (playable.isEmpty() || (tapped != null && tapped !in playable)) {
                toast(tr("You’re offline — only downloaded songs can play", "Çevrimdışısınız — yalnızca indirilen şarkılar çalabilir"))
                if (playable.isEmpty()) return
            }
            if (playable.size != songs.size) {
                play(playable, playable.indexOf(tapped).coerceAtLeast(0), shuffle, radio = false)
                return
            }
        }
        val start = startIndex.coerceIn(songs.indices)
        val seed = songs[start]
        // A new queue: whatever was saved from before the connection dropped no longer applies.
        onlineUpNext = if (network.online.value) null else emptyList()
        smartOrder = null
        offlineFill.clear()
        _current.value = seed
        _positionMs.value = 0
        _durationMs.value = 0
        radioJob?.cancel()

        withController { c ->
            c.shuffleModeEnabled = shuffle
            if (c.isPlaying) keepSlot(c)
            c.setMediaItems(songs.map { it.toMediaItem() }, start, 0L)
            c.prepare()
            c.play()
        }

        if (radio && network.online.value && !com.enes.liquidtube.data.LocalMusic.isLocal(seed.id)) {
            radioJob = scope.launch {
                val more = shapeStation(repository.radio(seed.id).filterNot { it.id == seed.id }, seed)
                withController { c ->
                    if (c.currentMediaItem?.mediaId == seed.id && c.mediaItemCount == 1) {
                        autoIds += more.map { it.id }
                        AudioTwins.prewarm(more)   // music videos in the station: find their studio versions now
                        c.addMediaItems(more.map { it.toAutoMediaItem() })
                    }
                }
            }
        }
    }

    /** App-icon shortcut: shuffle everything you've favorited. */
    fun shuffleFavorites() {
        leaveGroupForOwnMusic()
        val favs = library.favorites.value
        if (favs.isEmpty()) { toast(tr("No favorites yet", "Henüz favori yok")); return }
        shufflePlay(favs)
    }

    /** App-icon shortcut: play the Offline Mix (falls back to favorites if it's empty). */
    fun playOfflineMix() {
        leaveGroupForOwnMusic()
        val mix = smart.mix.value.ifEmpty { library.favorites.value }
        if (mix.isEmpty()) { toast(tr("Nothing to play yet", "Henüz çalacak bir şey yok")); return }
        shufflePlay(mix)
    }

    /** Single tap on a song: play it and keep going with its radio. */
    fun playSong(song: SongItem) = play(listOf(song), radio = !song.episode)

    fun shufflePlay(songs: List<SongItem>) {
        com.enes.liquidtube.data.Usage.feature("shuffle")
        if (songs.isEmpty()) return
        val order = smartShuffle(songs, lastArtists = emptyList())
        play(order, startIndex = 0, shuffle = false)
        smartOrder = songs.map { it.id }
        controller?.let(::sync)
    }

    /** Smart shuffle on: the order the queue had before shuffling (to restore it). */
    private var smartOrder: List<String>? = null

    /**
     * Smart shuffle: random, but never the same artist twice in a row (or within three
     * songs, when the list allows), and leaning a little toward favorites and songs you
     * play often, so a shuffled playlist sounds like a good mix rather than dice rolls.
     */
    private fun smartShuffle(songs: List<SongItem>, lastArtists: List<String>): List<SongItem> =
        StationShaping.smartShuffle(
            songs, lastArtists, library.favorites.value.map { it.id }.toSet(), library.playCounts.value,
            kotlin.random.Random(System.nanoTime()),
        )

    private fun primaryArtist(s: SongItem): String = StationShaping.primaryArtist(s)
    private fun songKey(s: SongItem): String = StationShaping.songKey(s)

    fun playNext(song: SongItem) = withController { c ->
        if (onAirFollowing && !groupApplying) { toast(tr("Live radio can't be queued", "Canlı radyo sıraya eklenemez")); return@withController }
        if (groupFollowing && !groupApplying) { onGroupAdd?.invoke(song); return@withController }
        if (c.mediaItemCount == 0) playSong(song)
        else c.addMediaItem(c.currentMediaItemIndex + 1, song.toPickedMediaItem())
        toast(tr("Playing next", "Sıradaki olarak çalacak"))
    }

    /**
     * Play [song] now and keep the queue: it goes in right after the song playing and starts, so Previous
     * goes back to what was playing and the rest of the queue follows. ("Play in LiquidTube" links.)
     * A live station or an empty player starts fresh instead, with the song's radio after it.
     */
    fun playNow(song: SongItem) {
        val wasOnAir = onAirFollowing   // an On Air station's queue is the station's, not yours to keep
        leaveGroupForOwnMusic()
        withController { c ->
            val cur = c.currentMediaItem?.mediaId
            if (wasOnAir || c.mediaItemCount == 0 || cur == null || com.enes.liquidtube.data.RadioLive.isLive(cur) || cur == song.id) {
                if (!wasOnAir && cur == song.id && c.mediaItemCount > 0) { c.play(); return@withController }
                play(listOf(song), radio = !song.episode)
                return@withController
            }
            if (!network.online.value && !isOffline(song)) {
                toast(tr("You’re offline — only downloaded songs can play", "Çevrimdışısınız — yalnızca indirilen şarkılar çalabilir"))
                return@withController
            }
            if (c.isPlaying) keepSlot(c)
            val at = c.currentMediaItemIndex + 1
            c.addMediaItem(at, song.toPickedMediaItem())
            c.seekToDefaultPosition(at)
            if (c.playbackState == Player.STATE_IDLE) c.prepare()
            c.play()
        }
    }

    /** The song behind a link's id: one this phone already knows (downloads, favorites), else YouTube Music's details. */
    suspend fun songForLink(id: String, episode: Boolean): SongItem? {
        downloads.downloads.value[id]?.song?.let { return it }
        library.favorites.value.firstOrNull { it.id == id }?.let { return it }
        current.value?.takeIf { it.id == id }?.let { return it }
        return runCatching { com.enes.innertube.InnerTube.songInfo(id) }.getOrNull()?.let { if (episode) it.copy(episode = true) else it }
    }

    fun addToQueue(song: SongItem) = withController { c ->
        if (onAirFollowing && !groupApplying) { toast(tr("Live radio can't be queued", "Canlı radyo sıraya eklenemez")); return@withController }
        if (groupFollowing && !groupApplying) { onGroupAdd?.invoke(song); return@withController }
        // Behind what was picked before, ahead of anything autoplay added.
        if (c.mediaItemCount == 0) playSong(song)
        else {
            val items = (0 until c.mediaItemCount).map { c.getMediaItemAt(it) }
            val auto = items.map { it.isAuto() }
            val at = if (partyHosting) QueueOrder.partyIndex(items.map { it.toSong().addedBy }, auto, items.map { it.isPicked() }, c.currentMediaItemIndex, null)
                else QueueOrder.insertAfterChosen(auto, c.currentMediaItemIndex)
            c.addMediaItem(at, song.toPickedMediaItem())
        }
        toast(tr("Added to queue", "Sıraya eklendi"))
    }

    /** Toasts are for when you're looking at the app: nothing pops up while it's in the background. */
    private fun toast(text: String) {
        if (!appInForeground()) return
        runCatching { Toast.makeText(context, text, Toast.LENGTH_SHORT).show() }
    }

    private fun appInForeground(): Boolean {
        val info = android.app.ActivityManager.RunningAppProcessInfo()
        android.app.ActivityManager.getMyMemoryState(info)
        return info.importance <= android.app.ActivityManager.RunningAppProcessInfo.IMPORTANCE_VISIBLE
    }

    private val stationArtworkCache = java.util.concurrent.ConcurrentHashMap<String, String>()

    /**
     * A representative artist portrait for a Radio station tile — the top (most popular right now)
     * artist for the seed. Cached so revisiting Radio is instant. Null when nothing matched, so the
     * tile can fall back to its plain gradient.
     */
    suspend fun stationArtwork(seed: String): String? {
        stationArtworkCache[seed]?.let { return it }
        val page = repository.searchFiltered(seed, com.enes.innertube.models.SearchFilter.Artists).getOrNull()
        val url = page?.items
            ?.filterIsInstance<com.enes.innertube.models.CollectionItem>()
            ?.firstOrNull { it.type == com.enes.innertube.models.CollectionType.ARTIST && !it.thumbnailUrl.isNullOrBlank() }
            ?.thumbnailUrl
        if (url != null) stationArtworkCache[seed] = url
        return url
    }

    /** Search a seed query and start a radio from the top result (Radio stations). */
    fun playFromQuery(query: String) {
        leaveGroupForOwnMusic()
        scope.launch {
            val first = repository.searchSongs(query).getOrNull()?.firstOrNull()
            if (first != null) playSong(first)
            else Toast.makeText(context, tr("Couldn't start station", "İstasyon başlatılamadı"), Toast.LENGTH_SHORT).show()
        }
    }

    fun playAt(index: Int) = withController { c ->
        if (memberBlocked()) return@withController
        // A row drawn before the queue changed can name a place that is gone (a negative one throws in Media3).
        if (index !in 0 until c.mediaItemCount) return@withController
        c.seekToDefaultPosition(index)
        c.play()
    }

    fun togglePlayPause() = withController { c ->
        if (memberBlocked(pause = true)) return@withController
        if (onAirFollowing) onAirKick.trySend(Unit)
        when {
            c.playbackState == Player.STATE_ENDED -> {
                c.seekToDefaultPosition()
                c.play()
            }
            c.playbackState == Player.STATE_IDLE -> {
                c.prepare()
                c.play()
            }
            c.playWhenReady -> c.pause()
            else -> c.play()
        }
    }

    fun skipNext() = withController { c ->
        if (memberBlocked()) return@withController
        if (liveStep(1)) return@withController
        _advanceForward.value = true
        if (c.hasNextMediaItem()) { pendingDirection = true; c.seekToNextMediaItem() }
    }

    fun skipPrevious() = withController { c ->
        if (memberBlocked()) return@withController
        if (liveStep(-1)) return@withController
        // Only when it really goes to the song before (not back to the start of this one) is a change coming.
        if (c.hasPreviousMediaItem() && c.currentPosition <= c.maxSeekToPreviousPosition) { _advanceForward.value = false; pendingDirection = false }
        c.seekToPrevious()
    }

    fun seekTo(ms: Long) {
        if (memberBlocked()) return
        _positionMs.value = ms
        withController { it.seekTo(ms) }
    }

    /** Shuffle the rest of the queue (smart shuffle), or put it back in its original order. */
    fun toggleShuffle() = withController { c ->
        if (memberBlocked()) return@withController
        if (!_shuffle.value) com.enes.liquidtube.data.Usage.feature("shuffle")
        if (c.shuffleModeEnabled) {
            c.shuffleModeEnabled = false
            return@withController
        }
        val cur = c.currentMediaItemIndex.coerceAtLeast(0)
        // The items themselves are moved, so each keeps whether autoplay added it or somebody picked it.
        val items = (cur + 1 until c.mediaItemCount).map { c.getMediaItemAt(it) }
        val upcoming = items.map { it.toSong() }
        val original = smartOrder
        if (original != null) {
            // Off: back to the order the songs had (new additions stay at the end).
            val rank = original.withIndex().associate { it.value to it.index }
            smartOrder = null
            if (items.isNotEmpty()) {
                c.removeMediaItems(cur + 1, c.mediaItemCount)
                c.addMediaItems(items.sortedBy { rank[it.mediaId] ?: Int.MAX_VALUE })
            }
        } else {
            smartOrder = upcoming.map { it.id }
            if (upcoming.size > 1) {
                val playing = c.currentMediaItem?.toSong()
                val mixed = smartShuffle(upcoming, listOfNotNull(playing?.let(::primaryArtist)))
                c.removeMediaItems(cur + 1, c.mediaItemCount)
                c.addMediaItems(QueueFlags.reorder(items, mixed.map { it.id }))
            }
        }
        sync(c)
    }

    fun toggleAutoplay() {
        if (memberBlocked()) return
        settings.setAutoplay(!settings.autoplay.value)
        if (settings.autoplay.value) maybeExtendQueue()
    }

    /** Move a queue item (player indices). */
    fun moveQueueItem(from: Int, to: Int) = withController { c ->
        if (memberBlocked()) return@withController
        if (from in 0 until c.mediaItemCount && to in 0 until c.mediaItemCount && from != to) c.moveMediaItem(from, to)
    }

    /** Put a song back where it was (Undo after removing it from the queue). */
    fun insertQueueItem(index: Int, song: SongItem) = withController { c ->
        // The queue may have changed since the song was removed (a station stopped and emptied it): never an empty range.
        val count = c.mediaItemCount
        c.addMediaItem(index.coerceIn((c.currentMediaItemIndex + 1).coerceIn(0, count), count), song.toMediaItem())
    }

    fun removeQueueItem(index: Int) = withController { c ->
        if (memberBlocked()) return@withController
        if (index in 0 until c.mediaItemCount && index != c.currentMediaItemIndex) c.removeMediaItem(index)
    }

    fun clearUpNext() = withController { c ->
        if (memberBlocked()) return@withController
        val count = c.mediaItemCount
        val cur = c.currentMediaItemIndex
        if (cur + 1 < count) c.removeMediaItems(cur + 1, count)
    }

    /** A party guest's pick plays next, after the picks already waiting. */
    fun addForParty(song: SongItem) = withController { c ->
        if (c.mediaItemCount == 0) playSong(song) else {
            val items = (0 until c.mediaItemCount).map { c.getMediaItemAt(it) }
            val at = QueueOrder.partyIndex(items.map { it.toSong().addedBy }, items.map { it.isAuto() }, items.map { it.isPicked() }, c.currentMediaItemIndex, song.addedBy ?: "")
            autoIds -= song.id
            c.addMediaItem(at, song.toPickedMediaItem())
        }
        toast(tr("Added to queue", "Sıraya eklendi"))
    }

    /** The song the running autoplay request is for. */
    private var radioFor: String? = null

    /** Autoplay: when two or fewer songs are left, append a radio of the current song. */
    private fun maybeExtendQueue() {
        val c = controller ?: return
        if (radioFor != c.currentMediaItem?.mediaId) radioJob?.cancel()
        if (groupFollowing || onAirFollowing || !settings.autoplay.value || radioJob?.isActive == true) return
        if (c.repeatMode != Player.REPEAT_MODE_OFF) return
        if (c.mediaItemCount - c.currentMediaItemIndex > 2) return
        // Offline: keep going with downloads instead of a radio we can't fetch.
        if (!network.online.value) {
            fillOffline(c, target = 25)
            return
        }
        val seed = c.currentMediaItem?.mediaId ?: return
        if (c.currentMediaItem?.toSong()?.episode == true) return // a podcast doesn't grow into a station
        if (com.enes.liquidtube.data.LocalMusic.isLocal(seed)) return // no station grows from a file
        radioFor = seed
        radioJob = scope.launch {
            val existingSongs = (0 until c.mediaItemCount).map { c.getMediaItemAt(it).toSong() }
            val existing = existingSongs.map { it.id }.toSet()
            val existingKeys = existingSongs.map { songKey(it) }.toSet()
            val seedSong = c.currentMediaItem?.toSong()
            // A refused or dropped request must not end the music: ask again while this song still plays.
            var radio = repository.radio(seed)
            for (wait in listOf(5_000L, 20_000L, 45_000L)) {
                if (radio.isNotEmpty()) break
                delay(wait)
                if (c.currentMediaItem?.mediaId != seed || !network.online.value) return@launch
                radio = repository.radio(seed)
            }
            val more = shapeStation(radio.filterNot { it.id in existing }, seedSong, existingKeys)
                .filterNot { it.id in existing }.take(25)
            autoIds += more.map { it.id }
            AudioTwins.prewarm(more)   // music videos autoplay picked: find their studio versions now
            if (more.isNotEmpty()) withController { it.addMediaItems(more.map { s -> s.toAutoMediaItem() }) }
        }
    }

    // ------------------------------------------------------- sleep timer & speed

    private var sleepJob: Job? = null
    private val _sleepAtMs = MutableStateFlow<Long?>(null)
    /** Wall-clock time the sleep timer fires; -1 = at the end of the current song; null = off. */
    val sleepAtMs: StateFlow<Long?> = _sleepAtMs.asStateFlow()

    /** Pause after [minutes]; 0 = at the end of this song; null cancels. */
    fun setSleepTimer(minutes: Int?) {
        if (minutes != null) com.enes.liquidtube.data.Usage.feature("sleep")
        sleepJob?.cancel()
        _sleepAtMs.value = null
        if (minutes == null) { toast(tr("Sleep timer off", "Uyku zamanlayıcısı kapalı")); return }
        if (minutes == 0) {
            _sleepAtMs.value = -1L
            val target = controller?.currentMediaItem?.mediaId
            sleepJob = scope.launch {
                while (isActive) {
                    delay(500)
                    val c = controller ?: continue
                    val endingNow = c.duration > 0 && c.duration - c.currentPosition < 900
                    if (c.currentMediaItem?.mediaId != target || endingNow) {
                        c.pause()
                        if (c.currentMediaItem?.mediaId != target) c.seekTo(0)
                        break
                    }
                }
                _sleepAtMs.value = null
            }
            toast(tr("Stopping at the end of this song", "Bu şarkının sonunda duracak"))
            return
        }
        val at = System.currentTimeMillis() + minutes * 60_000L
        _sleepAtMs.value = at
        sleepJob = scope.launch {
            delay(minutes * 60_000L)
            // Gentle stop: fade the volume down over ~4 seconds, then pause.
            controller?.let { c ->
                for (i in 20 downTo 0) { c.volume = i / 20f; delay(200) }
                c.pause()
                c.volume = 1f
            }
            _sleepAtMs.value = null
        }
        toast(tr("Sleep timer: %s min", "Uyku zamanlayıcısı: %1\$s dk").format(minutes))
    }

    private val _speed = MutableStateFlow(1f)
    val speed: StateFlow<Float> = _speed.asStateFlow()

    fun setSpeed(speed: Float) = withController { c ->
        c.setPlaybackSpeed(speed)
        _speed.value = speed
    }

    /**
     * Station styles (Settings): "familiar" mixes your favorites and most-played songs by the
     * same artists into YouTube's radio, "discovery" drops songs you already play a lot,
     * "balanced" leaves the radio as it is.
     */
    private fun shapeStation(
        radio: List<SongItem>,
        seed: SongItem?,
        alreadyQueued: Set<String> = emptySet(),
    ): List<SongItem> = StationShaping.spreadArtists(
        StationShaping.dedupe(
            StationShaping.styled(radio, seed, settings.stationStyle.value, library.playCounts.value, library.favorites.value, library.frequent.value),
            seed, alreadyQueued,
        ),
        seed,
    )

    fun cycleRepeat() = withController { c ->
        if (memberBlocked()) return@withController
        c.repeatMode = when (c.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
    }

    suspend fun lyrics(song: SongItem, durationMs: Long) = if (song.episode) null else repository.lyrics(song, durationMs)

    suspend fun podcast(browseId: String, token: String? = null, shown: com.enes.innertube.models.PodcastPage? = null) =
        repository.podcast(browseId, token, shown)

    /** Songs YouTube Music would put with these (its radio and search), for the suggestions under a playlist. */
    suspend fun suggestForPlaylist(title: String, songs: List<SongItem>) = repository.suggestForPlaylist(title, songs, library.recents.value)

    suspend fun searchSongs(query: String) = repository.searchSongs(query.trim())

    suspend fun searchPodcasts(query: String, filter: com.enes.innertube.models.SearchFilter, rank: Boolean = true) = repository.searchFiltered(query, filter, rank)

    suspend fun relatedEpisodes(videoId: String) = repository.relatedEpisodes(videoId).getOrDefault(emptyList())
    suspend fun followers(channelId: String) = repository.followers(channelId)
    suspend fun popularShows(queries: List<String>) = repository.popularShows(queries)

    /** Remembers where the episode being played has got to. */
    private fun keepPlace() {
        val c = controller ?: return
        val song = c.currentMediaItem?.toSong()?.takeIf { it.episode } ?: return
        podcasts.save(song, c.currentPosition, c.duration.coerceAtLeast(0))
    }

    /** Back or forward within an episode. */
    fun skipBy(ms: Long) {
        val c = controller ?: return
        val end = if (c.duration > 0) c.duration - 1_000 else Long.MAX_VALUE
        seekTo((c.currentPosition + ms).coerceIn(0, end))
        keepPlace()
    }

    // ------------------------------------------------------ collections & playlists

    /** Play (or shuffle) a whole album / playlist / artist straight from a menu. */
    fun playCollection(browseId: String, shuffle: Boolean = false) {
        scope.launch {
            val songs = repository.browse(browseId).getOrNull()?.songs.orEmpty()
            if (songs.isEmpty()) toast(tr("Couldn't load songs", "Şarkılar yüklenemedi")) else if (shuffle) shufflePlay(songs) else play(songs)
        }
    }

    fun downloadCollection(browseId: String) {
        scope.launch {
            val songs = repository.browse(browseId).getOrNull()?.songs.orEmpty()
            if (songs.isEmpty()) toast(tr("Couldn't load songs", "Şarkılar yüklenemedi")) else {
                downloads.download(songs)
                toast(tr("Downloading %s songs", "%1\$s şarkı indiriliyor").format(songs.size))
            }
        }
    }

    suspend fun playlistOptions(songs: List<SongItem>) =
        repository.playlistOptions(songs.map { it.id }).getOrDefault(emptyList())

    private val _playlistChanged = kotlinx.coroutines.flow.MutableSharedFlow<String>(extraBufferCapacity = 16)
    /** A playlist's songs changed (id without "VL"): open pages of it reload. */
    val playlistChanged: kotlinx.coroutines.flow.SharedFlow<String> = _playlistChanged

    private fun changed(playlistId: String) { _playlistChanged.tryEmit(playlistId.removePrefix("VL")) }

    fun addToPlaylist(playlistId: String, title: String, songs: List<SongItem>, quiet: Boolean = false, onDone: () -> Unit = {}) {
        scope.launch {
            repository.addToPlaylist(playlistId, songs.map { it.id })
                .onSuccess {
                    if (!quiet) toast(tr("Added to \u201C%s\u201D", "“%1\$s” listesine eklendi").format(title))
                    changed(playlistId)
                    onDone()
                }
                .onFailure { toast(tr("Couldn't add to playlist", "Çalma listesine eklenemedi")) }
        }
    }

    fun createPlaylist(title: String, songs: List<SongItem>, onCreated: (String) -> Unit = {}) {
        com.enes.liquidtube.data.Usage.feature("playlist_new")
        scope.launch {
            val id = repository.createPlaylist(title, songs.map { it.id }).getOrNull()
            if (id != null) {
                toast(tr("Created \u201C%s\u201D", "“%1\$s” oluşturuldu").format(title))
                onCreated(id)
            } else toast(tr("Couldn't create playlist", "Çalma listesi oluşturulamadı"))
        }
    }

    /**
     * Read a public Spotify / Apple Music playlist link and rebuild it here: each song is
     * searched on YouTube Music and the best match kept, then a new playlist is created from
     * the matches. [onProgress] runs on the main thread as it works; [onResult] gives the
     * outcome (or the failure) at the end.
     */
    fun importPlaylist(
        url: String,
        onProgress: (done: Int, total: Int, name: String) -> Unit,
        onResult: (Result<ImportOutcome>) -> Unit,
    ) {
        scope.launch {
            val source = repository.importSource(url).getOrElse { onResult(Result.failure(it)); return@launch }
            val total = source.tracks.size
            if (total == 0) { onResult(Result.failure(IllegalStateException("empty"))); return@launch }
            onProgress(0, total, source.title)
            val ids = ArrayList<String>(total)
            val missed = ArrayList<String>()
            source.tracks.forEachIndexed { i, track ->
                val query = listOf(track.title, track.artist).filter { it.isNotBlank() }.joinToString(" ")
                val match = repository.searchSongs(query).getOrNull()?.let { pickMatch(it, track) }
                if (match != null) ids.add(match.id)
                else missed.add(listOf(track.title, track.artist).filter { it.isNotBlank() }.joinToString(" — "))
                onProgress(i + 1, total, source.title)
            }
            val name = source.title.ifBlank { tr("Imported Playlist", "İçe Aktarılan Liste") }
            val playlistId = if (ids.isNotEmpty()) repository.createPlaylist(name, ids).getOrNull() else null
            onResult(Result.success(ImportOutcome(playlistId, name, ids.size, total, missed)))
        }
    }

    /** The YouTube Music result that best matches an imported track, or null if none is close. */
    private fun pickMatch(results: List<SongItem>, track: com.enes.innertube.ImportedTrack): SongItem? {
        if (results.isEmpty()) return null
        fun tokens(s: String) = com.enes.liquidtube.data.FuzzySearch.normalize(s).split(' ').filter { it.isNotBlank() }.toSet()
        val wantTitle = tokens(track.title)
        val wantArtist = tokens(track.artist)
        if (wantTitle.isEmpty()) return results.first()
        val best = results.maxBy { r ->
            val titleHit = (tokens(r.title) intersect wantTitle).size
            val artistHit = (tokens(r.artists) intersect wantArtist).size
            titleHit * 2 + artistHit
        }
        // Keep it only if it shares at least one title word, so a failed search doesn't add a wrong song.
        return best.takeIf { (tokens(it.title) intersect wantTitle).isNotEmpty() }
    }

    fun removeFromPlaylist(playlistId: String, song: SongItem, onDone: () -> Unit) {
        val setId = song.setVideoId ?: return toast(tr("Can't remove this song", "Bu şarkı kaldırılamıyor"))
        scope.launch {
            repository.removeFromPlaylist(playlistId, song.id, setId)
                .onSuccess { toast(tr("Removed", "Kaldırıldı")); changed(playlistId); onDone() }
                .onFailure { toast(tr("Couldn't remove song", "Şarkı kaldırılamadı")) }
        }
    }

    fun renamePlaylist(playlistId: String, name: String, onDone: () -> Unit) {
        scope.launch {
            repository.renamePlaylist(playlistId, name)
                .onSuccess { onDone() }
                .onFailure { toast(tr("Couldn't rename playlist", "Çalma listesi yeniden adlandırılamadı")) }
        }
    }

    fun setPlaylistPrivacy(playlistId: String, privacy: String, onDone: () -> Unit) {
        scope.launch {
            repository.setPlaylistPrivacy(playlistId, privacy)
                .onSuccess {
                    toast(when (privacy) {
                        "PUBLIC" -> tr("Playlist is now public", "Çalma listesi artık herkese açık")
                        "UNLISTED" -> tr("Playlist is now unlisted", "Çalma listesi artık liste dışı")
                        else -> tr("Playlist is now private", "Çalma listesi artık özel")
                    })
                    onDone()
                }
                .onFailure { toast(tr("Couldn't change who can see it", "Görünürlük değiştirilemedi")) }
        }
    }

    fun deletePlaylist(playlistId: String, onDone: () -> Unit) {
        scope.launch {
            repository.deletePlaylist(playlistId)
                .onSuccess { toast(tr("Playlist deleted", "Çalma listesi silindi")); onDone() }
                .onFailure { toast(tr("Couldn't delete playlist", "Çalma listesi silinemedi")) }
        }
    }

    fun savePlaylist(playlistId: String, save: Boolean) {
        scope.launch {
            // Albums are opened by their page id (MPREb_…); the library saves their playlist (OLAK5uy_…).
            val id = if (playlistId.startsWith("MPRE")) {
                repository.browse(playlistId).getOrNull()?.playlistId
            } else playlistId
            if (id == null) {
                toast(tr("Couldn't update your library", "Kitaplığınız güncellenemedi"))
                return@launch
            }
            repository.savePlaylist(id, save)
                .onSuccess { toast(if (save) tr("Added to Library", "Kitaplığa Eklendi") else tr("Removed from Library", "Kitaplıktan Kaldırıldı")) }
                .onFailure { toast(tr("Couldn't update your library", "Kitaplığınız güncellenemedi")) }
        }
    }

    /** Follow or unfollow an artist; [onDone] gets the new state, or the old one on failure. */
    fun followArtist(channelId: String, follow: Boolean, onDone: (Boolean) -> Unit) {
        scope.launch {
            repository.subscribe(channelId, follow)
                .onSuccess { toast(if (follow) tr("Following", "Takip ediliyor") else tr("Unfollowed", "Takip bırakıldı")); onDone(follow) }
                .onFailure { toast(tr("Couldn't update following", "Takip güncellenemedi")); onDone(!follow) }
        }
    }

    fun share(title: String, url: String) {
        val send = android.content.Intent(android.content.Intent.ACTION_SEND)
            .setType("text/plain")
            .putExtra(android.content.Intent.EXTRA_SUBJECT, title)
            .putExtra(android.content.Intent.EXTRA_TEXT, url)
        context.startActivity(
            android.content.Intent.createChooser(send, tr("Share", "Paylaş")).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    /** Local favorite; when signed in, also likes/unlikes it on YouTube Music. */
    fun toggleFavorite(song: SongItem) {
        if (com.enes.liquidtube.data.RadioLive.isLive(song.id)) {
            val station = com.enes.liquidtube.data.RadioLive.stationOf(song) ?: return
            com.enes.liquidtube.data.RadioLive.toggleFavorite(station)
            return toast(if (com.enes.liquidtube.data.RadioLive.isFavorite(station.id)) tr("Station saved", "İstasyon kaydedildi") else tr("Station removed", "İstasyon kaldırıldı"))
        }
        if (com.enes.liquidtube.data.LocalMusic.isLocal(song.id)) return toast(tr("Files on this phone can’t be favorited", "Telefondaki dosyalar favorilere eklenemez"))
        com.enes.liquidtube.data.Usage.feature("favorite")
        val nowFavorite = library.favorites.value.none { it.id == song.id }
        library.toggleFavorite(song)
        pushWidget()
        favoriteChanged?.invoke()
        if (auth.isLoggedIn.value) scope.launch { repository.like(song.id, nowFavorite) }
    }

    // ------------------------------------------------------------------ state

    private fun sync(p: Player) {
        val state = p.playbackState
        _isPlaying.value = p.playWhenReady && (state == Player.STATE_READY || state == Player.STATE_BUFFERING)
        _isBuffering.value = state == Player.STATE_BUFFERING
        if (p.mediaItemCount == 0) {
            if (radioJob?.isActive != true && pending.isEmpty()) _current.value = null
            _durationMs.value = 0L
        } else {
            p.currentMediaItem?.toSong()?.let { _current.value = it }
            // Keep the last known duration while a new song's is still unknown, so the progress
            // bar doesn't flash to zero (and glitch) for a frame at a song change / crossfade.
            p.duration.takeIf { it != C.TIME_UNSET && it > 0 }?.let { _durationMs.value = it }
        }
        _positionMs.value = p.currentPosition
        _shuffle.value = p.shuffleModeEnabled || smartOrder != null
        _repeatMode.value = p.repeatMode

        val timeline = p.currentTimeline
        val next = mutableListOf<QueueEntry>()
        var i = p.currentMediaItemIndex
        if (!timeline.isEmpty && i != C.INDEX_UNSET) {
            while (next.size < 200) {
                i = timeline.getNextWindowIndex(i, Player.REPEAT_MODE_OFF, p.shuffleModeEnabled)
                if (i == C.INDEX_UNSET) break
                next += QueueEntry(i, p.getMediaItemAt(i).toSong(), p.getMediaItemAt(i).isAuto())
            }
        }
        _upNext.value = next
        val cur = p.currentMediaItemIndex
        _history.value = if (timeline.isEmpty || cur == C.INDEX_UNSET || p.shuffleModeEnabled) emptyList()
            else (maxOf(0, cur - 50) until cur).map { QueueEntry(it, p.getMediaItemAt(it).toSong()) }
        pushWidget()
    }

    /** Home screen widget + lock-screen favorite button follow the player. */
    private fun pushWidget() {
        val song = _current.value
        val fav = song != null && library.favorites.value.any { it.id == song.id }
        // The widget shows the release's square cover too; a video frame is looked up once and the widget redrawn.
        if (song != null && Covers.isVideoFrame(song.thumbnailUrl) && Covers.coverFor(song) == song.thumbnailUrl) {
            scope.launch { if (Covers.lookUp(song) != song.thumbnailUrl && _current.value?.id == song.id) pushWidget() }
        }
        com.enes.liquidtube.widget.WidgetState.update(
            context, song?.title, song?.artists, song?.let(Covers::coverFor), _isPlaying.value, fav, _shuffle.value, _repeatMode.value,
            // "From the artwork" has no one colour here: the app’s red stands in.
            com.enes.liquidtube.ui.theme.AccentPalette.getOrElse(settings.accent.value) { com.enes.liquidtube.ui.theme.AccentPalette[0] }.second.toArgb(),
        )
    }

    private fun startPositionLoop() {
        if (positionJob?.isActive == true) return
        positionJob = scope.launch {
            while (isActive) {
                controller?.let { c ->
                    if (c.connected) {
                        _positionMs.value = c.currentPosition
                        if (c.isPlaying) _current.value?.let {
                            library.listen(it, 250L)
                            com.enes.liquidtube.data.Usage.listened(250L)
                            countTowardHistory(it)
                        }
                        if (c.duration > 0) _durationMs.value = c.duration
                        if (++saveTick % 16 == 0) saveSession(c) // every ~4 seconds
                        if (c.isPlaying && saveTick % 32 == 0) keepPlace()
                        lyricsWidgetTick(c)
                    }
                }
                delay(250)
            }
        }
    }

    // ------------------------------------------------- YouTube Music history sync

    private var historySong: String? = null
    private var historyMs = 0L
    private val historyPrefs = context.getSharedPreferences("history_sync", Context.MODE_PRIVATE)

    /**
     * After 30 seconds of a song (the same rule YouTube uses), it's added to your YouTube
     * Music history, so it shows under Recently Played on your other devices. Plays
     * while offline wait and are sent when the connection is back.
     */
    private fun countTowardHistory(song: SongItem) {
        if (com.enes.liquidtube.data.LocalMusic.isLocal(song.id)) return // files and stations never go to YouTube
        if (historySong != song.id) {
            historySong = song.id
            historyMs = 0
        }
        historyMs += 250
        if (historyMs != 30_000L) return
        if (!auth.isLoggedIn.value) return
        val queued = (historyPrefs.getString("pending", "").orEmpty().split(',').filter { it.isNotBlank() } + song.id).takeLast(100)
        historyPrefs.edit().putString("pending", queued.joinToString(",")).apply()
        flushHistory()
    }

    private var historyJob: Job? = null

    private fun flushHistory() {
        if (historyJob?.isActive == true || !network.online.value) return
        historyJob = scope.launch {
            while (true) {
                val queued = historyPrefs.getString("pending", "").orEmpty().split(',').filter { it.isNotBlank() }
                val id = queued.firstOrNull() ?: break
                val ok = repository.reportPlayback(id)
                if (!ok && !network.online.value) break // try again when back online
                historyPrefs.edit().putString("pending", queued.drop(1).joinToString(",")).apply()
                if (ok) Log.i(TAG, "Added to YouTube Music history: $id")
                _accountHistoryStale = true
            }
        }
    }

    @Volatile private var _accountHistoryStale = true
    private val _accountHistory = MutableStateFlow<List<SongItem>?>(null)
    /** Recently Played from YouTube Music: every device (null until loaded). */
    val accountHistory: StateFlow<List<SongItem>?> = _accountHistory.asStateFlow()

    fun refreshAccountHistory() {
        if (!auth.isLoggedIn.value) return
        scope.launch {
            repository.history().onSuccess {
                _accountHistory.value = it
                _accountHistoryStale = false
            }
        }
    }

    // ------------------------------------------------------------- lyrics widget

    private var widgetLyricsFor: String? = null
    private var widgetLyrics: com.enes.innertube.models.Lyrics? = null
    private var widgetLyricsJob: Job? = null

    /** Keeps the home screen lyrics widget on the line being sung (only if one is placed). */
    private fun lyricsWidgetTick(c: Player) {
        val widget = com.enes.liquidtube.widget.LyricsWidgetState
        val onWidget = widget.installed(context)
        val onLockScreen = settings.lockScreenLyrics.value
        if (!onWidget && !onLockScreen) {
            LockScreenLyrics.publish(null)
            return
        }
        val song = _current.value
        if (song == null) {
            if (onWidget) widget.update(context, null, null, null, null, "", tr("Play a song to see its lyrics here", "Sözlerini burada görmek için bir şarkı çalın"), "", null, false)
            LockScreenLyrics.publish(null)
            return
        }
        if (widgetLyricsFor != song.id) {
            widgetLyricsFor = song.id
            widgetLyrics = null
            widgetLyricsJob?.cancel()
            widgetLyricsJob = scope.launch { widgetLyrics = repository.lyrics(song, c.duration.coerceAtLeast(0L)) }
        }
        val lyrics = widgetLyrics
        val synced = lyrics?.synced
        val pos = c.currentPosition + 250
        var key: Any? = song.id
        var progress: Float? = null
        var next2 = "" // the lines after next, for the roomier 4x3 / 4x4 lyrics widget
        var next3 = ""
        val (prev, line, next) = when {
            synced != null && synced.isNotEmpty() -> {
                val i = synced.indexOfLast { it.timeMs <= pos }
                key = song.id to i
                next2 = synced.getOrNull(i + 2)?.text.orEmpty()
                next3 = synced.getOrNull(i + 3)?.text.orEmpty()
                if (i < 0) Triple("", "♪", synced.first().text)
                else {
                    // How far into the line we are, for the word-by-word fill: the line
                    // lasts until the next one starts (or ~5 s for the last).
                    val start = synced[i].timeMs
                    val end = synced.getOrNull(i + 1)?.timeMs ?: (start + 5_000)
                    val singing = (end - start).coerceAtMost(8_000).coerceAtLeast(500)
                    progress = ((pos - start).toFloat() / (singing * 0.85f)).coerceIn(0f, 1f)
                    Triple(
                        synced.getOrNull(i - 1)?.text.orEmpty(),
                        synced[i].text.ifBlank { "♪" },
                        synced.getOrNull(i + 1)?.text.orEmpty(),
                    )
                }
            }
            lyrics?.plain != null -> {
                val lines = lyrics.plain.orEmpty().lines().filter { it.isNotBlank() }
                next2 = lines.getOrNull(2).orEmpty()
                next3 = lines.getOrNull(3).orEmpty()
                Triple("", lines.firstOrNull().orEmpty(), lines.getOrNull(1).orEmpty())
            }
            widgetLyricsJob?.isActive == true -> Triple("", "…", "")
            else -> Triple("", tr("No lyrics for this song", "Bu şarkının sözleri yok"), "")
        }
        val fav = library.favorites.value.any { it.id == song.id }
        if (onWidget) widget.update(context, song.title, song.artists, Covers.coverFor(song), key, prev, line, next, progress, c.isPlaying, fav, next2, next3)
        // Lock screen: only real sung lines (intros and gaps show the artist as usual).
        LockScreenLyrics.publish(
            if (onLockScreen && synced != null && line.isNotBlank() && line != "♪" && pos >= (synced.firstOrNull()?.timeMs ?: 0L)) "♪ $line" else null,
        )
    }

    /** Set by the playback service to refresh the lock-screen ★ button. */
    @Volatile var favoriteChanged: (() -> Unit)? = null

    fun isFavorite(id: String) = library.favorites.value.any { it.id == id }

    /** Playable without a connection: downloaded, or fully in the listening cache. */
    fun isOffline(song: SongItem) = downloads.downloads.value[song.id]?.isDone == true || playCache.isCached(song.id)

    internal companion object {
        const val TAG = "LiquidTube"
        const val KEY_PAUSED_AT = "paused_at"
        /** Outputs you listen on: headphones, Bluetooth audio (incl. cars), USB headsets. */
        val LISTENING_DEVICES = setOf(
            android.media.AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
            android.media.AudioDeviceInfo.TYPE_WIRED_HEADSET,
            android.media.AudioDeviceInfo.TYPE_AUX_LINE,
            android.media.AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
            android.media.AudioDeviceInfo.TYPE_USB_HEADSET,
            android.media.AudioDeviceInfo.TYPE_BLE_HEADSET,
            android.media.AudioDeviceInfo.TYPE_BLE_SPEAKER,
        )
        /** Playback errors that mean "couldn't reach the server". */
        val NETWORK_ERRORS = setOf(
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
            PlaybackException.ERROR_CODE_IO_UNSPECIFIED,
        )
        const val KEY_QUEUE = "queue"
        const val KEY_QUEUE_FLAGS = "queue_flags"
        const val KEY_INDEX = "index"
        const val KEY_POSITION = "position"
        const val KEY_SHUFFLE = "shuffle"
        const val KEY_REPEAT = "repeat"
        const val KEY_DURATION = "duration"
        const val KEY_AUTO = "auto"
        const val KEY_ALBUM = "album"
        const val KEY_ARTIST_ID = "artistId"
        const val KEY_ALBUM_ID = "albumId"
        const val KEY_ADDED_BY = "addedBy"
        const val KEY_EPISODE = "episode"
        const val KEY_PICKED = "picked"

        fun SongItem.toMediaItem(): MediaItem {
            if (!episode) AudioTwins.hint(this)
            return MediaItem.Builder()
                .setMediaId(id)
                .setUri(PlaybackService.placeholderUri(id))
                .also { if (com.enes.liquidtube.data.RadioLive.isLive(id) && com.enes.liquidtube.data.RadioLive.isHls(id)) it.setMimeType(androidx.media3.common.MimeTypes.APPLICATION_M3U8) }
                .setCustomCacheKey(id)
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(title)
                        .setArtist(artists)
                        .setAlbumTitle(album)
                        .setArtworkUri(thumbnailUrl?.toUri())
                        .setExtras(Bundle().apply {
                            putString(KEY_DURATION, durationText)
                            putString(KEY_ALBUM, album)
                            putString(KEY_ARTIST_ID, artistId)
                            putString(KEY_ALBUM_ID, albumId)
                            putString(KEY_ADDED_BY, addedBy)
                            if (episode) putBoolean(KEY_EPISODE, true)
                        })
                        .build()
                )
                .build()
        }

        /** A queue entry the automatic queue added (radio, similar songs), as opposed to one somebody picked. */
        fun SongItem.toAutoMediaItem(): MediaItem {
            val item = toMediaItem()
            val extras = Bundle(item.mediaMetadata.extras ?: Bundle()).apply { putBoolean(KEY_AUTO, true) }
            return item.buildUpon().setMediaMetadata(item.mediaMetadata.buildUpon().setExtras(extras).build()).build()
        }

        fun MediaItem.isAuto(): Boolean = mediaMetadata.extras?.getBoolean(KEY_AUTO) == true

        /** A queue entry somebody picked (Play Next, Add to Queue, a party guest's add), not one of the playlist it started with. */
        fun SongItem.toPickedMediaItem(): MediaItem {
            val item = toMediaItem()
            val extras = Bundle(item.mediaMetadata.extras ?: Bundle()).apply { putBoolean(KEY_PICKED, true) }
            return item.buildUpon().setMediaMetadata(item.mediaMetadata.buildUpon().setExtras(extras).build()).build()
        }

        fun MediaItem.isPicked(): Boolean = mediaMetadata.extras?.getBoolean(KEY_PICKED) == true || mediaMetadata.extras?.getString(KEY_ADDED_BY) != null

        fun MediaItem.toSong(): SongItem {
            val m = mediaMetadata
            return SongItem(
                id = mediaId,
                title = m.title?.toString() ?: "Unknown",
                artists = m.artist?.toString() ?: "Unknown Artist",
                album = m.albumTitle?.toString() ?: m.extras?.getString(KEY_ALBUM),
                durationText = m.extras?.getString(KEY_DURATION),
                thumbnailUrl = m.artworkUri?.toString(),
                artistId = m.extras?.getString(KEY_ARTIST_ID),
                albumId = m.extras?.getString(KEY_ALBUM_ID),
                addedBy = m.extras?.getString(KEY_ADDED_BY),
                episode = m.extras?.getBoolean(KEY_EPISODE) == true,
            )
        }
    }
}

/** The result of importing a Spotify / Apple Music playlist link. */
data class ImportOutcome(
    /** The created YouTube Music playlist id (without the "VL" browse prefix), or null if nothing matched. */
    val playlistId: String?,
    val name: String,
    val matched: Int,
    val total: Int,
    /** "Title — Artist" for each source track no match was found for. */
    val missed: List<String>,
)

package com.enes.liquidtube.playback

import android.app.PendingIntent
import android.content.Intent
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaLibraryService.LibraryParams
import androidx.media3.session.MediaLibraryService.MediaLibrarySession
import com.enes.liquidtube.MainActivity
import com.enes.liquidtube.download.DownloadUtil
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Media3 playback service. Background play, notification, lockscreen and
 * Bluetooth controls come from MediaSessionService.
 *
 * Data path: CacheDataSource (downloaded songs, keyed by videoId) → on a miss,
 * StreamResolver turns the placeholder URI into a fresh googlevideo URL.
 */
@OptIn(UnstableApi::class)
@AndroidEntryPoint
class PlaybackService : androidx.media3.session.MediaLibraryService() {

    @Inject lateinit var resolver: StreamResolver
    @Inject lateinit var downloads: DownloadUtil
    @Inject lateinit var settings: com.enes.liquidtube.data.SettingsStore
    @Inject lateinit var connection: PlayerConnection
    @Inject lateinit var playCache: com.enes.liquidtube.download.PlaybackCache
    @Inject lateinit var quality: com.enes.liquidtube.premium.QualityStore

    private val fx = AudioFx()
    private var skipAssist: SkipAssist? = null
    private var preloader: NextPreloader? = null
    private lateinit var preloadSource: CacheDataSource.Factory
    @Inject lateinit var network: com.enes.liquidtube.data.NetworkMonitor
    private val serviceScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Main + kotlinx.coroutines.SupervisorJob())

    /** EQ preset + Sound Check gain for whatever is playing now. */
    private fun applyFx(player: Player) {
        val id = player.currentMediaItem?.mediaId
        val gain = if (settings.soundCheck.value && id != null) AudioFx.soundCheckGain(quality.loudness(id)) else 0f
        fx.set(settings.eqPreset.value, gain)
    }

    private var mediaSession: MediaLibrarySession? = null
    @Inject lateinit var repository: com.enes.liquidtube.data.MusicRepository
    @Inject lateinit var libraryStore: com.enes.liquidtube.data.LibraryStore
    private val car by lazy { CarLibrary(repository, libraryStore, downloads, playCache, serviceScope) }
    private lateinit var sourceFactory: DefaultMediaSourceFactory
    private var retryId: String? = null
    private var retries = 0

    override fun onCreate() {
        super.onCreate()

        val keyFactory = androidx.media3.datasource.cache.CacheKeyFactory { spec ->
            spec.uri.getQueryParameter("v") ?: spec.key ?: spec.uri.toString()
        }
        // Listening cache: everything you stream is saved as it plays (LRU, size in Settings).
        val listeningFactory = CacheDataSource.Factory()
            .setCache(playCache.cache)
            .setUpstreamDataSourceFactory(resolver.dataSourceFactory)
            .setCacheKeyFactory(keyFactory)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
        // Downloads first (read-only), then the listening cache, then the network.
        val dataSourceFactory = CacheDataSource.Factory()
            .setCache(downloads.cache)
            .setUpstreamDataSourceFactory(listeningFactory)
            .setCacheWriteDataSinkFactory(null) // read-only: only downloads write
            .setCacheKeyFactory(keyFactory)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)

        preloadSource = listeningFactory
        // Files on the phone are read directly; everything else goes through the caches.
        sourceFactory = DefaultMediaSourceFactory(androidx.media3.datasource.DefaultDataSource.Factory(this, LiveAwareDataSource.Factory(dataSourceFactory)))
        // Same audio output as usual, plus a listener that notices silence.
        val silence = SilenceDetector()
        val renderers = object : androidx.media3.exoplayer.DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: android.content.Context, enableFloatOutput: Boolean, enableAudioTrackPlaybackParams: Boolean,
            ): androidx.media3.exoplayer.audio.AudioSink = androidx.media3.exoplayer.audio.DefaultAudioSink.Builder(context)
                .setEnableFloatOutput(enableFloatOutput)
                .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                .setAudioProcessors(arrayOf(androidx.media3.exoplayer.audio.TeeAudioProcessor(silence)))
                .build()
        }
        val player = ExoPlayer.Builder(this, renderers)
            .setMediaSourceFactory(sourceFactory)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .setUsage(C.USAGE_MEDIA)
                    .build(),
                /* handleAudioFocus = */ true,
            )
            // We handle "becoming noisy" ourselves (see noisyReceiver) so a flaky USB/AUX
            // adapter that blips the audio output for a moment doesn't bounce playback.
            .setHandleAudioBecomingNoisy(false)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()

        player.addListener(RecoveryListener(player))
        registerNoisyHandling(player)
        fx.attach(player.audioSessionId)
        player.addListener(object : Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) { fx.attach(audioSessionId); applyFx(player) }
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) = applyFx(player)
        })
        serviceScope.launch {
            kotlinx.coroutines.flow.combine(settings.eqPreset, settings.soundCheck) { _, _ -> }.collect { applyFx(player) }
        }
        startCrossfade(player)
        preloader = NextPreloader(
            player, preloadSource, resolver, serviceScope,
            isSaved = { com.enes.liquidtube.data.LocalMusic.isLocal(it) || downloads.downloads.value[it]?.isDone == true || playCache.isCached(it) },
            wholeSong = { network.isUnmetered() && !settings.dataSaver.value },
            evict = playCache::evict,
            onSaved = playCache::refresh,
        ).also { player.addListener(it) }
        skipAssist = SkipAssist(
            { mediaSession?.player }, player, silence, repository, serviceScope,
            auto = { settings.autoSkip.value },
            excluded = { it in settings.noSkipSongs.value },
            onAutoSkip = connection::announceSkip,
            sponsors = { settings.skipSponsors.value },
        ).also { it.start() }

        val openApp = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        // The session sees the player through the lock-screen lyrics layer.
        val sessionPlayer = LyricsMetadataPlayer(player)
        localPlayer = player
        localSessionPlayer = sessionPlayer
        LockScreenLyrics.player = sessionPlayer
        mediaSession = MediaLibrarySession.Builder(this, sessionPlayer, SessionCallback())
            .setSessionActivity(openApp)
            .build()
        // Lock screen / notification: a ★ button next to the transport controls.
        player.addListener(object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                refreshFavoriteButton()
                playCache.refresh() // the song that just finished is now complete in the cache
            }

            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_ENDED || state == Player.STATE_READY) playCache.refresh()
            }
        })
        connection.favoriteChanged = { handler.post { refreshFavoriteButton() } }
        refreshFavoriteButton()
        runCatching { setUpCast(player, dataSourceFactory) }.onFailure { Log.w(TAG, "Cast setup failed", it) }
    }

    // ------------------------------------------------------------- cast (beta)

    private lateinit var localPlayer: ExoPlayer
    private lateinit var localSessionPlayer: LyricsMetadataPlayer
    private var castPlayer: androidx.media3.cast.CastPlayer? = null
    private var castSessionPlayer: LyricsMetadataPlayer? = null
    private var castServer: com.enes.liquidtube.playback.cast.CastServer? = null

    /** What the speaker was playing, kept up to date: the queue comes back to the phone from it. */
    private var castQueue: List<MediaItem> = emptyList()
    private var castIndex = 0
    private var castPosition = 0L
    private var castPlaying = false

    private fun setUpCast(local: ExoPlayer, dataSources: androidx.media3.datasource.DataSource.Factory) {
        val castContext = com.enes.liquidtube.playback.cast.Cast.castContext(this) ?: return
        val server = com.enes.liquidtube.playback.cast.CastServer(dataSources)
        castServer = server
        val cp = androidx.media3.cast.CastPlayer(castContext, com.enes.liquidtube.playback.cast.CastItemConverter(server))
        castPlayer = cp
        cp.addListener(object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) = refreshFavoriteButton()
        })
        cp.setSessionAvailabilityListener(object : androidx.media3.cast.SessionAvailabilityListener {
            override fun onCastSessionAvailable() = toCast(local, cp, server)
            override fun onCastSessionUnavailable() = toPhone(local, cp, server)
        })
        com.enes.liquidtube.playback.cast.Cast.startDiscovery(this)
        if (cp.isCastSessionAvailable) toCast(local, cp, server)
    }

    private fun castDeviceName(): String? =
        com.enes.liquidtube.playback.cast.Cast.castContext(this)?.sessionManager?.currentCastSession?.castDevice?.friendlyName

    private fun toCast(local: ExoPlayer, cp: androidx.media3.cast.CastPlayer, server: com.enes.liquidtube.playback.cast.CastServer) {
        server.start()
        if (com.enes.liquidtube.playback.cast.CastServer.lanAddress() == null) {
            android.widget.Toast.makeText(this, com.enes.liquidtube.ui.theme.tr("Connect to Wi-Fi to cast", "Yayınlamak için Wi-Fi'a bağlanın"), android.widget.Toast.LENGTH_LONG).show()
        }
        releaseTail()
        val count = local.mediaItemCount
        if (count > 0) {
            // A window around the current song: a speaker takes a limited queue in one go.
            val index = local.currentMediaItemIndex.coerceIn(0, count - 1)
            val from = (index - 5).coerceAtLeast(0)
            val to = (index + 80).coerceAtMost(count)
            val items = (from until to).map { local.getMediaItemAt(it) }
            cp.repeatMode = local.repeatMode
            cp.setMediaItems(items, index - from, local.currentPosition.coerceAtLeast(0))
            cp.playWhenReady = local.playWhenReady
            cp.prepare()
        }
        local.pause()
        val wrapper = castSessionPlayer ?: LyricsMetadataPlayer(cp).also { castSessionPlayer = it }
        LockScreenLyrics.player = wrapper
        mediaSession?.player = wrapper
        com.enes.liquidtube.playback.cast.Cast.sessionStarted(castDeviceName())
        Log.i(TAG, "Cast: playing on ${castDeviceName()}")
        handler.removeCallbacks(castTick)
        handler.post(castTick)
    }

    private val castTick = object : Runnable {
        override fun run() {
            val cp = castPlayer ?: return
            if (!cp.isCastSessionAvailable) return
            if (cp.mediaItemCount > 0) {
                castQueue = (0 until cp.mediaItemCount).map { cp.getMediaItemAt(it) }
                castIndex = cp.currentMediaItemIndex
                castPosition = cp.currentPosition
                castPlaying = cp.playWhenReady
            }
            handler.postDelayed(this, 1000)
        }
    }

    private fun toPhone(local: ExoPlayer, cp: androidx.media3.cast.CastPlayer, server: com.enes.liquidtube.playback.cast.CastServer) {
        handler.removeCallbacks(castTick)
        val items = if (cp.mediaItemCount > 0) (0 until cp.mediaItemCount).map { cp.getMediaItemAt(it) } else castQueue
        val index = if (cp.mediaItemCount > 0) cp.currentMediaItemIndex else castIndex
        val position = if (cp.mediaItemCount > 0) cp.currentPosition else castPosition
        if (items.isNotEmpty()) {
            local.setMediaItems(items, index.coerceIn(0, items.size - 1), position.coerceAtLeast(0))
            local.repeatMode = cp.repeatMode
            local.prepare()
        }
        // Like other music apps: when the speaker goes away, the phone waits paused.
        local.playWhenReady = false
        LockScreenLyrics.player = localSessionPlayer
        mediaSession?.player = localSessionPlayer
        server.stop()
        castQueue = emptyList()
        com.enes.liquidtube.playback.cast.Cast.sessionEnded()
        Log.i(TAG, "Cast: back on the phone (${items.size} songs)")
    }

    /** Re-resolves once on failure (e.g. expired URL → 403), then skips the track. */
    private inner class RecoveryListener(private val player: ExoPlayer) : Player.Listener {
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            retryId = null
            retries = 0
        }

        override fun onPlayerError(error: PlaybackException) {
            val id = player.currentMediaItem?.mediaId
            val http = generateSequence<Throwable>(error) { it.cause }
                .filterIsInstance<HttpDataSource.InvalidResponseCodeException>()
                .firstOrNull()
            Log.e(TAG, "Playback error on $id: ${error.errorCodeName} http=${http?.responseCode}", error)
            if (id != null) {
                resolver.invalidate(id)
                // A song that only half-streamed (e.g. a connection blip during a Premium
                // stream) leaves a partial in the listening cache. On the next attempt the
                // Premium URL may be dead and it falls back to a different format, so the
                // cached seconds play and then the rest won't decode — it skips every time.
                // Drop the partial (a finished download or fully-cached song is untouched)
                // so the retry re-streams it in one consistent format.
                if (!playCache.isCached(id)) playCache.evict(id)

                // Premium stream died mid-song: don't skip. Fall back to the regular stream
                // and carry on from the same spot. prepare() keeps the current position, and
                // demoting Premium for this song makes the re-resolve pick the stable stream.
                if (quality.isPremium(id)) {
                    resolver.demotePremium(id)
                    Log.i(TAG, "Premium failed on $id — continuing on the regular stream")
                    retryId = id
                    retries = 0
                    player.prepare()
                    player.play()
                    return
                }
            }

            if (retryId != id) {
                retryId = id
                retries = 0
            }
            if (retries < 1) {
                retries++
                player.prepare()
                player.play()
            } else if (player.hasNextMediaItem()) {
                player.seekToNextMediaItem()
                player.prepare()
                player.play()
            }
        }
    }

    // ------------------------------------------------------- lock-screen favorite

    private val favoriteCommand = androidx.media3.session.SessionCommand(ACTION_FAVORITE, android.os.Bundle.EMPTY)

    private fun refreshFavoriteButton() {
        val session = mediaSession ?: return
        val id = session.player.currentMediaItem?.mediaId
        val fav = id != null && connection.isFavorite(id)
        val button = androidx.media3.session.CommandButton.Builder()
            .setDisplayName(if (fav) "Unfavorite" else "Favorite")
            .setIconResId(if (fav) com.enes.liquidtube.R.drawable.ic_w_star else com.enes.liquidtube.R.drawable.ic_w_star_outline)
            .setSessionCommand(favoriteCommand)
            .build()
        session.setCustomLayout(com.google.common.collect.ImmutableList.of(button))
    }

    /** Session callbacks: the lock-screen ★, plus the browsable library for Android Auto. */
    private inner class SessionCallback : MediaLibrarySession.Callback {
        override fun onGetLibraryRoot(session: MediaLibrarySession, browser: MediaSession.ControllerInfo, params: LibraryParams?) =
            car.root(params)

        override fun onGetChildren(
            session: MediaLibrarySession, browser: MediaSession.ControllerInfo, parentId: String, page: Int, pageSize: Int, params: LibraryParams?,
        ) = car.children(parentId, params)

        override fun onGetItem(session: MediaLibrarySession, browser: MediaSession.ControllerInfo, mediaId: String) = car.item(mediaId)

        override fun onSearch(session: MediaLibrarySession, browser: MediaSession.ControllerInfo, query: String, params: LibraryParams?) =
            car.search(session, browser, query, params)

        override fun onGetSearchResult(
            session: MediaLibrarySession, browser: MediaSession.ControllerInfo, query: String, page: Int, pageSize: Int, params: LibraryParams?,
        ) = car.searchResult(query, page, pageSize, params)

        override fun onAddMediaItems(
            mediaSession: MediaSession, controller: MediaSession.ControllerInfo, mediaItems: MutableList<MediaItem>,
        ): com.google.common.util.concurrent.ListenableFuture<MutableList<MediaItem>> =
            com.google.common.util.concurrent.Futures.immediateFuture(mediaItems.map(car::complete).toMutableList())

        override fun onSetMediaItems(
            mediaSession: MediaSession, controller: MediaSession.ControllerInfo, mediaItems: MutableList<MediaItem>, startIndex: Int, startPositionMs: Long,
        ) = car.resolve(mediaItems, startIndex, startPositionMs)

        override fun onConnect(session: MediaSession, controller: MediaSession.ControllerInfo): MediaSession.ConnectionResult {
            val commands = MediaSession.ConnectionResult.DEFAULT_SESSION_AND_LIBRARY_COMMANDS.buildUpon().add(favoriteCommand).build()
            return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                .setAvailableSessionCommands(commands)
                .build()
        }

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: androidx.media3.session.SessionCommand,
            args: android.os.Bundle,
        ): com.google.common.util.concurrent.ListenableFuture<androidx.media3.session.SessionResult> {
            if (customCommand.customAction == ACTION_FAVORITE) {
                session.player.currentMediaItem?.let { item ->
                    with(PlayerConnection) { connection.toggleFavorite(item.toSong()) }
                }
                refreshFavoriteButton()
            }
            return com.google.common.util.concurrent.Futures.immediateFuture(
                androidx.media3.session.SessionResult(androidx.media3.session.SessionResult.RESULT_SUCCESS),
            )
        }
    }

    // -------------------------------------------- output changes (becoming noisy)

    private var noisyPlayer: ExoPlayer? = null

    /** Runs a beat after the output blipped: pause only if it's really gone. */
    private val noisyPauseCheck = Runnable {
        val p = noisyPlayer ?: return@Runnable
        if (hasListeningOutput()) return@Runnable      // came right back — a blip, keep playing
        if (p.playWhenReady) {
            Log.i(TAG, "Audio output gone — pausing")
            p.pause()
        }
    }

    private val noisyReceiver = object : android.content.BroadcastReceiver() {
        override fun onReceive(context: android.content.Context?, intent: Intent?) {
            if (intent?.action != android.media.AudioManager.ACTION_AUDIO_BECOMING_NOISY) return
            // A cheap USB-C/AUX adapter re-announces its output every so often. Pausing on
            // each blip fought ExoPlayer's resume into a play/pause loop. So don't pause
            // instantly: wait briefly and pause only if the output is still gone (a real
            // unplug), not if the adapter reconnects a moment later.
            handler.removeCallbacks(noisyPauseCheck)
            handler.postDelayed(noisyPauseCheck, NOISY_GRACE_MS)
        }
    }

    private fun registerNoisyHandling(player: ExoPlayer) {
        noisyPlayer = player
        androidx.core.content.ContextCompat.registerReceiver(
            this, noisyReceiver,
            android.content.IntentFilter(android.media.AudioManager.ACTION_AUDIO_BECOMING_NOISY),
            androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        // One line per automatic play/pause with the cause — a flaky-adapter loop stands out.
        player.addListener(object : Player.Listener {
            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                Log.i(TAG, "playWhenReady=$playWhenReady (${reasonName(reason)}) output=${if (hasListeningOutput()) "device" else "speaker"}")
            }
        })
    }

    /** A real listening output — wired, USB/AUX, Bluetooth or a dock — is connected right now. */
    private fun hasListeningOutput(): Boolean {
        val audio = getSystemService(android.media.AudioManager::class.java) ?: return false
        return runCatching {
            audio.getDevices(android.media.AudioManager.GET_DEVICES_OUTPUTS).any { it.type in LISTENING_OUTPUTS }
        }.getOrDefault(false)
    }

    private fun reasonName(reason: Int): String = when (reason) {
        Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST -> "USER"
        Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS -> "FOCUS_LOSS"
        Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_BECOMING_NOISY -> "BECOMING_NOISY"
        Player.PLAY_WHEN_READY_CHANGE_REASON_REMOTE -> "REMOTE"
        Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM -> "END_OF_ITEM"
        else -> "reason$reason"
    }

    // ------------------------------------------------------------- crossfade

    private val handler = android.os.Handler(android.os.Looper.getMainLooper())

    /**
     * Real crossfade (AutoMix-style): near the end of a song a second "tail" player picks
     * up its last seconds and fades them out, while the session's player has already
     * moved on to the next song and fades it in, so the two overlap. Off (0) leaves
     * ExoPlayer's gapless playback untouched.
     */
    private var tail: ExoPlayer? = null
    private var tailStartMs = -1L          // position in the ending song where the overlap starts
    private var tailWarmStart = -1L        // slightly before that, where the muted warm-up begins
    private var tailWarmed = false         // the tail is already playing (muted) and warm
    private var swapAt = 0L                // uptime when the tail started taking over from the main player; 0 = none
    private var waitingNew = false         // the main player has moved on and is still starting the next song
    private var waitingSince = 0L
    private var handoffAt = 0L             // uptime when the next song became audible and the fade began; 0 = none
    private var fadeLen = 1L               // how long that fade lasts
    private var ourTransition = false
    private var lastDriftFix = 0L         // uptime of the last tail realignment
    private var softStartAt = 0L           // manual skips fade in briefly

    private fun startCrossfade(player: ExoPlayer) {
        player.addListener(object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                if (ourTransition) { ourTransition = false; return }
                // Any other change (skip, new queue) cancels an overlap in progress.
                releaseTail()
                if (settings.crossfadeSeconds.value > 0 && reason != Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) {
                    softStartAt = android.os.SystemClock.uptimeMillis()
                    player.volume = 0f
                } else {
                    player.volume = 1f
                }
            }

            // Follow the user's pause/resume, not "isPlaying": when the main player jumps to the
            // next song it buffers for a moment (isPlaying=false), and pausing the tail then
            // is exactly the little stop you'd hear in the middle of the crossfade.
            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                val t = tail ?: return
                if (handoffAt > 0 || tailWarmed) { if (playWhenReady) t.play() else t.pause() }
            }
        })

        val tick = object : Runnable {
            override fun run() {
                runCatching { crossfadeTick(player) }.onFailure { Log.w(TAG, "crossfade", it); releaseTail(); player.volume = 1f }
                // Finer steps while two players are in play: a 40 ms volume step is audible as a flutter.
                handler.postDelayed(this, if (tail != null) 16 else 40)
            }
        }
        handler.post(tick)
    }

    private fun crossfadeTick(player: ExoPlayer) {
        val episode = player.currentMediaItem?.mediaMetadata?.extras?.getBoolean(PlayerConnection.KEY_EPISODE) == true
        val fade = if (episode) 0L else settings.crossfadeSeconds.value * 1000L
        val now = android.os.SystemClock.uptimeMillis()
        val curve = { x: Float -> kotlin.math.sin(x.coerceIn(0f, 1f) * (Math.PI / 2)).toFloat() }

        // 0. The tail is taking over the ending from the main player: a very short equal-power
        //    swap of two copies of the same audio (already lined up), so nothing jumps. Only then
        //    does the main player move on to the next song.
        if (swapAt > 0) {
            val x = (now - swapAt).toFloat() / SWAP_MS
            tail?.volume = curve(x)
            player.volume = curve(1f - x)
            if (x >= 1f) {
                swapAt = 0
                ourTransition = true
                player.volume = 0f
                player.seekToNextMediaItem()
                waitingNew = true
                waitingSince = now
            }
            return
        }
        // 1. The next song is starting (silently). The ending keeps playing at full volume
        //    meanwhile; the fade only begins once the new song is really audible, so a slow
        //    start never leaves a hole between the two.
        if (waitingNew) {
            val t = tail
            if (t == null) { waitingNew = false; softStartAt = now; return }
            if (player.isPlaying) {
                val left = if (t.duration == C.TIME_UNSET) fade else (t.duration - t.currentPosition)
                fadeLen = left.coerceIn(MIN_FADE_MS, fade.coerceAtLeast(MIN_FADE_MS))
                handoffAt = now
                waitingNew = false
                Log.i(TAG, "Crossfade: next song audible after ${now - waitingSince}ms, fading over ${fadeLen}ms")
            } else if (t.playbackState == Player.STATE_ENDED || now - waitingSince > 5_000) {
                // The next song didn't come in time: let it in gently on its own.
                releaseTail()
                softStartAt = now
            }
            return
        }
        // 1b. An overlap in progress: tail fades out, the new song fades in.
        if (handoffAt > 0) {
            val t = (now - handoffAt).toFloat() / fadeLen
            tail?.volume = curve(1f - t)
            player.volume = curve(t)
            if (t >= 1f) { releaseTail(); player.volume = 1f }
            return
        }
        // 2. Soft start after a manual skip.
        if (softStartAt > 0) {
            val t = (now - softStartAt) / 450f
            player.volume = curve(t)
            if (t >= 1f) softStartAt = 0
        }
        if (fade <= 0 || !player.isPlaying) return

        val duration = player.duration
        if (duration == C.TIME_UNSET || duration < fade * 3) return
        if (!player.hasNextMediaItem() || player.repeatMode == Player.REPEAT_MODE_ONE) return
        val pos = player.currentPosition
        val start = duration - fade

        // 3. Well before the overlap, get the tail ready at the overlap point. The lead is
        //    generous so a streaming tail has time to buffer and be READY by the handoff;
        //    a tail that loads late is the main cause of a missing or abrupt crossfade.
        if (tail == null && pos >= start - 8000 && pos < start) {
            val item = player.currentMediaItem ?: return
            tailStartMs = start
            // Prepared a touch before the overlap so the warm-up can start aligned with the
            // main player (it plays the same stretch) rather than a seek-back later.
            // Long enough that the muted tail can be nudged into sync before it matters.
            tailWarmStart = (start - 3000).coerceAtLeast(0L)
            tail = ExoPlayer.Builder(this)
                .setMediaSourceFactory(sourceFactory)
                .setAudioAttributes(
                    AudioAttributes.Builder().setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).setUsage(C.USAGE_MEDIA).build(),
                    false,
                )
                .build().apply {
                    setMediaItem(item, tailWarmStart)
                    volume = 0f
                    playWhenReady = false
                    prepare()
                }
            Log.i(TAG, "Crossfade: preparing tail at ${tailWarmStart}ms of ${item.mediaId}")
        }

        // 3b. Just before the overlap, start the tail muted and (near-)aligned so its audio
        //     pipeline is already running. Taking it over at the handoff is then a volume
        //     flip, not an AudioTrack cold start — which is what caused the little cut-off.
        val warm = tail
        if (warm != null && !tailWarmed && tailWarmStart >= 0 && pos >= tailWarmStart && pos < tailStartMs) {
            if (warm.playbackState == Player.STATE_READY) {
                warm.volume = 0f
                warm.seekTo(pos + TAIL_START_LAG_MS) // it needs a moment to start; aim ahead of that
                warm.play()
                tailWarmed = true
                lastDriftFix = now
            }
        }

        // 3c. While the tail is still silent, keep it locked to the main player. Any offset
        //     here would be heard at the swap as a skip or an echo, so it's fixed (inaudibly,
        //     it's muted) rather than discovered afterwards.
        val syncing = tail
        if (syncing != null && tailWarmed && syncing.isPlaying && pos < tailStartMs && now - lastDriftFix > 600) {
            val drift = syncing.currentPosition - pos
            if (kotlin.math.abs(drift) > DRIFT_TOLERANCE_MS) {
                syncing.seekTo(pos + TAIL_START_LAG_MS)
                lastDriftFix = now
                Log.i(TAG, "Crossfade: tail was ${drift}ms off, realigned")
            }
        }

        // 4. Overlap point reached: once the muted tail is lined up with the main player, it
        //    takes over the ending and the player moves on. Not lined up (a streamed seek can
        //    land a little off) means waiting and re-aiming, never unmuting a section that
        //    would be heard twice.
        val t = tail
        if (t != null && pos >= tailStartMs) {
            if (t.playbackState == Player.STATE_READY) {
                if (!tailWarmed) {
                    t.seekTo(pos + TAIL_START_LAG_MS)
                    t.play()
                    tailWarmed = true
                    lastDriftFix = now
                } else {
                    val drift = t.currentPosition - pos
                    if (t.isPlaying && kotlin.math.abs(drift) <= SWAP_TOLERANCE_MS) {
                        swapAt = now
                        Log.i(TAG, "Crossfade: overlap started (${fade}ms, drift ${drift}ms)")
                    } else if (now - lastDriftFix > 250) {
                        t.seekTo(pos + TAIL_START_LAG_MS)
                        lastDriftFix = now
                        Log.i(TAG, "Crossfade: tail was ${drift}ms off at the handoff, realigned")
                    }
                }
            }
            if (swapAt == 0L && pos > tailStartMs + 2_500) {
                // Couldn't line the tail up (or load it) in time: plain fade-out of this song.
                releaseTail()
            }
        } else if (t == null && pos >= start) {
            player.volume = curve((duration - pos).toFloat() / fade)
        }
    }

    private fun releaseTail() {
        tail?.release()
        tail = null
        tailStartMs = -1L
        tailWarmStart = -1L
        tailWarmed = false
        swapAt = 0L
        waitingNew = false
        handoffAt = 0L
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? =
        mediaSession

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaSession?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        runCatching { unregisterReceiver(noisyReceiver) }
        noisyPlayer = null
        releaseTail()
        skipAssist?.release()
        preloader?.release()
        fx.release()
        LockScreenLyrics.player = null
        serviceScope.cancel()
        castPlayer?.setSessionAvailabilityListener(null)
        castPlayer?.release()
        castServer?.stop()
        if (::localPlayer.isInitialized) localPlayer.release()
        mediaSession?.release()
        mediaSession = null
        super.onDestroy()
    }

    companion object {
        const val TAG = "LiquidTube"
        const val ACTION_FAVORITE = "com.enes.liquidtube.FAVORITE"
        private const val NOISY_GRACE_MS = 1200L
        /** How far ahead a freshly started tail is aimed: its audio output takes about this long to begin. */
        private const val TAIL_START_LAG_MS = 90L
        private const val DRIFT_TOLERANCE_MS = 40L
        /** The tail may take over only when this close to the main player (an offset any bigger is heard as an echo). */
        private const val SWAP_TOLERANCE_MS = 45L
        private const val SWAP_MS = 60f
        private const val MIN_FADE_MS = 800L
        private val LISTENING_OUTPUTS = intArrayOf(
            android.media.AudioDeviceInfo.TYPE_WIRED_HEADSET,
            android.media.AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
            android.media.AudioDeviceInfo.TYPE_AUX_LINE,
            android.media.AudioDeviceInfo.TYPE_LINE_ANALOG,
            android.media.AudioDeviceInfo.TYPE_LINE_DIGITAL,
            android.media.AudioDeviceInfo.TYPE_USB_HEADSET,
            android.media.AudioDeviceInfo.TYPE_USB_DEVICE,
            android.media.AudioDeviceInfo.TYPE_USB_ACCESSORY,
            android.media.AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
            android.media.AudioDeviceInfo.TYPE_BLE_HEADSET,
            android.media.AudioDeviceInfo.TYPE_DOCK,
        )
        fun placeholderUri(videoId: String) = StreamResolver.placeholderUri(videoId)
    }
}

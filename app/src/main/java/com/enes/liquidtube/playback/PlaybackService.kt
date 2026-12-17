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

    private val fx = AudioFx()          // effects of player A
    private val spareFx = AudioFx()     // effects of player B
    private var skipAssist: SkipAssist? = null
    private var preloader: NextPreloader? = null
    private var spareLoader: NextPreloader? = null
    private lateinit var playerA: ExoPlayer
    private lateinit var playerB: ExoPlayer
    private lateinit var engine: CrossfadeEngine
    private val musicAttributes = AudioAttributes.Builder().setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).setUsage(C.USAGE_MEDIA).build()
    private fun fxOf(p: Player): AudioFx = if (p === playerB) spareFx else fx
    private lateinit var preloadSource: CacheDataSource.Factory
    @Inject lateinit var network: com.enes.liquidtube.data.NetworkMonitor
    private val serviceScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Main + kotlinx.coroutines.SupervisorJob())

    /** EQ preset + Sound Check gain for whatever [player] plays now (each of the two players has its own effects). */
    private fun applyFx(player: Player) {
        val id = player.currentMediaItem?.mediaId
        val gain = if (settings.soundCheck.value && id != null) AudioFx.soundCheckGain(quality.loudness(id)) else 0f
        fxOf(player).set(settings.eqPreset.value, gain)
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
        // Two players with the same setup. One is active (the session's); the other is the spare a crossfade starts the
        // next song in. They swap roles after each crossfade (see CrossfadeEngine): the playing song is never moved.
        fun build(focus: Boolean) = ExoPlayer.Builder(this, renderers)
            .setMediaSourceFactory(sourceFactory)
            .setAudioAttributes(musicAttributes, /* handleAudioFocus = */ focus)
            // We handle "becoming noisy" ourselves (see noisyReceiver) so a flaky USB/AUX
            // adapter that blips the audio output for a moment doesn't bounce playback.
            .setHandleAudioBecomingNoisy(false)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()
        playerA = build(focus = true)
        playerB = build(focus = false)
        val player = playerA
        registerNoisyHandling(player)
        for (p in listOf(playerA, playerB)) {
            p.addListener(RecoveryListener(p))
            fxOf(p).attach(p.audioSessionId)
            p.addListener(object : Player.Listener {
                override fun onAudioSessionIdChanged(audioSessionId: Int) { fxOf(p).attach(audioSessionId); applyFx(p) }
                override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) = applyFx(p)
            })
        }
        serviceScope.launch {
            kotlinx.coroutines.flow.combine(settings.eqPreset, settings.soundCheck) { _, _ -> }.collect { applyFx(playerA); applyFx(playerB) }
        }
        val isSaved = { id: String -> com.enes.liquidtube.data.LocalMusic.isLocal(id) || downloads.downloads.value[id]?.isDone == true || playCache.isCached(id) }
        preloader = NextPreloader(
            playerA, preloadSource, resolver, serviceScope,
            isSaved = isSaved,
            wholeSong = { network.isUnmetered() && !settings.dataSaver.value },
            evict = playCache::evict,
            onSaved = playCache::refresh,
        ).also { playerA.addListener(it) }
        spareLoader = NextPreloader(
            playerB, preloadSource, resolver, serviceScope,
            isSaved = isSaved,
            wholeSong = { network.isUnmetered() && !settings.dataSaver.value },
            evict = playCache::evict,
            onSaved = playCache::refresh,
        ).also { playerB.addListener(it) }
        skipAssist = SkipAssist(
            { mediaSession?.player }, { localPlayer }, silence, repository, serviceScope,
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
        // The session sees the player through the lock-screen lyrics layer (one wrapper per player; it follows the active one).
        val sessionPlayer = LyricsMetadataPlayer(playerA)
        wrapperB = LyricsMetadataPlayer(playerB)
        wrapperA = sessionPlayer
        localPlayer = player
        localSessionPlayer = sessionPlayer
        LockScreenLyrics.player = sessionPlayer
        mediaSession = MediaLibrarySession.Builder(this, sessionPlayer, SessionCallback())
            .setSessionActivity(openApp)
            // Covers come through Coil (the app's own image loader and caches) at full size, never a placeholder.
            .setBitmapLoader(CoverBitmapLoader(this))
            .build()
        // LiquidTube's own icon in the status bar, like its other notifications (not Media3's play triangle).
        setMediaNotificationProvider(
            androidx.media3.session.DefaultMediaNotificationProvider.Builder(this).build()
                .apply { setSmallIcon(com.enes.liquidtube.R.drawable.ic_launcher_monochrome) },
        )
        // Lock screen / notification: a ★ button next to the transport controls.
        for (p in listOf(playerA, playerB)) {
            p.addListener(object : Player.Listener {
                override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                    if (p === localPlayer) refreshFavoriteButton()
                    playCache.refresh() // the song that just finished is now complete in the cache
                }

                override fun onPlaybackStateChanged(state: Int) {
                    if (state == Player.STATE_ENDED || state == Player.STATE_READY) playCache.refresh()
                }

                override fun onRepeatModeChanged(repeatMode: Int) { if (p === localPlayer) refreshFavoriteButton() }
            })
        }
        startCrossfade()
        connection.favoriteChanged = { handler.post { refreshFavoriteButton() } }
        // The app's own view of the player (listening activity for friends, Recently Played, Replay, the session other
        // devices continue from) normally starts with the screen. Android Auto or a headset can start the music without
        // the app ever being opened, so the service starts it too; it does nothing if it is already connected.
        handler.post { connection.initialize() }
        refreshFavoriteButton()
        runCatching { setUpCast(dataSourceFactory) }.onFailure { Log.w(TAG, "Cast setup failed", it) }
    }

    // ------------------------------------------------------------- cast (beta)

    private lateinit var localPlayer: ExoPlayer
    private lateinit var localSessionPlayer: LyricsMetadataPlayer
    private lateinit var wrapperA: LyricsMetadataPlayer
    private lateinit var wrapperB: LyricsMetadataPlayer
    private var casting = false
    private var castPlayer: androidx.media3.cast.CastPlayer? = null
    private var castSessionPlayer: LyricsMetadataPlayer? = null
    private var castServer: com.enes.liquidtube.playback.cast.CastServer? = null

    /** What the speaker was playing, kept up to date: the queue comes back to the phone from it. */
    private var castQueue: List<MediaItem> = emptyList()
    private var castIndex = 0
    private var castPosition = 0L
    private var castPlaying = false

    private fun setUpCast(dataSources: androidx.media3.datasource.DataSource.Factory) {
        val castContext = com.enes.liquidtube.playback.cast.Cast.castContext(this) ?: return
        val server = com.enes.liquidtube.playback.cast.CastServer(dataSources)
        castServer = server
        val cp = androidx.media3.cast.CastPlayer(castContext, com.enes.liquidtube.playback.cast.CastItemConverter(server))
        castPlayer = cp
        cp.addListener(object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) = refreshFavoriteButton()
        })
        cp.setSessionAvailabilityListener(object : androidx.media3.cast.SessionAvailabilityListener {
            override fun onCastSessionAvailable() = toCast(localPlayer, cp, server)
            override fun onCastSessionUnavailable() = toPhone(localPlayer, cp, server)
        })
        com.enes.liquidtube.playback.cast.Cast.startDiscovery(this)
        if (cp.isCastSessionAvailable) toCast(localPlayer, cp, server)
    }

    private fun castDeviceName(): String? =
        com.enes.liquidtube.playback.cast.Cast.castContext(this)?.sessionManager?.currentCastSession?.castDevice?.friendlyName

    private fun toCast(local: ExoPlayer, cp: androidx.media3.cast.CastPlayer, server: com.enes.liquidtube.playback.cast.CastServer) {
        server.start()
        if (com.enes.liquidtube.playback.cast.CastServer.lanAddress() == null) {
            android.widget.Toast.makeText(this, com.enes.liquidtube.ui.theme.tr("Connect to Wi-Fi to cast", "Yayınlamak için Wi-Fi'a bağlanın"), android.widget.Toast.LENGTH_LONG).show()
        }
        engine.cancel()
        casting = true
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
        casting = false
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

    private val repeatCommand = androidx.media3.session.SessionCommand(ACTION_REPEAT, android.os.Bundle.EMPTY)

    /**
     * The two buttons beside prev / play / next: Repeat on one side and ★ on the other, so play sits in the middle of
     * the row (Android 13+ media controls and the lock screen). Both follow their state.
     */
    private fun refreshFavoriteButton() {
        val session = mediaSession ?: return
        val id = session.player.currentMediaItem?.mediaId
        val fav = id != null && connection.isFavorite(id)
        val repeat = MediaButtons.repeat(session.player.repeatMode)
        val repeatButton = androidx.media3.session.CommandButton.Builder()
            .setDisplayName(repeat.label)
            .setIconResId(if (repeat.one) com.enes.liquidtube.R.drawable.ic_w_repeat_one else com.enes.liquidtube.R.drawable.ic_w_repeat)
            .setSessionCommand(repeatCommand)
            .setEnabled(true)
            .build()
        val favButton = androidx.media3.session.CommandButton.Builder()
            .setDisplayName(if (fav) "Unfavorite" else "Favorite")
            .setIconResId(if (fav) com.enes.liquidtube.R.drawable.ic_w_star else com.enes.liquidtube.R.drawable.ic_w_star_outline)
            .setSessionCommand(favoriteCommand)
            .build()
        session.setCustomLayout(com.google.common.collect.ImmutableList.of(repeatButton, favButton))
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
            com.google.common.util.concurrent.Futures.immediateFuture(car.completeAll(mediaItems))

        override fun onSetMediaItems(
            mediaSession: MediaSession, controller: MediaSession.ControllerInfo, mediaItems: MutableList<MediaItem>, startIndex: Int, startPositionMs: Long,
        ) = car.resolve(mediaItems, startIndex, startPositionMs) { queueNow(mediaSession.player) }

        /** The queue as it is, for a request that had nothing playable in it: replacing it with itself changes nothing. */
        private fun queueNow(player: Player) = MediaSession.MediaItemsWithStartPosition(
            (0 until player.mediaItemCount).map(player::getMediaItemAt),
            if (player.mediaItemCount == 0) androidx.media3.common.C.INDEX_UNSET else player.currentMediaItemIndex,
            if (player.mediaItemCount == 0) androidx.media3.common.C.TIME_UNSET else player.currentPosition,
        )

        override fun onConnect(session: MediaSession, controller: MediaSession.ControllerInfo): MediaSession.ConnectionResult {
            val commands = MediaSession.ConnectionResult.DEFAULT_SESSION_AND_LIBRARY_COMMANDS.buildUpon().add(favoriteCommand).add(repeatCommand).build()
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
            if (customCommand.customAction == ACTION_REPEAT) {
                session.player.repeatMode = MediaButtons.nextRepeat(session.player.repeatMode)
                refreshFavoriteButton()
            }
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
     * Crossfade with two players that swap roles (CrossfadeEngine): the song playing is never moved, the next one starts
     * in the spare player and the session follows it. Off (0) leaves ExoPlayer's gapless playback untouched.
     */
    private fun startCrossfade() {
        engine = CrossfadeEngine(
            playerA, playerB,
            fadeMsFor = { p ->
                val episode = p.currentMediaItem?.mediaMetadata?.extras?.getBoolean(PlayerConnection.KEY_EPISODE) == true
                Crossfade.fadeMs(settings.crossfadeSeconds.value, episode)
            },
            gainsFor = { outId, inId -> Crossfade.matchGains(outId?.let(quality::loudness), inId?.let(quality::loudness), settings.soundCheck.value) },
            // The spare plays the next song through the same EQ, with that song's Sound Check level.
            onPrepareSpare = { p, item ->
                fxOf(p).set(settings.eqPreset.value, if (settings.soundCheck.value) AudioFx.soundCheckGain(quality.loudness(item.mediaId)) else 0f)
            },
            onFlip = { new, old -> flipTo(new as ExoPlayer, old as ExoPlayer) },
            // Every step of an overlap, both players' real numbers: `adb logcat -s CrossfadeLevels`.
            log = { Log.i("CrossfadeLevels", it) },
        )
        val tick = object : Runnable {
            override fun run() {
                val next = if (casting) 500L else runCatching { engine.tick() }.getOrElse { Log.w(TAG, "crossfade", it); engine.cancel(); 40L }
                handler.postDelayed(this, next)
            }
        }
        handler.post(tick)
        handler.post(stallTick)
    }

    private val stallWatch = StallWatch()

    /** Once a second: a song stuck loading (0:00, the pause button showing) is restarted fresh, then skipped. */
    private val stallTick = object : Runnable {
        override fun run() {
            val p = if (::localPlayer.isInitialized && !casting) localPlayer else null
            if (p != null) {
                when (stallWatch.check(android.os.SystemClock.uptimeMillis(), p.currentMediaItem?.mediaId, p.playWhenReady, p.playbackState, p.currentPosition)) {
                    StallWatch.Action.RECOVER -> restartStuck(p)
                    StallWatch.Action.SKIP -> skipStuck(p)
                    StallWatch.Action.NONE -> Unit
                }
            }
            handler.postDelayed(this, 1_000)
        }
    }

    /** A fresh start of the same song: a new stream, the half-saved cache copy dropped, Premium set aside for it. */
    private fun restartStuck(p: ExoPlayer) {
        val id = p.currentMediaItem?.mediaId ?: return
        Log.w(TAG, "Stuck loading $id for ${StallWatch.LIMIT_MS / 1000}s: starting it again on a fresh stream")
        resolver.invalidate(id)
        // Stuck even though it may be "complete" in the listening cache: that copy is not helping (it can be the wrong
        // format after a Premium stream died), so it goes, and the song streams again cleanly.
        playCache.evict(id)
        if (quality.isPremium(id)) resolver.demotePremium(id)
        val at = p.currentPosition
        p.stop()
        p.seekTo(p.currentMediaItemIndex, at)
        p.prepare()
        p.play()
    }

    /** Still stuck: say so and go on with the next song (nothing after it: stop waiting, paused). */
    private fun skipStuck(p: ExoPlayer) {
        val title = p.currentMediaItem?.mediaMetadata?.title?.toString().orEmpty()
        Log.w(TAG, "Still stuck after a fresh start: skipping ${p.currentMediaItem?.mediaId}")
        android.widget.Toast.makeText(this, com.enes.liquidtube.ui.theme.tr("Couldn’t play “%s”", "“%1\$s” çalınamadı").format(title), android.widget.Toast.LENGTH_SHORT).show()
        if (p.hasNextMediaItem()) { p.seekToNextMediaItem(); p.prepare(); p.play() } else p.pause()
    }

    /** The spare took over: focus, the session (notification, lock screen, controllers) and noisy handling follow it. */
    private fun flipTo(new: ExoPlayer, old: ExoPlayer) {
        // Focus moves without a gap: the old one lets go first (it keeps playing, fading out), the new one takes it.
        old.setAudioAttributes(musicAttributes, false)
        new.setAudioAttributes(musicAttributes, true)
        val wrapper = if (new === playerB) wrapperB else wrapperA
        localPlayer = new
        localSessionPlayer = wrapper
        noisyPlayer = new
        if (!casting) {
            LockScreenLyrics.player = wrapper
            mediaSession?.player = wrapper
        }
        refreshFavoriteButton()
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
        if (::engine.isInitialized) engine.cancel()
        skipAssist?.release()
        preloader?.release()
        spareLoader?.release()
        fx.release()
        spareFx.release()
        LockScreenLyrics.player = null
        serviceScope.cancel()
        castPlayer?.setSessionAvailabilityListener(null)
        castPlayer?.release()
        castServer?.stop()
        if (::playerA.isInitialized) playerA.release()
        if (::playerB.isInitialized) playerB.release()
        mediaSession?.release()
        mediaSession = null
        super.onDestroy()
    }

    companion object {
        const val TAG = "LiquidTube"
        const val ACTION_FAVORITE = "com.enes.liquidtube.FAVORITE"
        const val ACTION_REPEAT = "com.enes.liquidtube.REPEAT"
        private const val NOISY_GRACE_MS = 1200L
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

package com.enes.liquidtube.qa

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Looper
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionToken
import androidx.test.core.app.ApplicationProvider
import com.enes.innertube.models.SongItem
import com.enes.liquidtube.playback.PlaybackService
import com.enes.liquidtube.playback.PlayerConnection
import com.enes.liquidtube.playback.PlayerConnection.Companion.toMediaItem
import com.enes.liquidtube.sync.ServerApi
import com.enes.liquidtube.sync.ServerSync
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ServiceController
import org.robolectric.annotation.Config
import java.time.Duration

/**
 * The playback service started the way Android Auto or a headset starts it: no Activity, nothing but the service.
 * Its own controller (PlayerConnection, posted from onCreate) connects for real over Robolectric's in-process binding,
 * and a second controller plays the part of the car. Each test tries to lose a play, count one twice, leak a
 * controller, or let the app's restored queue overwrite what the car asked for.
 */
@RunWith(QaRunner::class)
@Config(sdk = [34], application = QaApp::class)
class PlaybackServiceAutoTest {
    private val app get() = ApplicationProvider.getApplicationContext<QaApp>()
    private lateinit var h: PlaybackHarness
    private val services = mutableListOf<ServiceController<PlaybackService>>()
    private val cars = mutableListOf<MediaController>()
    private val conn: PlayerConnection get() = h.connection

    private fun idle(ms: Long = 0) {
        if (ms > 0) shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms)) else shadowOf(Looper.getMainLooper()).idle()
    }
    /** Lets work bounce between the main looper and other threads (Media3 futures, our IO). */
    private fun settle(rounds: Int = 30) = repeat(rounds) { idle(); Thread.sleep(3); idle(20) }

    private fun s(id: String) = SongItem(id, "T$id", "A$id")
    private fun session(service: PlaybackService): MediaSession = service.getField("mediaSession") as MediaSession
    private fun sessionPlayer(service: PlaybackService): Player = session(service).player
    private fun appController(): Player? = conn.getField("controller") as Player?

    private val component get() = ComponentName(app, PlaybackService::class.java)

    /** Starts the service like the system does for a media button / Auto: create, and let bindService reach it. */
    private fun startService(bindable: Boolean = true): PlaybackService {
        val sc = if (bindable) createPlaybackService(app) else {
            shadowOf(app).declareComponentUnbindable(component)
            Robolectric.buildService(PlaybackService::class.java).create()
        }
        services += sc
        return sc.get()
    }

    /** Undoes declareComponentUnbindable (Robolectric has no call for it). */
    private fun allowBinding() {
        val target = org.robolectric.shadow.api.Shadow.extract<Any>(androidx.test.platform.app.InstrumentationRegistry.getInstrumentation())
        var removed = false
        for (c in generateSequence<Class<*>>(target.javaClass) { it.superclass }) for (f in c.declaredFields) {
            f.isAccessible = true
            @Suppress("UNCHECKED_CAST")
            (runCatching { f.get(target) }.getOrNull() as? MutableCollection<Any>)?.let { coll -> if (coll.remove(component)) removed = true }
        }
        check(removed) { "could not undo declareComponentUnbindable" }
    }

    /** A second controller, like Android Auto's. */
    private fun car(): MediaController {
        val f = MediaController.Builder(app, SessionToken(app, component)).buildAsync()
        var tries = 0
        while (!f.isDone && tries++ < 200) settle(1)
        return f.get().also { cars += it }
    }

    private fun savedSession(vararg ids: String, index: Int = 0) {
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        app.getSharedPreferences("session", Context.MODE_PRIVATE).edit()
            .putString(PlayerConnection.KEY_QUEUE, json.encodeToString(ListSerializer(SongItem.serializer()), ids.map(::s)))
            .putInt(PlayerConnection.KEY_INDEX, index)
            .putLong("position", 0)
            .commit()
    }

    @Before fun setUp() {
        NoNetwork.install()
        app.getSharedPreferences("session", Context.MODE_PRIVATE).edit().clear().commit()
        h = PlaybackHarness(app)       // not attached: only the service connects it
        app.harness = h
    }

    @After fun tearDown() {
        cars.forEach { runCatching { it.release() } }
        runCatching { (appController() as? MediaController)?.release() }
        services.forEach { runCatching { it.destroy() } }
        runCatching { idle() }
        h.release()
        ServerApi.transport = null
    }

    // ------------------------------------------------------------ the service alone connects the app's view

    @Test fun theServiceAloneConnectsTheAppsPlayerView() {
        val service = startService()
        settle()
        val c = appController()
        assertTrue("PlayerConnection has a controller without any Activity: $c", c is MediaController && c.isConnected)
        // what the car plays is what the app sees
        val car = car()
        car.setMediaItems(listOf(s("auto1").toMediaItem(), s("auto2").toMediaItem())); car.prepare(); settle()
        assertEquals(listOf("auto1", "auto2"), (0 until sessionPlayer(service).mediaItemCount).map { sessionPlayer(service).getMediaItemAt(it).mediaId })
        assertEquals("auto1", conn.current.value?.id)
    }

    @Test fun aSongTheCarPlaysReachesRecentlyPlayedOnce() {
        startService(); settle()
        val car = car()
        car.setMediaItems(listOf(s("auto1").toMediaItem(), s("auto2").toMediaItem())); car.prepare(); settle()
        assertEquals("auto1 is in Recently Played", "auto1", h.library.recents.value.firstOrNull()?.id)
        assertEquals("counted once", 1, h.library.playCounts.value["auto1"])
        car.seekToNextMediaItem(); settle()
        assertEquals("auto2", h.library.recents.value.firstOrNull()?.id)
        assertEquals(1, h.library.playCounts.value["auto2"])
        assertEquals("auto1 still once", 1, h.library.playCounts.value["auto1"])
    }

    @Test fun aSongAlreadyPlayingWhenTheAppConnectsStillReachesRecentlyPlayed() {
        // Auto was quicker than our own controller: its song is on the player before PlayerConnection attaches.
        val service = startService()
        sessionPlayer(service).setMediaItems(listOf(s("early").toMediaItem(), s("next").toMediaItem()))
        sessionPlayer(service).prepare()
        settle()
        assertEquals("early", conn.current.value?.id)
        assertTrue("the song that was already playing is in Recently Played: ${h.library.recents.value.map { it.id }}",
            h.library.recents.value.any { it.id == "early" })
    }

    @Test fun friendsSeeWhatTheCarPlays() {
        app.getSharedPreferences("server_sync", Context.MODE_PRIVATE).edit().putString("token", "tok").putString("account", "maya").putString("owner", "maya").commit()
        val server = FakeServer()
        ServerApi.transport = { p, t, b, d -> server.handle(p, t, b, d) }
        val sync: ServerSync = h.serverSync()
        app.sync = sync
        sync.start()
        startService(); settle()
        val car = car()
        car.setMediaItems(listOf(s("road").toMediaItem())); car.prepare(); car.play(); settle(60)
        idle(6_000); settle(30)
        val states = server.bodies("/live/state")
        assertTrue("the live state names the car's song: $states", states.any { it.contains("\"road\"") })
    }

    @Test fun friendsAndContinueGetTheAlbumCoverOnceItIsFound() {
        com.enes.liquidtube.playback.Covers.clear()
        app.getSharedPreferences("server_sync", Context.MODE_PRIVATE).edit().putString("token", "tok").putString("account", "maya").putString("owner", "maya").commit()
        val server = FakeServer()
        ServerApi.transport = { p, t, b, d -> server.handle(p, t, b, d) }
        val sync: ServerSync = h.serverSync()
        app.sync = sync
        sync.start()
        startService(); settle()
        val car = car()
        val frame = "https://i.ytimg.com/vi/vidAAAAAAAA/hqdefault.jpg"
        val album = "https://lh3.googleusercontent.com/the-album=w544-h544"
        val video = SongItem("vidAAAAAAAA", "Song", "Band", thumbnailUrl = frame)
        car.setMediaItems(listOf(video.toMediaItem())); car.prepare(); car.play(); settle(60)
        idle(6_000); settle(30)
        assertTrue("first the video frame: ${server.bodies("/live/state")}", server.bodies("/live/state").any { it.contains(frame) })
        com.enes.liquidtube.playback.Covers.remember(video.id, album)
        settle(30); idle(3_000); settle(30)
        val states = server.bodies("/live/state")
        assertTrue("the live state is sent again with the album cover: $states", states.last().contains(album) && !states.last().contains(frame))
        idle(6_000); settle(30)
        val sessions = server.records.filterKeys { it.startsWith("session\n") }.values
        assertTrue("Continue (session) is on the account: ${server.records.keys}", sessions.isNotEmpty())
        assertTrue("Continue carries the album cover: $sessions", sessions.all { it.value.toString().contains(album) && !it.value.toString().contains(frame) })
        val recent = server.records["recent\n${video.id}"]
        assertTrue("Recently Played carries the album cover: $recent", recent != null && recent.value.toString().contains(album))
        com.enes.liquidtube.playback.Covers.clear()
    }

    @Test fun aSongTheCarListedBeforeOurProcessDiedStillPlays() {
        val service = startService(); settle()
        val car = car()
        // only an id and a title: what a car (or the Assistant) sends for an item from a list this process never made
        val bare = MediaItem.Builder().setMediaId("fJ9rUzIMcZQ")
            .setMediaMetadata(androidx.media3.common.MediaMetadata.Builder().setTitle("Bohemian Rhapsody").setArtist("Queen").build()).build()
        car.setMediaItems(listOf(bare)); car.prepare(); car.play(); settle()
        val p = sessionPlayer(service)
        assertEquals("the tap plays", "fJ9rUzIMcZQ", p.currentMediaItem?.mediaId)
        assertNotNull("with an address the player can load", p.currentMediaItem?.localConfiguration)
        assertEquals("Bohemian Rhapsody", conn.current.value?.title)
    }

    @Test fun aJunkIdFromTheCarDoesNotCrashTheAppsController() {
        val service = startService(); settle()
        val car = car()
        val errors = mutableListOf<Throwable>()
        val old = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { _, e -> errors += e }
        try {
            for (junk in listOf("nope", "radio:nope~!!!", "local:999999999", "\u0000", "x".repeat(3_000))) {
                runCatching { car.setMediaItems(listOf(MediaItem.Builder().setMediaId(junk).build())); car.prepare(); car.play(); settle() }
                    .onFailure { errors += it }
            }
        } finally { Thread.setDefaultUncaughtExceptionHandler(old) }
        assertTrue("crashed: ${errors.map { it.toString() }}", errors.isEmpty())
        assertTrue("the car is still connected", car.isConnected)
        val c = appController()
        assertTrue("the app's controller is still connected", c is MediaController && c.isConnected)
        // and a real song still plays afterwards
        car.setMediaItems(listOf(s("after").toMediaItem())); car.prepare(); settle()
        assertEquals("after", sessionPlayer(service).currentMediaItem?.mediaId)
        assertEquals("after", conn.current.value?.id)
    }

    // ------------------------------------------------------------ initialize() from everywhere at once

    @Test fun initializeSpamMakesOneControllerAndCountsOnce() {
        startService()
        repeat(50) { conn.initialize() }                       // widgets, MainActivity, the dream, the service
        settle()
        val first = appController()
        repeat(50) { conn.initialize(); idle() }
        settle()
        assertSame("still the same controller", first, appController())
        val car = car()
        car.setMediaItems(listOf(s("x").toMediaItem())); car.prepare(); settle()
        assertEquals("one listener: one count", 1, h.library.playCounts.value["x"])
    }

    @Test fun initializeFromAnotherThreadDoesNotCrashOrDuplicate() {
        startService()
        val errors = java.util.Collections.synchronizedList(mutableListOf<Throwable>())
        val threads = (1..8).map { Thread { runCatching { repeat(20) { conn.initialize() } }.onFailure { errors += it } } }
        threads.forEach { it.start() }
        threads.forEach { it.join(10_000) }
        settle()
        assertTrue("initialize from a widget's thread failed: $errors", errors.isEmpty())
        val car = car()
        car.setMediaItems(listOf(s("y").toMediaItem())); car.prepare(); settle()
        assertEquals(1, h.library.playCounts.value["y"])
    }

    // ------------------------------------------------------------ restored queue vs what the car asked for

    @Test fun theRestoredQueueNeverReplacesWhatTheCarAlreadyStarted() {
        savedSession("old1", "old2", "old3", index = 1)
        val service = startService()
        // The car's play arrives before our controller has attached.
        sessionPlayer(service).setMediaItems(listOf(s("car1").toMediaItem(), s("car2").toMediaItem()))
        sessionPlayer(service).prepare(); sessionPlayer(service).play()
        settle()
        val p = sessionPlayer(service)
        assertEquals(listOf("car1", "car2"), (0 until p.mediaItemCount).map { p.getMediaItemAt(it).mediaId })
        assertTrue("still playing", p.playWhenReady)
    }

    @Test fun aCarRequestRacingTheRestoreWins() {
        savedSession("old1", "old2", index = 0)
        val service = startService()
        settle(2)                                                // our controller is connecting / restoring
        val car = car()
        car.setMediaItems(listOf(s("car1").toMediaItem())); car.prepare(); car.play()
        settle()
        val p = sessionPlayer(service)
        assertEquals("the car's song plays, not the restored queue",
            listOf("car1"), (0 until p.mediaItemCount).map { p.getMediaItemAt(it).mediaId })
        assertTrue(p.playWhenReady)
    }

    @Test fun aRestoredQueueIsNotAPlay() {
        h.library.addRecent(s("yesterday"))
        val before = h.library.playCounts.value["old1"] ?: 0
        savedSession("old1", "old2", index = 0)
        val service = startService()
        settle()
        val p = sessionPlayer(service)
        assertEquals("restored", "old1", p.currentMediaItem?.mediaId)
        assertFalse("paused", p.playWhenReady)
        assertEquals("restoring at launch counts no play", before, h.library.playCounts.value["old1"] ?: 0)
        assertEquals("and doesn't jump Recently Played", "yesterday", h.library.recents.value.first().id)
    }

    @Test fun aRestoredSongCountsOnceWhenItReallyPlays() {
        savedSession("old1", "old2", index = 0)
        val service = startService(); settle()
        assertEquals(0, h.library.playCounts.value["old1"] ?: 0)
        val car = car()
        car.play(); settle()
        assertTrue(sessionPlayer(service).playWhenReady)
        // the fake-less ExoPlayer can't load (no network): it is "playing" only once ready, so judge by the app's view
        conn.getField("listener").let { l ->
            (l as Player.Listener).onEvents(object : androidx.media3.common.ForwardingPlayer(sessionPlayer(service)) {
                override fun isPlaying() = true
            }, Player.Events(androidx.media3.common.FlagSet.Builder().add(Player.EVENT_IS_PLAYING_CHANGED).build()))
        }
        settle()
        assertEquals("played after the restore: counted once", 1, h.library.playCounts.value["old1"])
        assertEquals("old1", h.library.recents.value.first().id)
        car.seekToNextMediaItem(); settle()
        assertEquals(1, h.library.playCounts.value["old1"])
        assertEquals(1, h.library.playCounts.value["old2"])
    }

    // ------------------------------------------------------------ the service dies and comes back

    @Test fun serviceDestroyedAndRecreatedReconnectsWithoutDoubleCounting() {
        startService(); settle()
        val firstController = appController()
        services.removeAt(0).destroy(); settle()
        // the system starts it again (Auto reconnects)
        val again = startService(); settle()
        val now = appController()
        assertTrue("reconnected", now is MediaController && now.isConnected)
        assertTrue("a new controller", now !== firstController)
        val car = car()
        car.setMediaItems(listOf(s("z").toMediaItem())); car.prepare(); settle()
        assertEquals("one count after a reconnect", 1, h.library.playCounts.value["z"])
        assertEquals("z", sessionPlayer(again).currentMediaItem?.mediaId)
    }

    @Test fun theOldControllerIsLetGoAfterAReconnect() {
        startService(); settle()
        val first = appController() as MediaController
        services.removeAt(0).destroy(); settle()
        startService(); settle()
        assertFalse("the dead controller is disconnected", first.isConnected)
    }

    @Test fun aFailedConnectionIsRetriedAndQueuedActionsStillHappen() {
        startService(bindable = false)
        settle()
        assertTrue("no controller", appController() == null || !(appController() as? MediaController)?.isConnected!!)
        conn.play(listOf(s("q1"), s("q2")))                // waits for a controller
        settle()
        // now the service can be reached: the next initialize() connects and the play happens
        services.forEach { runCatching { it.destroy() } }; services.clear(); settle()
        allowBinding()
        val service = startService()
        conn.initialize(); settle()
        val p = sessionPlayer(service)
        val c = appController()
        assertTrue("connected after the retry: $c ${(c as? MediaController)?.isConnected} pending=${(conn.getField("pending") as Collection<*>).size} connecting=${conn.getField("connecting")}", c is MediaController && c.isConnected)
        assertEquals("the play asked for while disconnected happens", "q1", p.currentMediaItem?.mediaId)
    }

    @Test fun destroyingTheServiceTwiceAndMediaButtonsAfterDeathDontCrash() {
        val sc = createPlaybackService(app)
        settle()
        sc.destroy(); settle()
        // a media button arrives for a service that is gone: the app's actions must not crash
        conn.togglePlayPause(); conn.skipNext(); conn.skipPrevious()
        settle()
        assertNotNull(conn)
    }
}

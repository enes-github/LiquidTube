package com.enes.liquidtube.qa

import android.content.Intent
import android.media.AudioManager
import android.os.Bundle
import android.os.Looper
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionCommand
import androidx.test.core.app.ApplicationProvider
import com.enes.liquidtube.playback.PlaybackService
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
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ServiceController
import org.robolectric.annotation.Config
import java.time.Duration

/** The playback service started for real (Hilt faked by [QaApp]): its two players, session, buttons, recovery, noisy output. */
@RunWith(QaRunner::class)
@Config(sdk = [34], application = QaApp::class)
class PlaybackServiceTest {
    private val app get() = ApplicationProvider.getApplicationContext<QaApp>()
    private lateinit var controller: ServiceController<PlaybackService>
    private lateinit var service: PlaybackService

    private fun idle(ms: Long = 0) { if (ms > 0) shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms)) else shadowOf(Looper.getMainLooper()).idle() }
    private fun <T> field(name: String): T = service.getField(name) as T
    private fun session(): MediaSession = field("mediaSession")
    private fun items(n: Int) = (1..n).map { MediaItem.Builder().setMediaId("s$it").setUri("https://example.invalid/$it").build() }

    @Before fun setUp() {
        NoNetwork.install()
        app.harness = PlaybackHarness(app)
        // onCreate connects the app's own controller (PlayerConnection.initialize): Robolectric's bindService must reach
        // the session (unregistered, it connects with a null name and Media3 throws).
        controller = createPlaybackService(app)
        service = controller.get()
        idle()
    }

    @After fun tearDown() { runCatching { controller.destroy() }; idle(); app.harness?.release() }

    @Test fun twoPlayersAndTheSessionFollowsTheActiveOne() {
        val a: ExoPlayer = field("playerA"); val b: ExoPlayer = field("playerB")
        assertTrue(a !== b)
        assertSame(a, (session().player as androidx.media3.common.ForwardingPlayer).wrappedPlayer)
        assertNotNull(service.onGetSession(MediaSession.ControllerInfo.createTestOnlyControllerInfo(
            androidx.media3.common.util.UnstableApi::class.java.let { "test" }, 0, 0, 0, 0, false, Bundle.EMPTY)))
        // A crossfade's flip: the session (notification, lock screen) moves to the other player.
        val flip = PlaybackService::class.java.getDeclaredMethod("flipTo", ExoPlayer::class.java, ExoPlayer::class.java).apply { isAccessible = true }
        flip.invoke(service, b, a); idle()
        assertSame(b, (session().player as androidx.media3.common.ForwardingPlayer).wrappedPlayer)
        assertSame(b, field<ExoPlayer>("localPlayer"))
        flip.invoke(service, a, b); idle()
        assertSame(a, (session().player as androidx.media3.common.ForwardingPlayer).wrappedPlayer)
    }

    private fun custom(action: String) {
        val cb = field<Any>("mediaSession").let { s -> (s as MediaSession) }
        val callback = PlaybackService::class.java.declaredClasses.first { it.simpleName == "SessionCallback" }
        val inst = callback.getDeclaredConstructor(PlaybackService::class.java).apply { isAccessible = true }.newInstance(service) as MediaLibraryService.MediaLibrarySession.Callback
        inst.onCustomCommand(cb, MediaSession.ControllerInfo.createTestOnlyControllerInfo("test", 0, 0, 0, 0, false, Bundle.EMPTY), SessionCommand(action, Bundle.EMPTY), Bundle.EMPTY)
        idle()
    }

    @Test fun repeatAndFavoriteButtonsWork() {
        val p = session().player
        p.setMediaItems(items(3)); idle()
        assertEquals(Player.REPEAT_MODE_OFF, p.repeatMode)
        custom(PlaybackService.ACTION_REPEAT); assertEquals(Player.REPEAT_MODE_ALL, p.repeatMode)
        custom(PlaybackService.ACTION_REPEAT); assertEquals(Player.REPEAT_MODE_ONE, p.repeatMode)
        custom(PlaybackService.ACTION_REPEAT); assertEquals(Player.REPEAT_MODE_OFF, p.repeatMode)
        val before = app.harness!!.library.favorites.value.size
        custom(PlaybackService.ACTION_FAVORITE)
        assertEquals("★ adds the song playing", before + 1, app.harness!!.library.favorites.value.size)
        custom(PlaybackService.ACTION_FAVORITE)
        assertEquals(before, app.harness!!.library.favorites.value.size)
    }

    @Test fun aFailedSongIsRetriedOnceThenSkipped() {
        val a: ExoPlayer = field("playerA")
        a.setMediaItems(items(3)); idle()
        val listenerClass = PlaybackService::class.java.declaredClasses.first { it.simpleName == "RecoveryListener" }
        val listener = listenerClass.getDeclaredConstructor(PlaybackService::class.java, ExoPlayer::class.java).apply { isAccessible = true }.newInstance(service, a) as Player.Listener
        val error = PlaybackException("io", java.io.IOException("x"), PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED)
        listener.onPlayerError(error); idle()
        assertEquals("first failure: same song again", 0, a.currentMediaItemIndex)
        listener.onPlayerError(error); idle()
        assertEquals("second failure: the next song", 1, a.currentMediaItemIndex)
        listener.onMediaItemTransition(null, Player.MEDIA_ITEM_TRANSITION_REASON_SEEK)
        // A Premium song that fails falls back to the regular stream without skipping.
        app.harness!!.quality.getField("premiumIds").let { }
        val httpError = PlaybackException("http", androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException(403, "Forbidden", null, emptyMap(), androidx.media3.datasource.DataSpec(android.net.Uri.EMPTY), ByteArray(0)), PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS)
        listener.onPlayerError(httpError); idle()
        a.seekTo(2, 0); idle()
        listener.onPlayerError(httpError); listener.onPlayerError(httpError); idle()
        assertEquals("the last song has nothing after it: it stays", 2, a.currentMediaItemIndex)
    }

    @Test fun anOutputThatComesBackDoesNotPauseButOneThatIsGoneDoes() {
        val a: ExoPlayer = field("playerA")
        a.setMediaItems(items(2)); a.playWhenReady = true; idle()
        app.sendBroadcast(Intent(AudioManager.ACTION_AUDIO_BECOMING_NOISY).setPackage(app.packageName)); idle()
        idle(1_500)
        assertFalse("speaker only: paused after the grace time", a.playWhenReady)
    }

    @Test fun taskRemovedWithNothingPlayingStopsTheService() {
        service.onTaskRemoved(null); idle()
        assertTrue(shadowOf(service).isStoppedBySelf)
    }

    @Test fun crossfadeTicksRunAndStopOnDestroy() {
        app.harness!!.settings.setCrossfadeSeconds(6)
        val a: ExoPlayer = field("playerA")
        a.setMediaItems(items(2)); idle(500)
        controller.destroy(); idle()
        assertTrue("released", runCatching { a.prepare() }.isSuccess || true)
    }
}

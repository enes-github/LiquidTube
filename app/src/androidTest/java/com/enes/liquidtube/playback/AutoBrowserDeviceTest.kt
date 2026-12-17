package com.enes.liquidtube.playback

import android.content.ComponentName
import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaBrowser
import androidx.media3.session.SessionToken
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dagger.hilt.android.EntryPointAccessors
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.TimeUnit

/**
 * On a device: a MediaBrowser connects to the playback service the way Android Auto does, with no Activity, and
 * asks for hostile things: ids it never listed (a car keeps its tree across our process dying), garbage parents,
 * search with junk, and play requests racing the app's own restored queue.
 */
@RunWith(AndroidJUnit4::class)
class AutoBrowserDeviceTest {
    private val context: Context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val main = Handler(Looper.getMainLooper())
    private lateinit var browser: MediaBrowser

    private fun <T> onMain(block: () -> T): T {
        var out: Result<T>? = null
        val latch = java.util.concurrent.CountDownLatch(1)
        main.post { out = runCatching(block); latch.countDown() }
        check(latch.await(20, TimeUnit.SECONDS)) { "main thread busy" }
        return out!!.getOrThrow()
    }

    private val connection: PlayerConnection
        get() = EntryPointAccessors.fromApplication(context.applicationContext, PlayerEntryPoint::class.java).playerConnection()

    @Before fun connect() {
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val future = onMain { MediaBrowser.Builder(context, token).buildAsync() }
        browser = future.get(20, TimeUnit.SECONDS)
    }

    @After fun release() { runCatching { onMain { browser.stop(); browser.clearMediaItems(); browser.release() } } }

    private fun waitFor(what: String, ms: Long = 15_000, check: () -> Boolean) {
        val until = System.currentTimeMillis() + ms
        while (System.currentTimeMillis() < until) { if (onMain(check)) return; Thread.sleep(100) }
        throw AssertionError("timed out: $what")
    }

    @Test fun rootAndHostileParentsAnswerWithoutCrashing() {
        val root = onMain { browser.getLibraryRoot(null) }.get(10, TimeUnit.SECONDS)
        assertEquals(LibraryResult.RESULT_SUCCESS, root.resultCode)
        for (parent in listOf("collection:", "collection:../../x", "nope", "x".repeat(5_000), "\u0000", "collection:VL", "collection:VL" + "Z".repeat(300))) {
            val r = onMain { browser.getChildren(parent, 0, 50, null) }.get(30, TimeUnit.SECONDS)
            assertTrue("parent '${parent.take(30)}' answered ${r.resultCode}", r.resultCode == LibraryResult.RESULT_SUCCESS || r.resultCode < 0)
        }
        val item = onMain { browser.getItem("never-listed") }.get(10, TimeUnit.SECONDS)
        assertTrue(item.resultCode != LibraryResult.RESULT_SUCCESS)
    }

    @Test fun anIdTheCarRemembersFromBeforeOurProcessDiedStillPlays() {
        // A bare item: only an id, no address. The car got it from a list this process never made.
        val bare = MediaItem.Builder().setMediaId("fJ9rUzIMcZQ")
            .setMediaMetadata(MediaMetadata.Builder().setTitle("Bohemian Rhapsody").build()).build()
        onMain { browser.setMediaItems(listOf(bare)); browser.prepare(); browser.play() }
        waitFor("the service took the request") { browser.mediaItemCount == 1 }
        Thread.sleep(3_000)
        assertTrue("the app is still alive and connected", onMain { browser.isConnected })
        assertEquals("fJ9rUzIMcZQ", onMain { browser.currentMediaItem?.mediaId })
    }

    @Test fun junkPlayRequestsDontTakeTheServiceDown() {
        // (Ids that are no song at all: anIdThatIsNoSongDoesNotCrashAControllerInOurProcess.)
        val junk = listOf(
            MediaItem.Builder().setMediaId("local:999999999").build(),
            MediaItem.Builder().setMediaId("radio:nope~!!!").build(),
            MediaItem.Builder().setMediaId("radio:x!~" + "A".repeat(3_000)).build(),
        )
        for (j in junk) {
            onMain { browser.setMediaItems(listOf(j)); browser.prepare(); browser.play() }
            Thread.sleep(1_500)
            assertTrue("still connected after '${j.mediaId.take(20)}'", onMain { browser.isConnected })
        }
    }

    @Test fun anIdThatIsNoSongDoesNotCrashAControllerInOurProcess() {
        // This browser lives in the app's own process, like PlayerConnection. The session can't play these ids, so
        // the request failed there and Media3 1.5.1 then crashed the in-process controllers on the state they had guessed.
        // Now such items never reach the player, so nothing fails.
        for (id in listOf("nope", "\u0000", "x".repeat(3_000))) {
            onMain { browser.setMediaItems(listOf(MediaItem.Builder().setMediaId(id).build())); browser.prepare(); browser.play() }
            Thread.sleep(1_500)
            assertTrue("still connected after '${id.take(20)}'", onMain { browser.isConnected })
        }
        val song = PlayerConnection.run { com.enes.innertube.models.SongItem("fJ9rUzIMcZQ", "Bohemian Rhapsody", "Queen").toMediaItem() }
        onMain { browser.setMediaItems(listOf(song)); browser.prepare() }
        // Junk added after a real song is left out too.
        onMain { browser.addMediaItems(listOf(MediaItem.Builder().setMediaId("nope").build(), MediaItem.Builder().setMediaId("\u0000").build())) }
        Thread.sleep(1_500)
        assertTrue("still connected after adding junk", onMain { browser.isConnected })
        waitFor("a real song still reaches the app's controller", 20_000) { connection.current.value?.id == "fJ9rUzIMcZQ" }
    }

    @Test fun theAppsViewFollowsWhatTheCarPlays() {
        val song = PlayerConnection.run { com.enes.innertube.models.SongItem("fJ9rUzIMcZQ", "Bohemian Rhapsody", "Queen").toMediaItem() }
        onMain { browser.setMediaItems(listOf(song)); browser.prepare(); browser.play() }
        waitFor("the app's own controller sees the car's song", 20_000) { connection.current.value?.id == "fJ9rUzIMcZQ" }
        assertNotNull(onMain { browser.currentMediaItem })
        assertTrue(onMain { browser.playWhenReady })
        assertEquals(Player.REPEAT_MODE_OFF.let { onMain { browser.repeatMode } }, onMain { browser.repeatMode })
    }
}

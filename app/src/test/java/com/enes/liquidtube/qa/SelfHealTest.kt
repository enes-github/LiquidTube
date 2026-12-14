package com.enes.liquidtube.qa

import android.app.Application
import androidx.media3.common.Player
import androidx.media3.exoplayer.offline.Download
import com.enes.innertube.models.SongItem
import com.enes.liquidtube.download.DownloadInfo
import com.enes.liquidtube.playback.StallWatch
import com.enes.liquidtube.playback.StallWatch.Action
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A song that never starts is rescued (fresh start, then skip); a failed download can be downloaded again. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class SelfHealTest {
    @Test fun aSongStuckAtZeroIsRestartedThenSkipped() {
        val w = StallWatch(limitMs = 15_000)
        var t = 0L
        fun tick(state: Int = Player.STATE_BUFFERING, pos: Long = 0, id: String = "melek", pwr: Boolean = true) = w.check(t, id, pwr, state, pos).also { t += 1_000 }
        assertEquals(Action.NONE, tick())                     // a new song: watching starts
        repeat(15) { assertEquals("still within the limit", Action.NONE, tick()) }
        assertEquals("15 s at 0:00 while 'playing': a fresh start", Action.RECOVER, tick())
        repeat(14) { assertEquals(Action.NONE, tick()) }
        assertEquals("stuck again: skip it", Action.SKIP, tick())
    }

    @Test fun progressOrPauseIsNotAStall() {
        val w = StallWatch(limitMs = 3_000)
        var t = 0L
        w.check(t, "a", true, Player.STATE_BUFFERING, 0)
        for (i in 1..20) { t += 1_000; assertEquals("position moving", Action.NONE, w.check(t, "a", true, Player.STATE_BUFFERING, i * 1_000L)) }
        for (i in 1..20) { t += 1_000; assertEquals("paused", Action.NONE, w.check(t, "a", false, Player.STATE_BUFFERING, 20_000)) }
        for (i in 1..20) { t += 1_000; assertEquals("playing normally", Action.NONE, w.check(t, "a", true, Player.STATE_READY, 20_000)) }
        // A new song resets the watch (and its one fresh start).
        t += 1_000; assertEquals(Action.NONE, w.check(t, "b", true, Player.STATE_BUFFERING, 0))
        repeat(3) { t += 1_000; w.check(t, "b", true, Player.STATE_BUFFERING, 0) }
        t += 1_000; assertEquals(Action.RECOVER, w.check(t, "b", true, Player.STATE_BUFFERING, 0))
    }

    @Test fun aFailedDownloadOffersDownloadAgain() {
        val s = SongItem("melek", "Melek", "Hadise")
        val failed = DownloadInfo(s, Download.STATE_FAILED, 30f)
        assertTrue(failed.isFailed); assertFalse(failed.isActive); assertFalse(failed.isDone)
        assertFalse(DownloadInfo(s, Download.STATE_DOWNLOADING, 30f).isFailed)
        assertTrue(DownloadInfo(s, Download.STATE_COMPLETED, 100f).isDone)
    }
}

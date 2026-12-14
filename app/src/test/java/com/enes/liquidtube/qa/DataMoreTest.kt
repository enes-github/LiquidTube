package com.enes.liquidtube.qa

import android.app.ActivityManager
import android.app.Application
import android.app.ApplicationExitInfo
import android.content.ClipboardManager
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.test.core.app.ApplicationProvider
import com.enes.liquidtube.data.NetworkMonitor
import com.enes.liquidtube.data.ProblemReport
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowNetworkCapabilities
import java.io.File

/** The connection watcher (real checks against [FakeWeb]) and the crash/problem reports. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class DataMoreTest {
    private val context: Application get() = ApplicationProvider.getApplicationContext()
    private val cm get() = context.getSystemService(ConnectivityManager::class.java)

    @Before fun setUp() { FakeWeb.install(); FakeWeb.reset() }
    @After fun tearDown() = FakeWeb.reset()

    private fun internet(on: Boolean, validated: Boolean = on) {
        val sh = shadowOf(cm)
        if (!on) { sh.setDefaultNetworkActive(false); sh.setNetworkCapabilities(cm.activeNetwork, null); return }
        val caps = ShadowNetworkCapabilities.newInstance()
        shadowOf(caps).addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        if (validated) shadowOf(caps).addCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        sh.setNetworkCapabilities(cm.activeNetwork, caps)
    }

    private fun waitFor(ms: Long = 4_000, cond: () -> Boolean): Boolean { val end = System.currentTimeMillis() + ms; while (System.currentTimeMillis() < end) { if (cond()) return true; Thread.sleep(25) }; return cond() }

    @Test fun onlineWhenAProbeAnswers204() {
        internet(true)
        FakeWeb.on("https://www.gstatic.com/generate_204", code = 204)
        val m = NetworkMonitor(context)
        m.reportFailure()
        assertTrue(waitFor { m.online.value })
        assertTrue("probes are plain requests, no cookies", FakeWeb.sent.all { "Cookie" !in it.headers })
    }

    @Test fun offlineOnlyAfterTwoFailedChecks() {
        internet(true)
        FakeWeb.on("https://www.gstatic.com/generate_204", code = 204)
        val m = NetworkMonitor(context)
        assertTrue(waitFor { m.online.value })
        // A captive portal / dead Wi-Fi: both probes answer something else than 204.
        FakeWeb.reset(); FakeWeb.on("https://www.gstatic.com/", code = 302); FakeWeb.failOn("https://www.youtube.com/")
        m.reportFailure()
        assertTrue("a second check confirms it", waitFor(5_000) { !m.online.value })
        // Back: the next good check brings it online (one success is enough).
        FakeWeb.reset(); FakeWeb.on("https://www.youtube.com/generate_204", code = 204)
        m.reportFailure()
        assertTrue(waitFor { m.online.value })
    }

    @Test fun noNetworkAtAllIsOfflineAtOnceAndForegroundTrustsAValidatedOne() {
        internet(false)
        val m = NetworkMonitor(context)
        m.reportFailure()
        assertTrue(waitFor { !m.online.value })
        assertFalse(m.isUnmetered())
        internet(true, validated = true)
        FakeWeb.failOn("https://")   // the probes would fail, but the system has verified the network
        m.onForeground()
        assertTrue("validated by the system: trusted right away", waitFor { m.online.value })
        m.onForeground()   // already online: just a check
    }

    @Test fun networkCallbacksTriggerChecks() {
        internet(true)
        FakeWeb.on("https://www.gstatic.com/generate_204", code = 204)
        val m = NetworkMonitor(context)
        val callbacks = shadowOf(cm).networkCallbacks.toList()
        assertTrue(callbacks.isNotEmpty())
        val net = cm.activeNetwork!!
        callbacks.forEach { it.onAvailable(net); it.onCapabilitiesChanged(net, cm.getNetworkCapabilities(net)!!) }
        assertTrue(waitFor { m.online.value })
        internet(false)
        callbacks.forEach { it.onLost(net) }
        assertTrue("the last network gone: offline without asking", waitFor { !m.online.value })
    }

    // ------------------------------------------------------------ problem reports

    @Test fun redactionRemovesSecretsLinksAndEmails() {
        val raw = "Cookie: SAPISID=abc; Authorization: Bearer xyz\nGET https://music.youtube.com/watch?v=1&sig=SECRET token=t0k mail me at a.b+c@example.co.uk key=K"
        val out = ProblemReport.redact(raw)
        listOf("abc", "xyz", "SECRET", "t0k", "a.b+c@example.co.uk", "watch?v").forEach { assertFalse("$it leaked: $out", it in out) }
        assertTrue(out.contains("https://music.youtube.com/…")); assertTrue(out.contains("[email]"))
    }

    @Test fun aCrashIsSavedShownAndCleared() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        var passedOn = false
        Thread.setDefaultUncaughtExceptionHandler { _, _ -> passedOn = true }
        try {
            ProblemReport.init(context)
            val handler = Thread.getDefaultUncaughtExceptionHandler()!!
            handler.uncaughtException(Thread.currentThread(), IllegalStateException("boom with token=SECRET and me@mail.com"))
            assertTrue("Android still closes the app as usual", passedOn)
            val crash = ProblemReport.pendingCrash()
            assertNotNull(crash); assertTrue(crash!!.contains("IllegalStateException")); assertFalse(crash.contains("SECRET")); assertFalse(crash.contains("me@mail.com"))
            assertTrue(ProblemReport.lastProblem(context)!!.contains("boom"))
            ProblemReport.clearCrash()
            assertNull(ProblemReport.pendingCrash())
            assertNotNull("history kept for Settings", ProblemReport.lastProblem(context))
            ProblemReport.clearAll(context)
            assertNull(ProblemReport.lastProblem(context))
            assertTrue(File(context.filesDir, "crash/cleared").exists())
        } finally { Thread.setDefaultUncaughtExceptionHandler(previous) }
    }

    @Test fun androidsOwnExitReasonsAreListed() {
        ProblemReport.init(context)
        ProblemReport.clearAll(context)
        val am = context.getSystemService(ActivityManager::class.java)
        val info = org.robolectric.shadows.ShadowActivityManager.ApplicationExitInfoBuilder.newBuilder()
            .setReason(ApplicationExitInfo.REASON_ANR).setTimestamp(System.currentTimeMillis() + 10_000).setDescription("input dispatching timed out https://x.y/z?token=1")
            .setProcessName(context.packageName).build()
        shadowOf(am).addApplicationExitInfo(info)
        val text = ProblemReport.lastProblem(context)
        assertNotNull(text); assertTrue(text!!.contains("Not responding")); assertTrue(text.contains("Closed by Android")); assertFalse(text.contains("token=1"))
    }

    @Test fun sendingOpensAPrefilledIssueAndCopiesTheReport() = runBlocking {
        ProblemReport.send(context, "Crash on thread \"main\" at x\n\njava.lang.RuntimeException: boom\n" + "at a.b.C(D.kt:1)\n".repeat(2_000))
        val intent = shadowOf(context).nextStartedActivity
        assertNotNull(intent)
        val url = intent.data.toString()
        assertTrue(url.startsWith("https://github.com/enes-github/LiquidTube/issues/new?title=Crash"))
        assertTrue("a link GitHub accepts", url.length < 8_000)
        val clip = context.getSystemService(ClipboardManager::class.java).primaryClip!!.getItemAt(0).text.toString()
        assertTrue(clip.contains("**Device**")); assertTrue(clip.contains("RuntimeException"))
        ProblemReport.send(context, null)
        assertTrue(shadowOf(context).nextStartedActivity.data.toString().contains("title=Problem"))
    }
}

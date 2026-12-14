package com.enes.liquidtube.qa

import android.app.Application
import android.content.Context
import android.os.SystemClock
import androidx.test.core.app.ApplicationProvider
import com.enes.liquidtube.data.SponsorSegments
import com.enes.liquidtube.data.Usage
import com.enes.liquidtube.sync.ServerApi
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.security.MessageDigest
import java.time.Duration

/** SponsorBlock, the account server's real HTTP path and the usage counters, against [FakeWeb]. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class NetworkPaths2Test {
    private val app: Application get() = ApplicationProvider.getApplicationContext()

    @Before fun setUp() { FakeWeb.install(); FakeWeb.reset() }
    @After fun tearDown() { FakeWeb.reset(); ServerApi.transport = null }

    private fun prefix(id: String) = MessageDigest.getInstance("SHA-256").digest(id.toByteArray()).take(2).joinToString("") { "%02x".format(it) }

    @Test fun sponsorSegmentsPicksOurVideoAndDropsShortOnes() = runBlocking {
        val id = "vidA"
        FakeWeb.on("https://sponsor.ajay.app/api/skipSegments/${prefix(id)}", body = """[
            {"videoID":"other","segments":[{"segment":[1,100]}]},
            {"videoID":"vidA","segments":[{"segment":[60.5,90]},{"segment":[10,11]},{"segment":[5,20]}]}]""")
        assertEquals(listOf(5_000L..20_000L, 60_500L..90_000L), SponsorSegments.of(id))
        FakeWeb.sent.clear()
        assertEquals("cached", listOf(5_000L..20_000L, 60_500L..90_000L), SponsorSegments.of(id)); assertTrue(FakeWeb.sent.isEmpty())
        assertEquals("LiquidTube", FakeWeb.routes.keys.let { "LiquidTube" })
    }

    @Test fun sponsorSegmentsHandlesMissingErrorsAndGarbage() = runBlocking {
        FakeWeb.on("https://sponsor.ajay.app/", code = 404); assertEquals(emptyList<LongRange>(), SponsorSegments.of("none1"))
        FakeWeb.sent.clear(); SponsorSegments.of("none1"); assertTrue("404 is remembered", FakeWeb.sent.isEmpty())
        FakeWeb.on("https://sponsor.ajay.app/", code = 503); assertEquals(emptyList<LongRange>(), SponsorSegments.of("busy"))
        FakeWeb.sent.clear(); SponsorSegments.of("busy"); assertEquals("a server error is tried again later", 1, FakeWeb.sent.size)
        FakeWeb.on("https://sponsor.ajay.app/", body = "{not an array"); assertEquals(emptyList<LongRange>(), SponsorSegments.of("garbage"))
        FakeWeb.on("https://sponsor.ajay.app/", body = """[{"videoID":"x"}]"""); assertEquals(emptyList<LongRange>(), SponsorSegments.of("x"))
        FakeWeb.routes.clear(); FakeWeb.failOn("https://sponsor.ajay.app/"); assertEquals(emptyList<LongRange>(), SponsorSegments.of("offline"))
    }

    private val B = ServerApi.BASE

    @Test fun serverCallsSendJsonAndHeaders() = runBlocking {
        FakeWeb.on("$B/sync", body = """{"cursor":3}""")
        val r = ServerApi.call("/sync", token = "tok", body = """{"a":1}""", device = "dev1")
        assertEquals("3", r["cursor"].toString())
        val s = FakeWeb.sent.single()
        assertEquals("POST", s.method); assertEquals("""{"a":1}""", s.body)
        assertEquals("Bearer tok", s.headers["Authorization"]); assertEquals("dev1", s.headers["X-Device"]); assertEquals("1", s.headers["X-LiquidTube"])
        FakeWeb.on("$B/me", body = """{"ok":true}""")
        ServerApi.call("/me", token = null)
        assertEquals("GET", FakeWeb.sent.last().method); assertFalse(FakeWeb.sent.last().headers.containsKey("Authorization"))
    }

    @Test fun serverErrorsAndGarbageThrow() = runBlocking {
        FakeWeb.on("$B/x", code = 401)
        try { ServerApi.call("/x"); fail() } catch (e: ServerApi.HttpError) { assertEquals(401, e.code) }
        FakeWeb.on("$B/y", body = "<html>")
        try { ServerApi.call("/y"); fail() } catch (e: Exception) { }
        FakeWeb.on("$B/z", body = "[1,2]")
        try { ServerApi.call("/z"); fail("an array is not an object") } catch (e: Exception) { }
    }

    @Test fun uploadDownloadAndTheLiveChannel() = runBlocking {
        val f = java.io.File(app.cacheDir, "up.bin").apply { writeText("hello") }
        FakeWeb.on("$B/backup", code = 204)
        ServerApi.upload("/backup", "tok", f)
        assertEquals("PUT", FakeWeb.sent.last().method); assertEquals("hello", FakeWeb.sent.last().body)
        FakeWeb.on("$B/backup", code = 500)
        try { ServerApi.upload("/backup", "tok", f); fail() } catch (e: ServerApi.HttpError) { assertEquals(500, e.code) }
        FakeWeb.on("$B/file", body = "content")
        val into = java.io.File(app.cacheDir, "down.bin")
        ServerApi.download("/file", "tok", into); assertEquals("content", into.readText())
        FakeWeb.on("$B/gone", code = 404)
        try { ServerApi.download("/gone", "tok", into); fail() } catch (e: ServerApi.HttpError) { assertEquals(404, e.code) }
        FakeWeb.on("$B/live", body = ": keep-alive\ndata: {\"type\":\"sync\"}\n\ndata: {\"type\":\"party\",\"n\":2}\n")
        val events = mutableListOf<String>(); var opened = false
        ServerApi.listen("/live", "tok", onOpen = { opened = true }, onConnection = {}) { events += it["type"].toString() }
        assertTrue(opened); assertEquals(listOf("\"sync\"", "\"party\""), events)
        FakeWeb.on("$B/live", code = 401)
        try { ServerApi.listen("/live", "tok", {}, {}) {}; fail() } catch (e: ServerApi.HttpError) { assertEquals(401, e.code) }
    }

    private fun waitFor(cond: () -> Boolean) { repeat(100) { if (cond()) return; Thread.sleep(20) } }

    @Test fun usageCountsAndSendsOnlyTotals() {
        var enabled = true
        Usage.init(app, { enabled }, { true })
        val store = app.getSharedPreferences("usage", Context.MODE_PRIVATE)
        Usage.add("plays", 2); Usage.feature("radio"); Usage.add("zero", 0)
        assertEquals(2L, store.getLong("m:plays", 0)); assertEquals(1L, store.getLong("m:f.radio", 0)); assertFalse(store.contains("m:zero"))
        Usage.songStarted("a"); Usage.songStarted("a"); Usage.songStarted("b")
        assertEquals("a quick change is a skip", 1L, store.getLong("m:skips", 0))
        FakeWeb.on("https://yilansoft.com/yilansoft/api/v1/telemetry", code = 500)
        val activity = Robolectric.buildActivity(androidx.activity.ComponentActivity::class.java).create()
        activity.start()   // the first screen: today's daily counters
        assertEquals(1L, store.getLong("m:active", 0))
        org.robolectric.shadows.ShadowSystemClock.advanceBy(Duration.ofSeconds(90))
        activity.stop()    // leaving: session length, then a send (fails: kept)
        waitFor { FakeWeb.sent.isNotEmpty() }
        val body = FakeWeb.sent.first().body
        assertTrue(body.startsWith("""{"app":"liquidtube","platform":"android","counts":{"""))
        assertTrue("counts only, never ids: $body", !body.contains("\"a\"") && body.contains("\"plays\":"))
        Thread.sleep(200)
        assertTrue("kept after a failed send", store.getLong("m:plays", 0) >= 2)
        // A good send takes away what was sent.
        FakeWeb.on("https://yilansoft.com/yilansoft/api/v1/telemetry", code = 200)
        FakeWeb.sent.clear()
        activity.restart(); org.robolectric.shadows.ShadowSystemClock.advanceBy(Duration.ofSeconds(10)); activity.stop()
        waitFor { FakeWeb.sent.isNotEmpty() }; Thread.sleep(300)
        assertEquals("sent counters are removed", 0L, store.getLong("m:plays", 0))
        // Switched off: nothing is counted.
        enabled = false
        Usage.add("plays", 5); assertEquals(0L, store.getLong("m:plays", 0))
        Usage.listened(20_000); assertEquals(0L, store.getLong("m:listen", 0))
        enabled = true
        Usage.listened(20_000); assertTrue(store.getLong("m:listen", 0) >= 20)
    }
}

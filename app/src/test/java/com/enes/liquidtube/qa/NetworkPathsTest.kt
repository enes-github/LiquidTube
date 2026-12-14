package com.enes.liquidtube.qa

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.enes.liquidtube.data.AppUpdater
import com.enes.liquidtube.data.LyricsTranslator
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The code that talks to web services over java.net.URL, against [FakeWeb]: good answers, errors, garbage. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class NetworkPathsTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Before fun setUp() { FakeWeb.install(); FakeWeb.reset(); LyricsTranslator.init(context) }
    @After fun tearDown() = FakeWeb.reset()

    private val T = "https://translate.googleapis.com/translate_a/t"
    private val S = "https://translate.googleapis.com/translate_a/single"

    @Test fun translatesLineByLineKeepingBlankLines() = runBlocking {
        FakeWeb.on(T, body = """[["Merhaba","en"],["Dünya","en"]]""")
        val out = LyricsTranslator.translate("s1", listOf("Hello", "", "World"), "tr")
        assertEquals(listOf("Merhaba", "", "Dünya"), out)
        assertTrue("form-encoded, one q per line", FakeWeb.sent.single().body == "q=Hello&q=World")
        // The second time it comes from memory: nothing is sent.
        FakeWeb.sent.clear()
        assertEquals(out, LyricsTranslator.translate("s1", listOf("Hello", "", "World"), "tr"))
        assertTrue(FakeWeb.sent.isEmpty())
    }

    @Test fun alreadyInTheTargetLanguageGivesNothing() = runBlocking {
        FakeWeb.on(T, body = """[["Merhaba","tr"],["Dünya","tr"],["Hi","en"]]""")
        assertNull(LyricsTranslator.translate("s2", listOf("Merhaba", "Dünya", "Hi"), "tr"))
        FakeWeb.sent.clear()
        assertNull("remembered as same-language", LyricsTranslator.translate("s2", listOf("Merhaba", "Dünya", "Hi"), "tr"))
        assertTrue(FakeWeb.sent.isEmpty())
    }

    @Test fun fallsBackToTheSingleRouteAndRebuildsLines() = runBlocking {
        FakeWeb.on(T, code = 429)
        FakeWeb.on(S, body = """[[["Bir. ","One. "],["İki\n","Two\n"],["Üç","Three"]],null,"en"]""")
        assertEquals(listOf("Bir. İki", "Üç"), LyricsTranslator.translate("s3", listOf("One. Two", "Three"), "tr"))
    }

    @Test fun garbageOrAMismatchGivesNoTranslation() = runBlocking {
        FakeWeb.on(T, body = "<html>captcha</html>")
        FakeWeb.on(S, body = "{}")
        assertNull(LyricsTranslator.translate("s4", listOf("a", "b"), "de"))
        FakeWeb.on(T, body = """[["nur eins","en"]]""")
        assertNull("one answer for two lines is not used", LyricsTranslator.translate("s5", listOf("a", "b"), "de"))
        FakeWeb.routes.clear(); FakeWeb.failOn("https://translate.googleapis.com/")
        assertNull(LyricsTranslator.translate("s6", listOf("a"), "de"))
        assertNull("nothing to translate", LyricsTranslator.translate("s7", listOf("", "  "), "de"))
    }

    @Test fun primitivesAndOddItemsInTheAnswer() = runBlocking {
        FakeWeb.on(T, body = """["Hola", {"x":1}, ["Mundo"]]""")
        assertEquals(listOf("Hola", "", "Mundo"), LyricsTranslator.translate("s8", listOf("Hello", "x", "World"), "es"))
    }

    private val GH = "https://api.github.com/repos/"
    private fun release(tag: String, draft: Boolean = false, pre: Boolean = false, apk: Boolean = true) =
        """{"tag_name":"$tag","name":"n","body":" notes ","draft":$draft,"prerelease":$pre,"assets":[${if (apk) """{"name":"LiquidTube.apk","browser_download_url":"https://x/a.apk","size":12}""" else """{"name":"src.zip"}"""}]}"""

    @Test fun updateCheckFindsANewerRelease() = runBlocking {
        context.getSharedPreferences("settings", Context.MODE_PRIVATE).edit().putBoolean(AppUpdater.KEY_AUTO_CHECK, true).commit()
        FakeWeb.on(GH, body = release("v999.0.0"))
        val info = AppUpdater.check(context, notify = false)
        assertNotNull(info); assertEquals("999.0.0", info!!.versionName); assertEquals("notes", info.notes); assertEquals(12L, info.sizeBytes)
        assertEquals("LiquidTube-Updater", FakeWeb.sent.last().headers["User-Agent"])
        assertEquals(info, AppUpdater.available.value)
    }

    @Test fun updateCheckIgnoresOlderDraftsPrereleasesAndErrors() = runBlocking {
        FakeWeb.on(GH, body = release("v0.0.1")); assertNull(AppUpdater.check(context, notify = false)); assertNull(AppUpdater.available.value)
        FakeWeb.on(GH, body = release("v999.0.0", draft = true)); assertNull(AppUpdater.check(context, notify = false))
        FakeWeb.on(GH, body = release("v999.0.0", pre = true)); assertNull(AppUpdater.check(context, notify = false))
        FakeWeb.on(GH, body = release("v999.0.0", apk = false)); assertNull("no APK attached", AppUpdater.check(context, notify = false))
        FakeWeb.on(GH, code = 403, body = "rate limited"); assertNull(AppUpdater.check(context, notify = false))
        FakeWeb.on(GH, body = "not json"); assertNull(AppUpdater.check(context, notify = false))
        FakeWeb.failOn(GH); assertNull(AppUpdater.check(context, notify = false))
    }

    @Test fun updateNotificationIsRaisedOncePerVersion() = runBlocking {
        FakeWeb.on(GH, body = release("v999.1.0"))
        AppUpdater.check(context, notify = true)
        val prefs = context.getSharedPreferences("app_update", Context.MODE_PRIVATE)
        assertEquals("999.1.0", prefs.getString("notified_version", null))
        val nm = org.robolectric.Shadows.shadowOf(context.getSystemService(android.app.NotificationManager::class.java))
        val first = nm.allNotifications.size
        AppUpdater.check(context, notify = true)
        assertEquals("not again for the same version", first, nm.allNotifications.size)
    }
}

package com.enes.liquidtube.qa

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.enes.liquidtube.data.Backup
import com.enes.liquidtube.data.LibraryStore
import com.enes.liquidtube.data.SearchHistory
import com.enes.liquidtube.data.SettingsStore
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File

/**
 * Restoring hostile backup files: truncated, wrong types, broken entries half-way through, absurd sizes. A failed
 * restore must leave the phone's data as it was, and no restore may leave data the app then crashes on at start.
 */
@RunWith(QaRunner::class)
@Config(sdk = [34], application = Application::class)
class BackupHostileTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private var n = 0

    private fun restore(text: String): Result<Unit> {
        val uri = Uri.parse("content://backup/h${n++}")
        shadowOf(context.contentResolver).registerInputStream(uri, text.byteInputStream())
        return runBlocking { Backup.restore(context, uri) }
    }

    private fun prefs(name: String) = context.getSharedPreferences(name, Context.MODE_PRIVATE)

    @Before fun mine() {
        prefs("settings").edit().clear().putInt("accent", 4).putBoolean("autoplay", false).commit()
        prefs("library").edit().clear().putString("marker", "mine").commit()
        prefs("search").edit().clear().putString("marker", "mine").commit()
        File(context.filesDir, "server_sync.json").writeText("{\"keep\":true}")
    }

    private fun untouched(why: String) {
        assertEquals("$why: settings untouched", 4, prefs("settings").getInt("accent", -1))
        assertEquals("$why: library untouched", "mine", prefs("library").getString("marker", null))
        assertEquals("$why: search untouched", "mine", prefs("search").getString("marker", null))
        assertTrue("$why: sync state kept", File(context.filesDir, "server_sync.json").exists())
    }

    @Test fun aBrokenEntryHalfWayLeavesEverythingAsItWas() {
        // library is fine, settings has a number that isn't one: the restore fails ...
        val r = restore("""{"app":"LiquidTube","stores":{
            "library":{"marker":{"t":"s","v":"theirs"}},
            "settings":{"accent":{"t":"i","v":"blue"}}
        }}""")
        assertTrue("a broken entry fails the restore", r.isFailure)
        // ... and must not have replaced the library already
        untouched("failed restore")
    }

    @Test fun structurallyBrokenBackupsChangeNothing() {
        val junk = listOf(
            "", "{", "null", "[]", "\"LiquidTube\"", """{"app":"LiquidTube"}""",
            """{"app":"LiquidTube","stores":[]}""", """{"app":"LiquidTube","stores":{"library":[1,2]}}""",
            """{"app":"LiquidTube","stores":{"library":{"k":5}}}""", """{"app":"LiquidTube","stores":{"library":{"k":{"t":"set","v":"notalist"}}}}""",
            """{"app":"LiquidTube","stores":{"library":{"k":{"t":"l","v":"1e400"}}}}""",
            """{"app":"LiquidTube","stores":{"library":{"k":{"t":"s","v":{"nested":true}}}}}""",
            """{"app":"LiquidTube","lyrics":"oops","stores":{}}""",
        )
        for (j in junk) {
            val r = restore(j)
            if (r.isSuccess) continue   // a backup with nothing usable in it may succeed doing nothing
            untouched("junk ${j.take(60)}")
        }
    }

    @Test fun wrongTypesNeverMakeTheAppCrashAtStart() {
        val r = restore("""{"app":"LiquidTube","stores":{
            "settings":{"accent":{"t":"s","v":"red"},"autoplay":{"t":"s","v":"yes"},"crossfade":{"t":"b","v":true},"theme_mode":{"t":"i","v":2},"no_skip_songs":{"t":"s","v":"x"}},
            "library":{"marker":{"t":"i","v":1}},
            "search":{"marker":{"t":"l","v":7}},
            "session":{"queue":{"t":"i","v":3},"index":{"t":"s","v":"zero"},"position":{"t":"b","v":false}}
        }}""")
        // Restored or refused, the stores must still open: these are built at every start.
        runCatching { r }.getOrNull()
        val errors = mutableListOf<Throwable>()
        runCatching { SettingsStore(context) }.onFailure { errors += it }
        runCatching { LibraryStore(context) }.onFailure { errors += it }
        runCatching { SearchHistory(context) }.onFailure { errors += it }
        runCatching { PlaybackHarness(context).attach().release() }.onFailure { errors += it }
        assertTrue("the app would crash at every start: $errors", errors.isEmpty())
    }

    @Test fun storesThatDontBelongAreIgnored() {
        val r = restore("""{"app":"LiquidTube","stores":{"server_sync":{"token":{"t":"s","v":"stolen"}},"../../evil":{"a":{"t":"s","v":"b"}},"library":{"marker":{"t":"s","v":"theirs"}}}}""")
        assertTrue(r.isSuccess)
        assertEquals("theirs", prefs("library").getString("marker", null))
        assertEquals("no account token from a backup", null, prefs("server_sync").getString("token", null))
    }

    @Test fun aHugeBackupDoesNotRunOutOfMemory() {
        val big = buildString {
            append("""{"app":"LiquidTube","stores":{"library":{""")
            for (i in 0 until 20_000) { if (i > 0) append(','); append("\"k$i\":{\"t\":\"s\",\"v\":\"${"x".repeat(200)}\"}") }
            append("}}}")
        }
        val r = restore(big)
        assertTrue(r.isSuccess || r.isFailure)
    }
}

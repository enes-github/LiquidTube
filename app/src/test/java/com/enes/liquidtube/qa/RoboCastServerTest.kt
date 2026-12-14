package com.enes.liquidtube.qa

import android.app.Application
import android.net.Uri
import androidx.media3.common.C
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import com.enes.liquidtube.playback.cast.CastServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Ignore
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.net.ServerSocket
import java.net.Socket

/**
 * The phone's little web server for Cast speakers, driven over the loopback interface only (no outside network).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class RoboCastServerTest {
    private val mp4 = ByteArray(100_000) { (it % 251).toByte() }.also { "ftyp".toByteArray().copyInto(it, 4) }
    private val webm = ByteArray(5_000) { 7 }.also { it[0] = 0x1A; it[1] = 0x45 }

    private var bytes = mp4
    private var unknownLength = false
    private var failOpen = false
    private val opened = mutableListOf<DataSpec>()

    private inner class Source : DataSource {
        private var pos = 0
        override fun addTransferListener(transferListener: TransferListener) {}
        override fun open(dataSpec: DataSpec): Long {
            opened += dataSpec
            if (failOpen) throw java.io.IOException("offline")
            pos = dataSpec.position.toInt().coerceAtMost(bytes.size)
            return if (unknownLength) C.LENGTH_UNSET.toLong() else (bytes.size - pos).toLong()
        }
        override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
            if (pos >= bytes.size) return C.RESULT_END_OF_INPUT
            val n = minOf(length, bytes.size - pos, 3_000)   // short reads, like a network source
            System.arraycopy(bytes, pos, buffer, offset, n); pos += n
            return n
        }
        override fun getUri(): Uri? = null
        override fun close() {}
    }

    private lateinit var server: CastServer
    private val port get() = (CastServer::class.java.getDeclaredField("server").apply { isAccessible = true }.get(server) as ServerSocket).localPort
    private val token get() = CastServer::class.java.getDeclaredField("token").apply { isAccessible = true }.get(server) as String

    @Before fun start() {
        server = CastServer(object : DataSource.Factory { override fun createDataSource(): DataSource = Source() })
        server.start()
        assertTrue(server.isRunning)
    }

    @After fun stop() { server.stop(); assertFalse(server.isRunning) }

    private class Reply(val status: Int, val headers: Map<String, String>, val body: ByteArray, val raw: String)

    private fun request(text: String): Reply {
        Socket("127.0.0.1", port).use { s ->
            s.soTimeout = 10_000
            s.getOutputStream().write(text.toByteArray(Charsets.ISO_8859_1)); s.getOutputStream().flush(); s.shutdownOutput()
            val all = ByteArrayOutputStream().also { s.getInputStream().copyTo(it) }.toByteArray()
            val split = (0 until all.size - 3).firstOrNull { all[it] == '\r'.code.toByte() && all[it + 1] == '\n'.code.toByte() && all[it + 2] == '\r'.code.toByte() && all[it + 3] == '\n'.code.toByte() }
                ?: return Reply(-1, emptyMap(), ByteArray(0), String(all, Charsets.ISO_8859_1))
            val head = String(all, 0, split, Charsets.ISO_8859_1).split("\r\n")
            val status = head[0].split(' ')[1].toInt()
            val headers = head.drop(1).associate { it.substringBefore(':').lowercase() to it.substringAfter(':').trim() }
            return Reply(status, headers, all.copyOfRange(split + 4, all.size), head.joinToString("\n"))
        }
    }

    private fun get(path: String, vararg extra: String, method: String = "GET") =
        request("$method $path HTTP/1.1\r\nHost: x\r\n" + extra.joinToString("") { "$it\r\n" } + "\r\n")

    @Test fun wrongTokenPathOrMethodIs404() {
        assertEquals(404, get("/nottoken/abcdefghijk").status)
        assertEquals(404, get("/$token").status)
        assertEquals(404, get("/$token/abc/def").status)
        assertEquals(404, get("/$token/../../etc").status)
        assertEquals(404, get("/$token/local:42").status)            // files on the phone are never served
        assertEquals(404, get("/$token/abcdefghijk", method = "POST").status)
        assertTrue(opened.isEmpty())
    }

    @Test fun preflightIs204() {
        val r = get("/anything", method = "OPTIONS")
        assertEquals(204, r.status)
        assertEquals("Range", r.headers["access-control-allow-headers"])
    }

    @Test fun wholeSongWithType() {
        val r = get("/$token/abcdefghijk?x=1")
        assertEquals(200, r.status)
        assertEquals("audio/mp4", r.headers["content-type"])
        assertEquals(mp4.size.toString(), r.headers["content-length"])
        assertTrue(mp4.contentEquals(r.body))
        assertEquals("https://music.youtube.com/watch?v=abcdefghijk", opened.single().uri.toString())
        assertEquals("abcdefghijk", opened.single().key)
    }

    @Test fun webmIsRecognised() {
        bytes = webm
        assertEquals("audio/webm", get("/$token/abcdefghijk").headers["content-type"])
    }

    @Test fun rangeRequests() {
        val r = get("/$token/abcdefghijk", "Range: bytes=10-19")
        assertEquals(206, r.status)
        assertEquals("bytes 10-19/${mp4.size}", r.headers["content-range"])
        assertTrue(mp4.copyOfRange(10, 20).contentEquals(r.body))
        val open = get("/$token/abcdefghijk", "Range: bytes=99990-")
        assertEquals(206, open.status)
        assertEquals(10, open.body.size)
        val past = get("/$token/abcdefghijk", "Range: bytes=10-999999999")
        assertEquals("bytes 10-${mp4.size - 1}/${mp4.size}", past.headers["content-range"])
    }

    @Test fun rangePastTheEndIs416() {
        val r = get("/$token/abcdefghijk", "Range: bytes=${mp4.size}-")
        assertEquals(416, r.status)
        assertEquals("bytes */${mp4.size}", r.headers["content-range"])
    }

    @Test fun laterRangesKeepTheTypeSeenAtTheStart() {
        bytes = webm
        get("/$token/abcdefghijk")
        assertEquals("audio/webm", get("/$token/abcdefghijk", "Range: bytes=100-").headers["content-type"])
    }

    @Test fun headSendsNoBody() {
        val r = get("/$token/abcdefghijk", method = "HEAD")
        assertEquals(200, r.status)
        assertEquals(0, r.body.size)
    }

    @Test fun unknownLengthStreamsWithoutContentLength() {
        unknownLength = true
        val r = get("/$token/abcdefghijk", "Range: bytes=0-")
        assertEquals(200, r.status)                    // no total: not a partial answer
        assertFalse(r.headers.containsKey("content-length"))
        assertTrue(mp4.contentEquals(r.body))
    }

    @Test fun sourceFailureIs502() {
        failOpen = true
        assertEquals(502, get("/$token/abcdefghijk").status)
    }

    @Test fun headerNamesAreCaseInsensitive() {
        assertEquals(206, get("/$token/abcdefghijk", "rAnGe: bytes=0-0").status)
    }

    @Test fun hugeRequestLineIsDropped() {
        val r = request("GET /" + "a".repeat(20_000) + " HTTP/1.1\r\n\r\n")
        assertTrue(r.status == -1 || r.status == 404)
    }

    @Test fun garbageRequest() {
        assertEquals(404, request("\r\n\r\n").status)
        assertEquals(-1, request("").status)
    }

    /**
     * BUG: "bytes=500-100" (end before start) computes a negative length; writing the first chunk then throws
     * IndexOutOfBoundsException before the buffered header is flushed, so the speaker gets no reply at all
     * (connection closed). Should be 416.
     */
    @Test fun bug_reversedRangeGetsANegativeContentLength() {
        val r = get("/$token/abcdefghijk", "Range: bytes=500-100")
        assertEquals("reply was: ${r.raw}", 416, r.status)
    }

    /** BUG: a suffix range ("bytes=-100", the last 100 bytes, which some players use to read an index) returns the whole file as 206. */
    @Test fun bug_suffixRangeIsIgnored() {
        val r = get("/$token/abcdefghijk", "Range: bytes=-100")
        assertEquals("bytes ${mp4.size - 100}-${mp4.size - 1}/${mp4.size}", r.headers["content-range"])
        assertEquals(100, r.body.size)
    }

    @Test fun urlNeedsARunningServer() {
        server.stop()
        assertEquals(null, server.urlFor("abcdefghijk"))
    }
}

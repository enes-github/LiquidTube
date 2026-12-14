package com.enes.liquidtube.sync

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlin.coroutines.coroutineContext

/** The LiquidTube server. Only library data goes there: never the YouTube cookie or stream links. */
internal object ServerApi {
    const val BASE = "https://yilansoft.com/liquidtube/webplayer/api/v1"

    class HttpError(val code: Int) : IOException("HTTP $code")

    private fun open(path: String, token: String?, device: String?): HttpURLConnection =
        (URL(BASE + path).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000
            readTimeout = 30_000
            setRequestProperty("X-LiquidTube", "1")
            token?.let { setRequestProperty("Authorization", "Bearer $it") }
            device?.let { setRequestProperty("X-Device", it) }
        }

    /** Tests answer calls themselves (gets what would be sent, after the [Outbound] scrub). Null in the app. */
    @androidx.annotation.VisibleForTesting
    @Volatile internal var transport: (suspend (path: String, token: String?, body: String?, device: String?) -> JsonObject)? = null

    suspend fun call(path: String, token: String? = null, body: String? = null, device: String? = null): JsonObject =
        withContext(Dispatchers.IO) {
            // Files on the phone and radio stations never leave it (see Outbound).
            val sent = body?.let { Outbound.scrub(it) ?: return@withContext JsonObject(emptyMap()) }
            transport?.let { return@withContext it(path, token, sent, device) }
            val connection = open(path, token, device)
            try {
                if (sent != null) {
                    connection.requestMethod = "POST"
                    connection.doOutput = true
                    connection.setRequestProperty("Content-Type", "application/json")
                    connection.outputStream.use { it.write(sent.toByteArray()) }
                }
                if (connection.responseCode !in 200..299) throw HttpError(connection.responseCode)
                val text = connection.inputStream.use { it.readBytes().decodeToString() }
                syncJson.parseToJsonElement(text).jsonObject
            } finally {
                connection.disconnect()
            }
        }

    suspend fun upload(path: String, token: String, data: java.io.File) = withContext(Dispatchers.IO) {
        val connection = open(path, token, null)
        try {
            connection.requestMethod = "PUT"
            connection.doOutput = true
            connection.readTimeout = 120_000
            connection.setRequestProperty("Content-Type", "application/octet-stream")
            connection.setFixedLengthStreamingMode(data.length())
            connection.outputStream.use { out -> data.inputStream().use { it.copyTo(out) } }
            if (connection.responseCode !in 200..299) throw HttpError(connection.responseCode)
        } finally {
            connection.disconnect()
        }
    }

    suspend fun download(path: String, token: String, into: java.io.File) = withContext(Dispatchers.IO) {
        val connection = open(path, token, null)
        try {
            connection.readTimeout = 120_000
            if (connection.responseCode != 200) throw HttpError(connection.responseCode)
            connection.inputStream.use { input -> into.outputStream().use { input.copyTo(it) } }
        } finally {
            connection.disconnect()
        }
    }

    /** The live channel: calls [onEvent] for each message until the connection drops. */
    suspend fun listen(path: String, token: String, onOpen: () -> Unit, onConnection: (java.net.HttpURLConnection) -> Unit, onEvent: suspend (JsonObject) -> Unit) =
        withContext(Dispatchers.IO) {
            val connection = open(path, token, null)
            onConnection(connection)
            // The server sends a keep-alive every 15 s; silence longer than this means the line is dead.
            connection.readTimeout = 35_000
            try {
                if (connection.responseCode != 200) throw HttpError(connection.responseCode)
                onOpen()
                connection.inputStream.bufferedReader().use { reader ->
                    while (true) {
                        coroutineContext.ensureActive()
                        val line = reader.readLine() ?: break
                        if (line.startsWith("data: ")) onEvent(syncJson.parseToJsonElement(line.substring(6)).jsonObject)
                    }
                }
            } finally {
                connection.disconnect()
            }
        }
}

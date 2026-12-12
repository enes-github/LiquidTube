package com.enes.liquidtube.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * Where the paid reads are in an episode, from SponsorBlock (sponsor.ajay.app, viewer-made,
 * CC BY-NC-SA 4.0). Only the first characters of a fingerprint of the video id are sent, which
 * many videos share, so the service can't tell which one is being played.
 */
object SponsorSegments {
    private val cache = HashMap<String, List<LongRange>>()

    suspend fun of(videoId: String): List<LongRange> = withContext(Dispatchers.IO) {
        synchronized(cache) { cache[videoId] }?.let { return@withContext it }
        val prefix = MessageDigest.getInstance("SHA-256").digest(videoId.toByteArray()).take(2).joinToString("") { "%02x".format(it) }
        val connection = URL("https://sponsor.ajay.app/api/skipSegments/$prefix?categories=%5B%22sponsor%22%5D").openConnection() as HttpURLConnection
        val found = try {
            connection.connectTimeout = 8_000
            connection.readTimeout = 8_000
            connection.setRequestProperty("User-Agent", "LiquidTube")
            when (connection.responseCode) {
                200 -> parse(connection.inputStream.bufferedReader().readText(), videoId)
                404 -> emptyList()
                else -> return@withContext emptyList() // try again another time
            }
        } catch (e: Exception) {
            return@withContext emptyList()
        } finally {
            connection.disconnect()
        }
        synchronized(cache) { cache[videoId] = found }
        found
    }

    /** The reply covers every video sharing the prefix; ours is picked out here, on the phone. */
    private fun parse(body: String, videoId: String): List<LongRange> {
        val videos = JSONArray(body)
        for (i in 0 until videos.length()) {
            val video = videos.getJSONObject(i)
            if (video.optString("videoID") != videoId) continue
            val segments = video.getJSONArray("segments")
            return (0 until segments.length()).mapNotNull { j ->
                val part = segments.getJSONObject(j).getJSONArray("segment")
                val start = (part.getDouble(0) * 1000).toLong()
                val end = (part.getDouble(1) * 1000).toLong()
                if (end - start >= 3_000) start..end else null
            }.sortedBy { it.first }
        }
        return emptyList()
    }
}

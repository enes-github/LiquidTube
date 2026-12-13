package com.enes.liquidtube.playback

import android.util.Log
import androidx.annotation.OptIn
import androidx.core.net.toUri
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.ResolvingDataSource
import com.enes.liquidtube.data.MusicRepository
import com.enes.liquidtube.data.SettingsStore
import com.enes.innertube.models.StreamInfo
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.launch
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Turns placeholder URIs (music.youtube.com/watch?v=ID) into real googlevideo URLs
 * right when ExoPlayer or the downloader opens them. Shared by playback and downloads.
 */
@OptIn(UnstableApi::class)
@Singleton
class StreamResolver @Inject constructor(
    private val repository: MusicRepository,
    private val settings: SettingsStore,
    private val premium: com.enes.liquidtube.premium.PremiumStreams,
    private val quality: com.enes.liquidtube.premium.QualityStore,
    private val twins: AudioTwins,
) {
    init {
        // The premium module replaces InnerTube's old probe (which couldn't decipher).
        com.enes.innertube.InnerTube.legacyPremiumProbe = false
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Default).launch {
            kotlinx.coroutines.delay(6_000) // after sign-in state and the UI have settled
            premium.warmUp()
        }
    }

    private val cache = ConcurrentHashMap<String, StreamInfo>()

    private val httpFactory = DefaultHttpDataSource.Factory()
        .setAllowCrossProtocolRedirects(true)
        .setConnectTimeoutMs(15_000)
        .setReadTimeoutMs(20_000)

    val dataSourceFactory: ResolvingDataSource.Factory =
        ResolvingDataSource.Factory(httpFactory) { spec -> resolve(spec) }

    private val premiumBlockedUntil = ConcurrentHashMap<String, Long>()

    /** The id whose audio is actually streamed for [videoId] (itself, or its studio-audio twin). Blocking. */
    fun streamIdFor(videoId: String): String = twins.streamIdFor(videoId)

    fun invalidate(videoId: String) {
        cache.remove(twins.knownStreamIdFor(videoId))
    }

    /**
     * A Premium stream for [videoId] just failed mid-playback (e.g. its URL expired early).
     * Skip Premium for this song for a while so it resolves to the stable regular stream and
     * keeps playing, instead of dying on Premium again. The quality upgrader can still lift it
     * back to Premium later, on its own verified path.
     */
    fun demotePremium(videoId: String) {
        premiumBlockedUntil[twins.knownStreamIdFor(videoId)] = System.currentTimeMillis() + PREMIUM_DEMOTE_MS
    }

    /** Use this already-verified stream for [videoId] next (the quality upgrader). */
    fun prime(videoId: String, stream: StreamInfo) {
        cache[twins.knownStreamIdFor(videoId)] = stream
    }

    /** Looks up [videoId]'s stream ahead of time (blocking: call off the main thread). */
    fun prefetch(videoId: String) {
        resolve(DataSpec(placeholderUri(videoId).toUri()))
    }

    /** Runs on loader threads, so blocking is fine. */
    private fun resolve(spec: DataSpec): DataSpec {
        if (spec.uri.host != PLACEHOLDER_HOST) return spec
        val songId = spec.uri.getQueryParameter("v") ?: return spec
        // A music video streams as its studio-audio version when YouTube Music has one.
        val id = streamIdFor(songId)

        val now = System.currentTimeMillis()
        val lowQuality = settings.dataSaver.value
        val premiumBlocked = (premiumBlockedUntil[id] ?: 0L) > now
        val stream = cache[id]?.takeIf { it.expiresAtMs > now && !(premiumBlocked && it.clientName.contains("Premium")) }
            // 1. Premium 256kbps (separate module); any failure falls through unchanged.
            ?: (if (premium.enabled(lowQuality) && !premiumBlocked) runBlocking { premium.resolve(id) } else null)?.also {
                cache[id] = it
                Log.i(TAG, "Resolved $id via ${it.clientName}: ${it.mimeType} @ ${it.bitrate / 1000}kbps")
            }
            // 2. The regular path.
            ?: runBlocking { repository.resolveStream(id, lowQuality) }?.also {
                cache[id] = it
                Log.i(TAG, "Resolved $id via ${it.clientName}: ${it.mimeType} @ ${it.bitrate / 1000}kbps")
            }
            ?: throw IOException("No playable stream for $id")

        // Whatever is fetched now becomes the stored copy (cache/download): remember its quality.
        quality.mark(songId, premium = stream.clientName.contains("Premium"))
        stream.loudnessDb?.let { quality.setLoudness(songId, it) }
        val headers = if (stream.clientName.contains("Premium")) {
            mapOf("User-Agent" to stream.userAgent, "Origin" to "https://music.youtube.com", "Referer" to "https://music.youtube.com/")
        } else {
            mapOf("User-Agent" to stream.userAgent)
        }
        return spec.withUri(stream.url.toUri()).withAdditionalHeaders(headers)
    }

    companion object {
        const val TAG = "LiquidTube"
        const val PLACEHOLDER_HOST = "music.youtube.com"
        private const val PREMIUM_DEMOTE_MS = 15 * 60_000L
        fun placeholderUri(videoId: String) = if (com.enes.liquidtube.data.RadioLive.isLive(videoId)) (com.enes.liquidtube.data.RadioLive.url(videoId) ?: "https://invalid.invalid/") else if (com.enes.liquidtube.data.LocalMusic.isFile(videoId)) com.enes.liquidtube.data.LocalMusic.uri(videoId) else "https://$PLACEHOLDER_HOST/watch?v=$videoId"
    }
}

package com.enes.liquidtube.playback

import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.TeeAudioProcessor
import com.enes.innertube.models.LyricLine
import com.enes.liquidtube.data.MusicRepository
import com.enes.liquidtube.playback.PlayerConnection.Companion.toSong
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs

/** What the Now Playing "Skip" pill is offering right now (null: nothing to skip). */
object SkipOffer {
    enum class Kind { INTRO, BREAK, SILENCE, SPONSOR }

    val kind = MutableStateFlow<Kind?>(null)
    internal var action: (() -> Unit)? = null

    fun skip() {
        action?.invoke()
    }
}

/** Listens to the decoded audio and keeps count of how long it has been silent. */
@OptIn(UnstableApi::class)
class SilenceDetector : TeeAudioProcessor.AudioBufferSink {
    @Volatile var silentMs = 0L
        private set
    private var bytesPerSecond = 0
    private var pcm16 = false
    private var silentBytes = 0L

    override fun flush(sampleRateHz: Int, channelCount: Int, encoding: Int) {
        pcm16 = encoding == C.ENCODING_PCM_16BIT
        bytesPerSecond = sampleRateHz * channelCount * 2
        reset()
    }

    fun reset() {
        silentBytes = 0
        silentMs = 0
    }

    override fun handleBuffer(buffer: ByteBuffer) {
        if (!pcm16 || bytesPerSecond <= 0) return
        val samples = buffer.duplicate().order(ByteOrder.nativeOrder())
        val size = samples.remaining()
        var quiet = true
        while (samples.remaining() >= 2) {
            if (abs(samples.short.toInt()) > THRESHOLD) {
                quiet = false
                break
            }
        }
        silentBytes = if (quiet) silentBytes + size else 0
        silentMs = silentBytes * 1000 / bytesPerSecond
    }

    private companion object {
        /** About -44 dBFS: real silence, not just a quiet passage. */
        const val THRESHOLD = 200
    }
}

/**
 * Finds the parts worth skipping: long intros and instrumental breaks (from the timed
 * lyrics) and real silence (from the audio itself). Either skips them or offers to.
 */
@OptIn(UnstableApi::class)
class SkipAssist(
    private val player: () -> Player?,
    /** The active local player (it changes after each crossfade). */
    private val localNow: () -> ExoPlayer,
    private val detector: SilenceDetector,
    private val repository: MusicRepository,
    private val scope: CoroutineScope,
    private val auto: () -> Boolean,
    /** Songs you asked to always hear in full. */
    private val excluded: (String) -> Boolean,
    /** Something was just skipped without asking. */
    private val onAutoSkip: (SkipOffer.Kind) -> Unit,
    /** Whether to jump over paid reads in podcasts. */
    private val sponsors: () -> Boolean,
) {
    private class Segment(val start: Long, val end: Long, val kind: SkipOffer.Kind)

    private val handler = Handler(Looper.getMainLooper())
    private var songId: String? = null
    private var segments = emptyList<Segment>()
    private var lyricsJob: Job? = null
    /** Already skipped automatically: seeking back to listen to it must work. */
    private val done = HashSet<Segment>()

    private val tick = object : Runnable {
        override fun run() {
            runCatching { update() }
            handler.postDelayed(this, 250)
        }
    }

    fun start() {
        handler.post(tick)
    }

    fun release() {
        handler.removeCallbacks(tick)
        lyricsJob?.cancel()
        offer(null, null)
    }

    private fun update() {
        val p = player() ?: return
        val item = p.currentMediaItem
        if (item?.mediaId != songId) {
            songId = item?.mediaId
            segments = emptyList()
            done.clear()
            lyricsJob?.cancel()
            lyricsJob = null
            detector.reset()
            localNow().skipSilenceEnabled = false
        }
        if (item == null) return offer(null, null)
        // In a podcast the quiet parts and long openings are the programme; only paid reads go.
        if (item.mediaMetadata.extras?.getBoolean(PlayerConnection.KEY_EPISODE) == true) {
            offer(null, null)
            if (!sponsors()) return
            if (lyricsJob == null) {
                val id = item.mediaId
                lyricsJob = scope.launch {
                    val found = com.enes.liquidtube.data.SponsorSegments.of(id)
                    if (songId == id) segments = found.map { Segment(it.first, it.last, SkipOffer.Kind.SPONSOR) }
                }
            }
            val at = p.currentPosition
            val read = segments.firstOrNull { at >= it.start && at < it.end - 1_500 }
            if (read != null && p.isPlaying && done.add(read)) {
                p.seekTo(read.end)
                onAutoSkip(read.kind)
            }
            return
        }
        if (excluded(item.mediaId)) {
            localNow().skipSilenceEnabled = false
            return offer(null, null)
        }

        // The lyrics lookup wants the song's length, so wait until it's known.
        val duration = p.duration
        if (lyricsJob == null && duration != C.TIME_UNSET && duration > 0) {
            val song = item.toSong()
            lyricsJob = scope.launch {
                val lines = runCatching { repository.lyrics(song, duration)?.synced }.getOrNull()
                if (songId == song.id) segments = segmentsOf(lines.orEmpty())
            }
        }

        val position = p.currentPosition
        val segment = segments.firstOrNull { position >= it.start && position < it.end - 1_500 }
        // Silence is only heard on the phone itself, not on a cast speaker.
        val silent = localNow().isPlaying && detector.silentMs >= MIN_SILENCE_MS
        if (detector.silentMs == 0L) localNow().skipSilenceEnabled = false

        when {
            segment != null && auto() && p.isPlaying && done.add(segment) -> {
                p.seekTo(segment.end)
                onAutoSkip(segment.kind)
                offer(null, null)
            }
            segment != null && !auto() -> offer(segment.kind) { player()?.seekTo(segment.end) }
            silent && auto() -> {
                if (!localNow().skipSilenceEnabled) onAutoSkip(SkipOffer.Kind.SILENCE)
                localNow().skipSilenceEnabled = true
                offer(null, null)
            }
            silent && !localNow().skipSilenceEnabled -> offer(SkipOffer.Kind.SILENCE) { localNow().skipSilenceEnabled = true }
            else -> offer(null, null)
        }
    }

    private fun offer(kind: SkipOffer.Kind?, action: (() -> Unit)?) {
        SkipOffer.action = action
        SkipOffer.kind.value = kind
    }

    private fun segmentsOf(lines: List<LyricLine>): List<Segment> {
        val first = lines.indexOfFirst { it.text.isSung() }
        if (first < 0) return emptyList()
        val result = mutableListOf<Segment>()
        val intro = lines[first].timeMs
        if (intro >= 15_000) result += Segment(0, intro - LEAD_IN_MS, SkipOffer.Kind.INTRO)
        var last = lines[first].timeMs
        var breakAt: Long? = null // an empty or ♪ line: where the singing is marked as stopping
        for (line in lines.drop(first + 1)) {
            if (!line.text.isSung()) {
                if (breakAt == null) breakAt = line.timeMs
                continue
            }
            val marked = breakAt
            if (marked != null && line.timeMs - marked >= 15_000) {
                result += Segment(marked + 1_000, line.timeMs - LEAD_IN_MS, SkipOffer.Kind.BREAK)
            } else if (marked == null && line.timeMs - last >= 30_000) {
                // No marker: leave the previous line plenty of time to be sung.
                result += Segment(last + 10_000, line.timeMs - LEAD_IN_MS, SkipOffer.Kind.BREAK)
            }
            last = line.timeMs
            breakAt = null
        }
        return result
    }

    private fun String.isSung() = any { it.isLetterOrDigit() }

    private companion object {
        const val MIN_SILENCE_MS = 2_000L
        const val LEAD_IN_MS = 3_000L
    }
}

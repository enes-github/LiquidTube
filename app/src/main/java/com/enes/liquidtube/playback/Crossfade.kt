package com.enes.liquidtube.playback

import androidx.media3.common.C
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.cos

/**
 * The numbers of the crossfade (see PlaybackService): when an ending song may overlap the next, where the overlap
 * starts, when its "tail" player is prepared and warmed up, and the equal-power volume curves. No player in here.
 */
object Crossfade {
    /** Lead before the overlap at which the tail starts loading: streamed tails need time to buffer. */
    const val PREPARE_LEAD_MS = 8_000L
    /** The tail plays muted from this long before the overlap, so its audio is running at the handoff. */
    const val WARM_LEAD_MS = 3_000L
    /** Shortest fade, even when little of the ending song is left. */
    const val MIN_FADE_MS = 800L
    /** Manual skips fade in over this long. */
    const val SOFT_START_MS = 450f

    /** Equal-power curve: sin over 0..1 (clamped); two of them sum to constant power. */
    fun curve(x: Float): Float = sin(x.coerceIn(0f, 1f) * (PI / 2)).toFloat()

    /** The fade length for the setting; podcasts never crossfade. */
    fun fadeMs(seconds: Int, episode: Boolean): Long = if (episode) 0L else seconds.coerceAtLeast(0) * 1000L

    /** Whether the current song can crossfade into the next one at all; with repeat-one it crossfades into itself. */
    fun eligible(fadeMs: Long, playing: Boolean, durationMs: Long, hasNext: Boolean, repeatOne: Boolean): Boolean =
        fadeMs > 0 && playing && durationMs != C.TIME_UNSET && durationMs >= fadeMs * 3 && (hasNext || repeatOne)

    /** At the overlap the song starts again from the top (repeat-one, or nothing after it) instead of moving on. */
    fun restartsItself(repeatOne: Boolean, hasNext: Boolean): Boolean = repeatOne || !hasNext

    /** A tail must have been playing (muted) at least this long before it takes over: before that its audio may not flow yet. */
    const val MIN_WARM_PLAY_MS = 400L

    /**
     * The tail may take over the ending: it has been playing long enough for its sound to be really running, and it was
     * lined up with the main player on [inSyncTicks] checks in a row (one lucky sample isn't enough).
     */
    fun swapReady(playingSinceMs: Long, nowMs: Long, inSyncTicks: Int): Boolean =
        playingSinceMs > 0 && nowMs - playingSinceMs >= MIN_WARM_PLAY_MS && inSyncTicks >= 2

    /** Never more than this much quieter when matching loudness (a gentle correction, not a squash). */
    const val MAX_MATCH_DB = 9f

    /**
     * Gains that keep the two songs equally loud during the overlap, from YouTube's loudness (dB, higher is louder).
     * Only the louder one is turned down; with Sound Check on (both already levelled) or a loudness unknown, nothing.
     * Returns (outgoing, incoming at the start of the fade); the incoming gain rises to 1 by the end of the fade.
     */
    fun matchGains(outgoingDb: Float?, incomingDb: Float?, soundCheck: Boolean): Pair<Float, Float> {
        if (soundCheck || outgoingDb == null || incomingDb == null) return 1f to 1f
        val diff = (incomingDb - outgoingDb).coerceIn(-MAX_MATCH_DB, MAX_MATCH_DB)
        val down = { db: Float -> Math.pow(10.0, (-db / 20f).toDouble()).toFloat() }
        return if (diff > 0) 1f to down(diff) else down(-diff) to 1f
    }

    /** Volumes (tail, new song) during the overlap with loudness matching: equal-power curves times the gains. */
    fun overlap(elapsedMs: Long, fadeMs: Long, gains: Pair<Float, Float>): Pair<Float, Float> {
        val t = (elapsedMs.toFloat() / fadeMs.coerceAtLeast(1L)).coerceIn(0f, 1f)
        val (tail, main) = overlap(elapsedMs, fadeMs)
        val outGain = 1f + (gains.first - 1f) * (t * 2f).coerceAtMost(1f)   // eases down in the first half, no step
        val inGain = gains.second + (1f - gains.second) * t                   // rises to full by the end
        return tail * outGain to main * inGain
    }

    fun overlapStart(durationMs: Long, fadeMs: Long): Long = durationMs - fadeMs

    /** Inside the window where the tail should be prepared (before the overlap, within [PREPARE_LEAD_MS]). */
    fun shouldPrepareTail(positionMs: Long, startMs: Long): Boolean = positionMs >= startMs - PREPARE_LEAD_MS && positionMs < startMs

    fun warmStart(startMs: Long): Long = (startMs - WARM_LEAD_MS).coerceAtLeast(0L)

    /** How long the handoff fade lasts: what is left of the ending song, between [MIN_FADE_MS] and the setting. */
    fun handoffFadeMs(tailDurationMs: Long, tailPositionMs: Long, fadeMs: Long): Long {
        val left = if (tailDurationMs == C.TIME_UNSET) fadeMs else tailDurationMs - tailPositionMs
        return left.coerceIn(MIN_FADE_MS, fadeMs.coerceAtLeast(MIN_FADE_MS))
    }

    /** 0..1 with a slow start and end and a quick middle (Perlin's smootherstep). */
    fun smoother(t: Float): Float { val x = t.coerceIn(0f, 1f); return x * x * x * (x * (x * 6f - 15f) + 10f) }

    /**
     * Volumes (tail, new song) [elapsedMs] into a handoff fade of [fadeMs]. Still equal power (cos/sin of one angle, so
     * the sum never dips or bulges), but the angle follows [smoother]: the new song stays low while the old one is
     * still strong, the two cross quickly in the middle, then the old one goes. With a straight angle both were above
     * half volume for a third of the fade, heard as two songs playing at once.
     */
    fun overlap(elapsedMs: Long, fadeMs: Long): Pair<Float, Float> {
        val theta = smoother(elapsedMs.toFloat() / fadeMs.coerceAtLeast(1L)) * (PI / 2)
        return cos(theta).toFloat() to sin(theta).toFloat()
    }

    /** The swap of two copies of the SAME audio (main to tail) lasts this long. */
    const val SWAP_MS = 120L

    /**
     * Gains (tail, main) [elapsedMs] into the swap. The copies are the same sound, so their amplitudes add: a straight
     * (linear) crossfade keeps the level constant. An equal-power one made a +3 dB bump with a comb-filter "blip".
     */
    fun swapGains(elapsedMs: Long): Pair<Float, Float> { val x = (elapsedMs.toFloat() / SWAP_MS).coerceIn(0f, 1f); return x to 1f - x }

    /** The two copies must be within this of each other before swapping: a bigger offset is heard as a skip or a repeat. */
    const val SWAP_TOLERANCE_MS = 15L

    /** The plain fade-out of a song with no tail (it couldn't be lined up or loaded). */
    fun fadeOutVolume(durationMs: Long, positionMs: Long, fadeMs: Long): Float =
        curve((durationMs - positionMs).toFloat() / fadeMs.coerceAtLeast(1L))

    fun softStartVolume(elapsedMs: Long): Float = curve(elapsedMs / SOFT_START_MS)

    /** Two copies of the same audio this far apart would be heard as an echo: within [toleranceMs] they count as one. */
    fun inSync(driftMs: Long, toleranceMs: Long): Boolean = abs(driftMs) <= toleranceMs
}

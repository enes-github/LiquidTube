package com.enes.liquidtube.playback

import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player

/**
 * The crossfade with two players that swap roles. The song that is playing is NEVER moved, re-prepared or seeked: it
 * keeps playing in its own player and only its volume goes down. The next song is prepared ahead in the other player
 * (the "spare"), starts silently at the overlap, and once its sound is really running the roles flip: the spare becomes
 * the active player (the media session, notification and controls follow it through [onFlip]) and the two cross on
 * equal-power curves. After the fade the old player is stopped and waits as the next spare.
 *
 * (The earlier design copied the PLAYING song into a second player at the start of the overlap; that copy's
 * prepare/seek/buffer was heard as a short cut.)
 *
 * Players are plain [Player]s so this can be tested with fakes; the clock is [now].
 */
class CrossfadeEngine(
    active: Player,
    spare: Player,
    /** The fade length for the song playing in [Player] (0 = off: gapless as usual). */
    private val fadeMsFor: (Player) -> Long,
    /** Loudness matching (outgoing, incoming at start) for two media ids. */
    private val gainsFor: (outId: String?, inId: String?) -> Pair<Float, Float> = { _, _ -> 1f to 1f },
    /** The spare is about to play [MediaItem]: set its audio effects (EQ, Sound Check) for it. */
    private val onPrepareSpare: (Player, MediaItem) -> Unit = { _, _ -> },
    /** Roles flipped: the session (and focus, noisy handling…) must follow [newActive]. */
    private val onFlip: (newActive: Player, old: Player) -> Unit = { _, _ -> },
    private val now: () -> Long = { android.os.SystemClock.uptimeMillis() },
    private val log: (String) -> Unit = {},
) {
    var active: Player = active
        private set
    var spare: Player = spare
        private set

    /** The player fading out after a flip; null when no overlap is running. */
    var outgoing: Player? = null
        private set

    private var prepared = false           // the spare has the next song loaded
    private var preparedIds: List<String> = emptyList()
    private var preparedIndex = C.INDEX_UNSET
    private var startedAt = 0L             // the spare was told to play (silently); 0 = not yet
    private var fadeAt = 0L                // the overlap's fade began; 0 = none
    private var fadeLen = 1L
    private var gains = 1f to 1f
    private var softStartAt = 0L

    val fading: Boolean get() = fadeAt > 0

    private val activeListener = object : Player.Listener {
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            if (fading || startedAt > 0) return   // our own flip (the new active's first song) is not a skip
            // Something else changed the song (a skip, a new queue): a prepared next song is out of date.
            dropSpare()
            if (reason != Player.MEDIA_ITEM_TRANSITION_REASON_AUTO && fadeMsFor(this@CrossfadeEngine.active) > 0) {
                softStartAt = now(); this@CrossfadeEngine.active.volume = 0f
            } else this@CrossfadeEngine.active.volume = 1f
        }
        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            // Pause / play follows the user on both players while two are sounding.
            outgoing?.playWhenReady = playWhenReady
            if (startedAt > 0 && !fading) spare.playWhenReady = playWhenReady
        }
        override fun onPositionDiscontinuity(oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) {
            // A seek on the new song while the old one still fades: end the overlap at once.
            if (reason == Player.DISCONTINUITY_REASON_SEEK && fading) finishFade()
        }
    }

    init { this.active.addListener(activeListener) }

    /** One step; call every 16–40 ms. Returns the delay until the next step. */
    fun tick(): Long {
        val t = now()
        val a = active
        // 1. The overlap: the old player fades out untouched, the new one fades in.
        outgoing?.let { out ->
            val (o, i) = Crossfade.overlap(t - fadeAt, fadeLen, gains)
            out.volume = o
            a.volume = i
            log("fade out(vol=%.3f pos=%d playing=%b state=%d) in(vol=%.3f pos=%d playing=%b state=%d)".format(o, out.currentPosition, out.isPlaying, out.playbackState, i, a.currentPosition, a.isPlaying, a.playbackState))
            if (t - fadeAt >= fadeLen || out.playbackState == Player.STATE_ENDED) finishFade()
            return 16
        }
        // 2. The next song was told to play (silently): flip as soon as its sound runs.
        if (startedAt > 0) {
            val s = spare
            log("wait out(vol=%.3f pos=%d playing=%b state=%d) in(vol=0 pos=%d playing=%b state=%d)".format(a.volume, a.currentPosition, a.isPlaying, a.playbackState, s.currentPosition, s.isPlaying, s.playbackState))
            if (s.isPlaying) flip(t)
            else if (t - startedAt > 5_000 || a.playbackState == Player.STATE_ENDED) {
                log("next song did not start in time: no overlap"); dropSpare(); a.volume = 1f
            }
            return 16
        }
        // 3. Soft start after a manual skip.
        if (softStartAt > 0) {
            a.volume = Crossfade.softStartVolume(t - softStartAt)
            if (t - softStartAt >= Crossfade.SOFT_START_MS) { softStartAt = 0; a.volume = 1f }
        }
        val fade = fadeMsFor(a)
        val duration = a.duration
        val repeatOne = a.repeatMode == Player.REPEAT_MODE_ONE
        if (!Crossfade.eligible(fade, a.isPlaying, duration, a.hasNextMediaItem(), repeatOne)) {
            if (prepared && !a.isPlaying) Unit else if (prepared && fade == 0L) dropSpare()
            return 40
        }
        val pos = a.currentPosition
        val start = Crossfade.overlapStart(duration, fade)
        val target = if (Crossfade.restartsItself(repeatOne, a.hasNextMediaItem())) a.currentMediaItemIndex else a.nextMediaItemIndex
        // 4. Well before the overlap: the next song is loaded in the spare (muted, not playing).
        if (!prepared && Crossfade.shouldPrepareTail(pos, start) && target != C.INDEX_UNSET) prepareSpare(a, target)
        // 5. The overlap point: the spare starts (silently). The playing song is not touched.
        if (prepared && pos >= start) {
            if (ids(a) != preparedIds || target != preparedIndex) {
                // The queue changed meanwhile: load the right next song again (still silent, still ahead of time).
                prepareSpare(a, target)
                return 16
            }
            if (spare.playbackState == Player.STATE_READY) {
                fadeLen = Crossfade.handoffFadeMs(duration, pos, fade)
                gains = gainsFor(a.currentMediaItem?.mediaId, spare.currentMediaItem?.mediaId)
                spare.volume = 0f
                spare.playWhenReady = true
                startedAt = t
                log("overlap: next song starting (fade ${fadeLen}ms)")
            } else if (pos > start + 2_500) {
                log("next song not loaded in time: plain fade-out"); dropSpare()
            }
            return 16
        }
        // No spare could be used: the song fades out on its own at its end.
        if (!prepared && pos >= start) a.volume = Crossfade.fadeOutVolume(duration, pos, fade)
        return 40
    }

    private fun ids(p: Player) = (0 until p.mediaItemCount).map { p.getMediaItemAt(it).mediaId }

    private fun prepareSpare(a: Player, target: Int) {
        val s = spare
        val items = (0 until a.mediaItemCount).map { a.getMediaItemAt(it) }
        s.volume = 0f
        s.playWhenReady = false
        s.repeatMode = a.repeatMode
        s.shuffleModeEnabled = a.shuffleModeEnabled
        s.playbackParameters = a.playbackParameters
        s.setMediaItems(items, target, 0L)
        onPrepareSpare(s, items[target])
        s.prepare()
        prepared = true
        preparedIds = items.map { it.mediaId }
        preparedIndex = target
        log("spare loading ${items[target].mediaId} (index $target)")
    }

    private fun flip(t: Long) {
        val old = active
        val new = spare
        old.removeListener(activeListener)
        // The old player plays out its song only: nothing after it (it must not move on to the next song by itself)
        // and no repeat (it must not loop). Removing items AFTER the current one does not touch what is playing.
        val after = old.currentMediaItemIndex + 1
        if (after < old.mediaItemCount) old.removeMediaItems(after, old.mediaItemCount)
        old.repeatMode = Player.REPEAT_MODE_OFF
        active = new
        spare = old
        outgoing = old
        new.addListener(activeListener)
        fadeAt = t
        startedAt = 0
        prepared = false
        onFlip(new, old)
        log("flip: overlap begins")
    }

    private fun finishFade() {
        val out = outgoing ?: return
        out.stop()
        out.clearMediaItems()
        out.volume = 1f
        outgoing = null
        fadeAt = 0
        active.volume = 1f
        log("overlap done")
    }

    /** Throws away a prepared or starting next song (the playing one is not touched). */
    fun dropSpare() {
        if (prepared || startedAt > 0) {
            spare.playWhenReady = false
            spare.stop()
            spare.clearMediaItems()
        }
        prepared = false
        startedAt = 0
        preparedIds = emptyList()
        preparedIndex = C.INDEX_UNSET
    }

    /** Stops any overlap now (e.g. moving to a cast device): the active player stays, at full volume. */
    fun cancel() {
        finishFade()
        dropSpare()
        softStartAt = 0
        active.volume = 1f
    }
}

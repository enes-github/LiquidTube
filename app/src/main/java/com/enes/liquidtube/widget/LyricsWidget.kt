package com.enes.liquidtube.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.util.SizeF
import android.widget.RemoteViews
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.request.transformations
import coil3.toBitmap
import com.enes.liquidtube.MainActivity
import com.enes.liquidtube.R
import com.enes.liquidtube.playback.PlayerConnection
import com.enes.liquidtube.ui.components.SoftBlurTransformation
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Home screen lyrics: the line being sung, big, with the one before and after, over a
 * blurred copy of the cover. Follows the song live (pushed by [PlayerConnection]).
 */
@AndroidEntryPoint
class LyricsWidget : AppWidgetProvider() {
    @Inject lateinit var connection: PlayerConnection

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        LyricsWidgetState.installedCache = true
        connection.initialize()
        LyricsWidgetState.push(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            ACTION_PLAY -> connection.togglePlayPause()
            ACTION_NEXT -> connection.skipNext()
            ACTION_PREV -> connection.skipPrevious()
            ACTION_FAV -> connection.current.value?.let(connection::toggleFavorite)
        }
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        LyricsWidgetState.installedCache = null
    }

    companion object {
        const val ACTION_PLAY = "com.enes.liquidtube.widget.LYRICS_PLAY"
        const val ACTION_NEXT = "com.enes.liquidtube.widget.LYRICS_NEXT"
        const val ACTION_PREV = "com.enes.liquidtube.widget.LYRICS_PREV"
        const val ACTION_FAV = "com.enes.liquidtube.widget.LYRICS_FAV"
    }
}

object LyricsWidgetState {
    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    /** Whether a lyrics widget is on the home screen (null = look it up). */
    @Volatile var installedCache: Boolean? = null
    private var checkedAt = 0L

    private var title: String? = null
    private var artist: String? = null
    private var playing = false
    private var favorite = false
    private var artUrl: String? = null
    private var art: Bitmap? = null
    private var backdrop: Bitmap? = null

    // The lines on show, and which of the two flipper pages holds them.
    private var lineKey: Any? = null
    private var prev = ""
    private var line = "Play a song to see its lyrics here"
    private var next = ""
    private var next2 = ""
    private var next3 = ""
    private var sungWords = -1
    private var page = 0

    fun installed(context: Context): Boolean {
        val now = System.currentTimeMillis()
        val cached = installedCache
        if (cached != null && now - checkedAt < 30_000) return cached
        checkedAt = now
        val ids = AppWidgetManager.getInstance(context).getAppWidgetIds(ComponentName(context, LyricsWidget::class.java))
        return ids.isNotEmpty().also { installedCache = it }
    }

    /**
     * [lineKey] identifies the line being sung (a new key = the next line slides in);
     * [progress] 0..1 is how far into it the singer is, for the word-by-word fill
     * (null = no timing, the whole line is lit).
     */
    fun update(
        context: Context, title: String?, artist: String?, artUrl: String?,
        lineKey: Any?, prev: String, line: String, next: String, progress: Float?, playing: Boolean,
        favorite: Boolean = false, next2: String = "", next3: String = "",
    ) {
        val app = context.applicationContext
        val words = line.split(' ').count { it.isNotBlank() }
        val sung = if (progress == null) words else kotlin.math.ceil(progress * words).toInt().coerceIn(0, words)
        val newSong = title != this.title || artist != this.artist || artUrl != this.artUrl
        val newLine = lineKey != this.lineKey || line != this.line

        if (favorite != this.favorite) { this.favorite = favorite; needsFull = true }
        this.title = title; this.artist = artist; this.playing = playing.also { if (it != this.playing) needsFull = true }
        if (artUrl != this.artUrl) {
            this.artUrl = artUrl
            art = null; backdrop = null
            if (artUrl != null) scope.launch {
                val loader = SingletonImageLoader.get(app)
                val small = loader.execute(
                    ImageRequest.Builder(app).data(com.enes.innertube.hiResThumbnail(artUrl, 400)).size(256).allowHardware(false).build()
                )
                val blurred = loader.execute(
                    ImageRequest.Builder(app).data(artUrl).size(256).allowHardware(false)
                        .transformations(SoftBlurTransformation(width = 48, radius = 5)).build()
                )
                if (this@LyricsWidgetState.artUrl == artUrl) {
                    art = (small as? SuccessResult)?.image?.toBitmap()
                    backdrop = (blurred as? SuccessResult)?.image?.toBitmap()
                    push(app)
                }
            }
        }

        when {
            newSong || needsFull -> {
                this.lineKey = lineKey; this.prev = prev; this.line = line; this.next = next; this.next2 = next2; this.next3 = next3; sungWords = sung
                needsFull = false
                push(app)
            }
            newLine -> {
                // Write the new lines into the hidden page and flip to it: it slides in.
                // This is the only update that flips. Android hands launchers the whole
                // widget each time, and a flip step in there would replay its animation on
                // every later update (the twitching).
                this.lineKey = lineKey; this.prev = prev; this.line = line; this.next = next; this.next2 = next2; this.next3 = next3; sungWords = sung
                page = 1 - page
                lastWordPush = System.currentTimeMillis() + 300 // let the slide finish first
                partial(app) { v, _ ->
                    fillPage(v, page)
                    v.setDisplayedChild(R.id.lw_flipper, page)
                }
            }
            sung != sungWords && System.currentTimeMillis() - lastWordPush > 450 -> {
                // Same line: light up the next word (at most ~2 updates a second). A full
                // update without the flip step: it also clears that step from what the
                // launcher keeps, so nothing re-animates.
                lastWordPush = System.currentTimeMillis()
                sungWords = sung
                push(app)
            }
        }
    }

    private var needsFull = true
    private var lastWordPush = 0L

    private fun lineId(p: Int) = if (p == 0) R.id.lw_line_a else R.id.lw_line_b

    private fun fillPage(v: RemoteViews, p: Int) {
        v.setTextViewText(if (p == 0) R.id.lw_prev_a else R.id.lw_prev_b, prev)
        v.setTextViewText(lineId(p), karaoke(line, sungWords))
        v.setTextViewText(if (p == 0) R.id.lw_next_a else R.id.lw_next_b, next)
        // Extra upcoming lines live only on the roomier layouts (next2 on 4x3+, next3 on
        // 4x4); where an id is absent the action is a safe no-op.
        v.setTextViewText(if (p == 0) R.id.lw_next2_a else R.id.lw_next2_b, next2)
        v.setTextViewText(if (p == 0) R.id.lw_next3_a else R.id.lw_next3_b, next3)
    }

    /** The line with its sung words bright and the rest dim, like the app's lyrics. */
    private fun karaoke(text: String, sung: Int): CharSequence {
        if (sung <= 0) return android.text.SpannableString(text).apply {
            setSpan(android.text.style.ForegroundColorSpan(DIM), 0, text.length, 0)
        }
        var seen = 0
        var cut = text.length
        for (m in Regex("\\S+").findAll(text)) {
            seen++
            if (seen == sung) { cut = m.range.last + 1; break }
        }
        return android.text.SpannableString(text).apply {
            if (cut < text.length) setSpan(android.text.style.ForegroundColorSpan(DIM), cut, text.length, 0)
        }
    }

    private const val DIM = 0x73FFFFFF

    /**
     * One widget, two layouts the launcher swaps between live as it's resized: the compact
     * 4x2 (lyrics + header play button) and, from 4x3 up, the same lyrics with a full
     * transport row ([build] gets `true` for that one). Keys are the smallest size each
     * layout may take, in dp; the launcher picks the largest that fits. Both carry the same
     * flipper ids, so a partial flip update reaches whichever one is on screen.
     */
    private fun sized(context: Context, build: (RemoteViews, Boolean) -> Unit): RemoteViews {
        val compact = RemoteViews(context.packageName, R.layout.widget_lyrics).also { build(it, false) }
        val controls = RemoteViews(context.packageName, R.layout.widget_lyrics_controls).also { build(it, true) }
        val big = RemoteViews(context.packageName, R.layout.widget_lyrics_big).also { build(it, true) }
        return RemoteViews(
            mapOf(
                SizeF(250f, 100f) to compact,   // 4x2: lyrics + header play button
                SizeF(250f, 170f) to controls,  // 4x3: + full transport row
                SizeF(250f, 230f) to big,       // 4x4: bigger lyrics, more lines
            ),
        )
    }

    private fun partial(context: Context, build: (RemoteViews, Boolean) -> Unit) {
        val manager = AppWidgetManager.getInstance(context)
        val ids = manager.getAppWidgetIds(ComponentName(context, LyricsWidget::class.java))
        if (ids.isEmpty()) return
        manager.partiallyUpdateAppWidget(ids, sized(context, build))
    }

    fun push(context: Context) {
        val manager = AppWidgetManager.getInstance(context)
        val ids = manager.getAppWidgetIds(ComponentName(context, LyricsWidget::class.java))
        if (ids.isEmpty()) return
        manager.updateAppWidget(ids, sized(context) { v, hasControls -> bind(context, v, hasControls) })
    }

    /** Fill one layout with the current song, lyrics and controls. */
    private fun bind(context: Context, v: RemoteViews, hasControls: Boolean) {
        v.setTextViewText(R.id.lw_title, title ?: "Not Playing")
        v.setTextViewText(R.id.lw_artist, artist ?: "LiquidTube")
        // Both pages carry the current lines: whichever one the launcher shows (it may
        // rebuild the widget at any time) is right, and no flip is needed here.
        fillPage(v, 0)
        fillPage(v, 1)
        art?.let { v.setImageViewBitmap(R.id.lw_art, it) } ?: v.setImageViewResource(R.id.lw_art, android.R.color.transparent)
        backdrop?.let { v.setImageViewBitmap(R.id.lw_backdrop, it) } ?: v.setImageViewResource(R.id.lw_backdrop, android.R.color.transparent)
        v.setImageViewResource(R.id.lw_play, if (playing) R.drawable.ic_w_pause else R.drawable.ic_w_play)
        v.setOnClickPendingIntent(R.id.lw_play, broadcast(context, LyricsWidget.ACTION_PLAY, 21))
        if (hasControls) {
            v.setImageViewResource(R.id.lw_fav, if (favorite) R.drawable.ic_w_star else R.drawable.ic_w_star_outline)
            v.setOnClickPendingIntent(R.id.lw_next, broadcast(context, LyricsWidget.ACTION_NEXT, 23))
            v.setOnClickPendingIntent(R.id.lw_prev, broadcast(context, LyricsWidget.ACTION_PREV, 24))
            v.setOnClickPendingIntent(R.id.lw_fav, broadcast(context, LyricsWidget.ACTION_FAV, 25))
        }
        v.setOnClickPendingIntent(
            R.id.lw_root,
            PendingIntent.getActivity(
                context, 22, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            ),
        )
    }

    private fun broadcast(context: Context, action: String, code: Int): PendingIntent =
        PendingIntent.getBroadcast(
            context, code, Intent(context, LyricsWidget::class.java).setAction(action),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
}

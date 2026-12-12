package com.enes.liquidtube.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.graphics.Bitmap
import android.util.SizeF
import android.util.TypedValue
import android.widget.RemoteViews
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import com.enes.liquidtube.MainActivity
import com.enes.liquidtube.R
import com.enes.liquidtube.playback.PlayerConnection
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Home screen widget: artwork, title, artist, previous / play-pause / next and the
 * favorite star. Buttons are broadcasts back to this provider, which forwards them to
 * the player through [PlayerConnection] (it connects to the playback service itself).
 */
@AndroidEntryPoint
class NowPlayingWidget : AppWidgetProvider() {

    @Inject lateinit var connection: PlayerConnection

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        connection.initialize()
        WidgetState.push(context)
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) {
        WidgetState.push(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action?.startsWith("com.enes.liquidtube.widget.") == true) com.enes.liquidtube.data.Usage.feature("widget")
        when (intent.action) {
            ACTION_PLAY -> connection.togglePlayPause()
            ACTION_NEXT -> connection.skipNext()
            ACTION_PREV -> connection.skipPrevious()
            ACTION_SHUFFLE -> connection.toggleShuffle()
            ACTION_REPEAT -> connection.cycleRepeat()
            ACTION_FAV -> connection.current.value?.let(connection::toggleFavorite)
            else -> return
        }
    }

    companion object {
        const val ACTION_PLAY = "com.enes.liquidtube.widget.PLAY"
        const val ACTION_NEXT = "com.enes.liquidtube.widget.NEXT"
        const val ACTION_PREV = "com.enes.liquidtube.widget.PREV"
        const val ACTION_FAV = "com.enes.liquidtube.widget.FAV"
        const val ACTION_SHUFFLE = "com.enes.liquidtube.widget.SHUFFLE"
        const val ACTION_REPEAT = "com.enes.liquidtube.widget.REPEAT"
    }
}

/** What the widget shows; pushed whenever the song, play state or favorite changes. */
object WidgetState {
    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private var title: String? = null
    private var artist: String? = null
    private var artUrl: String? = null
    private var art: Bitmap? = null
    private var playing = false
    private var favorite = false
    private var shuffle = false
    private var repeat = 0 // Player.REPEAT_MODE_*: off, one, all
    private var accent = 0xFFFA2D48.toInt()

    fun update(context: Context, title: String?, artist: String?, artUrl: String?, playing: Boolean, favorite: Boolean, shuffle: Boolean, repeat: Int, accent: Int) {
        val app = context.applicationContext
        val artChanged = artUrl != this.artUrl
        this.title = title
        this.artist = artist
        this.playing = playing
        this.favorite = favorite
        this.shuffle = shuffle
        this.repeat = repeat
        this.accent = accent
        if (artChanged) {
            this.artUrl = artUrl
            art = null
            if (artUrl != null) {
                scope.launch {
                    val request = ImageRequest.Builder(app)
                        .data(com.enes.innertube.hiResThumbnail(artUrl, 512))
                        .size(560)
                        .allowHardware(false)
                        .build()
                    val result = SingletonImageLoader.get(app).execute(request)
                    if (result is SuccessResult && this@WidgetState.artUrl == artUrl) {
                        art = result.image.toBitmap()
                        push(app)
                    }
                }
            }
        }
        push(app)
    }

    fun push(context: Context) {
        val manager = AppWidgetManager.getInstance(context)
        val ids = manager.getAppWidgetIds(ComponentName(context, NowPlayingWidget::class.java))
        if (ids.isEmpty()) return
        // Built for each size the launcher says this widget takes, so the square cover can
        // fill the space exactly; the launcher swaps between them as it rotates or resizes.
        for (id in ids) {
            val sizes = sizesOf(manager.getAppWidgetOptions(id))
            manager.updateAppWidget(id, RemoteViews(sizes.associateWith { viewsFor(context, it) }))
        }
    }

    private fun sizesOf(options: Bundle): List<SizeF> {
        @Suppress("DEPRECATION")
        val given = options.getParcelableArrayList<SizeF>(AppWidgetManager.OPTION_APPWIDGET_SIZES)
        if (!given.isNullOrEmpty()) return given.distinct().take(8)
        val width = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0)
        val height = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0)
        return listOf(if (width > 0 && height > 0) SizeF(width.toFloat(), height.toFloat()) else SizeF(340f, 170f))
    }

    private fun viewsFor(context: Context, size: SizeF): RemoteViews {
        val w = size.width
        val h = size.height
        // Up to about two columns: just the cover and a play button.
        if (w < 208f) return RemoteViews(context.packageName, R.layout.widget_now_playing_small).also { bindSmall(context, it) }
        // 24 is the padding; the text keeps at least 150 beside the cover, 110 without controls.
        val (layout, cover) = when {
            h < 240f -> R.layout.widget_now_playing to minOf(h - 24f - 54f, w - 24f - 14f - 130f, w * 0.28f)
            h < w + 40f -> R.layout.widget_now_playing_tall to minOf(h - 24f - 56f, w - 24f - 14f - 110f, w * 0.58f)
            else -> R.layout.widget_now_playing_card to minOf(w - 24f, h - 24f - 108f)
        }
        return RemoteViews(context.packageName, layout).also {
            bindFull(context, it)
            // Narrow widgets keep to the four main controls.
            val room = if (w >= 260f) android.view.View.VISIBLE else android.view.View.GONE
            it.setViewVisibility(R.id.widget_shuffle, room)
            it.setViewVisibility(R.id.widget_repeat, room)
            val side = cover.coerceAtLeast(if (layout == R.layout.widget_now_playing) 44f else 64f)
            it.setViewLayoutWidth(R.id.widget_art, side, TypedValue.COMPLEX_UNIT_DIP)
            it.setViewLayoutHeight(R.id.widget_art, side, TypedValue.COMPLEX_UNIT_DIP)
        }
    }

    /** 2x2: cover art plus the play/pause button that lifts out of its corner. */
    private fun bindSmall(context: Context, v: RemoteViews) {
        val a = art
        if (a != null) v.setImageViewBitmap(R.id.widget_art, a) else v.setImageViewResource(R.id.widget_art, android.R.color.transparent)
        v.setImageViewResource(R.id.widget_play_icon, if (playing) R.drawable.ic_w_pause else R.drawable.ic_w_play)
        v.setOnClickPendingIntent(R.id.widget_play, action(context, NowPlayingWidget.ACTION_PLAY, 1))
        v.setOnClickPendingIntent(R.id.widget_art, openApp(context))
    }

    /** The wide row and the big card: both carry title, artist and the full controls. */
    private fun bindFull(context: Context, v: RemoteViews) {
        v.setTextViewText(R.id.widget_title, title ?: "Not Playing")
        v.setTextViewText(R.id.widget_artist, artist ?: "LiquidTube")
        val a = art
        if (a != null) v.setImageViewBitmap(R.id.widget_art, a) else v.setImageViewResource(R.id.widget_art, android.R.color.transparent)
        v.setImageViewResource(R.id.widget_play, if (playing) R.drawable.ic_w_pause else R.drawable.ic_w_play)
        v.setImageViewResource(R.id.widget_fav, if (favorite) R.drawable.ic_w_star else R.drawable.ic_w_star_outline)
        v.setOnClickPendingIntent(R.id.widget_play, action(context, NowPlayingWidget.ACTION_PLAY, 1))
        v.setOnClickPendingIntent(R.id.widget_next, action(context, NowPlayingWidget.ACTION_NEXT, 2))
        v.setOnClickPendingIntent(R.id.widget_prev, action(context, NowPlayingWidget.ACTION_PREV, 3))
        v.setOnClickPendingIntent(R.id.widget_fav, action(context, NowPlayingWidget.ACTION_FAV, 4))
        // On is shown in the app's colour, off dimmed.
        val off = 0xFF8E8E93.toInt()   // solid: a see-through tint leaves a white icon white
        v.setImageViewResource(R.id.widget_repeat, if (repeat == androidx.media3.common.Player.REPEAT_MODE_ONE) R.drawable.ic_w_repeat_one else R.drawable.ic_w_repeat)
        v.setInt(R.id.widget_shuffle, "setColorFilter", if (shuffle) accent else off)
        v.setInt(R.id.widget_repeat, "setColorFilter", if (repeat != androidx.media3.common.Player.REPEAT_MODE_OFF) accent else off)
        v.setOnClickPendingIntent(R.id.widget_shuffle, action(context, NowPlayingWidget.ACTION_SHUFFLE, 6))
        v.setOnClickPendingIntent(R.id.widget_repeat, action(context, NowPlayingWidget.ACTION_REPEAT, 7))
        v.setOnClickPendingIntent(R.id.widget_art, openApp(context))
    }

    private fun openApp(context: Context): PendingIntent =
        PendingIntent.getActivity(
            context, 5,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    private fun action(context: Context, action: String, code: Int): PendingIntent =
        PendingIntent.getBroadcast(
            context, code,
            Intent(context, NowPlayingWidget::class.java).setAction(action),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
}

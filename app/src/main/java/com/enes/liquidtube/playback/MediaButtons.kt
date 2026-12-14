package com.enes.liquidtube.playback

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.media3.common.Player
import androidx.media3.common.util.BitmapLoader
import androidx.media3.common.util.UnstableApi
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import coil3.request.allowHardware

/** The notification's Repeat button: off → all → one → off, with the icon and words for each. */
object MediaButtons {
    /** The video id in an i.ytimg.com picture address (".../vi/<id>/hqdefault.jpg"). */
    fun videoIdOf(url: String): String? = Regex("""/vi(?:_webp)?/([A-Za-z0-9_-]{6,})/""").find(url)?.groupValues?.get(1)

    data class Repeat(val one: Boolean, val label: String)

    fun repeat(mode: Int): Repeat = when (mode) {
        Player.REPEAT_MODE_ONE -> Repeat(one = true, label = "Repeat one")
        Player.REPEAT_MODE_ALL -> Repeat(one = false, label = "Repeat all")
        else -> Repeat(one = false, label = "Repeat off")
    }

    fun nextRepeat(mode: Int): Int = when (mode) {
        Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
        Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
        else -> Player.REPEAT_MODE_OFF
    }

    /** The cover to load for the notification: YouTube thumbnails asked for at a large size. */
    fun coverUrl(uri: Uri): String {
        val s = uri.toString()
        return if (uri.scheme == "http" || uri.scheme == "https") com.enes.innertube.hiResThumbnail(s, 544) else s
    }
}

/**
 * Loads notification and lock-screen covers with Coil (the app's loader, its caches and the offline covers), so the
 * real cover always shows; when there is none the future fails and the notification simply has no picture.
 */
@UnstableApi
class CoverBitmapLoader(private val context: Context) : BitmapLoader {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun supportsMimeType(mimeType: String): Boolean = mimeType.startsWith("image/")

    override fun decodeBitmap(data: ByteArray): ListenableFuture<Bitmap> {
        val future = SettableFuture.create<Bitmap>()
        scope.launch {
            val bitmap = runCatching { android.graphics.BitmapFactory.decodeByteArray(data, 0, data.size) }.getOrNull()
            if (bitmap != null) future.set(bitmap) else future.setException(IllegalArgumentException("not an image"))
        }
        return future
    }

    /**
     * The notification and lock screen ask with the media item's details: a video frame is swapped for the release's
     * square cover (looked up by title and artist, as the screens do) before it is loaded.
     */
    override fun loadBitmapFromMetadata(metadata: androidx.media3.common.MediaMetadata): ListenableFuture<Bitmap>? {
        val uri = metadata.artworkUri ?: return null
        val url = uri.toString()
        if (!Covers.isVideoFrame(url)) return loadBitmap(uri)
        val id = MediaButtons.videoIdOf(url) ?: return loadBitmap(uri)
        val future = SettableFuture.create<Bitmap>()
        scope.launch {
            val song = com.enes.innertube.models.SongItem(id, metadata.title?.toString().orEmpty(), metadata.artist?.toString().orEmpty(), thumbnailUrl = url)
            val cover = runCatching { Covers.lookUp(song) }.getOrNull() ?: url
            runCatching { future.set(loadBitmap(Uri.parse(cover)).get()) }.onFailure { future.setException(it) }
        }
        return future
    }

    override fun loadBitmap(uri: Uri): ListenableFuture<Bitmap> {
        val future = SettableFuture.create<Bitmap>()
        scope.launch {
            val result = runCatching {
                val request = coil3.request.ImageRequest.Builder(context)
                    .data(MediaButtons.coverUrl(uri))
                    .size(544)
                    .allowHardware(false)   // the notification needs a normal bitmap
                    .build()
                val image = coil3.SingletonImageLoader.get(context).execute(request).image
                (image as? coil3.BitmapImage)?.bitmap
            }.getOrNull()
            if (result != null) future.set(result) else future.setException(java.io.IOException("no cover for $uri"))
        }
        return future
    }
}

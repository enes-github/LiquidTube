package com.enes.liquidtube.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.provider.MediaStore
import com.enes.innertube.models.SongItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Music files stored on the phone. They play like any song, but their ids mean nothing elsewhere,
 * so they never go to the account, the web player, YouTube or the usage counters.
 */
object LocalMusic {
    private const val PREFIX = "local:"

    /** Not a YouTube song: a file on this phone, or a live radio station. Neither goes anywhere but this phone's player. */
    fun isLocal(id: String) = id.startsWith(PREFIX) || RadioLive.isLive(id)
    fun isFile(id: String) = id.startsWith(PREFIX)

    fun uri(id: String) = "content://media/external/audio/media/" + id.removePrefix(PREFIX)

    val permission: String
        get() = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE

    fun allowed(context: Context) = context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    suspend fun load(context: Context): List<SongItem> = withContext(Dispatchers.IO) {
        if (!allowed(context)) return@withContext emptyList()
        val columns = arrayOf(
            MediaStore.Audio.Media._ID, MediaStore.Audio.Media.TITLE, MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM, MediaStore.Audio.Media.DURATION, MediaStore.Audio.Media.ALBUM_ID,
        )
        runCatching {
            context.contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, columns,
                // Music only: not ringtones, notification sounds or short clips.
                "${MediaStore.Audio.Media.IS_MUSIC} != 0 AND ${MediaStore.Audio.Media.DURATION} > 20000", null,
                // Newest first: the list's own order is "Recently Added"; the sort pill sorts by name or artist.
                "${MediaStore.Audio.Media.DATE_ADDED} DESC",
            )?.use { rows ->
                buildList {
                    while (rows.moveToNext()) {
                        val artist = rows.getString(2)?.takeIf { it != MediaStore.UNKNOWN_STRING }.orEmpty()
                        val seconds = rows.getLong(4) / 1000
                        add(
                            SongItem(
                                id = PREFIX + rows.getLong(0),
                                title = rows.getString(1).orEmpty(),
                                artists = artist.ifEmpty { com.enes.liquidtube.ui.theme.tr("Unknown Artist", "Bilinmeyen Sanatçı") },
                                album = rows.getString(3),
                                durationText = "%d:%02d".format(seconds / 60, seconds % 60),
                                thumbnailUrl = "content://media/external/audio/albumart/" + rows.getLong(5),
                            ),
                        )
                    }
                }
            }.orEmpty()
        }.getOrDefault(emptyList())
    }
}

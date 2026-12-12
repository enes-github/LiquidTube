package com.enes.liquidtube.sync

import android.content.Context
import com.enes.innertube.models.SongItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Signed out, a played song is added to the server's per-song total. Signed in, sync already carries it. */
internal object GuestPlays {
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    fun played(context: Context, song: SongItem) {
        if (context.getSharedPreferences("server_sync", Context.MODE_PRIVATE).contains("token")) return
        val body = buildJsonObject { put("id", song.id); put("title", song.title); put("artists", song.artists) }
        scope.launch { runCatching { ServerApi.call("/played", body = body.toString()) } }
    }
}

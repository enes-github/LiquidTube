package com.enes.liquidtube.sync

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.enes.innertube.models.SongItem
import com.enes.liquidtube.data.SmartPlaylists
import com.enes.liquidtube.ui.theme.tr
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** Playlists made in the web player, listed in the app's Library next to the smart playlists. */
object SyncedPlaylists {
    var current by mutableStateOf<List<SmartPlaylists.Smart>>(emptyList())
        private set

    internal fun update(state: SyncState) {
        val next = state.live("playlist").sortedByDescending { it.value.long("createdAt") }.mapNotNull { record ->
            runCatching {
                val value = record.value.jsonObject
                val songs: List<SongItem> = (value["songs"] as JsonArray).mapNotNull { it.song() }
                SmartPlaylists.Smart(
                    "smart-synced-${record.key}", value["title"]!!.jsonPrimitive.content,
                    tr("From the web player", "Web oynatıcıdan"), songs,
                )
            }.getOrNull()
        }
        if (next != current) current = next
    }
}

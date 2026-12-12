package com.enes.liquidtube.sync

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.enes.innertube.models.SongItem
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** A playlist of the YılanSoft account: made here or in the web player, the same everywhere. */
data class AccountPlaylist(val id: String, val title: String, val songs: List<SongItem>, val createdAt: Long, val cover: String? = null)

/** The account's playlists (sync records of kind "playlist": the admin page counts them too). */
object SyncedPlaylists {
    var accounts by mutableStateOf<List<AccountPlaylist>>(emptyList())
        private set

    internal fun update(state: SyncState) {
        val next = state.live("playlist").sortedByDescending { it.value.long("createdAt") }.mapNotNull { record ->
            runCatching {
                val value = record.value.jsonObject
                AccountPlaylist(
                    record.key, value["title"]!!.jsonPrimitive.content,
                    (value["songs"] as JsonArray).mapNotNull { it.song() }, value.long("createdAt"),
                    value["cover"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() },
                )
            }.getOrNull()
        }
        if (next != accounts) accounts = next
    }
}

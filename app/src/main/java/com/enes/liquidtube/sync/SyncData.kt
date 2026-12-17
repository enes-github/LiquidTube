package com.enes.liquidtube.sync

import com.enes.innertube.models.CollectionItem
import com.enes.innertube.models.SongItem
import com.enes.liquidtube.data.SearchEntry
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.put

/**
 * The sync records shared with the server and the web player. The shapes and the merge rule
 * must match shared/types.ts and shared/merge.ts in the LiquidTubeWeb repository.
 */
@Serializable
data class SyncRecord(
    val kind: String,
    val key: String,
    val value: JsonElement = JsonNull,
    val updatedAt: Long,
    val deleted: Boolean = false,
) {
    val id: String get() = "$kind\n$key"
}

internal val syncJson = Json { ignoreUnknownKeys = true; encodeDefaults = true; explicitNulls = true }

private val COUNTERS = setOf("playcount", "listening", "daypart")

/** Safe readers for what other clients wrote: a value of another shape reads as missing instead of throwing. */
internal val JsonElement.prim: JsonPrimitive? get() = this as? JsonPrimitive
internal val JsonElement.obj: JsonObject? get() = this as? JsonObject

fun JsonElement.long(name: String): Long =
    (this as? JsonObject)?.get(name)?.prim?.let { it.longOrNull ?: it.doubleOrNull?.toLong() } ?: 0L

/** A counter's amount, read like merge.ts reads it (Number(n)): fractions count. */
private fun JsonElement.amount(): Double = (this as? JsonObject)?.get("n")?.prim?.doubleOrNull ?: 0.0

/** The record to keep, or null when [incoming] changes nothing. */
fun merge(current: SyncRecord?, incoming: SyncRecord): SyncRecord? = when {
    current == null -> incoming
    incoming.kind in COUNTERS ->
        if (incoming.value.amount() > current.value.amount()) {
            incoming.copy(updatedAt = maxOf(incoming.updatedAt, current.updatedAt))
        } else null
    incoming.updatedAt > current.updatedAt -> incoming
    else -> null
}

/** Everything this phone knows about the server's copy; saved as one file. */
@Serializable
data class SyncState(
    val device: String,
    val cursor: Long = 0,
    /** False until the history from before sync existed has been handed over. */
    val imported: Boolean = false,
    val records: MutableMap<String, SyncRecord> = mutableMapOf(),
    val dirty: MutableSet<String> = mutableSetOf(),
    /** Setting values as last seen, to tell a local change from an unchanged one. */
    val seenSettings: MutableMap<String, String> = mutableMapOf(),
    val seenSearch: String = "",
) {
    fun put(kind: String, key: String, value: JsonElement, updatedAt: Long, deleted: Boolean = false) {
        val record = SyncRecord(kind, key, value, updatedAt, deleted)
        records[record.id] = record
        dirty += record.id
    }

    fun live(kind: String): List<SyncRecord> = records.values.filter { it.kind == kind && !it.deleted }
    fun get(kind: String, key: String): SyncRecord? = records["$kind\n$key"]?.takeIf { !it.deleted }
}

/** A song as the account gets it: with its release cover when one is known (see Covers.forUpload). */
fun SongItem.json(): JsonElement = syncJson.encodeToJsonElement(com.enes.liquidtube.playback.Covers.forUpload(this))
fun JsonElement.song(): SongItem? = runCatching { syncJson.decodeFromJsonElement<SongItem>(this) }.getOrNull()

// ---------------------------------------------------------------- search entries

/** The web's form of a search entry. Genre tiles exist only in the app and stay here. */
fun SearchEntry.json(): JsonObject? = when (this) {
    is SearchEntry.Query -> buildJsonObject { put("t", "query"); put("text", text) }
    is SearchEntry.Collection -> buildJsonObject { put("t", "collection"); put("item", syncJson.encodeToJsonElement(item)) }
    is SearchEntry.Song -> buildJsonObject { put("t", "song"); put("song", song.json()) }
    is SearchEntry.Genre -> null
}

val SearchEntry.syncKey: String get() = if (this is SearchEntry.Query) key.take(90) else key

fun searchEntryOf(value: JsonElement): SearchEntry? = runCatching {
    val entry = value.jsonObject["entry"]!!.jsonObject
    when (entry["t"]!!.jsonPrimitive.content) {
        "query" -> SearchEntry.Query(entry["text"]!!.jsonPrimitive.content)
        "collection" -> SearchEntry.Collection(syncJson.decodeFromJsonElement<CollectionItem>(entry["item"]!!))
        "song" -> entry["song"]!!.song()?.let { SearchEntry.Song(it) }
        else -> null
    }
}.getOrNull()

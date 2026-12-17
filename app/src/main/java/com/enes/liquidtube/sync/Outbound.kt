package com.enes.liquidtube.sync

import com.enes.innertube.models.SongItem
import com.enes.liquidtube.data.LocalMusic
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * The one gate for what leaves the phone. Files on the phone ("local:…") and radio stations ("radio:…", whose id
 * holds the stream address) mean nothing anywhere else, so they never go to the account, the web player or a party.
 * Every call to the LiquidTube server passes through [scrub]; the places that build lists use [songs] as well.
 */
internal object Outbound {
    fun allowed(id: String) = !LocalMusic.isLocal(id)
    fun songs(list: List<SongItem>): List<SongItem> = list.filter { allowed(it.id) }
    fun song(song: SongItem?): SongItem? = song?.takeIf { allowed(it.id) }

    /** A file or station id, also inside a sync key ("device:local:1", "favorite\nlocal:1", "2026-12:radio:…"). */
    fun isLocalId(s: String) = LocalMusic.isLocal(s) || MARK.containsMatchIn(s)

    private val MARK = Regex("[:\\n](local|radio):")
    private val ID_FIELDS = listOf("id", "key", "videoId")

    /** True when [text] (a JSON body) could name a file or a station; most bodies are let through without parsing. */
    fun mightLeak(text: String) = text.contains("local:") || text.contains("radio:")

    /**
     * [body] without anything that stands for a file or a station: such an object or string is dropped from its list,
     * or becomes null as a field. Null when the whole body is one (then nothing is sent).
     */
    fun scrub(body: String): String? {
        if (!mightLeak(body)) return body
        val parsed = runCatching { syncJson.parseToJsonElement(body) }.getOrNull() ?: return body
        return scrub(parsed)?.toString()
    }

    fun scrub(e: JsonElement): JsonElement? = when (e) {
        is JsonObject -> if (ID_FIELDS.any { (e[it] as? JsonPrimitive)?.takeIf { p -> p.isString }?.content?.let { looksLikeId(it) && isLocalId(it) } == true }) null
            else JsonObject(e.mapValues { (_, v) -> scrub(v) ?: JsonNull })
        is JsonArray -> JsonArray(e.mapNotNull { scrub(it) })
        is JsonPrimitive -> if (e.isString && looksLikeId(e.content) && isLocalId(e.content)) null else e
    }

    /**
     * Ids and sync keys never hold a space: a title, artist or search like "radio: hits" or "Local: Natives" is words,
     * not a file or a station, and goes as it is (it used to be blanked, losing the title or the search on the account).
     */
    private fun looksLikeId(s: String) = ' ' !in s
}

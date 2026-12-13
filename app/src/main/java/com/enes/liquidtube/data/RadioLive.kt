package com.enes.liquidtube.data

import android.content.Context
import android.util.Base64
import com.enes.innertube.models.SongItem
import com.enes.liquidtube.sync.ServerApi
import com.enes.liquidtube.sync.song
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.net.URLEncoder
import java.util.UUID

/** A real radio station on the internet, from the open radio-browser.info directory. */
data class LiveStation(
    val id: String,
    val name: String,
    val url: String,
    val codec: String,
    val bitrate: Int,
    val country: String,
    val countryCode: String,
    val tags: List<String>,
    val favicon: String,
    /** A stream the browser cannot play but the player can (HLS). */
    val hls: Boolean = false,
)

/**
 * Live radio plays like a song, but it is not one: its id carries the stream address (so a queue restored after a
 * restart still knows where to connect), it has no length, and, like files on the phone, it never goes to the
 * account, the web player or the usage counters. It is also never saved by the listening cache.
 */
object RadioLive {
    private const val PREFIX = "radio:"
    private const val FLAGS = Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING

    fun isLive(id: String) = id.startsWith(PREFIX)

    fun idOf(station: LiveStation) = PREFIX + station.id + (if (station.hls) "!" else "") + "~" + Base64.encodeToString(station.url.toByteArray(), FLAGS)

    /** HLS streams are told apart by a "!" after the station id, because many have no .m3u8 in their address. */
    fun isHls(id: String) = id.substringBefore("~").endsWith("!") || url(id)?.contains(".m3u8") == true

    /** The stream address hidden in a station's id. */
    fun url(id: String): String? = id.substringAfter("~", "").takeIf { it.isNotEmpty() }?.let { runCatching { String(Base64.decode(it, FLAGS)) }.getOrNull() }

    fun stationId(id: String) = id.removePrefix(PREFIX).substringBefore("~").removeSuffix("!")

    /** The station a queue item stands for (its address is in its id; the rest is what the item shows). */
    fun stationOf(song: SongItem): LiveStation? {
        val url = url(song.id) ?: return null
        val parts = song.artists.split(" · ")
        return LiveStation(stationId(song.id), song.title, url, "", 0, parts.firstOrNull().orEmpty(), "", parts.drop(1), song.thumbnailUrl.orEmpty(), isHls(song.id))
    }

    fun song(s: LiveStation) = SongItem(
        id = idOf(s), title = s.name,
        artists = listOf(s.country, s.tags.firstOrNull()).filter { !it.isNullOrBlank() }.joinToString(" · ").ifBlank { "Live radio" },
        thumbnailUrl = s.favicon.ifBlank { null },
    )

    // ------------------------------------------------------------ favourite stations (on this phone)

    private val _favorites = MutableStateFlow<List<LiveStation>>(emptyList())
    val favorites: StateFlow<List<LiveStation>> = _favorites.asStateFlow()
    private var prefs: android.content.SharedPreferences? = null

    fun init(context: Context) {
        if (prefs != null) return
        prefs = context.getSharedPreferences("radio_live", Context.MODE_PRIVATE)
        _favorites.value = runCatching {
            com.enes.liquidtube.sync.syncJson.parseToJsonElement(prefs!!.getString("favorites", "[]").orEmpty()).jsonArray.mapNotNull { (it as? JsonObject)?.let(::fromJson) }
        }.getOrDefault(emptyList())
    }

    fun isFavorite(stationId: String) = _favorites.value.any { it.id == stationId }

    fun toggleFavorite(s: LiveStation) {
        val now = if (isFavorite(s.id)) _favorites.value.filterNot { it.id == s.id } else listOf(s) + _favorites.value
        _favorites.value = now.take(60)
        prefs?.edit()?.putString("favorites", buildJsonArray { now.take(60).forEach { add(toJson(it)) } }.toString())?.apply()
    }

    private fun toJson(s: LiveStation) = buildJsonObject {
        put("id", s.id); put("name", s.name); put("url", s.url); put("codec", s.codec); put("bitrate", s.bitrate)
        put("country", s.country); put("countryCode", s.countryCode); put("favicon", s.favicon); put("hls", s.hls)
        put("tags", buildJsonArray { s.tags.forEach { add(JsonPrimitive(it)) } })
    }

    fun fromJson(o: JsonObject): LiveStation? {
        fun text(k: String) = (o[k] as? JsonPrimitive)?.contentOrNull.orEmpty()
        val id = text("id"); val url = text("url")
        if (id.isEmpty() || !url.startsWith("http")) return null
        return LiveStation(
            id, text("name"), url, text("codec"), (o["bitrate"] as? JsonPrimitive)?.intOrNull ?: 0,
            text("country"), text("countryCode"), (o["tags"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull },
            text("favicon"), (o["hls"] as? JsonPrimitive)?.booleanOrNull == true,
        )
    }
}

/** What an On Air station is playing right now, and what comes next. */
data class OnAirState(
    val id: String, val listeners: Int, val song: SongItem?, val offsetMs: Long, val endsInMs: Long,
    val upcoming: List<SongItem>,
    /** What the server says about the station itself, in this phone's language. */
    val name: String = "", val tagline: String = "", val colors: List<Long> = emptyList(), val icon: String = "",
    /** One made for where you are. */
    val region: Boolean = false,
)

/** The radio part of the LiquidTube server. Nothing here needs an account. */
object RadioApi {
    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
    private fun country() = java.util.Locale.getDefault().country.takeIf { it.length == 2 }

    /** Stations near you (or of a kind, or matching a search). The first part says which country was used. */
    suspend fun live(near: Boolean = true, tag: String? = null, q: String? = null, limit: Int = 30, country: String? = null): Pair<String, List<LiveStation>> {
        val path = buildString {
            append("/stations/live?any=1&limit=$limit")
            (country ?: if (near && tag == null && q == null) country() else null)?.let { append("&country=$it") }
            tag?.let { append("&tag=${enc(it)}") }
            q?.let { append("&q=${enc(it)}") }
        }
        val o = ServerApi.call(path)
        return (o["country"] as? JsonPrimitive)?.contentOrNull.orEmpty() to
            (o["stations"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonObject)?.let(RadioLive::fromJson) }
    }

    suspend fun station(id: String): LiveStation? =
        runCatching { (ServerApi.call("/stations/live/" + enc(id))["station"] as? JsonObject)?.let(RadioLive::fromJson) }.getOrNull()

    /** The title a live station reports it is playing, if it reports one. */
    suspend fun nowPlaying(id: String): String? =
        runCatching { (ServerApi.call("/stations/now/" + enc(id))["title"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() } }.getOrNull()

    private fun parse(o: JsonObject): OnAirState? {
        val cur = o["current"] as? JsonObject
        val song = (cur?.get("song") as? JsonObject)?.song()
        val offset = (cur?.get("offsetMs") as? JsonPrimitive)?.longOrNull ?: 0L
        val ends = (cur?.get("endsAt") as? JsonPrimitive)?.longOrNull
        val started = (cur?.get("startedAt") as? JsonPrimitive)?.longOrNull
        val length = if (ends != null && started != null) ends - started else 0L
        return OnAirState(
            (o["id"] as? JsonPrimitive)?.contentOrNull ?: return null,
            (o["listeners"] as? JsonPrimitive)?.intOrNull ?: 0, song, offset, (length - offset).coerceAtLeast(0),
            (o["upcoming"] as? JsonArray).orEmpty().mapNotNull { ((it as? JsonObject)?.get("song") as? JsonObject)?.song() },
            (o["name"] as? JsonPrimitive)?.contentOrNull.orEmpty(), (o["tagline"] as? JsonPrimitive)?.contentOrNull.orEmpty(),
            (o["colors"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.let { h -> runCatching { 0xFF000000L or h.removePrefix("#").toLong(16) }.getOrNull() } },
            (o["icon"] as? JsonPrimitive)?.contentOrNull.orEmpty(), (o["region"] as? JsonPrimitive)?.booleanOrNull == true,
        ).also { names[it.id] = it }
    }

    /** The stations seen so far, so the mini player can say which one you are tuned to. */
    private val names = java.util.concurrent.ConcurrentHashMap<String, OnAirState>()
    fun infoOf(id: String): OnAirState? = names[id]
    private fun lang() = java.util.Locale.getDefault().language.takeIf { it in setOf("tr", "de", "es") } ?: "en"

    suspend fun onAirAll(): List<OnAirState> =
        runCatching { (ServerApi.call("/stations/onair?lang=" + lang() + (country()?.let { "&country=$it" } ?: ""))["stations"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonObject)?.let(::parse) } }.getOrDefault(emptyList())

    /** [listener] is a random id for this run of the app, only used to count how many are listening. */
    suspend fun onAir(id: String): OnAirState? =
        runCatching { parse(ServerApi.call("/stations/onair/" + enc(id) + "?c=" + listener + "&lang=" + lang() + (country()?.let { "&country=$it" } ?: ""))) }.getOrNull()

    private val listener = UUID.randomUUID().toString().take(12)
}

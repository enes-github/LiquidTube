package com.enes.innertube

import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** One track read from a source playlist: enough to search YouTube Music for a match. */
data class ImportedTrack(val title: String, val artist: String)

/** A playlist read from a public Spotify/Apple Music link. */
data class ImportedPlaylist(
    val title: String,
    val tracks: List<ImportedTrack>,
    val source: Source,
) {
    enum class Source { SPOTIFY, APPLE_MUSIC }
}

/**
 * Reads the track list out of a **public** Spotify or Apple Music playlist link, with no
 * account and no API key: it fetches the page the link points at and pulls the song/artist
 * pairs out of the JSON the page ships with (Spotify's `__NEXT_DATA__`, Apple's
 * `serialized-server-data`). It only needs titles and artists — the app then searches
 * YouTube Music for each. Because it reads the providers' own pages, a page redesign on
 * their side can break it; when that happens [fetch] throws [ImportError.Unreadable].
 */
object PlaylistImport {

    sealed class ImportError(message: String) : Exception(message) {
        /** The link isn't a Spotify or Apple Music playlist we can read. */
        object Unsupported : ImportError("unsupported")
        /** The page loaded but held no track list we could parse (private, empty, or redesigned). */
        object Unreadable : ImportError("unreadable")
    }

    /** Which provider a link points at, or null if it's neither. */
    fun detect(url: String): ImportedPlaylist.Source? = when {
        SPOTIFY_ID.containsMatchIn(url) || url.startsWith("spotify:playlist:") -> ImportedPlaylist.Source.SPOTIFY
        url.contains("music.apple.com") && url.contains("/playlist/") -> ImportedPlaylist.Source.APPLE_MUSIC
        else -> null
    }

    suspend fun fetch(url: String): ImportedPlaylist = when (detect(url)) {
        ImportedPlaylist.Source.SPOTIFY -> fetchSpotify(url)
        ImportedPlaylist.Source.APPLE_MUSIC -> fetchApple(url)
        null -> throw ImportError.Unsupported
    }

    // ------------------------------------------------------------------ Spotify

    private suspend fun fetchSpotify(url: String): ImportedPlaylist {
        val id = SPOTIFY_ID.find(url)?.groupValues?.get(1)
            ?: url.removePrefix("spotify:playlist:").takeIf { it.isNotBlank() }
            ?: throw ImportError.Unsupported
        // The embed page ships the whole track list as JSON in a __NEXT_DATA__ script tag.
        val html = page("https://open.spotify.com/embed/playlist/$id")
        val root = extractJson(html, NEXT_DATA) ?: throw ImportError.Unreadable
        // Somewhere in the tree is an object with a "trackList" array; find it wherever it moved.
        val holder = firstObjectWith(root, "trackList") ?: throw ImportError.Unreadable
        val list = (holder["trackList"] as? JsonArray).orEmpty()
        val tracks = list.mapNotNull { el ->
            val o = el as? JsonObject ?: return@mapNotNull null
            val title = o.text("title") ?: return@mapNotNull null
            ImportedTrack(title, o.text("subtitle").orEmpty())
        }
        if (tracks.isEmpty()) throw ImportError.Unreadable
        val name = holder.text("name") ?: holder.text("title") ?: ogTitle(html) ?: "Spotify Playlist"
        return ImportedPlaylist(name, tracks, ImportedPlaylist.Source.SPOTIFY)
    }

    // --------------------------------------------------------------- Apple Music

    private suspend fun fetchApple(url: String): ImportedPlaylist {
        val html = page(url)
        val root = extractJson(html, APPLE_DATA) ?: throw ImportError.Unreadable
        // Apple's track lockups each carry a "title" and artist links ("subtitleLinks"); the
        // playlist header and other cards don't, so that pair is what marks a real track.
        val tracks = ArrayList<ImportedTrack>()
        collectAppleTracks(root, tracks)
        val deduped = tracks.distinctBy { it.title + "\u0000" + it.artist }
        if (deduped.isEmpty()) throw ImportError.Unreadable
        val name = ogTitle(html)?.substringBefore(" by ")?.trim()?.ifBlank { null } ?: "Apple Music Playlist"
        return ImportedPlaylist(name, deduped, ImportedPlaylist.Source.APPLE_MUSIC)
    }

    private fun collectAppleTracks(el: JsonElement, out: MutableList<ImportedTrack>) {
        when (el) {
            is JsonObject -> {
                val title = el.text("title")
                val artist = appleArtist(el)
                if (title != null && artist != null) out.add(ImportedTrack(title, artist))
                el.values.forEach { collectAppleTracks(it, out) }
            }
            is JsonArray -> el.forEach { collectAppleTracks(it, out) }
            else -> {}
        }
    }

    private fun appleArtist(o: JsonObject): String? {
        (o["subtitleLinks"] as? JsonArray)?.mapNotNull { (it as? JsonObject)?.text("title") }
            ?.takeIf { it.isNotEmpty() }?.let { return it.joinToString(", ") }
        return o.text("artistName") ?: o.text("artistNames")
    }

    // -------------------------------------------------------------------- shared

    private suspend fun page(url: String): String =
        Http.client.get(url) {
            header("User-Agent", BROWSER_UA)
            header("Accept-Language", "en-US,en;q=0.9")
        }.bodyAsText()

    /** The JSON inside a `<script id="...">…</script>` tag, parsed, or null. */
    private fun extractJson(html: String, id: String): JsonElement? {
        val raw = Regex(
            "<script[^>]*id=\"$id\"[^>]*>(.*?)</script>",
            setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE),
        ).find(html)?.groupValues?.get(1)?.trim() ?: return null
        return runCatching { Http.json.parseToJsonElement(raw) }.getOrNull()
    }

    private fun ogTitle(html: String): String? =
        Regex("<meta[^>]*property=\"og:title\"[^>]*content=\"([^\"]*)\"", RegexOption.IGNORE_CASE)
            .find(html)?.groupValues?.get(1)
            ?.replace("&amp;", "&")?.replace("&#39;", "'")?.replace("&quot;", "\"")

    /** The first object anywhere in the tree that has [key] (depth-first). */
    private fun firstObjectWith(el: JsonElement, key: String): JsonObject? {
        when (el) {
            is JsonObject -> {
                if (el.containsKey(key)) return el
                el.values.forEach { child -> firstObjectWith(child, key)?.let { return it } }
            }
            is JsonArray -> el.forEach { child -> firstObjectWith(child, key)?.let { return it } }
            else -> {}
        }
        return null
    }

    private fun JsonObject.text(key: String): String? =
        (this[key] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }

    private fun JsonArray?.orEmpty(): JsonArray = this ?: JsonArray(emptyList())

    private val SPOTIFY_ID = Regex("open\\.spotify\\.com/(?:embed/)?playlist/([A-Za-z0-9]+)")
    private const val NEXT_DATA = "__NEXT_DATA__"
    private const val APPLE_DATA = "serialized-server-data"
    private const val BROWSER_UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) " +
            "Chrome/122.0.0.0 Safari/537.36"
}

package com.enes.liquidtube.sync

import com.enes.liquidtube.data.Show
import com.enes.liquidtube.data.PodcastStore
import com.enes.liquidtube.data.EpisodeState
import com.enes.innertube.models.SongItem
import com.enes.liquidtube.data.LibraryStore
import com.enes.liquidtube.data.SearchHistory
import com.enes.liquidtube.data.SettingsStore
import com.enes.liquidtube.ui.theme.AccentPalette
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put

/**
 * Moves changes between the app's own stores and the sync records, so the stores don't need
 * to know about sync. Call [collect] then (after merging) [apply] on the main thread.
 */
internal class SyncReconciler(
    private val library: LibraryStore,
    private val settings: SettingsStore,
    private val searches: SearchHistory,
    private val podcasts: PodcastStore,
) {
    /** Local changes → records. */
    fun collect(state: SyncState): SyncState {
        val now = System.currentTimeMillis()
        val first = !state.imported
        // Data from before sync is stamped as very old, so it never overrides newer changes made elsewhere.
        val stamp = if (first) 1L else now

        val favorites = library.favorites.value
        favorites.forEachIndexed { i, song ->
            if (state.get("favorite", song.id) == null && !(first && state.records.containsKey("favorite\n${song.id}"))) {
                state.put("favorite", song.id, buildJsonObject { put("song", song.json()); put("addedAt", now - i) }, stamp)
            }
            else refreshCover(state, "favorite", song)
        }
        val kept = favorites.mapTo(HashSet()) { it.id }
        if (!first) state.live("favorite").filter { it.key !in kept }.forEach { state.put("favorite", it.key, JsonNull, now, deleted = true) }

        val lastPlayed = library.lastPlayed.value
        library.recents.value.forEachIndexed { i, song ->
            val at = lastPlayed[song.id] ?: (now - 86_400_000L - i * 1000L)
            if (at > (state.get("recent", song.id)?.value?.long("playedAt") ?: 0L)) {
                state.put("recent", song.id, buildJsonObject { put("song", song.json()); put("playedAt", at) }, at)
            }
            else refreshCover(state, "recent", song)
        }

        val known = HashMap<String, SongItem>()
        (library.recents.value + library.frequent.value + favorites).forEach { known.putIfAbsent(it.id, it) }
        // Play counts and listening time are kept per device; this phone only ever adds to its own.
        val owner = if (first) "app-import" else state.device
        counters(state, "playcount", owner, library.playCounts.value.mapKeys { it.key }) { id ->
            (known[id] ?: library.songFor(id))?.json()
        }
        counters(state, "listening", owner, flatten(library.listening.value)) { null }
        counters(state, "daypart", owner, flatten(library.dayparts.value)) { null }

        collectSettings(state, first, now)
        collectSearches(state, first, now)
        collectPodcasts(state, first, now)
        return state.copy(imported = true, seenSearch = searches.entries.value.firstOrNull()?.syncKey.orEmpty())
    }

    /**
     * A song already on the account with a video frame whose release cover has since been found: the record goes up
     * again with the album picture (everything else as it was; one step newer so the server takes it).
     */
    private fun refreshCover(state: SyncState, kind: String, song: SongItem) {
        val record = state.get(kind, song.id) ?: return
        val value = record.value as? JsonObject ?: return
        val sent = (value["song"] as? JsonObject)?.get("thumbnailUrl")?.prim?.contentOrNull
        val cover = com.enes.liquidtube.playback.Covers.forUpload(song).thumbnailUrl ?: return
        if (sent == cover || !com.enes.liquidtube.playback.Covers.isVideoFrame(sent) || com.enes.liquidtube.playback.Covers.isVideoFrame(cover)) return
        val sentSong = value["song"] as? JsonObject ?: return
        state.put(kind, song.id, JsonObject(value + ("song" to JsonObject(sentSong + ("thumbnailUrl" to JsonPrimitive(cover))))), record.updatedAt + 1)
    }

    private fun collectPodcasts(state: SyncState, first: Boolean, now: Long) {
        val shows = podcasts.followed.value
        shows.forEachIndexed { i, show ->
            if (state.get("podcast", show.browseId) == null && !(first && state.records.containsKey("podcast\n${show.browseId}"))) {
                state.put("podcast", show.browseId, buildJsonObject {
                    put("show", syncJson.encodeToJsonElement(Show.serializer(), show))
                    put("addedAt", now - i)
                }, if (first) 1L else now)
            }
        }
        val kept = shows.mapTo(HashSet()) { it.browseId }
        if (!first) state.live("podcast").filter { it.key !in kept }.forEach { state.put("podcast", it.key, JsonNull, now, deleted = true) }
        podcasts.episodes.value.forEach { (id, place) ->
            if (place.at > (state.get("episode", id)?.value?.long("at") ?: 0L)) {
                state.put("episode", id, syncJson.encodeToJsonElement(EpisodeState.serializer(), place), place.at)
            }
        }
    }

    /** "bucket → id → n" as "bucket:id → n". */
    private fun flatten(map: Map<String, Map<String, Long>>): Map<String, Long> =
        map.flatMap { (bucket, ids) -> ids.map { "$bucket:${it.key}" to it.value } }.toMap()

    /** Record keys are "device:rest"; the app's totals are the sum over devices. */
    private fun sums(state: SyncState, kind: String): Map<String, Long> =
        state.live(kind).groupBy { it.key.substringAfter(':') }.mapValues { (_, list) -> list.sumOf { it.value.long("n") } }

    private fun <N : Number> counters(
        state: SyncState, kind: String, owner: String, local: Map<String, N>, song: (String) -> JsonElement?,
    ) {
        val sums = sums(state, kind)
        val now = System.currentTimeMillis()
        for ((rest, value) in local) {
            val added = value.toLong() - (sums[rest] ?: 0L)
            if (added <= 0) continue
            val key = "$owner:$rest"
            val n = (state.get(kind, key)?.value?.long("n") ?: 0L) + added
            state.put(kind, key, buildJsonObject {
                put("n", n)
                song(rest)?.let { put("song", it) }
            }, now)
        }
    }

    private fun localSettings(): Map<String, JsonPrimitive> = buildMap {
        AccentPalette.getOrNull(settings.accent.value)?.let { (_, color) ->
            val argb = (color.value shr 32).toInt()
            put("accent", JsonPrimitive("#%06x".format(argb and 0xFFFFFF)))
        }
        put("background", JsonPrimitive(settings.background.value))
        put("theme", JsonPrimitive(settings.themeMode.value))
        put("language", JsonPrimitive(settings.appLanguage.value))
        put("translateLyrics", JsonPrimitive(settings.translateLyrics.value))
        put("translateTo", JsonPrimitive(settings.translateTo.value))
        put("autoplay", JsonPrimitive(settings.autoplay.value))
    }

    private fun collectSettings(state: SyncState, first: Boolean, now: Long) {
        for ((name, value) in localSettings()) {
            // Never having picked a background or a theme says nothing about what the account should have.
            val unpicked = (name == "background" && value.content == "none") || (name == "theme" && value.content == "system")
            if (unpicked && state.seenSettings[name] == null && state.get("setting", name) == null) continue
            val text = value.toString()
            val changed = state.seenSettings[name].let { it != null && it != text }
            if (changed || (state.get("setting", name) == null && first)) {
                state.put("setting", name, buildJsonObject { put("v", value) }, if (changed) now else 1L)
            }
            state.seenSettings[name] = text
        }
    }

    private fun collectSearches(state: SyncState, first: Boolean, now: Long) {
        val entries = searches.entries.value
        entries.forEachIndexed { i, entry ->
            val json = entry.json() ?: return@forEachIndexed
            val movedToTop = i == 0 && !first && state.seenSearch != entry.syncKey
            val missing = if (first) "search\n${entry.syncKey}" !in state.records else state.get("search", entry.syncKey) == null
            if (missing || movedToTop) {
                state.put("search", entry.syncKey, buildJsonObject { put("entry", json); put("at", now - i) }, if (first) 1L else now)
            }
        }
        // A full history drops old entries by itself: that isn't the user removing them.
        if (first || entries.size >= SearchHistory.MAX) return
        val kept = entries.mapTo(HashSet()) { it.syncKey }
        state.live("search").filter { it.key !in kept }.forEach { state.put("search", it.key, JsonNull, now, deleted = true) }
    }

    /** Records → the app's stores. */
    fun apply(state: SyncState) {
        val favorites = state.live("favorite").sortedByDescending { it.value.long("addedAt") }
            .mapNotNull { it.value.obj?.get("song")?.song() }
        val played = state.live("recent").sortedByDescending { it.value.long("playedAt") }
        val songs = HashMap<String, SongItem>()
        (state.live("playcount") + played + state.live("favorite")).forEach { record ->
            (record.value as? kotlinx.serialization.json.JsonObject)?.get("song")?.song()?.let { songs[it.id] = it }
        }

        library.applySync(
            favorites = favorites,
            recents = played.take(100).mapNotNull { songs[it.key] },
            lastPlayed = played.associate { it.key to it.value.long("playedAt") },
            playCounts = sums(state, "playcount").mapValues { it.value.toInt() },
            listening = unflatten(sums(state, "listening")),
            dayparts = unflatten(sums(state, "daypart")),
            songs = songs,
        )

        applySettings(state)

        podcasts.setFollowed(
            state.live("podcast").sortedByDescending { it.value.long("addedAt") }.mapNotNull { record ->
                runCatching { syncJson.decodeFromJsonElement(Show.serializer(), record.value.jsonObject["show"]!!) }.getOrNull()
            },
        )
        podcasts.put(
            state.live("episode").mapNotNull { record ->
                runCatching { record.key to syncJson.decodeFromJsonElement(EpisodeState.serializer(), record.value) }.getOrNull()
            }.toMap(),
        )

        // Genre tiles live only on this phone: keep them where they were.
        val synced = state.live("search").sortedByDescending { it.value.long("at") }.mapNotNull { searchEntryOf(it.value) }
        val next = keepGenres(searches.entries.value, synced)
        if (next != searches.entries.value) searches.replaceAll(next)

        SyncedPlaylists.update(state)
    }

    /** The synced entries in their order, with each genre tile left at the place it had in [current]. */
    internal fun keepGenres(current: List<com.enes.liquidtube.data.SearchEntry>, synced: List<com.enes.liquidtube.data.SearchEntry>): List<com.enes.liquidtube.data.SearchEntry> {
        val rest = synced.iterator()
        val out = ArrayList<com.enes.liquidtube.data.SearchEntry>()
        for (entry in current) {
            if (entry is com.enes.liquidtube.data.SearchEntry.Genre) out += entry
            else if (rest.hasNext()) out += rest.next()
        }
        rest.forEachRemaining { out += it }
        return out.take(SearchHistory.MAX)
    }

    private fun unflatten(flat: Map<String, Long>): Map<String, Map<String, Long>> =
        flat.entries.groupBy({ it.key.substringBefore(':') }, { it.key.substringAfter(':') to it.value })
            .mapValues { it.value.toMap() }

    private fun applySettings(state: SyncState) {
        fun value(name: String) = state.get("setting", name)?.value?.obj?.get("v") as? JsonPrimitive
        value("accent")?.contentOrNull?.let { hex ->
            val index = AccentPalette.indexOfFirst { (_, c) -> "#%06x".format((c.value shr 32).toInt() and 0xFFFFFF) == hex }
            // "From artwork" is outside the palette and exists only in the app: leave it chosen.
            if (index >= 0 && index != settings.accent.value && settings.accent.value in AccentPalette.indices) settings.setAccent(index)
        }
        value("background")?.contentOrNull?.let { if (it != settings.background.value) settings.setBackground(it) }
        value("theme")?.contentOrNull?.let { if (it != settings.themeMode.value && it in listOf("system", "light", "dark")) settings.setThemeMode(it) }
        value("language")?.contentOrNull?.let { if (it != settings.appLanguage.value) settings.setAppLanguage(it) }
        value("translateLyrics")?.booleanOrNull?.let { if (it != settings.translateLyrics.value) settings.setTranslateLyrics(it) }
        value("translateTo")?.contentOrNull?.let { if (it != settings.translateTo.value) settings.setTranslateTo(it) }
        value("autoplay")?.booleanOrNull?.let { if (it != settings.autoplay.value) settings.setAutoplay(it) }
        localSettings().forEach { (name, v) -> state.seenSettings[name] = v.toString() }
    }
}

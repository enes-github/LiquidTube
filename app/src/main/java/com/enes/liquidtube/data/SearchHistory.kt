package com.enes.liquidtube.data

import android.content.Context
import com.enes.innertube.models.CollectionItem
import com.enes.innertube.models.SongItem
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

/**
 * One thing you searched for or opened from search. Besides plain text searches this keeps the
 * artist / album / playlist / song you actually opened, and the genre tiles you tapped, so
 * "Recently Searched" can reopen them directly instead of re-running a query.
 */
@Serializable
sealed interface SearchEntry {
    /** Stable identity: opening the same thing again moves it to the top instead of duplicating. */
    val key: String

    @Serializable data class Query(val text: String) : SearchEntry {
        override val key get() = "q:" + text.trim().lowercase()
    }

    @Serializable data class Collection(val item: CollectionItem) : SearchEntry {
        override val key get() = "c:" + item.browseId
    }

    @Serializable data class Song(val song: SongItem) : SearchEntry {
        override val key get() = "s:" + song.id
    }

    /** A Browse Categories tile; [name] is its English id (see the Search screen's list). */
    @Serializable data class Genre(val name: String) : SearchEntry {
        override val key get() = "g:$name"
    }
}

@Singleton
class SearchHistory @Inject constructor(@ApplicationContext context: Context) {

    private val prefs = context.getSharedPreferences("search", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true; classDiscriminator = "t" }
    private val serializer = ListSerializer(SearchEntry.serializer())

    private val _entries = MutableStateFlow(load())
    /** Newest first. */
    val entries: StateFlow<List<SearchEntry>> = _entries.asStateFlow()

    private fun load(): List<SearchEntry> {
        prefs.safeGetString(KEY, null)?.let { raw ->
            runCatching { json.decodeFromString(serializer, raw) }.getOrNull()?.let { return it }
        }
        // Before typed entries, history was just newline-separated queries.
        return prefs.safeGetString("history", null)?.split("\n")?.filter { it.isNotBlank() }
            ?.map { SearchEntry.Query(it) }.orEmpty()
    }

    private fun save() {
        prefs.edit().putString(KEY, json.encodeToString(serializer, _entries.value)).remove("history").apply()
    }

    /** Put [entry] at the top (replacing an older copy of the same thing). */
    fun add(entry: SearchEntry) {
        if (entry is SearchEntry.Collection && entry.item.type == com.enes.innertube.models.CollectionType.PODCAST) return
        _entries.value = (listOf(entry) + _entries.value.filterNot { it.key == entry.key }).take(MAX)
        save()
    }

    /**
     * Something already in the history was used again (tapped there, or a genre tile tapped again). It keeps its place;
     * only an entry used again and again rises to the top: on its [RISE_AFTER]th use. New entries go on top at once.
     * (A local count only: the synced records are unchanged, so the web reads the history as before.)
     */
    fun reuse(entry: SearchEntry) {
        if (entry is SearchEntry.Collection && entry.item.type == com.enes.innertube.models.CollectionType.PODCAST) return
        if (_entries.value.none { it.key == entry.key }) return add(entry)
        val uses = prefs.safeGetInt(USES + entry.key, 0) + 1
        if (shouldRise(uses)) {
            prefs.edit().remove(USES + entry.key).apply()
            add(entry)
        } else prefs.edit().putInt(USES + entry.key, uses).apply()
    }

    /**
     * You opened [item] from the results of [query]: remember the page itself, and drop the plain
     * text search that led there (searching "drake" and tapping Drake keeps just Drake).
     */
    fun addOpened(entry: SearchEntry, query: String) {
        val q = query.trim().lowercase()
        _entries.value = (listOf(entry) + _entries.value.filterNot {
            it.key == entry.key || (q.isNotEmpty() && it is SearchEntry.Query && it.text.trim().lowercase() == q)
        }).take(MAX)
        save()
    }

    /** The merged history from sync. */
    fun replaceAll(entries: List<SearchEntry>) {
        _entries.value = entries.take(MAX)
        save()
    }

    fun remove(entry: SearchEntry) {
        _entries.value = _entries.value.filterNot { it.key == entry.key }
        save()
    }

    fun clear() {
        _entries.value = emptyList()
        prefs.edit().remove(KEY).remove("history").apply()
    }

    companion object {
        private const val KEY = "history2"
        private const val USES = "uses:"
        const val MAX = 60
        /** Uses (after the first) that bring an entry back to the top. */
        const val RISE_AFTER = 2
        fun shouldRise(uses: Int) = uses >= RISE_AFTER
    }
}

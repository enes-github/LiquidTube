package com.enes.liquidtube.data

import android.content.Context
import com.enes.innertube.models.SongItem
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

/** A followed show. The field names are the ones the web player syncs. */
@Serializable
data class Show(val browseId: String, val title: String, val subtitle: String? = null, val thumbnailUrl: String? = null)

/** Where an episode was left. */
@Serializable
data class EpisodeState(val song: SongItem, val positionMs: Long, val durationMs: Long, val done: Boolean, val at: Long)

/** The podcasts you follow and your place in each episode. */
@Singleton
class PodcastStore @Inject constructor(@ApplicationContext context: Context) {
    private val prefs = context.getSharedPreferences("podcasts", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }
    private val shows = ListSerializer(Show.serializer())
    private val places = MapSerializer(String.serializer(), EpisodeState.serializer())

    private val _followed = MutableStateFlow(
        prefs.safeGetString("shows", null)?.let { runCatching { json.decodeFromString(shows, it) }.getOrNull() }.orEmpty(),
    )
    /** Newest first. */
    val followed: StateFlow<List<Show>> = _followed.asStateFlow()

    private val _episodes = MutableStateFlow(
        prefs.safeGetString("episodes", null)?.let { runCatching { json.decodeFromString(places, it) }.getOrNull() }.orEmpty(),
    )
    val episodes: StateFlow<Map<String, EpisodeState>> = _episodes.asStateFlow()

    fun toggleFollow(show: Show) = setFollowed(
        if (_followed.value.any { it.browseId == show.browseId }) _followed.value.filterNot { it.browseId == show.browseId }
        else listOf(show) + _followed.value,
    )

    fun setFollowed(list: List<Show>) {
        if (list == _followed.value) return
        _followed.value = list
        prefs.edit().putString("shows", json.encodeToString(shows, list)).apply()
    }

    /** Near the end counts as heard. */
    fun save(song: SongItem, positionMs: Long, durationMs: Long) {
        if (positionMs < 5_000) return
        val done = durationMs > 0 && positionMs > durationMs - minOf(90_000L, durationMs / 20)
        put(mapOf(song.id to EpisodeState(song.copy(addedBy = null), positionMs, durationMs, done, System.currentTimeMillis())))
    }

    /** Adds what is newer; the oldest places are forgotten past a few hundred. */
    fun put(newer: Map<String, EpisodeState>) {
        val merged = _episodes.value.toMutableMap()
        var changed = false
        for ((id, state) in newer) if (state.at > (merged[id]?.at ?: 0L)) { merged[id] = state; changed = true }
        if (!changed) return
        val kept = if (merged.size > 400) merged.entries.sortedByDescending { it.value.at }.take(400).associate { it.key to it.value } else merged
        _episodes.value = kept
        prefs.edit().putString("episodes", json.encodeToString(places, kept)).apply()
    }

    /** Topics you open or follow from move to the front. Kept on this phone. */
    fun liked(topic: String) {
        prefs.edit().putInt("taste:$topic", prefs.safeGetInt("taste:$topic", 0) + 1).apply()
    }

    fun taste(topic: String): Int = prefs.safeGetInt("taste:$topic", 0)

    /** Where to pick an episode up, or 0 to start from the beginning. */
    fun resumeAt(id: String): Long = _episodes.value[id]?.takeUnless { it.done }?.positionMs ?: 0L

    /** Started and not finished, latest first. */
    fun unfinished(map: Map<String, EpisodeState> = _episodes.value): List<SongItem> =
        map.values.filterNot { it.done }.sortedByDescending { it.at }.take(20).map { it.song }
}

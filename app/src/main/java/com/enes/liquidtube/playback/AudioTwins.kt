package com.enes.liquidtube.playback

import android.content.Context
import android.util.Log
import com.enes.innertube.InnerTube
import com.enes.innertube.models.SongItem
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.text.Normalizer
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

/**
 * Many songs reach the app as their official *music video* (search results, playlists, radio),
 * whose audio has a film intro, skits or a different mix. YouTube Music usually also has the
 * plain studio-audio upload of the same song. This finds it, so playback, downloads and the
 * lyric-timed "skip" use the real track.
 *
 * The song keeps its own id everywhere (queue, favorites, history); only the audio stream
 * that gets fetched is the studio one. When there is any doubt (a live version, a remix, a
 * different title) nothing is swapped.
 */
@Singleton
class AudioTwins @Inject constructor(@ApplicationContext context: Context) {
    private val file = File(context.filesDir, "audio-twins.tsv")

    /** video id -> studio id ("" = checked, it has none). */
    private val verdicts = ConcurrentHashMap<String, String>().also { map ->
        runCatching {
            if (file.exists()) file.forEachLine { line ->
                val p = line.split('\t')
                if (p.size == 2 && p[0].isNotEmpty()) map[p[0]] = p[1]
            }
        }
    }

    /** Like [streamIdFor] but never waits: whatever is already known. */
    fun knownStreamIdFor(id: String): String = verdicts[id]?.ifEmpty { id } ?: id

    /** The studio-audio id to stream instead of [id], or [id] itself. Blocking: runs on loader threads. */
    fun streamIdFor(id: String): String {
        verdicts[id]?.let { return it.ifEmpty { id } }
        val hint = hints[id]
        // Known to be the audio track (or a plain upload): nothing to look for.
        if (hint?.videoType != null && !hint.isMusicVideo) return id
        val twin = runCatching {
            runBlocking { withTimeoutOrNull(LOOKUP_TIMEOUT_MS) { find(id, hint) } }
        }.getOrNull() ?: return id // couldn't find out (offline?): don't remember, ask again next time
        remember(id, twin.orEmpty())
        if (!twin.isNullOrEmpty()) Log.i(TAG, "Audio version: $id -> $twin")
        return twin?.ifEmpty { null } ?: id
    }

    /** The studio id, "" if there is none, null if it could not be determined. */
    private suspend fun find(id: String, hint: SongItem?): String? {
        val info = (if (hint?.videoType != null) hint else InnerTube.songInfo(id)) ?: return null
        if (!info.isMusicVideo) return ""
        if (TwinMatcher.hasQualifier(info.title)) return ""
        val query = "${TwinMatcher.clean(info.title)} ${info.artists}".trim()
        val found = InnerTube.searchSongs(query)
        return TwinMatcher.pick(info, found)?.id ?: ""
    }

    private fun remember(id: String, twin: String) {
        verdicts[id] = twin
        runCatching {
            synchronized(file) {
                file.appendText("$id\t$twin\n")
                // Don't let it grow forever: keep the newest entries.
                if (verdicts.size > MAX_ENTRIES && file.length() > 1_000_000) {
                    file.writeText(verdicts.entries.joinToString("") { "${it.key}\t${it.value}\n" })
                }
            }
        }
    }

    companion object {
        private const val TAG = "LiquidTube"
        private const val LOOKUP_TIMEOUT_MS = 4_000L
        private const val MAX_ENTRIES = 20_000

        /** Songs the app has queued, so the lookup knows what it is looking at without asking again. */
        private val hints = ConcurrentHashMap<String, SongItem>()

        fun hint(song: SongItem) {
            if (song.videoType == null) return
            if (hints.size > 5_000) hints.clear()
            hints[song.id] = song
        }
    }
}

/** The "is this the same song" rules, kept free of Android so they can be tested. */
object TwinMatcher {
    /** Words that make it a different recording or edit: such a song is left exactly as it is. */
    private val QUALIFIERS = Regex(
        "\\b(live|remix|rmx|acoustic|cover|sped up|speed up|slowed|reverb|nightcore|8d|instrumental|karaoke|" +
            "extended|edit|mix|version|reprise|demo|session|unplugged|concert|tour|mashup|bootleg|rework|flip|" +
            "ao vivo|en vivo|canli|canlı)\\b",
        RegexOption.IGNORE_CASE,
    )

    /** "(Official Video)", "[Lyric Video]", "- Official Music Video" and the like. */
    private val VIDEO_TAGS = Regex(
        "[(\\[]\\s*(official\\s*)?(hd\\s*)?(music\\s*)?(video|audio|lyrics?\\s*video|lyrics?|visuali[sz]er|mv|m/v|clip|videoclip|4k|hd)(\\s*(version|hd|4k))?\\s*[)\\]]" +
            "|[-–—|]\\s*(official\\s*)?(music\\s*)?(video|audio|lyric video|visuali[sz]er)\\s*$",
        RegexOption.IGNORE_CASE,
    )

    private val FEAT = Regex("[(\\[]\\s*(feat\\.?|ft\\.?|featuring|with)\\b[^)\\]]*[)\\]]|\\s(feat\\.?|ft\\.?|featuring)\\s.*$", RegexOption.IGNORE_CASE)

    fun hasQualifier(title: String): Boolean = QUALIFIERS.containsMatchIn(VIDEO_TAGS.replace(title, " "))

    /** The title with video tags removed ("Blinding Lights (Official Video)" -> "Blinding Lights"). */
    fun clean(title: String): String = VIDEO_TAGS.replace(title, " ").replace(Regex("\\s+"), " ").trim()

    private fun key(s: String): String =
        Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "")
            .replace(Regex("[^\\p{L}\\p{N}]+"), "")

    private fun coreTitle(title: String, vararg artists: String): String {
        var t = clean(title)
        // Videos are often titled "Artist - Song" (and the channel's name may differ from the artist's).
        for (artist in artists) {
            val name = artist.substringBefore(',').substringBefore(" &").trim()
            if (name.isEmpty()) continue
            val stripped = Regex("^" + Regex.escape(name) + "\\s*[-–—:]\\s*", RegexOption.IGNORE_CASE).replace(t, "")
            if (stripped != t) { t = stripped; break }
        }
        return key(FEAT.replace(t, ""))
    }

    private fun primaryArtist(artists: String) = key(artists.substringBefore(',').substringBefore(" &").substringBefore(" x ").substringBefore(" feat"))

    private fun seconds(text: String?): Int? {
        val parts = text?.split(':')?.map { it.trim().toIntOrNull() ?: return null } ?: return null
        return when (parts.size) {
            2 -> parts[0] * 60 + parts[1]
            3 -> parts[0] * 3600 + parts[1] * 60 + parts[2]
            else -> null
        }
    }

    /** The studio-audio version of [video] among [candidates], or null when none is clearly the same song. */
    fun pick(video: SongItem, candidates: List<SongItem>): SongItem? {
        if (hasQualifier(video.title)) return null
        val artist = primaryArtist(video.artists)
        if (coreTitle(video.title, video.artists).isEmpty()) return null
        val length = seconds(video.durationText)
        return candidates.firstOrNull { c ->
            if (c.id == video.id || c.videoType != "MUSIC_VIDEO_TYPE_ATV") return@firstOrNull false
            if (hasQualifier(c.title)) return@firstOrNull false
            if (coreTitle(c.title, c.artists) != coreTitle(video.title, video.artists, c.artists)) return@firstOrNull false
            val a = primaryArtist(c.artists)
            // A video's channel is often "ArtistVEVO": accept one containing the other.
            val sameArtist = a == artist || (minOf(a.length, artist.length) >= 3 && (a.contains(artist) || artist.contains(a)))
            if (!sameArtist) return@firstOrNull false
            val cl = seconds(c.durationText)
            length == null || cl == null || abs(length - cl) <= MAX_LENGTH_GAP
        }
    }

    private const val MAX_LENGTH_GAP = 30
}

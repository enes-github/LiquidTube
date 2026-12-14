package com.enes.liquidtube.playback

import com.enes.innertube.models.SongItem
import kotlin.random.Random

/**
 * How stations and shuffles put songs in order: the same artist spread out, near-duplicates (a single and its video)
 * dropped, the station style applied, and smart shuffle's weighted draw. Kept free of the player so it can be tested.
 */
object StationShaping {
    /** "Mariah Carey & Boyz II Men" → "mariah carey". */
    fun primaryArtist(s: SongItem): String =
        s.artists.split(" & ", ", ", " feat", " ft.", " x ", " X ", " and ").first().trim().lowercase()

    /**
     * A loose identity for a song: its title and primary artist with version noise stripped, so the single and its
     * "(Official Video)" / "- Official Music Video" / "(Audio)" land on the same key.
     */
    fun songKey(s: SongItem): String {
        val title = s.title.lowercase()
            .replace(Regex("\\([^)]*\\)"), " ")        // (Official Video), (feat. X), (Remastered)
            .replace(Regex("\\[[^\\]]*]"), " ")        // [Official Audio]
            .replace(
                Regex("\\s*[-–—]?\\s*(official\\s+)?(music\\s+|lyric[s]?\\s+)?(video|audio|visuali[sz]er|mv)\\s*$"),
                " ",
            )
            .replace(Regex("[^a-z0-9]+"), " ")
            .trim()
        return "$title|${primaryArtist(s)}"
    }

    /** Drops near-duplicates, keeping the first of each and anything matching [seed] or an [alreadyQueued] key. */
    fun dedupe(songs: List<SongItem>, seed: SongItem?, alreadyQueued: Set<String> = emptySet()): List<SongItem> {
        val seen = HashSet(alreadyQueued)
        seed?.let { seen += songKey(it) }
        return songs.filter { seen.add(songKey(it)) }
    }

    /**
     * Keeps a list's order but spaces the same artist out: it won't place an artist again while one of their last [gap]
     * songs is still in view, pulling a later, different artist forward instead (or the next song when there is no choice).
     */
    fun spreadArtists(songs: List<SongItem>, after: SongItem?, gap: Int = 3): List<SongItem> {
        val pending = songs.toMutableList()
        val out = ArrayList<SongItem>(songs.size)
        val recent = ArrayDeque<String>()
        after?.let { recent.addLast(primaryArtist(it)) }
        while (pending.isNotEmpty()) {
            val i = pending.indexOfFirst { primaryArtist(it) !in recent }.let { if (it < 0) 0 else it }
            val next = pending.removeAt(i)
            out += next
            recent.addLast(primaryArtist(next))
            while (recent.size > gap) recent.removeFirst()
        }
        return out
    }

    /** The station style: "discovery" leaves out what you know, "familiar" mixes one of yours in after every two. */
    fun styled(
        radio: List<SongItem>, seed: SongItem?, style: String,
        counts: Map<String, Int>, favorites: List<SongItem>, frequent: List<SongItem>,
        shuffle: (List<SongItem>) -> List<SongItem> = { it.shuffled() },
    ): List<SongItem> = when (style) {
        "discovery" -> {
            val known = favorites.map { it.id }.toSet()
            radio.filter { (counts[it.id] ?: 0) < 2 && it.id !in known }.ifEmpty { radio }
        }
        "familiar" -> {
            val artists = (radio.map { it.artists } + listOfNotNull(seed?.artists)).map { it.lowercase() }.toSet()
            val loved = (favorites + frequent).distinctBy { it.id }
            val related = shuffle(loved.filter { it.artists.lowercase() in artists })
            val pool = (related + shuffle(loved)).distinctBy { it.id }
                .filter { it.id != seed?.id && radio.none { r -> r.id == it.id } }
            buildList {
                var p = 0
                radio.forEachIndexed { i, s ->
                    add(s)
                    if (i % 2 == 1 && p < pool.size) add(pool[p++])
                }
            }
        }
        else -> radio
    }

    /**
     * Smart shuffle: random, but never the same artist twice in a row (or within three songs, when the list allows),
     * leaning a little toward favorites and songs played often.
     */
    fun smartShuffle(
        songs: List<SongItem>, lastArtists: List<String>, favorites: Set<String>, counts: Map<String, Int>, random: Random,
    ): List<SongItem> {
        val pool = songs.distinctBy { it.id }.toMutableList()
        if (pool.size < 2) return pool
        val left = HashMap<String, Int>()
        pool.forEach { left.merge(primaryArtist(it), 1, Int::plus) }
        val biggest = left.values.max().toFloat() / pool.size
        // With one artist over a third of the list, "not twice in a row" is the best possible.
        val window = if (biggest > 0.34f) 1 else 2
        val out = ArrayList<SongItem>(pool.size)
        val recent = ArrayDeque(lastArtists.takeLast(window))
        while (pool.isNotEmpty()) {
            // An artist holding more than half of what is left must come now, or two of theirs would end up side by side.
            val last = recent.lastOrNull()
            val forced = left.entries.firstOrNull { (a, n) -> n > 0 && a != last && n * 2 > pool.size }?.key
            val candidates = if (forced != null) pool.filter { primaryArtist(it) == forced }
                else pool.filter { primaryArtist(it) !in recent }.ifEmpty { pool.filter { primaryArtist(it) != last }.ifEmpty { pool } }
            val weights = candidates.map { s ->
                val taste = 1.0 + (if (s.id in favorites) 1.5 else 0.0) + kotlin.math.ln(1.0 + (counts[s.id] ?: 0)) * 0.5
                taste * Math.pow((left[primaryArtist(s)] ?: 1).toDouble(), 1.5)
            }
            var r = random.nextDouble() * weights.sum()
            var pick = candidates.last()
            for (i in candidates.indices) {
                r -= weights[i]
                if (r <= 0) { pick = candidates[i]; break }
            }
            out += pick
            pool.remove(pick)
            val a = primaryArtist(pick)
            left[a] = (left[a] ?: 1) - 1
            recent.addLast(a)
            while (recent.size > window) recent.removeFirst()
        }
        return out
    }
}

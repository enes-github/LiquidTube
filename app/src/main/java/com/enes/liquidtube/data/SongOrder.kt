package com.enes.liquidtube.data

import kotlin.math.roundToInt

import com.enes.innertube.models.SongItem
import com.enes.liquidtube.ui.theme.tr

/**
 * How a song list is sorted (the sort pill on Library song lists, On This Phone and Add Songs). "Recently Added" keeps
 * the list's own order; Name and Artist sort the way people read them: case, accents and Turkish letters don't matter.
 */
enum class SongOrder(val key: String) {
    Added("added"), Name("name"), Artist("artist");

    val label: String get() = when (this) {
        Added -> tr("Recently Added", "Son Eklenen")
        Name -> tr("Name", "Ad")
        Artist -> tr("Artist", "Sanatçı")
    }

    fun sort(songs: List<SongItem>): List<SongItem> = when (this) {
        Added -> songs
        Name -> songs.sortedWith(compareBy<SongItem>({ sortKey(it.title) }, { sortKey(it.artists) }))
        Artist -> songs.sortedWith(compareBy<SongItem>({ sortKey(it.artists) }, { sortKey(it.title) }))
    }

    companion object {
        fun of(key: String?): SongOrder = entries.firstOrNull { it.key == key } ?: Added

        /** "Éclair" with the E's, "Şebnem" with the S's; a leading "The " is kept (as most players do). */
        fun sortKey(text: String): String = FuzzySearch.normalize(text)

        /** The index letter for a title: A–Z, or "#" for anything else (digits, other scripts, symbols). */
        fun letterOf(title: String): Char {
            val c = sortKey(title).firstOrNull()?.uppercaseChar() ?: return '#'
            return if (c in 'A'..'Z') c else '#'
        }

        /** For the A–Z strip: each letter present, with the position of its first song in [sorted] (sorted by name). */
        fun letters(sorted: List<SongItem>, of: (SongItem) -> String = { it.title }): List<Pair<Char, Int>> {
            val out = LinkedHashMap<Char, Int>()
            sorted.forEachIndexed { i, s -> out.putIfAbsent(letterOf(of(s)), i) }
            return out.entries.sortedBy { if (it.key == '#') 0 else it.key.code }.map { it.key to it.value }
        }

        /** The strip's letters for a list in this order: titles by Name, artists by Artist, none for Recently Added. */
        fun lettersFor(order: SongOrder, sorted: List<SongItem>): List<Pair<Char, Int>> = when (order) {
            Name -> letters(sorted)
            Artist -> letters(sorted) { it.artists }
            Added -> emptyList()
        }

        /** The index strip always shows the whole alphabet (as Apple Music does), letters without songs dimmed. */
        val FULL: List<Char> = ('A'..'Z').toList() + '#'

        /**
         * What the index shows in [rows] rows: all [letters] when they fit, else letters picked evenly (first and last
         * kept) with a dot (null) between each, Apple Music style. Never more than [rows] entries.
         */
        fun indexRows(letters: List<Char>, rows: Int): List<Char?> {
            if (rows >= letters.size) return letters
            if (rows < 3) return listOfNotNull(letters.firstOrNull(), letters.lastOrNull()).take(rows.coerceAtLeast(0))
            val keep = (rows + 1) / 2
            val picked = (0 until keep).map { i -> letters[(i * (letters.size - 1).toFloat() / (keep - 1)).roundToInt()] }.distinct()
            val out = ArrayList<Char?>()
            picked.forEachIndexed { i, l -> if (i > 0) out += null; out += l }
            return out.take(rows)
        }

        /** The whole alphabet with # where its songs are in the list: first when they sort before A (digits), else last. */
        fun fullFor(entries: List<Pair<Char, Int>>): List<Char> =
            if (entries.firstOrNull()?.first == '#') listOf('#') + ('A'..'Z') else FULL

        /**
         * Where touching [letter] goes: its first song, or for a letter with none the next letter down the strip that has
         * songs (the previous one at the end). Null for an empty list.
         */
        fun jumpIndex(letter: Char, entries: List<Pair<Char, Int>>): Int? {
            if (entries.isEmpty()) return null
            val at = entries.toMap()
            at[letter]?.let { return it }
            val strip = fullFor(entries)
            val i = strip.indexOf(letter).coerceAtLeast(0)
            strip.drop(i + 1).firstNotNullOfOrNull { at[it] }?.let { return it }
            return strip.take(i).asReversed().firstNotNullOfOrNull { at[it] } ?: entries.first().second
        }

        /** Where a fast-scroll thumb at [fraction] (0..1 down the track) takes a list of [count] songs. */
        fun indexAt(fraction: Float, count: Int): Int = if (count <= 0) 0 else (fraction.coerceIn(0f, 1f) * (count - 1)).toInt()

        /** The letter under a finger at [y] on a strip [height] tall holding [letters] evenly (clamped to the ends). */
        fun letterAt(y: Float, height: Int, letters: List<Char>): Char? {
            if (letters.isEmpty() || height <= 0) return null
            val i = (y / height * letters.size).toInt().coerceIn(0, letters.lastIndex)
            return letters[i]
        }
    }
}

package com.enes.liquidtube.qa

import com.enes.innertube.models.SongItem
import com.enes.liquidtube.playback.StationShaping
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

@org.junit.runner.RunWith(com.enes.liquidtube.qa.TimedRunner::class)
class StationShapingTest {
    private fun s(id: String, title: String = id, artists: String = "A") = SongItem(id, title, artists)

    @Test fun primaryArtistSplits() {
        assertEquals("mariah carey", StationShaping.primaryArtist(s("x", artists = "Mariah Carey & Boyz II Men")))
        assertEquals("a", StationShaping.primaryArtist(s("x", artists = "A, B")))
        assertEquals("a", StationShaping.primaryArtist(s("x", artists = "A feat. B")))
        assertEquals("a", StationShaping.primaryArtist(s("x", artists = "A x B")))
        assertEquals("", StationShaping.primaryArtist(s("x", artists = "")))
    }

    @Test fun songKeyIgnoresVideoNoise() {
        val k = StationShaping.songKey(s("1", "Song", "A"))
        for (t in listOf("Song (Official Video)", "Song [Official Audio]", "Song - Official Music Video", "SONG (feat. X)", "Song (Audio)", "Song – Lyric Video", "Song visualizer", "Song MV"))
            assertEquals(t, k, StationShaping.songKey(s("2", t, "A")))
        assertTrue(k != StationShaping.songKey(s("3", "Song", "B")))
    }

    @Test fun dedupeKeepsFirstAndHonoursSeedAndQueue() {
        val seed = s("0", "Hit", "A")
        val list = listOf(s("1", "Hit (Official Video)", "A"), s("2", "Other", "A"), s("3", "Other [Audio]", "A"), s("4", "Queued", "B"))
        val queued = setOf(StationShaping.songKey(s("q", "Queued", "B")))
        assertEquals(listOf("2"), StationShaping.dedupe(list, seed, queued).map { it.id })
        assertEquals(listOf("1", "2", "4"), StationShaping.dedupe(list, null).map { it.id })
        assertEquals(emptyList<SongItem>(), StationShaping.dedupe(emptyList(), seed))
    }

    @Test fun spreadArtistsSpacesTheSameArtist() {
        val list = listOf(s("1", artists = "A"), s("2", artists = "A"), s("3", artists = "B"), s("4", artists = "C"), s("5", artists = "D"))
        val out = StationShaping.spreadArtists(list, after = s("0", artists = "A"))
        assertEquals(listOf("3", "4", "5", "1", "2"), out.map { it.id })
        // no choice: falls back to the list order
        val one = List(4) { s("$it", artists = "Z") }
        assertEquals(one, StationShaping.spreadArtists(one, null))
        assertEquals(5, out.size)
    }

    @Test fun spreadPropertyNeverLosesOrDuplicatesSongs() {
        val r = Random(5)
        repeat(300) {
            val list = List(r.nextInt(0, 30)) { s("id$it", artists = "a${r.nextInt(4)}") }
            val out = StationShaping.spreadArtists(list, null, gap = r.nextInt(1, 5))
            assertEquals(list.map { it.id }.sorted(), out.map { it.id }.sorted())
        }
    }

    @Test fun discoveryLeavesOutKnownSongsButNeverEmpties() {
        val radio = listOf(s("1"), s("2"), s("3"))
        assertEquals(listOf("3"), StationShaping.styled(radio, null, "discovery", mapOf("1" to 5), listOf(s("2")), emptyList()).map { it.id })
        assertEquals(radio, StationShaping.styled(radio, null, "discovery", mapOf("1" to 5, "2" to 2, "3" to 9), emptyList(), emptyList()))
    }

    @Test fun familiarMixesOneOfYoursAfterEveryTwo() {
        val radio = listOf(s("1", artists = "A"), s("2", artists = "B"), s("3", artists = "C"), s("4", artists = "D"))
        val fav = listOf(s("f1", artists = "A"), s("f2", artists = "X"), s("1", artists = "A"))
        val out = StationShaping.styled(radio, s("seed", artists = "Q"), "familiar", emptyMap(), fav, emptyList()) { it }
        assertEquals(listOf("1", "2", "f1", "3", "4", "f2"), out.map { it.id })
        assertEquals(radio, StationShaping.styled(radio, null, "balanced", emptyMap(), fav, emptyList()))
        assertEquals(radio, StationShaping.styled(radio, null, "unknown", emptyMap(), fav, emptyList()))
    }

    @Test fun familiarNeverAddsTheSeed() {
        val seed = s("seed", artists = "A")
        val out = StationShaping.styled(listOf(s("1", artists = "A"), s("2", artists = "A")), seed, "familiar", emptyMap(), listOf(seed), emptyList()) { it }
        assertTrue(out.none { it.id == "seed" })
    }

    @Test fun smartShuffleKeepsEverySongOnceAndAvoidsRepeats() {
        val r = Random(9)
        repeat(200) {
            val artists = r.nextInt(1, 6)
            val list = List(r.nextInt(0, 40)) { s("id$it", artists = "a${r.nextInt(artists)}") }
            val out = StationShaping.smartShuffle(list, emptyList(), setOf("id1"), mapOf("id2" to 10), Random(it))
            assertEquals(list.map { it.id }.toSet(), out.map { it.id }.toSet())
            assertEquals(out.size, out.map { it.id }.toSet().size)
            // Whenever another artist was still available, the same artist never plays twice in a row.
            val counts = list.groupingBy { StationShaping.primaryArtist(it) }.eachCount()
            if (counts.size > 1 && counts.values.max() * 3 <= list.size) {
                out.zipWithNext().forEach { (a, b) -> assertTrue("$out", StationShaping.primaryArtist(a) != StationShaping.primaryArtist(b)) }
            }
        }
    }

    @Test fun smartShuffleSmallAndDuplicateLists() {
        assertEquals(emptyList<SongItem>(), StationShaping.smartShuffle(emptyList(), emptyList(), emptySet(), emptyMap(), Random(1)))
        assertEquals(listOf("a"), StationShaping.smartShuffle(listOf(s("a"), s("a")), emptyList(), emptySet(), emptyMap(), Random(1)).map { it.id })
    }

    @Test fun smartShuffleAvoidsTheArtistJustPlayed() {
        val list = listOf(s("1", artists = "A"), s("2", artists = "B"), s("3", artists = "C"))
        repeat(50) { seed ->
            val out = StationShaping.smartShuffle(list, listOf("a"), emptySet(), emptyMap(), Random(seed))
            assertTrue(out.first().artists != "A")
        }
    }

    @Test fun smartShuffleLeansTowardFavorites() {
        val list = List(10) { s("id$it", artists = "a$it") }
        var favFirst = 0
        repeat(2_000) { if (StationShaping.smartShuffle(list, emptyList(), setOf("id0"), emptyMap(), Random(it)).first().id == "id0") favFirst++ }
        // weight 2.5 of 11.5 ≈ 22% vs 10% for a plain draw
        assertTrue("favourite first $favFirst / 2000", favFirst in 300..600)
    }
}

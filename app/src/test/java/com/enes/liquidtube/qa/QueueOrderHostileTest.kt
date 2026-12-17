package com.enes.liquidtube.qa

import com.enes.liquidtube.playback.QueueOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/**
 * Product rule: songs the listener picks (Play Next / Add to Queue) always play before the songs autoplay added,
 * in the order they were picked. In a party each person's picks stay together, the host's first.
 */
@org.junit.runner.RunWith(com.enes.liquidtube.qa.TimedRunner::class)
class QueueOrderHostileTest {

    // ------------------------------------------------------------ insertAfterChosen

    @Test fun emptyQueueWithUnsetIndexInsertsAtZero() {
        // Player.currentMediaItemIndex is C.INDEX_UNSET (-1) for an empty timeline in some states.
        assertEquals(0, QueueOrder.insertAfterChosen(emptyList(), -1))
    }

    @Test fun unsetIndexWithAQueueStillStopsAtTheFirstAutoSong() {
        assertEquals(1, QueueOrder.insertAfterChosen(listOf(false, true, true), -1))
    }

    @Test fun indexPastTheEndAppends() {
        assertEquals(3, QueueOrder.insertAfterChosen(listOf(false, true, false), 7))
        assertEquals(3, QueueOrder.insertAfterChosen(listOf(false, true, false), 2))
    }

    @Test fun currentIsLastItem() {
        assertEquals(4, QueueOrder.insertAfterChosen(listOf(true, true, true, true), 3))
    }

    @Test fun autoSongsBeforeTheCurrentOneAreIgnored() {
        // Songs already played (before current) never decide where a new pick goes.
        assertEquals(4, QueueOrder.insertAfterChosen(listOf(true, true, true, false), 3))
        assertEquals(3, QueueOrder.insertAfterChosen(listOf(true, true, false, true), 1))
    }

    @Test fun allAutoAfterCurrentPutsPickRightAfterCurrent() {
        assertEquals(1, QueueOrder.insertAfterChosen(listOf(false, true, true, true), 0))
    }

    @Test fun hugeQueueIsHandled() {
        val auto = List(100_000) { it > 99_000 }
        assertEquals(99_001, QueueOrder.insertAfterChosen(auto, 5))
    }

    /** Random walk: many picks into random queues; picks are always before every auto song, in pick order. */
    @Test fun propertyPicksStayAheadOfAutoplayAndInOrder() {
        val random = Random(42)
        repeat(500) {
            val queue = MutableList(random.nextInt(0, 12)) { "a$it" to random.nextBoolean() }   // (id, auto)
            val current = if (queue.isEmpty()) -1 else random.nextInt(queue.size)
            val picks = (0 until random.nextInt(1, 8)).map { "p$it" }
            for (p in picks) queue.add(QueueOrder.insertAfterChosen(queue.map { it.second }, current), p to false)
            val after = queue.drop(current + 1)
            val firstAuto = after.indexOfFirst { it.second }
            val pickPositions = picks.map { p -> after.indexOfFirst { it.first == p } }
            if (firstAuto >= 0) assertTrue("picks behind autoplay: $queue", pickPositions.all { it < firstAuto })
            assertEquals("pick order lost: $queue", pickPositions.sorted(), pickPositions)
        }
    }

    // ------------------------------------------------------------ partyIndex

    private fun party(by: List<String?>, auto: List<Boolean>, current: Int, who: String?) = QueueOrder.partyIndex(by, auto, current, who)

    @Test fun partyEmptyAfterCurrent() {
        assertEquals(1, party(listOf(null), listOf(false), 0, null))
        assertEquals(1, party(listOf(null), listOf(false), 0, "maya"))
    }

    @Test fun partyGuestWithEmptyNameIsAGroupOfItsOwn() {
        // "" = a guest without an account; null = the host. They must not be merged.
        val by = listOf(null, null, "", "maya")
        val auto = listOf(false, false, false, false)
        assertEquals(3, party(by, auto, 0, ""))
        assertEquals(2, party(by, auto, 0, null))
    }

    @Test fun partyNeverJumpsBehindAutoplay() {
        // maya's earlier song was pushed behind autoplay by someone (e.g. moved there): her next pick must still be ahead of autoplay.
        val by = listOf(null, "noah", null, "maya")
        val auto = listOf(false, false, true, false)
        val at = party(by, auto, 0, "maya")
        assertTrue("index $at must be <= first auto (2)", at <= 2)
    }

    @Test fun partyCurrentSongOfTheSameGuestDoesNotFormAGroup() {
        // maya's song is playing: her next one goes after the other guests (the current song is not a waiting pick).
        val by = listOf("maya", "noah", null)
        val auto = listOf(false, false, true)
        assertEquals(2, party(by, auto, 0, "maya"))
    }

    @Test fun propertyEachPersonsPicksStayTogetherAndAheadOfAutoplay() {
        val random = Random(7)
        val people = listOf(null, "maya", "noah", "sam", "")
        repeat(400) {
            val by = mutableListOf<String?>(null)
            val auto = mutableListOf(false)
            repeat(random.nextInt(0, 5)) { by += null; auto += true }   // autoplay already there
            val order = mutableListOf<Pair<String?, Int>>()
            repeat(random.nextInt(1, 15)) { n ->
                val who = people[random.nextInt(people.size)]
                val at = party(by, auto, 0, who)
                by.add(at, who); auto.add(at, false)
                order += who to n
            }
            val picks = by.indices.drop(1).filter { !auto[it] }
            val firstAuto = auto.indexOfFirst { it }.takeIf { it > 0 } ?: Int.MAX_VALUE
            assertTrue("pick behind autoplay: $by $auto", picks.all { it < firstAuto })
            // contiguous per person
            for (p in people) {
                val idx = picks.filter { by[it] == p }
                if (idx.size > 1) assertEquals("$p not together: $by", idx.last() - idx.first() + 1, idx.size)
            }
            // host on top
            val hostIdx = picks.filter { by[it] == null }
            val guestIdx = picks.filter { by[it] != null }
            if (hostIdx.isNotEmpty() && guestIdx.isNotEmpty()) assertTrue("host not on top: $by", hostIdx.max() < guestIdx.min())
        }
    }

    /**
     * Suspicious (documented, not a failing bug): a party started from a long playlist keeps the host's whole
     * remaining playlist "on top", so a guest's first pick waits behind every one of those songs instead of playing next.
     */
    @Test fun partyGuestWaitsBehindTheHostsWholePlaylist() {
        val by = List(51) { null as String? }
        val auto = List(51) { false }
        assertEquals(51, party(by, auto, 0, "maya"))
    }
}

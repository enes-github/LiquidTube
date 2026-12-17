package com.enes.liquidtube.playback

import org.junit.Assert.assertEquals
import org.junit.Test

@org.junit.runner.RunWith(com.enes.liquidtube.qa.TimedRunner::class)
class QueueOrderTest {
    @Test fun goesBehindChosenSongsAndAheadOfAutoplay() {
        // now, mine1, auto1, auto2
        assertEquals(2, QueueOrder.insertAfterChosen(listOf(false, false, true, true), 0))
    }

    @Test fun withNoAutoplaySongsItGoesLast() {
        assertEquals(2, QueueOrder.insertAfterChosen(listOf(false, false), 0))
        assertEquals(1, QueueOrder.insertAfterChosen(listOf(false), 0))
    }

    @Test fun whileAnAutoplaySongPlaysTheNextAutoSongIsTheLimit() {
        // now is auto1 (index 2): the new song goes before auto2, not behind it
        assertEquals(3, QueueOrder.insertAfterChosen(listOf(false, false, true, true), 2))
    }

    @Test fun twoPicksKeepTheirOrder() {
        val queue = mutableListOf(false, true, true)       // now, auto, auto
        queue.add(QueueOrder.insertAfterChosen(queue, 0), false)   // first pick
        queue.add(QueueOrder.insertAfterChosen(queue, 0), false)   // second pick
        assertEquals(listOf(false, false, false, true, true), queue)
    }
}

@org.junit.runner.RunWith(com.enes.liquidtube.qa.TimedRunner::class)
class PartyOrderTest {
    // by: who added each queue item after the current one (null = the host); auto: added by autoplay
    private fun at(by: List<String?>, auto: List<Boolean>, who: String?) = QueueOrder.partyIndex(listOf<String?>(null) + by, listOf(false) + auto, 0, who)

    @Test fun theHostStartsOnTop() {
        assertEquals(1, at(listOf("maya"), listOf(false), null))
    }

    @Test fun aGuestsSongsStayTogether() {
        // host, maya, noah, auto  -> maya adds another: right after her first one
        assertEquals(3, at(listOf(null, "maya", "noah", null), listOf(false, false, false, true), "maya").let { it })
    }

    @Test fun aNewGuestGoesAfterEveryoneAndBeforeAutoplay() {
        assertEquals(4, at(listOf(null, "maya", "noah", null), listOf(false, false, false, true), "sam"))
    }

    @Test fun theHostsNextSongJoinsTheHostsGroup() {
        assertEquals(2, at(listOf(null, "maya"), listOf(false, false), null))
    }
}

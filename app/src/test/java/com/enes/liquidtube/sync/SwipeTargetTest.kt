package com.enes.liquidtube.sync

import com.enes.innertube.models.SongItem
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Swiping a song adds it to the party or group session's queue only while you are in one; leaving or the end brings back the normal queue. */
@org.junit.runner.RunWith(com.enes.liquidtube.qa.TimedRunner::class)
class SwipeTargetTest {
    private val song = SongItem(id = "abc", title = "Song", artists = "Artist")
    private val episode = song.copy(id = "ep", episode = true)
    private val party = ActiveParty("code1", "Road trip")

    @Before fun start() = PartyState.leave()
    @After fun end() = PartyState.leave()

    @Test fun outsideASessionTheSwipeAddsToTheOwnQueue() {
        assertNull(PartyState.active.value)
        assertEquals(SwipeTarget.OwnQueue, PartyState.swipeTarget(song, isLocal = false))
    }

    @Test fun insideASessionTheSwipeAddsToTheSessionsQueue() {
        PartyState.join(party)
        assertNotNull(PartyState.active.value)
        assertEquals(SwipeTarget.Session, PartyState.swipeTarget(song, isLocal = false))
    }

    @Test fun leavingBringsBackTheNormalQueue() {
        PartyState.join(party)
        PartyState.leave()
        assertEquals(SwipeTarget.OwnQueue, PartyState.swipeTarget(song, isLocal = false))
    }

    @Test fun whenTheSessionEndsTheSwipeGoesBackToNormal() {
        PartyState.join(party)
        PartyState.settle(404)                                  // the server says it is gone
        assertNull(PartyState.active.value)
        assertEquals(SwipeTarget.OwnQueue, PartyState.swipeTarget(song, isLocal = false))
    }

    @Test fun otherAnswersKeepYouInTheSession() {
        for (code in listOf(200, 403, 409, 429, 0, 500)) {
            PartyState.join(party)
            PartyState.settle(code)
            assertNotNull("code $code", PartyState.active.value)
            assertEquals(SwipeTarget.Session, PartyState.swipeTarget(song, isLocal = false))
        }
        assertTrue(PartyState.endsSession(404))
        assertFalse(PartyState.endsSession(409))
    }

    @Test fun episodesAndFilesOnThePhoneNeverLeaveTheOwnQueue() {
        PartyState.join(party)
        assertEquals(SwipeTarget.OwnQueue, PartyState.swipeTarget(episode, isLocal = false))
        assertEquals(SwipeTarget.OwnQueue, PartyState.swipeTarget(song, isLocal = true))
    }
}

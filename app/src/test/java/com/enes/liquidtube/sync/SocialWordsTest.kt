package com.enes.liquidtube.sync

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@org.junit.runner.RunWith(com.enes.liquidtube.qa.TimedRunner::class)
class SocialWordsTest {
    private val kinds = listOf("friend_request", "friend_accepted", "collab_invited", "collab_joined", "collab_added", "party_invited", "party_request", "party_accepted", "group_invited", "group_request", "group_accepted")

    @Test fun everyKindHasATitleAndASentenceInEveryLanguage() {
        for (lang in listOf("en", "tr", "de", "es", "fr")) for (kind in kinds) {
            assertTrue("$lang $kind", Words.title(lang, kind).isNotBlank())
            val text = Words.text(lang, kind, "maya", "Road trip", 1)
            assertNotNull("$lang $kind", text)
            assertTrue(text!!.contains("maya"))
        }
    }

    @Test fun theNameAndTheListAreInTheSentence() {
        assertTrue(Words.text("en", "collab_invited", "noah", "Friday night", 1)!!.contains("Friday night"))
        assertEquals("noah added 3 songs to “Road trip”", Words.text("en", "collab_added", "noah", "Road trip", 3))
        assertEquals("noah added a song to “Road trip”", Words.text("en", "collab_added", "noah", "Road trip", 1))
        assertTrue(Words.text("tr", "collab_added", "noah", "Road trip", 3)!!.contains("3 şarkı"))
    }

    @Test fun anUnknownKindSaysNothing() {
        assertNull(Words.text("en", "something_new", "maya", "", 1))
    }
}

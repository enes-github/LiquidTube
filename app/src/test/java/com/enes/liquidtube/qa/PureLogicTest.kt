package com.enes.liquidtube.qa

import com.enes.innertube.models.SongItem
import com.enes.liquidtube.data.FuzzySearch
import com.enes.liquidtube.data.daypart
import com.enes.liquidtube.sync.ActiveParty
import com.enes.liquidtube.sync.PartyState
import com.enes.liquidtube.sync.SwipeTarget
import com.enes.liquidtube.sync.Words
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Ignore
import org.junit.Test

@org.junit.runner.RunWith(com.enes.liquidtube.qa.TimedRunner::class)
class PureLogicTest {
    @After fun tidy() = PartyState.leave()

    // ------------------------------------------------------------ daypart boundaries

    @Test fun daypartBoundaries() {
        val expected = mapOf(
            0 to "night", 4 to "night", 5 to "morning", 10 to "morning", 11 to "afternoon", 16 to "afternoon",
            17 to "evening", 21 to "evening", 22 to "night", 23 to "night",
        )
        expected.forEach { (h, p) -> assertEquals("hour $h", p, daypart(h)) }
    }

    @Test fun daypartOutOfRangeHours() {
        assertEquals("night", daypart(-1))
        assertEquals("night", daypart(24))
        assertEquals("night", daypart(Int.MAX_VALUE))
    }

    // ------------------------------------------------------------ FuzzySearch

    private val songs = listOf("Şebnem Ferah", "Beyoncé", "Mariah Carey", "Ariana Grande", "Rihanna", "AC/DC", "Simon & Garfunkel", "Ke\$ha", "İstanbul", "Sıla")

    private fun find(q: String) = FuzzySearch.filter(songs, q) { listOf(it) }

    @Test fun blankQueryReturnsEverything() {
        assertEquals(songs, find(""))
        assertEquals(songs, find("   "))
        assertEquals(songs, find("!!!"))      // only punctuation: no words
    }

    @Test fun accentsTurkishAndCase() {
        assertEquals("Şebnem Ferah", find("sebnem").first())
        assertEquals("Beyoncé", find("BEYONCE").first())
        assertEquals("İstanbul", find("istanbul").first())
        assertEquals("Sıla", find("sila").first())
        assertEquals("Sıla", find("SILA").first())
    }

    @Test fun typos() {
        assertEquals("Mariah Carey", find("mariha carey").first())
        assertEquals("Rihanna", find("rihana").first())
        assertTrue(find("xyzzy").isEmpty())
    }

    @Test fun shortWordsMustBeExactOrPrefix() {
        assertTrue(find("riq").isEmpty())   // 3 letters: no typos allowed
    }

    @Test fun symbolsAreWords() {
        assertEquals("Simon & Garfunkel", find("simon and garfunkel").first())
        assertEquals("Ke\$ha", find("kesha").first())
        assertEquals("AC/DC", find("ac dc").first())
    }

    @Test fun joinedWords() {
        assertEquals("Ariana Grande", find("arianagrande").first())
    }

    @Test fun wordOrderDoesNotMatterButPhraseRanksFirst() {
        val list = listOf("Grande Ariana", "Ariana Grande")
        assertEquals(listOf("Ariana Grande", "Grande Ariana"), FuzzySearch.filter(list, "ariana grande") { listOf(it) })
    }

    @Test fun equalScoresKeepTheListOrder() {
        val list = listOf("abc one", "abc two", "abc three")
        assertEquals(list, FuzzySearch.filter(list, "abc") { listOf(it) })
    }

    @Test fun nullAndEmptyFields() {
        val list = listOf("a", "b")
        assertEquals(emptyList<String>(), FuzzySearch.filter(list, "abc") { listOf(null, "") })
    }

    @Test fun normalizeEdgeCases() {
        assertEquals("", FuzzySearch.normalize(""))
        assertEquals("a b", FuzzySearch.normalize("  a\t\n b  "))
        assertEquals("cafe", FuzzySearch.normalize("CAFÉ"))
        assertEquals("i", FuzzySearch.normalize("İ"))
        assertEquals("s", FuzzySearch.normalize("$"))
        assertEquals("夜に駆ける", FuzzySearch.normalize("夜に駆ける"))
        assertEquals("", FuzzySearch.normalize("😀"))
    }

    @Test fun transposedLetters() {
        assertEquals("Rihanna", find("rihnana").first())
    }

    @Test fun longAndManyItemsIsFast() {
        val many = List(20_000) { "Song number $it by Artist ${it % 300}" }
        val start = System.nanoTime()
        val out = FuzzySearch.filter(many, "artsit 42") { listOf(it) }
        assertTrue(out.isNotEmpty())
        assertTrue((System.nanoTime() - start) < 10_000_000_000)
    }

    // ------------------------------------------------------------ party state and swipes

    private val song = SongItem("abc", "Song", "Artist")

    @Test fun onlyA404EndsTheSession() {
        for (code in -1..600) assertEquals("code $code", code == 404, PartyState.endsSession(code))
    }

    @Test fun swipeTargetMatrix() {
        val episode = song.copy(episode = true)
        PartyState.leave()
        for (s in listOf(song, episode)) for (local in listOf(true, false)) assertEquals(SwipeTarget.OwnQueue, PartyState.swipeTarget(s, local))
        PartyState.join(ActiveParty("c", "n"))
        assertEquals(SwipeTarget.Session, PartyState.swipeTarget(song, false))
        assertEquals(SwipeTarget.OwnQueue, PartyState.swipeTarget(song, true))
        assertEquals(SwipeTarget.OwnQueue, PartyState.swipeTarget(episode, false))
        assertEquals(SwipeTarget.OwnQueue, PartyState.swipeTarget(episode, true))
    }

    /**
     * Product rule: local files and radio stations never go to a session. The swipe asks the caller whether the song
     * is local; a radio station's id ("radio:…") passed with isLocal = false is sent to the party.
     */
    @Test fun radioStationIdIsNotDecidedByPartyStateItself() {
        PartyState.join(ActiveParty("c", "n"))
        val radio = SongItem("radio:abc~aHR0cA", "Station", "TR")
        assertEquals(SwipeTarget.Session, PartyState.swipeTarget(radio, isLocal = false))   // caller must pass LocalMusic.isLocal
    }

    @Test fun settleOnlyLeavesOn404() {
        PartyState.join(ActiveParty("c", "n"))
        PartyState.settle(500)
        assertEquals("c", PartyState.active.value?.code)
        PartyState.settle(404)
        assertNull(PartyState.active.value)
        PartyState.settle(404)          // twice is harmless
        assertNull(PartyState.active.value)
    }

    @Test fun addAsyncOutsideAPartyDoesNothing() {
        PartyState.leave()
        PartyState.addAsync(song)       // must not throw or launch
        assertNull(PartyState.active.value)
    }

    // ------------------------------------------------------------ social words

    private val kinds = listOf("friend_request", "friend_accepted", "collab_invited", "collab_joined", "collab_added", "party_invited", "party_request", "party_accepted", "group_invited", "group_request", "group_accepted")

    @Test fun everyLanguageAndRegionalCode() {
        for (lang in listOf("en", "tr", "de", "es", "tr-TR", "de_AT", "es-419", "", "x", "zz-ZZ")) {
            assertTrue(Words.channel(lang).isNotBlank())
            for (k in kinds) {
                assertTrue("$lang $k", Words.title(lang, k).isNotBlank())
                val t = Words.text(lang, k, "<b>maya</b>", "“quoted” title", 2)!!
                assertTrue(t.contains("<b>maya</b>"))
            }
        }
    }

    /** "added 0 songs" or a negative count reads "added a song". */
    @Test fun bug_zeroOrNegativeCountSaysASong() {
        val t = Words.text("en", "collab_added", "noah", "Mix", 0)
        assertFalse("0 songs reported as one: $t", t == "noah added a song to “Mix”")
    }

    @Test fun upperCaseLanguageFallsBackToEnglish() {
        // Locale codes are lower case on Android; an upper-case code gets English. Documented.
        assertEquals("Friend request", Words.title("TR", "friend_request"))
    }

    @Test fun unknownKindHasAGenericTitleButNoText() {
        assertEquals("New songs in a shared playlist", Words.title("en", "???"))
        assertNull(Words.text("en", "???", "a", "b", 1))
    }

    @Test fun emptyNamesAndTitles() {
        assertEquals(" sent you a friend request", Words.text("en", "friend_request", "", "", 1))
    }
}


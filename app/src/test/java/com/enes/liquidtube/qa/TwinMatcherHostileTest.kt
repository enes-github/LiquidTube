package com.enes.liquidtube.qa

import com.enes.innertube.models.SongItem
import com.enes.liquidtube.playback.TwinMatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Ignore
import org.junit.Test

@org.junit.runner.RunWith(com.enes.liquidtube.qa.TimedRunner::class)
class TwinMatcherHostileTest {
    private val omv = "MUSIC_VIDEO_TYPE_OMV"
    private val atv = "MUSIC_VIDEO_TYPE_ATV"
    private fun s(id: String, title: String, artists: String, dur: String? = "3:00", type: String? = atv) =
        SongItem(id = id, title = title, artists = artists, durationText = dur, videoType = type)

    @Test fun emptyCandidatesAndEmptyTitle() {
        assertNull(TwinMatcher.pick(s("v", "Song (Official Video)", "A", type = omv), emptyList()))
        assertNull(TwinMatcher.pick(s("v", "", "A", type = omv), listOf(s("a", "", "A"))))
        assertNull(TwinMatcher.pick(s("v", "(Official Video)", "A", type = omv), listOf(s("a", "", "A"))))
        assertNull(TwinMatcher.pick(s("v", "!!!", "A", type = omv), listOf(s("a", "!!!", "A"))))
    }

    @Test fun neverPicksItself() {
        val v = s("same", "Song", "A", type = atv)
        assertNull(TwinMatcher.pick(v, listOf(v)))
    }

    @Test fun firstMatchingCandidateWins() {
        val v = s("v", "Song (Official Video)", "A", type = omv)
        assertEquals("a1", TwinMatcher.pick(v, listOf(s("a1", "Song", "A"), s("a2", "Song", "A")))?.id)
    }

    @Test fun lengthBoundaryIsThirtySeconds() {
        val v = s("v", "Song (Official Video)", "A", "3:00", omv)
        assertEquals("a", TwinMatcher.pick(v, listOf(s("a", "Song", "A", "3:30")))?.id)
        assertNull(TwinMatcher.pick(v, listOf(s("a", "Song", "A", "3:31"))))
        assertEquals("a", TwinMatcher.pick(v, listOf(s("a", "Song", "A", "2:30")))?.id)
        assertNull(TwinMatcher.pick(v, listOf(s("a", "Song", "A", "2:29"))))
    }

    @Test fun unreadableLengthsDoNotBlockAMatch() {
        val v = s("v", "Song (Official Video)", "A", "live", omv)
        assertEquals("a", TwinMatcher.pick(v, listOf(s("a", "Song", "A", "1:2:3:4")))?.id)
        assertEquals("a", TwinMatcher.pick(s("v", "Song (Official Video)", "A", null, omv), listOf(s("a", "Song", "A", "x:y")))?.id)
    }

    @Test fun hourLongLengths() {
        val v = s("v", "Mix Tape (Official Video)", "A", "1:00:00", omv)
        // "mix" is a qualifier: never swapped
        assertNull(TwinMatcher.pick(v, listOf(s("a", "Mix Tape", "A", "1:00:00"))))
        val w = s("v", "Long Song (Official Video)", "A", "1:00:00", omv)
        assertEquals("a", TwinMatcher.pick(w, listOf(s("a", "Long Song", "A", "1:00:20")))?.id)
    }

    @Test fun accentsAndCaseDoNotMatter() {
        val v = s("v", "BEYONCÉ - Halo (Official Video)", "Beyoncé", type = omv)
        assertEquals("a", TwinMatcher.pick(v, listOf(s("a", "halo", "Beyonce")))?.id)
    }

    @Test fun turkishAndNonLatinTitles() {
        val v = s("v", "Sezen Aksu - Gülümse (Official Video)", "Sezen Aksu", type = omv)
        assertEquals("a", TwinMatcher.pick(v, listOf(s("a", "Gülümse", "Sezen Aksu")))?.id)
        val k = s("v", "夜に駆ける (Official Music Video)", "YOASOBI", type = omv)
        assertEquals("a", TwinMatcher.pick(k, listOf(s("a", "夜に駆ける", "YOASOBI")))?.id)
    }

    @Test fun qualifiersInTheCandidateAreRejected() {
        val v = s("v", "Song (Official Video)", "A", type = omv)
        for (q in listOf("Live", "Remix", "Acoustic", "Sped Up", "Slowed + Reverb", "Instrumental", "Karaoke Version", "Extended Mix", "Radio Edit", "Demo", "8D Audio", "Nightcore")) {
            assertNull(q, TwinMatcher.pick(v, listOf(s("a", "Song ($q)", "A"))))
        }
    }

    @Test fun videoTagsAreCleaned() {
        assertEquals("Blinding Lights", TwinMatcher.clean("Blinding Lights (Official Video)"))
        assertEquals("Blinding Lights", TwinMatcher.clean("Blinding Lights [Official Music Video]"))
        assertEquals("Blinding Lights", TwinMatcher.clean("Blinding Lights - Official Music Video"))
        assertEquals("Blinding Lights", TwinMatcher.clean("Blinding Lights (Lyric Video)"))
        assertEquals("Blinding Lights", TwinMatcher.clean("Blinding Lights (Official Visualizer)"))
        assertEquals("Blinding Lights", TwinMatcher.clean("Blinding Lights (4K)"))
        assertEquals("Blinding Lights", TwinMatcher.clean("Blinding Lights (Official HD Video)"))
        assertEquals("", TwinMatcher.clean("   "))
    }

    @Test fun qualifierDetection() {
        assertTrue(TwinMatcher.hasQualifier("Song (Live at Wembley)"))
        assertTrue(TwinMatcher.hasQualifier("SONG - ACOUSTIC"))
        assertFalse(TwinMatcher.hasQualifier("Song (Official Video)"))
        assertFalse(TwinMatcher.hasQualifier("Song (Official Video Version)"))   // "version" inside a video tag doesn't count
        assertTrue(TwinMatcher.hasQualifier("Song (Version 2)"))
        assertFalse(TwinMatcher.hasQualifier("Deliver"))                         // "live" inside a word
        assertFalse(TwinMatcher.hasQualifier("Mixed Feelings"))
    }

    /** Turkish "canlı" (live) is in the list but on a JVM the ASCII word boundary after "ı" never matches. */
    @Test fun turkishLiveWordIsAQualifier() {
        assertTrue(TwinMatcher.hasQualifier("Şarkı (canli)"))
        // On Android (ICU regex) \b is Unicode-aware; this documents the JVM behaviour only.
        val jvm = TwinMatcher.hasQualifier("Şarkı (Canlı)")
        println("JVM hasQualifier(\"Canlı\") = $jvm")
    }

    /**
     * BUG candidate: the "same artist" rule accepts any artist whose name contains the other's (for VEVO channels),
     * so "Eve" matches "Steve Lacy" and a song with the same title by a different artist is streamed instead.
     */
    @Test fun bug_artistContainmentMatchesADifferentArtist() {
        val v = s("v", "Bad Habit (Official Video)", "Eve", "3:52", omv)
        val other = s("a", "Bad Habit", "Steve Lacy", "3:52")
        assertNull("a different artist's song was accepted as the studio version", TwinMatcher.pick(v, listOf(other)))
    }

    /** Two uploads whose artist names have no letters or digits ("!!!", "√") both reduce to "" and are taken as the same artist. */
    @Test fun bug_artistsWithoutLettersAllMatchEachOther() {
        val v = s("v", "Heart of Hearts (Official Video)", "!!!", "4:00", omv)
        val other = s("a", "Heart of Hearts", "???", "4:00")
        assertNull(TwinMatcher.pick(v, listOf(other)))
    }

    @Test fun featuringOnlyInTheVideoStillMatches() {
        val v = s("v", "Song ft. B (Official Video)", "A", type = omv)
        assertEquals("a", TwinMatcher.pick(v, listOf(s("a", "Song", "A, B")))?.id)
        val w = s("v", "Song (with B) [Official Video]", "A", type = omv)
        assertEquals("a", TwinMatcher.pick(w, listOf(s("a", "Song", "A")))?.id)
    }

    @Test fun regexMetacharactersInArtistNames() {
        val v = s("v", "A\$AP Rocky - Praise The Lord (Official Video)", "A\$AP Rocky", type = omv)
        assertEquals("a", TwinMatcher.pick(v, listOf(s("a", "Praise The Lord", "A\$AP Rocky")))?.id)
        val w = s("v", "(G)I-DLE - Queencard (Official Video)", "(G)I-DLE", type = omv)
        assertEquals("a", TwinMatcher.pick(w, listOf(s("a", "Queencard", "(G)I-DLE")))?.id)
    }

    @Test fun nonEnglishVideoTagsAreNotCleaned() {
        // Conservative: a localized tag keeps the swap from happening (no wrong swap, just no swap).
        val v = s("v", "Canción (Video Oficial)", "A", type = omv)
        assertNull(TwinMatcher.pick(v, listOf(s("a", "Canción", "A"))))
    }
}

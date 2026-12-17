package com.enes.liquidtube.playback

import com.enes.innertube.models.SongItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

@org.junit.runner.RunWith(com.enes.liquidtube.qa.TimedRunner::class)
class TwinMatcherTest {
    private fun song(id: String, title: String, artists: String, dur: String, type: String) =
        SongItem(id = id, title = title, artists = artists, durationText = dur, videoType = type)

    private val omv = "MUSIC_VIDEO_TYPE_OMV"
    private val atv = "MUSIC_VIDEO_TYPE_ATV"

    @Test fun officialVideoMatchesItsAudioTrack() {
        val video = song("v", "Blinding Lights (Official Video)", "The Weeknd", "3:19", omv)
        val audio = song("a", "Blinding Lights", "The Weeknd", "3:20", atv)
        assertEquals("a", TwinMatcher.pick(video, listOf(song("x", "Other", "The Weeknd", "3:20", atv), audio))?.id)
    }

    @Test fun artistPrefixAndVevoChannelStillMatch() {
        val video = song("v", "The Weeknd - Blinding Lights", "TheWeekndVEVO", "3:19", omv)
        val audio = song("a", "Blinding Lights", "The Weeknd", "3:20", atv)
        assertEquals("a", TwinMatcher.pick(video, listOf(audio))?.id)
    }

    @Test fun liveVersionsAreLeftAlone() {
        val video = song("v", "Blinding Lights (Live On The 2020 MTV VMAs)", "The Weeknd", "4:00", omv)
        val audio = song("a", "Blinding Lights", "The Weeknd", "4:00", atv)
        assertNull(TwinMatcher.pick(video, listOf(audio)))
    }

    @Test fun remixIsNotTheOriginal() {
        val video = song("v", "Blinding Lights (Official Video)", "The Weeknd", "3:19", omv)
        val remix = song("a", "Blinding Lights (Remix)", "The Weeknd", "3:19", atv)
        assertNull(TwinMatcher.pick(video, listOf(remix)))
    }

    @Test fun differentArtistOrLengthIsRejected() {
        val video = song("v", "Hello (Official Video)", "Adele", "6:07", omv)
        assertNull(TwinMatcher.pick(video, listOf(song("a", "Hello", "Lionel Richie", "4:10", atv))))
        assertNull(TwinMatcher.pick(video, listOf(song("b", "Hello", "Adele", "4:55", atv))))
    }

    @Test fun onlyAudioTracksCount() {
        val video = song("v", "Song (Official Video)", "Artist", "3:00", omv)
        assertNull(TwinMatcher.pick(video, listOf(song("u", "Song", "Artist", "3:00", "MUSIC_VIDEO_TYPE_UGC"))))
    }

    @Test fun featuringIsIgnoredWhenComparing() {
        val video = song("v", "Starboy (feat. Daft Punk) (Official Video)", "The Weeknd", "3:50", omv)
        val audio = song("a", "Starboy", "The Weeknd, Daft Punk", "3:50", atv)
        assertEquals("a", TwinMatcher.pick(video, listOf(audio))?.id)
    }
}

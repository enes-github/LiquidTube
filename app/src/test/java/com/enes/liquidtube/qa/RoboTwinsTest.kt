package com.enes.liquidtube.qa

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.enes.innertube.models.SongItem
import com.enes.liquidtube.playback.AudioTwins
import com.enes.liquidtube.playback.TwinMatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** The studio-audio lookup's memory (no lookups: every case here is answered from what is already known). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class RoboTwinsTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Test fun savedVerdictsAreUsed() {
        File(context.filesDir, "audio-twins.tsv").writeText("vid1\tatv1\nvid2\t\nbroken line\n\tnokey\n")
        val twins = AudioTwins(context)
        assertEquals("atv1", twins.knownStreamIdFor("vid1"))
        assertEquals("atv1", twins.streamIdFor("vid1"))
        assertEquals("vid2", twins.streamIdFor("vid2"))            // checked before: has none
        assertEquals("other", twins.knownStreamIdFor("other"))      // unknown: itself, never waits
    }

    @Test fun audioTracksAreNeverLookedUp() {
        val twins = AudioTwins(context)
        AudioTwins.hint(SongItem("atvSong", "t", "a", videoType = "MUSIC_VIDEO_TYPE_ATV"))
        AudioTwins.hint(SongItem("ugcSong", "t", "a", videoType = "MUSIC_VIDEO_TYPE_UGC"))
        AudioTwins.hint(SongItem("noType", "t", "a"))               // ignored: nothing known
        assertEquals("atvSong", twins.streamIdFor("atvSong"))
        assertEquals("ugcSong", twins.streamIdFor("ugcSong"))
    }

    @Test fun sameArtistRule() {
        assertTrue(TwinMatcher.sameArtist("theweeknd", "theweekndvevo"))
        assertTrue(TwinMatcher.sameArtist("adeleofficial", "adele"))
        assertTrue(TwinMatcher.sameArtist("artisttopic", "artist"))
        assertTrue(TwinMatcher.sameArtist("music", "music"))
        assertFalse(TwinMatcher.sameArtist("eve", "stevelacy"))
        assertFalse(TwinMatcher.sameArtist("", ""))
        assertFalse(TwinMatcher.sameArtist("asia", "sia"))
    }
}

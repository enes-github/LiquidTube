package com.enes.liquidtube.data

import com.enes.liquidtube.data.PlayLink.Kind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** "Play in LiquidTube" links from LiquidSurf: /liquidtube/webplayer/play/<kind>/<id>. */
@org.junit.runner.RunWith(com.enes.liquidtube.qa.TimedRunner::class)
class PlayLinkTest {
    private fun p(path: String?) = PlayLink.parse(path)
    private val base = "/liquidtube/webplayer/play/"

    @Test fun everyKindParses() {
        assertEquals(PlayLink.Link(Kind.SONG, "dQw4w9WgXcQ"), p(base + "song/dQw4w9WgXcQ"))
        assertEquals(Kind.EPISODE, p(base + "episode/abcDEF12345")?.kind)
        assertEquals(PlayLink.Link(Kind.STATION, "960e57c5-0601-11e8-ae97-52543be04c81"), p(base + "station/960e57c5-0601-11e8-ae97-52543be04c81"))
        assertEquals(Kind.PODCAST, p(base + "podcast/MPSPPLxyz")?.kind)
        assertEquals(Kind.ALBUM, p(base + "album/MPREb_abc")?.kind)
        assertEquals(Kind.PLAYLIST, p(base + "playlist/PLabc_-1")?.kind)
        assertEquals(Kind.ARTIST, p(base + "artist/UCabc")?.kind)
    }

    @Test fun badKindsAreNotLinks() {
        assertNull(p(base + "video/abc"))
        assertNull(p(base + "songs/abc"))
        assertNull(p(base + "/abc"))
        assertNull(p(base + "local/abc"))
        assertNull(p(base + "%73ong%ZZ/abc"))
    }

    @Test fun kindIgnoresCase() {
        assertEquals(Kind.SONG, p(base + "SONG/abc")?.kind)
    }

    @Test fun emptyOrMissingIds() {
        assertNull(p(null)); assertNull(p("")); assertNull(p("   "))
        assertNull(p(base + "song"))
        assertNull(p(base + "song/"))
        assertNull(p(base + "song//"))
        assertNull(p(base + "song/%20"))
        assertNull(p(base))
    }

    @Test fun extraPathPartsAreRejected() {
        assertNull(p(base + "song/abc/def"))
        assertNull(p(base + "song/abc/extra/more"))
        assertNull(p("/other/webplayer/play/song/abc"))
        assertNull(p("/liquidtube/webplayer/party/song/abc"))
        assertNull(p("/x/liquidtube/webplayer/play/song/abc"))
        // A trailing slash is still the same link.
        assertEquals(PlayLink.Link(Kind.SONG, "abc"), p(base + "song/abc/"))
    }

    @Test fun queryAndFragmentAreIgnored() {
        assertEquals(PlayLink.Link(Kind.SONG, "abc"), p(base + "song/abc?t=30&from=liquidsurf"))
        assertEquals(PlayLink.Link(Kind.SONG, "abc"), p(base + "song/abc#x"))
        assertEquals(PlayLink.Link(Kind.SONG, "abc"), p(base + "song/abc/?a=/b/c"))
        assertNull(p(base + "song/?id=abc"))
    }

    @Test fun encodedIdsAreDecoded() {
        assertEquals("ab-c_d", p(base + "song/ab%2Dc%5Fd")?.id)
        assertEquals(Kind.SONG, p(base + "%73ong/abc")?.kind)
        assertEquals("OLAK5uy_x", p(base + "album/OLAK5uy%5fx")?.id)
    }

    @Test fun hostileIdsAreRejected() {
        assertNull("an encoded slash cannot smuggle a path", p(base + "song/abc%2Fdef"))
        assertNull(p(base + "song/ab+c"))
        assertNull(p(base + "song/ab%20c"))
        assertNull(p(base + "song/..%2F..%2Fsettings"))
        assertNull(p(base + "song/%"))
        assertNull(p(base + "song/ab%4"))
        assertNull(p(base + "song/%G1"))
        assertNull(p(base + "song/şarkı"))
        assertNull(p(base + "song/%C5%9Fark%C4%B1"))
        assertNull(p(base + "song/" + "a".repeat(129)))
        assertEquals(128, p(base + "song/" + "a".repeat(128))?.id?.length)
        assertNull("never a local file id", p(base + "song/local:123"))
        assertNull("never a radio id", p(base + "song/radio:abc"))
    }

    @Test fun pagesOpenTheRightBrowseId() {
        assertNull(PlayLink.Link(Kind.SONG, "x").browseId)
        assertNull(PlayLink.Link(Kind.STATION, "x").browseId)
        assertEquals("UCabc", PlayLink.Link(Kind.ARTIST, "UCabc").browseId)
        assertEquals("MPREb_1", PlayLink.Link(Kind.ALBUM, "MPREb_1").browseId)
        assertEquals("VLOLAK5uy_1", PlayLink.Link(Kind.ALBUM, "OLAK5uy_1").browseId)
        assertEquals("VLPL1", PlayLink.Link(Kind.PLAYLIST, "PL1").browseId)
        assertEquals("VLPL1", PlayLink.Link(Kind.PLAYLIST, "VLPL1").browseId)
        assertEquals("MPSPPL1", PlayLink.Link(Kind.PODCAST, "PL1").browseId)
        assertEquals("MPSPPL1", PlayLink.Link(Kind.PODCAST, "MPSPPL1").browseId)
        assertTrue(PlayLink.Link(Kind.EPISODE, "x").plays)
        assertFalse(PlayLink.Link(Kind.ALBUM, "x").plays)
    }

    @Test fun unknownKindsAndBrokenLinksOpenHome() {
        // docs/PLAY_IN_LIQUIDTUBE.md: any kind the app doesn't know opens its Home (new kinds may come).
        assertTrue(PlayLink.opensHome(base + "video/abc"))
        assertTrue(PlayLink.opensHome(base + "none/abc"))
        assertTrue(PlayLink.opensHome(base + "concert/abc?x=1"))
        assertTrue(PlayLink.opensHome(base + "song"))
        assertTrue(PlayLink.opensHome(base + "song/ab%2Fc"))
        assertTrue(PlayLink.opensHome(base))
        // Real links play or open their page instead; other addresses are not play links at all.
        assertFalse(PlayLink.opensHome(base + "song/abc"))
        assertFalse(PlayLink.opensHome(base + "album/MPREb_1"))
        assertFalse(PlayLink.opensHome(null))
        assertFalse(PlayLink.opensHome("/liquidtube/webplayer/party/AB12"))
        assertFalse(PlayLink.opensHome("/other/webplayer/play/song/abc"))
    }
}

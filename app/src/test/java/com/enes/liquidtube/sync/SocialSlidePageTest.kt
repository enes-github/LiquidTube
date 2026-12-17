package com.enes.liquidtube.sync

import org.junit.Assert.assertEquals
import org.junit.Test

/** Friends' inner pages paint the screen's background behind themselves, so a back swipe never shows two pages' text at once. */
@org.junit.runner.RunWith(com.enes.liquidtube.qa.TimedRunner::class)
class SocialSlidePageTest {
    @Test fun backdropLinesUpWithTheScreen() {
        // Screen 1080x2400; the sliding area starts 300 px down (status bar, padding); the page is 1080x2000.
        assertEquals(SocialBack.Backdrop(1080, 2400, 0, -300), SocialBack.pageBackdrop(1080, 2400, 0, 300, 1080, 2000))
    }

    @Test fun unmeasuredScreenStillGivesAnOpaquePage() {
        assertEquals(SocialBack.Backdrop(1080, 2000, 0, 0), SocialBack.pageBackdrop(0, 0, 0, 300, 1080, 2000))
        assertEquals(SocialBack.Backdrop(0, 0, 0, 0), SocialBack.pageBackdrop(0, 0, 5, 5, -3, -3))
    }

    @Test fun backdropAlwaysCoversThePage() {
        // A page that reaches past the screen (the keyboard moved things, or a stale size): still covered to its edge.
        val b = SocialBack.pageBackdrop(1080, 1000, 0, 300, 1080, 2000)
        assertEquals(2300, b.height); assertEquals(-300, b.y)
        assert(b.y + b.height >= 2000)
    }

    @Test fun eachPageHasItsOwnTitle() {
        // The title row moves with its page, so it is read from the page (never from what is open while the swipe runs).
        val titles = listOf(0, 1, 2).map(::friendsTitle)
        assertEquals(3, titles.toSet().size)
        assertEquals(friendsTitle(0), friendsTitle(7))
    }
}

package com.enes.liquidtube.ui.navigation

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RailFitTest {
    private fun total(f: RailFit, tabs: Int) = f.item * tabs + 8.dp + f.gap + f.search

    @Test fun tallScreensKeepTheFullRail() {
        val f = railFit(600.dp, 5)
        assertEquals(RailFit(58.dp, 68.dp, 10.dp), f)
    }

    @Test fun shortPhonesFitTheRailAndSearchInTheHeightThereIs() {
        for (h in listOf(376, 360, 340, 320, 300, 280)) {
            val f = railFit(h.dp, 5)
            assertTrue("height $h: ${total(f, 5)}", total(f, 5) <= h.dp + 0.5.dp)
            assertTrue("search stays round and tappable at $h", f.search >= 52.dp)
        }
    }

    @Test fun absurdlyShortScreensNeverShrinkTabsBelowAFingertip() {
        val f = railFit(120.dp, 5)
        assertEquals(36.dp, f.item)
    }
}

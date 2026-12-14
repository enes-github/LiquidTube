package com.enes.liquidtube.qa

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import com.enes.liquidtube.ui.components.ALPHABET_ROOM
import com.enes.liquidtube.ui.components.AlphabetRoomState
import com.enes.liquidtube.ui.components.alphabetRoom
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Rows give the A–Z index its room while it shows, so a duration or ••• never sits under the letters. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class AlphabetRoomTest {
    @get:Rule val rule = createComposeRule()

    @Test fun rowsNarrowWhileTheIndexShowsAndWidenAfter() {
        val room = AlphabetRoomState()
        rule.setContent { Box(Modifier.width(300.dp)) { Box(Modifier.fillMaxWidth().alphabetRoom(room).height(60.dp).testTag("row")) } }
        val full = rule.onNodeWithTag("row").getBoundsInRoot().let { it.right - it.left }
        assertEquals(300.dp, full)
        rule.runOnUiThread { runBlocking { room.fraction.snapTo(1f) } }
        rule.waitForIdle()
        val narrow = rule.onNodeWithTag("row").getBoundsInRoot().let { it.right - it.left }
        assertEquals("room for the letters (no overlap with •••)", 300.dp - ALPHABET_ROOM, narrow)
        rule.runOnUiThread { runBlocking { room.fraction.snapTo(0f) } }
        rule.waitForIdle()
        assertEquals(300.dp, rule.onNodeWithTag("row").getBoundsInRoot().let { it.right - it.left })
    }

    @Test fun theRoomCoversTheLetters() {
        // The letters' column (20 dp) plus its 3 dp from the edge fit inside the room the rows give up.
        assertEquals(true, ALPHABET_ROOM >= 23.dp)
    }
}

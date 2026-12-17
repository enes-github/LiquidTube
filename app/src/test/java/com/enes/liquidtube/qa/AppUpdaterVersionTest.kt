package com.enes.liquidtube.qa

import com.enes.liquidtube.data.AppUpdater
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@org.junit.runner.RunWith(com.enes.liquidtube.qa.TimedRunner::class)
class AppUpdaterVersionTest {
    private fun newer(r: String, l: String) = AppUpdater.isNewer(r, l)

    @Test fun numericNotLexicalComparison() {
        assertTrue(newer("0.7.10", "0.7.9"))
        assertFalse(newer("0.7.9", "0.7.10"))
        assertTrue(newer("0.10.0", "0.9.99"))
        assertTrue(newer("1.0", "0.99.99"))
    }

    @Test fun equalAndPaddedVersionsAreNotNewer() {
        assertFalse(newer("0.7.1", "0.7.1"))
        assertFalse(newer("0.7.1.0", "0.7.1"))
        assertFalse(newer("0.7.1", "0.7.1.0"))
        assertFalse(newer("v0.7.1", "0.7.1"))
        assertFalse(newer("0.7", "0.7.0.0.0"))
    }

    @Test fun extraNonZeroComponentIsNewer() {
        assertTrue(newer("0.7.1.1", "0.7.1"))
    }

    @Test fun garbageRemoteIsNeverNewer() {
        assertFalse(newer("", "0.7.1"))
        assertFalse(newer("latest", "0.7.1"))
        assertFalse(newer("vX", "0.0.0"))
        assertFalse(newer("   ", ""))
    }

    @Test fun unknownLocalVersionGetsTheUpdate() {
        // currentVersionName() falls back to "?" when the package info can't be read.
        assertTrue(newer("0.7.1", "?"))
        assertFalse(newer("0.0.0", "?"))
    }

    @Test fun olderIsNotNewer() {
        assertFalse(newer("0.6.9", "0.7.0"))
        assertFalse(newer("0.7.0", "1.0.0"))
    }

    @Test fun leadingZerosAreNumbers() {
        assertFalse(newer("0.07.01", "0.7.1"))
        assertTrue(newer("0.07.02", "0.7.1"))
    }

    @Test fun unicodeDigitsAndSeparators() {
        assertTrue(newer("0·8·0", "0.7.9"))         // any separator splits
        assertFalse(newer("0.7.1 (18)", "0.7.1 (18)"))
    }

    /** Fixed: a pre-release is older than its final release, and pre-releases compare by their number. */
    @Test fun bug_preReleaseIsOlderThanTheFinalRelease() {
        assertFalse(newer("1.0.0-rc1", "1.0.0"))
        assertTrue(newer("1.0.0", "1.0.0-rc1"))
        assertTrue(newer("1.0.0-rc2", "1.0.0-rc1"))
        assertFalse(newer("1.0.0-beta", "1.0.0"))
        assertTrue(newer("1.0.1-beta", "1.0.0"))
        assertTrue(newer("1.0.0-RC1", "0.9.9"))
    }

    /** Fixed: any length of number works ("0.7.99999999999" was read as "0.7.0"). */
    @Test fun bug_hugeVersionPartsAreCompared() {
        assertTrue(newer("0.7.99999999999", "0.7.1"))
        assertTrue(newer("0.7.99999999999999999999999", "0.7.99999999999999999999998"))
        assertFalse(newer("0.7.000000000000001", "0.7.1"))
    }
}

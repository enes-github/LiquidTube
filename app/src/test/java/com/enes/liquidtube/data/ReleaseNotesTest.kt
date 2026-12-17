package com.enes.liquidtube.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@org.junit.runner.RunWith(com.enes.liquidtube.qa.TimedRunner::class)
class ReleaseNotesTest {
    private val marked = """
        <!-- lang:en -->
        **What's new**
        - Friends
        - Podcasts
        <!-- lang:tr -->
        **Yenilikler**
        - Arkadaşlar
        <!-- lang:de -->
        **Neu**
        - Freunde
    """.trimIndent()

    @Test fun picksTheMarkedLanguage() {
        assertEquals("What's new\n• Friends\n• Podcasts", ReleaseNotes.forLanguage(marked, "en"))
        assertEquals("Yenilikler\n• Arkadaşlar", ReleaseNotes.forLanguage(marked, "tr"))
        assertEquals("Neu\n• Freunde", ReleaseNotes.forLanguage(marked, "de-DE"))
    }

    @Test fun aMissingLanguageGetsEnglish() {
        assertTrue(ReleaseNotes.forLanguage(marked, "es").startsWith("What's new"))
    }

    private val old = """
        ## What's new in 1.5.0

        **Password manager**
        - Saves sign-ins.

        ## 1.5.0 yenilikleri

        **Parola yöneticisi**
        - Girişleri kaydeder.

        **Full Changelog**: https://github.com/x/y/compare/a...b
    """.trimIndent()

    @Test fun olderReleasesAreToldApartByTheirHeading() {
        assertEquals("Parola yöneticisi\n• Girişleri kaydeder.", ReleaseNotes.forLanguage(old, "tr"))
        val en = ReleaseNotes.forLanguage(old, "en")
        assertTrue(en.startsWith("Password manager"))
        assertFalse(en.contains("Full Changelog"))
        assertTrue(ReleaseNotes.forLanguage(old, "es").startsWith("Password manager"))
    }

    @Test fun notesWithoutAnySectionsAreShownAsTheyAre() {
        assertEquals("Fixes a crash.", ReleaseNotes.forLanguage("Fixes a crash.", "tr"))
    }

    @Test fun linksBecomeTheirText() {
        assertEquals("See the changelog for more.", ReleaseNotes.forLanguage("See the [changelog](https://x.y/z) for more.", "en"))
    }
}

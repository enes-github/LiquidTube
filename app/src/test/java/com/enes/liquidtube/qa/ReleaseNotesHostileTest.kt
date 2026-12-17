package com.enes.liquidtube.qa

import com.enes.liquidtube.data.ReleaseNotes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Ignore
import org.junit.Test

@org.junit.runner.RunWith(com.enes.liquidtube.qa.TimedRunner::class)
class ReleaseNotesHostileTest {
    private fun pick(body: String, lang: String) = ReleaseNotes.forLanguage(body, lang)

    @Test fun emptyBody() {
        assertEquals("", pick("", "en"))
        assertEquals("", pick("   \n\n ", "tr"))
    }

    @Test fun languageCodesAreNormalised() {
        val b = "<!-- lang:en -->E<!-- lang:tr -->T"
        assertEquals("T", pick(b, "TR"))
        assertEquals("T", pick(b, "tr_TR"))
        assertEquals("E", pick(b, ""))
        assertEquals("E", pick(b, "x"))
        assertEquals("E", pick(b, "pt-BR"))
    }

    @Test fun markersWithoutEnglishFallBackToTheFirstPart() {
        assertEquals("T", pick("<!-- lang:tr -->T<!-- lang:de -->D", "es"))
    }

    @Test fun markerSpacingAndCase() {
        assertEquals("D", pick("<!--lang:DE-->D<!--   lang:en   -->E", "de"))
    }

    @Test fun textBeforeTheFirstMarkerIsDropped() {
        assertEquals("E", pick("Download below\n<!-- lang:en -->E", "en"))
    }

    @Test fun duplicateMarkerLastOneWins() {
        // documents current behaviour: the second English part replaces the first
        assertEquals("second", pick("<!-- lang:en -->first<!-- lang:en -->second", "en"))
    }

    @Test fun emptyLanguagePart() {
        assertEquals("", pick("<!-- lang:en --><!-- lang:tr -->T", "en"))
    }

    /** "<!-- lang:pt-BR -->" is not a marker (two letters only): its text is glued to the previous language. */
    @Test fun regionalMarkerLeaksIntoThePreviousLanguage() {
        val out = pick("<!-- lang:en -->E<!-- lang:pt-BR -->P", "en")
        assertTrue(out.contains("P"))
    }

    @Test fun markdownIsFlattened() {
        val b = """
            # Big
            ### Small
            * star bullet
            - dash bullet
            **bold** and [link](http://x) and [a](b) [c](d)
            **Full Changelog**: https://github.com/a/b
            **full changelog** lowercase too
        """.trimIndent()
        val out = pick(b, "en")
        assertEquals("Big\nSmall\n• star bullet\n• dash bullet\nbold and link and a c", out)
    }

    @Test fun manyBlankLinesCollapse() {
        assertEquals("a\n\nb", pick("a\n\n\n\n\nb", "en"))
    }

    @Test fun unicodeSurvives() {
        assertEquals("Şarkı 🎵 — ü", pick("<!-- lang:tr -->Şarkı 🎵 — ü", "tr"))
    }

    @Test fun olderStyleGermanAndSpanishHeadings() {
        val b = "## What's new\n- e\n## Neuigkeiten\n- d\n## Novedades\n- s\n## Yenilikler\n- t"
        assertEquals("• d", pick(b, "de"))
        assertEquals("• s", pick(b, "es"))
        assertEquals("• t", pick(b, "tr"))
        assertEquals("• e", pick(b, "en"))
    }

    /**
     * BUG: an older-style release with a line of text before its first "## " heading. The text before the heading is
     * taken as a section of its own (English, since it has no Turkish/German/Spanish words), so the real English
     * section is dropped by putIfAbsent and English users see only the first line's remainder (here: nothing).
     */
    @Test fun bug_preambleBeforeTheFirstHeadingHidesTheEnglishNotes() {
        val b = "Download the APK below.\n\n## What's new\n- Friends\n\n## Yenilikler\n- Arkadaşlar"
        val en = pick(b, "en")
        assertTrue("English notes lost: '$en'", en.contains("Friends"))
    }

    /** An English heading that happens to contain "neu" ("Neural…") is taken for German, so German users get the English text. */
    @Test fun bug_englishHeadingContainingNeuIsTakenForGerman() {
        val b = "## Neural lyrics timing\n- better sync\n## Neuigkeiten\n- besser synchron"
        assertEquals("• besser synchron", pick(b, "de"))
    }

    @Test fun hugeBodyIsFast() {
        val body = buildString { repeat(20_000) { append("- line $it\n") } }
        val start = System.nanoTime()
        val out = pick(body, "en")
        assertTrue(out.startsWith("• line 0"))
        assertTrue("slow: ${(System.nanoTime() - start) / 1_000_000} ms", System.nanoTime() - start < 5_000_000_000)
    }
}

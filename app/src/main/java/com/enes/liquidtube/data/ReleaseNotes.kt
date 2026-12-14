package com.enes.liquidtube.data

/**
 * A release's notes are written once for everybody; this picks the part in the app's language.
 *
 * New releases mark each language with a comment GitHub does not show:
 *     <!-- lang:en --> ... <!-- lang:tr --> ... <!-- lang:de --> ... <!-- lang:es --> ...
 * Older releases only have an English and a Turkish "## ..." section, told apart by their heading.
 * A language that has no part gets the English one. The result is plain text.
 */
object ReleaseNotes {
    private val marker = Regex("<!--\\s*lang:([a-zA-Z]{2})\\s*-->")

    fun forLanguage(body: String, language: String): String {
        val lang = language.lowercase().take(2)
        val marks = marker.findAll(body).toList()
        val parts: Map<String, String> =
            if (marks.isNotEmpty()) marks.mapIndexed { i, m ->
                m.groupValues[1].lowercase() to body.substring(m.range.last + 1, marks.getOrNull(i + 1)?.range?.first ?: body.length)
            }.toMap()
            else sections(body)
        val chosen = parts[lang] ?: parts["en"] ?: parts.values.firstOrNull() ?: body
        return plain(chosen)
    }

    /** "## ..." sections of an older release, by the language their heading is in. */
    private fun sections(body: String): Map<String, String> {
        // Whatever comes before the first heading (a download note, a blank line) is no language's section.
        val parts = Regex("(?m)^## ").split(body)
        val blocks = (if (parts.size > 1) parts.drop(1) else parts).filter { it.isNotBlank() }
        if (blocks.size < 2) return mapOf("en" to body)
        val out = LinkedHashMap<String, String>()
        for (block in blocks) {
            val heading = block.lineSequence().first().lowercase()
            val lang = when {
                "yenilik" in heading -> "tr"
                GERMAN.containsMatchIn(heading) -> "de"
                "novedades" in heading -> "es"
                else -> "en"
            }
            out.putIfAbsent(lang, block.substringAfter('\n', ""))
        }
        return out
    }

    /** German headings ("Neu", "Was ist neu", "Neuigkeiten"), as whole words: "Neural…" is not one. */
    private val GERMAN = Regex("\\b(neu|neue|neues|neuigkeiten|neuerungen|neuheiten)\\b")

    /** Markdown made readable as text: bullets, no bold marks, no "Full Changelog" link. */
    private fun plain(markdown: String): String = markdown.lines()
        .filterNot { it.trim().startsWith("**Full Changelog**", ignoreCase = true) }
        .joinToString("\n") { line ->
            line.trim()
                .replace(Regex("^#{1,6}\\s*"), "")
                .replace(Regex("^[-*]\\s+"), "• ")
                .replace("**", "")
                .replace(Regex("\\[([^\\]]+)]\\(([^)]+)\\)"), "$1")
        }
        .replace(Regex("\n{3,}"), "\n\n")
        .trim()
}

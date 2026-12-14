package com.enes.liquidtube.data

import com.enes.liquidtube.ui.theme.AppLanguage
import java.util.Locale

/** Counts YouTube writes in English short form ("20.3M"), written the app language's way ("20,3 Mn" in Turkish). */
object CompactCount {
    private val pattern = Regex("""^\s*(\d+(?:[.,]\d+)?)\s*([KMB])?\s*$""", RegexOption.IGNORE_CASE)

    /** "20.3M" → 20300000.0; null when it is not a plain short count. */
    fun parse(text: String): Double? {
        val m = pattern.find(text) ?: return null
        val number = m.groupValues[1].replace(',', '.').toDoubleOrNull() ?: return null
        return number * when (m.groupValues[2].uppercase(Locale.ROOT)) { "K" -> 1e3; "M" -> 1e6; "B" -> 1e9; else -> 1.0 }
    }

    /** [text] in [locale]'s short form, or [text] itself when it is not a count this understands. */
    fun localize(text: String, locale: Locale = AppLanguage.locale): String {
        val value = parse(text) ?: return text
        return runCatching {
            android.icu.text.CompactDecimalFormat.getInstance(locale, android.icu.text.CompactDecimalFormat.CompactStyle.SHORT)
                .apply { maximumSignificantDigits = 3 }.format(value)
        }.getOrDefault(text)
    }
}

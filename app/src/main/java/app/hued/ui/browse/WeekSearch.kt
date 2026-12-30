package app.hued.ui.browse

import java.text.Normalizer
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

/** Finding weeks by typed words. Pure, so it can be unit tested. */
object WeekSearch {

    /**
     * Whether the week starting on [start] answers [query]. Every word of the query has to begin
     * a word of the week's own: a day, month or year it touches, or one of [words] (its name, its
     * colours' names, their families). Dates have to agree on one day, so "30 december" finds the
     * week of 28 Dec – 3 Jan and "3 december" does not.
     */
    fun matches(query: String, start: LocalDate, words: List<String>): Boolean {
        val asked = split(query)
        if (asked.isEmpty()) return true
        val own = words.flatMap(::split)
        val left = asked.filterNot { word -> own.any { it.startsWith(word) } }
        return left.isEmpty() || (0L..6L).any { offset ->
            val day = start.plusDays(offset)
            left.all { isOf(it, day) }
        }
    }

    private fun isOf(word: String, day: LocalDate): Boolean =
        word.toIntOrNull() == day.dayOfMonth ||
            // "202" on the way to "2026", but not "2" or "20", which are days.
            (word.length > 2 && day.year.toString().startsWith(word)) ||
            day.month.getDisplayName(TextStyle.FULL, Locale.ENGLISH).lowercase().startsWith(word)

    /** Lowercase words without accents or apostrophes: "Raiden’s Café" is "raidens", "cafe". */
    private fun split(text: String): List<String> =
        Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD)
            .replace(Regex("[\\p{Mn}'’]"), "")
            .split(Regex("[^\\p{L}\\p{N}]+"))
            .filter { it.isNotEmpty() }
}

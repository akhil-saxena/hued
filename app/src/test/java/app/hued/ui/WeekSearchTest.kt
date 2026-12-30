package app.hued.ui

import app.hued.ui.browse.WeekSearch
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.LocalDate

class WeekSearchTest {

    private val newYear = LocalDate.of(2026, 12, 28)
    private fun find(query: String, vararg words: String) = WeekSearch.matches(query, newYear, words.toList())

    @Test
    fun `a week is found by either month and either year it touches`() {
        listOf("december", "Dec", "january", "2026", "2027", "202", "december 2026", "jan 2027").forEach {
            assertTrue(find(it), it)
        }
        listOf("november", "2025", "december 2027").forEach { assertFalse(find(it), it) }
    }

    @Test
    fun `a day has to be one of the week's`() {
        assertTrue(find("30 december"))
        assertTrue(find("3 jan"))
        assertFalse(find("3 december"))
        assertFalse(find("12"))
    }

    @Test
    fun `words match from their start, in names, colours and families`() {
        val words = arrayOf("lisbon", "Raiden’s Fury", "Café Noir", "Embittered", "pink")
        listOf("lis", "raidens", "raiden's", "cafe", "pink", "fury lisbon", "lisbon december").forEach {
            assertTrue(find(it, *words), it)
        }
        // "red" is inside "embittered", which is not a red week.
        listOf("red", "porto", "lisbon november").forEach { assertFalse(find(it, *words), it) }
    }

    @Test
    fun `nothing typed leaves every week`() {
        assertTrue(find("  "))
    }
}

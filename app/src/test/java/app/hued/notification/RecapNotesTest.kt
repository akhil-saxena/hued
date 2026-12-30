package app.hued.notification

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import java.time.LocalDate
import java.time.YearMonth

class RecapNotesTest {

    private val all = NotePreferences(weekly = true, monthly = true, yearly = true)
    private val monthlyOnly = NotePreferences(monthly = true)

    @Test
    fun `nothing is due unless it was asked for`() {
        assertNull(RecapNotes.due(LocalDate.of(2026, 12, 1), NotePreferences(), null, null))
        assertNull(RecapNotes.due(LocalDate.of(2027, 1, 1), NotePreferences(), null, null))
    }

    @Test
    fun `the first of a month notes the month that closed, once`() {
        val first = LocalDate.of(2026, 12, 1)
        assertEquals(RecapNote.MonthClosed(YearMonth.of(2026, 11)), RecapNotes.due(first, monthlyOnly, "2026-10", null))
        assertNull(RecapNotes.due(first, monthlyOnly, "2026-11", null))
        assertNull(RecapNotes.due(first.plusDays(1), monthlyOnly, "2026-11", null))
    }

    @Test
    fun `a phone that was off still gets the note for a few days, then not`() {
        assertEquals(
            RecapNote.MonthClosed(YearMonth.of(2026, 11)),
            RecapNotes.due(LocalDate.of(2026, 12, 4), monthlyOnly, "2026-10", null),
        )
        assertNull(RecapNotes.due(LocalDate.of(2026, 12, 9), monthlyOnly, "2026-10", null))
    }

    @Test
    fun `new year brings the year's note and not December's as well`() {
        val newYear = LocalDate.of(2027, 1, 1)
        assertEquals(RecapNote.YearClosed(2026), RecapNotes.due(newYear, all, "2026-11", 2025))
        // Once the year has been noted, January stays quiet.
        assertNull(RecapNotes.due(newYear.plusDays(1), all, "2026-11", 2026))
    }

    @Test
    fun `without the yearly note, January notes December like any month`() {
        assertEquals(
            RecapNote.MonthClosed(YearMonth.of(2026, 12)),
            RecapNotes.due(LocalDate.of(2027, 1, 1), monthlyOnly, "2026-11", null),
        )
    }

    @Test
    fun `the year's note is not sent in any other month`() {
        assertNull(RecapNotes.due(LocalDate.of(2027, 2, 1), NotePreferences(yearly = true), null, null))
    }
}

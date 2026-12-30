package app.hued.notification

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import java.time.LocalDate
import java.time.YearMonth

class RecapNotesTest {

    private val all = NotePreferences(weekly = true, monthly = true, yearly = true)
    private val monthlyOnly = NotePreferences(monthly = true)
    private val monday = LocalDate.of(2026, 12, 14)

    // The week before counts as noted unless a test is about weeks.
    private fun due(
        today: LocalDate,
        preferences: NotePreferences,
        month: String?,
        year: Int?,
        week: LocalDate? = RecapNotes.closedWeek(today),
    ) = RecapNotes.due(today, preferences, Noted(week?.toEpochDay(), month, year))

    @Test
    fun `nothing is due unless it was asked for`() {
        assertNull(due(LocalDate.of(2026, 12, 1), NotePreferences(), null, null))
        assertNull(due(LocalDate.of(2027, 1, 1), NotePreferences(), null, null))
    }

    @Test
    fun `the first of a month notes the month that closed, once`() {
        val first = LocalDate.of(2026, 12, 1)
        assertEquals(RecapNote.MonthClosed(YearMonth.of(2026, 11)), due(first, monthlyOnly, "2026-10", null))
        assertNull(due(first, monthlyOnly, "2026-11", null))
        assertNull(due(first.plusDays(1), monthlyOnly, "2026-11", null))
    }

    @Test
    fun `a phone that was off still gets the note for a few days, then not`() {
        assertEquals(
            RecapNote.MonthClosed(YearMonth.of(2026, 11)),
            due(LocalDate.of(2026, 12, 4), monthlyOnly, "2026-10", null),
        )
        assertNull(due(LocalDate.of(2026, 12, 9), monthlyOnly, "2026-10", null))
    }

    @Test
    fun `new year brings the year's note and not December's as well`() {
        val newYear = LocalDate.of(2027, 1, 1)
        assertEquals(RecapNote.YearClosed(2026), due(newYear, all, "2026-11", 2025))
        // Once the year has been noted, January stays quiet.
        assertNull(due(newYear.plusDays(1), all, "2026-11", 2026))
    }

    @Test
    fun `without the yearly note, January notes December like any month`() {
        assertEquals(
            RecapNote.MonthClosed(YearMonth.of(2026, 12)),
            due(LocalDate.of(2027, 1, 1), monthlyOnly, "2026-11", null),
        )
    }

    @Test
    fun `the year's note is not sent in any other month`() {
        assertNull(due(LocalDate.of(2027, 2, 1), NotePreferences(yearly = true), null, null))
    }

    @Test
    fun `a Monday notes the week before it, not the one it begins, and once`() {
        val note = due(monday, NotePreferences(), null, null, week = null)
        assertEquals(RecapNote.WeekClosed(LocalDate.of(2026, 12, 7)), note)
        assertNull(due(monday, NotePreferences(), null, null, week = LocalDate.of(2026, 12, 7)))
    }

    @Test
    fun `the week's note may come a day late, but never later in the week`() {
        val before = LocalDate.of(2026, 11, 30)
        assertEquals(RecapNote.WeekClosed(LocalDate.of(2026, 12, 7)), due(monday.plusDays(1), NotePreferences(), null, null, before))
        for (day in 2L..6L) assertNull(due(monday.plusDays(day), NotePreferences(), null, null, before))
    }

    @Test
    fun `no weekly note when it was not asked for`() {
        assertNull(due(monday, NotePreferences(weekly = false), null, null, week = null))
    }

    @Test
    fun `a month that closes on a Monday stands in for the week`() {
        val first = LocalDate.of(2027, 2, 1) // a Monday
        val noted = Noted(week = first.minusWeeks(2).toEpochDay(), month = "2026-12", year = 2026)
        val note = RecapNotes.due(first, all, noted)
        assertEquals(RecapNote.MonthClosed(YearMonth.of(2027, 1)), note)
        assertNull(RecapNotes.due(first.plusDays(1), all, RecapNotes.after(note!!, first, noted)))
    }

    @Test
    fun `a year of days never brings two notes in one, nor the same one twice`() {
        var noted = Noted(week = null, month = "2026-11", year = 2025)
        val sent = mutableListOf<RecapNote>()
        var day = LocalDate.of(2027, 1, 1)
        while (day.year == 2027) {
            RecapNotes.due(day, all, noted)?.let {
                noted = RecapNotes.after(it, day, noted)
                sent += it
            }
            // Whatever else closed was settled by the note that was sent.
            assertNull(RecapNotes.due(day, all, noted))
            day = day.plusDays(1)
        }
        assertEquals(sent.size, sent.distinct().size)
        assertEquals(1, sent.count { it is RecapNote.YearClosed })
        assertEquals(11, sent.count { it is RecapNote.MonthClosed })
    }
}

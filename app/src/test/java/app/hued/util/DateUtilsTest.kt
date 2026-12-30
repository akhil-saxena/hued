package app.hued.util

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import java.time.LocalDate

/**
 * DateUtils decides which photos land in which palette, so its boundaries are load-bearing:
 * an off-by-one here silently moves colors between periods.
 */
class DateUtilsTest {

    @Nested
    @DisplayName("weeks")
    inner class Weeks {

        @Test
        fun `week starts on Monday regardless of which day is asked`() {
            // Thu 2026-08-13 → Mon 2026-08-10
            assertEquals(LocalDate.of(2026, 8, 10), DateUtils.startOfWeek(LocalDate.of(2026, 8, 13)))
        }

        @Test
        fun `Monday is its own week start`() {
            val monday = LocalDate.of(2026, 8, 10)
            assertEquals(monday, DateUtils.startOfWeek(monday))
        }

        @Test
        fun `Sunday belongs to the week that began the preceding Monday`() {
            // The ISO trap: a Sunday-first convention would bucket this into the next week.
            assertEquals(LocalDate.of(2026, 8, 10), DateUtils.startOfWeek(LocalDate.of(2026, 8, 16)))
        }

        @Test
        fun `end of week is the exclusive start of the next week`() {
            val date = LocalDate.of(2026, 8, 13)
            assertEquals(DateUtils.startOfWeek(date).plusDays(7), DateUtils.endOfWeek(date))
        }

        @Test
        fun `consecutive weeks never overlap`() {
            val week = DateUtils.startOfWeek(LocalDate.of(2026, 8, 13))
            assertEquals(DateUtils.endOfWeek(week), DateUtils.startOfWeek(week.plusWeeks(1)))
        }
    }

    @Nested
    @DisplayName("months and years")
    inner class MonthsAndYears {

        @Test
        fun `month range covers exactly one month`() {
            val date = LocalDate.of(2026, 2, 17)
            assertEquals(LocalDate.of(2026, 2, 1), DateUtils.startOfMonth(date))
            assertEquals(LocalDate.of(2026, 3, 1), DateUtils.endOfMonth(date))
        }

        @Test
        fun `month range handles a leap February`() {
            val date = LocalDate.of(2024, 2, 29)
            assertEquals(LocalDate.of(2024, 2, 1), DateUtils.startOfMonth(date))
            assertEquals(LocalDate.of(2024, 3, 1), DateUtils.endOfMonth(date))
        }

        @Test
        fun `December month range rolls into the next year`() {
            val date = LocalDate.of(2026, 12, 25)
            assertEquals(LocalDate.of(2027, 1, 1), DateUtils.endOfMonth(date))
        }

        @Test
        fun `year range covers exactly one year`() {
            val date = LocalDate.of(2026, 6, 15)
            assertEquals(LocalDate.of(2026, 1, 1), DateUtils.startOfYear(date))
            assertEquals(LocalDate.of(2027, 1, 1), DateUtils.endOfYear(date))
        }
    }

    @Nested
    @DisplayName("labels")
    inner class Labels {

        @Test
        fun `week inside one month collapses the repeated month name`() {
            assertEquals("10–16 August 2026", DateUtils.formatWeek(LocalDate.of(2026, 8, 10)))
        }

        @Test
        fun `week spanning two months shortens both names`() {
            // Mon 2026-08-31 → Sun 2026-09-06
            assertEquals("31 Aug – 6 Sep 2026", DateUtils.formatWeek(LocalDate.of(2026, 8, 31)))
        }

        @Test
        fun `week spanning a year boundary reports the ending year`() {
            // Mon 2026-12-28 → Sun 2027-01-03
            assertEquals("28 Dec – 3 Jan 2027", DateUtils.formatWeek(LocalDate.of(2026, 12, 28)))
        }

        @Test
        fun `on screen this year goes without saying`() {
            val week = app.hued.data.model.TimePeriod.WEEK
            val month = app.hued.data.model.TimePeriod.MONTH
            val today = LocalDate.of(2026, 12, 30)
            fun short(period: app.hued.data.model.TimePeriod, date: LocalDate) = DateUtils.formatPeriodShort(period, date, today)
            assertEquals("10–16 August", short(week, LocalDate.of(2026, 8, 10)))
            assertEquals("31 Aug – 6 Sep", short(week, LocalDate.of(2026, 8, 31)))
            assertEquals("August", short(month, LocalDate.of(2026, 8, 1)))
            assertEquals("August 2025", short(month, LocalDate.of(2025, 8, 1)))
            assertEquals("11–17 August 2025", short(week, LocalDate.of(2025, 8, 11)))
            assertEquals("2026", short(app.hued.data.model.TimePeriod.YEAR, LocalDate.of(2026, 1, 1)))
            // Two weeks that cross into another year: the one we are in, and the one a year back.
            assertEquals("28 Dec – 3 Jan", short(week, LocalDate.of(2026, 12, 28)))
            assertEquals("29 Dec – 4 Jan 2026", short(week, LocalDate.of(2025, 12, 29)))
        }

        @Test
        fun `month label is capitalised with its year`() {
            assertEquals("August 2026", DateUtils.formatMonth(LocalDate.of(2026, 8, 13)))
        }
    }

    @Nested
    inner class PeriodStarts {

        @Test
        fun `period start and label agree for every grain`() {
            val day = LocalDate.of(2026, 12, 29)
            assertEquals(LocalDate.of(2026, 12, 28), DateUtils.startOf(app.hued.data.model.TimePeriod.WEEK, day))
            assertEquals(LocalDate.of(2026, 12, 1), DateUtils.startOf(app.hued.data.model.TimePeriod.MONTH, day))
            assertEquals(LocalDate.of(2026, 1, 1), DateUtils.startOf(app.hued.data.model.TimePeriod.YEAR, day))
            assertEquals("2026", DateUtils.formatPeriod(app.hued.data.model.TimePeriod.YEAR, day))
            assertEquals("December 2026", DateUtils.formatPeriod(app.hued.data.model.TimePeriod.MONTH, day))
        }
    }
}

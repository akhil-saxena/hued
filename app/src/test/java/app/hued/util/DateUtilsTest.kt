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
    @DisplayName("seasons")
    inner class Seasons {

        @Test
        fun `spring summer and autumn start in their own year`() {
            assertEquals(LocalDate.of(2026, 3, 1), DateUtils.startOfSeason(LocalDate.of(2026, 4, 10)))
            assertEquals(LocalDate.of(2026, 6, 1), DateUtils.startOfSeason(LocalDate.of(2026, 7, 10)))
            assertEquals(LocalDate.of(2026, 9, 1), DateUtils.startOfSeason(LocalDate.of(2026, 10, 10)))
        }

        @Test
        fun `December belongs to the winter that starts the same year`() {
            assertEquals(LocalDate.of(2026, 12, 1), DateUtils.startOfSeason(LocalDate.of(2026, 12, 20)))
        }

        @Test
        fun `January and February belong to the winter that started the previous December`() {
            // The boundary that is easy to get wrong: winter spans a year change.
            assertEquals(LocalDate.of(2025, 12, 1), DateUtils.startOfSeason(LocalDate.of(2026, 1, 5)))
            assertEquals(LocalDate.of(2025, 12, 1), DateUtils.startOfSeason(LocalDate.of(2026, 2, 27)))
        }

        @Test
        fun `every season is three months long`() {
            listOf(1, 4, 7, 10).forEach { month ->
                val date = LocalDate.of(2026, month, 15)
                assertEquals(
                    DateUtils.startOfSeason(date).plusMonths(3),
                    DateUtils.endOfSeason(date),
                    "season starting from month $month",
                )
            }
        }

        @Test
        fun `every day of a year falls inside exactly one season`() {
            var date = LocalDate.of(2026, 1, 1)
            while (date.year == 2026) {
                val start = DateUtils.startOfSeason(date)
                val end = DateUtils.endOfSeason(date)
                assertTrue(
                    !date.isBefore(start) && date.isBefore(end),
                    "$date should sit in [$start, $end)",
                )
                date = date.plusDays(1)
            }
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
        fun `month label is capitalised with its year`() {
            assertEquals("August 2026", DateUtils.formatMonth(LocalDate.of(2026, 8, 13)))
        }
    }

    @Nested
    inner class SeasonLabels {

        @Test
        fun `spring, summer and autumn are named for their year`() {
            assertEquals("Spring 2026", DateUtils.formatSeason(LocalDate.of(2026, 4, 10)))
            assertEquals("Summer 2026", DateUtils.formatSeason(LocalDate.of(2026, 8, 31)))
            assertEquals("Autumn 2026", DateUtils.formatSeason(LocalDate.of(2026, 9, 1)))
        }

        @Test
        fun `winter is named for both years it spans, from either side of new year`() {
            assertEquals("Winter 2026–27", DateUtils.formatSeason(LocalDate.of(2026, 12, 29)))
            assertEquals("Winter 2026–27", DateUtils.formatSeason(LocalDate.of(2027, 2, 14)))
        }

        @Test
        fun `the second year of a winter is always two digits`() {
            assertEquals("Winter 2008–09", DateUtils.formatSeason(LocalDate.of(2009, 1, 5)))
            assertEquals("Winter 2099–00", DateUtils.formatSeason(LocalDate.of(2100, 1, 5)))
        }

        @Test
        fun `period start and label agree for every grain`() {
            val day = LocalDate.of(2026, 12, 29)
            assertEquals(LocalDate.of(2026, 12, 28), DateUtils.startOf(app.hued.data.model.TimePeriod.WEEK, day))
            assertEquals(LocalDate.of(2026, 12, 1), DateUtils.startOf(app.hued.data.model.TimePeriod.MONTH, day))
            assertEquals(LocalDate.of(2026, 12, 1), DateUtils.startOf(app.hued.data.model.TimePeriod.SEASON, day))
            assertEquals(LocalDate.of(2026, 1, 1), DateUtils.startOf(app.hued.data.model.TimePeriod.YEAR, day))
            assertEquals("2026", DateUtils.formatPeriod(app.hued.data.model.TimePeriod.YEAR, day))
            assertEquals("December 2026", DateUtils.formatPeriod(app.hued.data.model.TimePeriod.MONTH, day))
        }
    }
}

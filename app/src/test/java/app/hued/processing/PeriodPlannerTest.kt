package app.hued.processing

import app.hued.data.model.TimePeriod
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.LocalDate
import java.time.ZoneId

class PeriodPlannerTest {

    private val zone = ZoneId.of("UTC")
    private val today = LocalDate.of(2026, 6, 17) // a Wednesday

    private fun at(date: LocalDate) = date.atTime(9, 30).atZone(zone).toInstant().toEpochMilli()

    @Test
    fun `ten photos taken today touch three palettes`() {
        val spans = PeriodPlanner.touchedBy(List(10) { at(today) }, today, zone)

        assertEquals(
            setOf(
                PeriodSpan(TimePeriod.WEEK, LocalDate.of(2026, 6, 15), LocalDate.of(2026, 6, 22)),
                PeriodSpan(TimePeriod.MONTH, LocalDate.of(2026, 6, 1), LocalDate.of(2026, 7, 1)),
                PeriodSpan(TimePeriod.YEAR, LocalDate.of(2026, 1, 1), LocalDate.of(2027, 1, 1)),
            ),
            spans,
        )
    }

    @Test
    fun `photos from two weeks touch both weeks and share the rest`() {
        val spans = PeriodPlanner.touchedBy(listOf(at(today), at(today.minusWeeks(1))), today, zone)

        assertEquals(2, spans.count { it.type == TimePeriod.WEEK })
        assertEquals(4, spans.size)
    }

    @Test
    fun `a photo older than anything the app keeps touches only what is kept`() {
        // Five years back: no week or month palette is kept that far, and no year either.
        assertTrue(PeriodPlanner.touchedBy(listOf(at(today.minusYears(5))), today, zone).isEmpty())
        // Two years back: the year is kept, the week and the month are not.
        val spans = PeriodPlanner.touchedBy(listOf(at(today.minusYears(2))), today, zone)
        assertEquals(setOf(TimePeriod.YEAR), spans.map { it.type }.toSet())
    }

    @Test
    fun `everything covers the current year and the kept history`() {
        val all = PeriodPlanner.everything(today)

        assertTrue(all.containsAll(PeriodPlanner.currentYear(today)))
        assertEquals(3, all.count { it.type == TimePeriod.YEAR })
        assertEquals(24, all.count { it.type == TimePeriod.MONTH })
        assertTrue(all.count { it.type == TimePeriod.WEEK } >= 52)
    }

    @Test
    fun `all of last year's weeks are kept, for its recap`() {
        for (day in listOf(LocalDate.of(2026, 1, 1), today, LocalDate.of(2026, 12, 31))) {
            val weeks = PeriodPlanner.everything(day).filter { it.type == TimePeriod.WEEK }.map { it.start }
            assertTrue(weeks.containsAll(app.hued.ui.recap.RecapMath.mondaysOf(2025, day)), "from $day")
        }
    }
}

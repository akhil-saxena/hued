package app.hued.ui

import app.hued.ui.main.enoughForRecap
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.LocalDate

class RecapOfferTest {
    private fun weeksOf(year: Int, count: Int) =
        (0 until count).map { LocalDate.of(year, 3, 2).plusWeeks(it.toLong()).toEpochDay() }

    @Test
    fun `a year with a couple of weeks is not offered a recap`() {
        assertFalse(enoughForRecap(2026, emptyList()))
        assertFalse(enoughForRecap(2026, weeksOf(2026, 7)))
    }

    @Test
    fun `eight weeks are enough`() = assertTrue(enoughForRecap(2026, weeksOf(2026, 8)))

    @Test
    fun `weeks of other years do not count`() = assertFalse(enoughForRecap(2026, weeksOf(2025, 30)))
}

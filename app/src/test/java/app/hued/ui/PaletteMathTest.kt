package app.hued.ui

import androidx.compose.ui.graphics.Color
import app.hued.ui.main.Comparison
import app.hued.ui.main.PaletteMath
import app.hued.ui.recap.RecapMath
import app.hued.ui.recap.RecapPeriod
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import java.time.DayOfWeek
import java.time.LocalDate

class PaletteMathTest {

    private val terracotta = Color(0xFFCB6D51)
    private val amber = Color(0xFFC49540)
    private val navy = Color(0xFF27455A)
    private val sky = Color(0xFF5B93B5)
    private val grey = Color(0xFF8A8A8A)
    private val vividGreen = Color(0xFF20C020)
    private val dullGreen = Color(0xFF6E8F6E)

    @Nested
    inner class Comparing {

        @Test
        fun `a redder palette is warmer, a bluer one cooler`() {
            assertEquals(Comparison.WARMER, PaletteMath.compare(listOf(terracotta, amber), listOf(navy, sky)))
            assertEquals(Comparison.COOLER, PaletteMath.compare(listOf(navy, sky), listOf(terracotta, amber)))
        }

        @Test
        fun `with temperature level, the more vivid palette is brighter`() {
            assertEquals(Comparison.BRIGHTER, PaletteMath.compare(listOf(vividGreen), listOf(dullGreen)))
            assertEquals(Comparison.SOFTER, PaletteMath.compare(listOf(dullGreen), listOf(vividGreen)))
        }

        @Test
        fun `the same palette, or a missing one, is similar`() {
            assertEquals(Comparison.SIMILAR, PaletteMath.compare(listOf(navy, amber), listOf(navy, amber)))
            assertEquals(Comparison.SIMILAR, PaletteMath.compare(emptyList(), listOf(navy)))
        }
    }

    @Nested
    inner class Matching {

        @Test
        fun `a colour is zero distance from itself and far from its opposite`() {
            assertEquals(0f, PaletteMath.distance(navy, navy), 0.001f)
            assertTrue(PaletteMath.distance(Color.Black, Color.White) > 99f)
        }

        @Test
        fun `a photo contains a colour when one of its own is a near shade of it`() {
            val slightlyLighterNavy = Color(0xFF2C4C63)
            assertTrue(PaletteMath.containsColor(listOf(grey, slightlyLighterNavy), navy))
            assertFalse(PaletteMath.containsColor(listOf(grey, terracotta), navy))
            assertFalse(PaletteMath.containsColor(emptyList(), navy))
        }
    }

    @Test
    fun `a palette copies as a title and one name-and-code line per colour`() {
        assertEquals(
            "10–16 August 2026\nToad King  #3E6B52\nOctober  #CB712D",
            PaletteMath.asText("10–16 August 2026", listOf("Toad King", "October"), listOf("#3E6B52", "#CB712D")),
        )
    }

    @Nested
    inner class Recap {

        private fun week(start: LocalDate, dominantHex: String, colors: List<Color>, photos: Int = 10) = RecapPeriod(
            start = start,
            label = start.toString(),
            colors = colors,
            colorNames = colors.map { "" },
            dominant = colors.first(),
            dominantHex = dominantHex,
            line = "",
            photoCount = photos,
        )

        @Test
        fun `a year's Mondays all fall in that year, a week apart`() {
            val mondays = RecapMath.mondaysOf(2026, LocalDate.of(2027, 3, 1))
            assertEquals(LocalDate.of(2026, 1, 5), mondays.first())
            assertEquals(LocalDate.of(2026, 12, 28), mondays.last())
            assertEquals(52, mondays.size)
            assertTrue(mondays.all { it.dayOfWeek == DayOfWeek.MONDAY && it.year == 2026 })
        }

        @Test
        fun `a year still running stops at this week, so weeks to come are not gaps`() {
            val mondays = RecapMath.mondaysOf(2026, LocalDate.of(2026, 6, 17))
            assertEquals(LocalDate.of(2026, 6, 15), mondays.last())
        }

        @Test
        fun `the top colour is the one that led the most weeks`() {
            val weeks = listOf(
                week(LocalDate.of(2026, 1, 5), "#27455A", listOf(navy)),
                week(LocalDate.of(2026, 1, 12), "#CB6D51", listOf(terracotta)),
                // A near shade of navy, not the same hex: still the same colour to the eye.
                week(LocalDate.of(2026, 1, 19), "#2C4C63", listOf(Color(0xFF2C4C63))),
            )
            val (top, count) = RecapMath.topColor(weeks)!!
            assertEquals("#27455A", top.dominantHex)
            assertEquals(2, count)
            assertNull(RecapMath.topColor(emptyList()))
        }

        @Test
        fun `extremes ignore weeks with too few photos when others qualify`() {
            val vividButThin = week(LocalDate.of(2026, 1, 5), "#18C048", listOf(vividGreen), photos = 2)
            val bright = week(LocalDate.of(2026, 1, 12), "#CB6D51", listOf(terracotta))
            val quiet = week(LocalDate.of(2026, 1, 19), "#8A8A8A", listOf(grey))
            val (brightest, quietest) = RecapMath.extremes(listOf(vividButThin, bright, quiet))!!
            assertEquals(bright, brightest)
            assertEquals(quiet, quietest)
        }

        @Test
        fun `with only thin weeks, extremes still pick from them`() {
            val only = week(LocalDate.of(2026, 1, 5), "#18C048", listOf(vividGreen), photos = 2)
            assertEquals(only to only, RecapMath.extremes(listOf(only)))
        }
    }
}

package app.hued.ui

import app.hued.ui.browse.HueFamily
import app.hued.ui.insights.longestWeekStreak
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test

class BrowseAndInsightsTest {

    @Nested
    inner class HueFamilies {

        private fun family(hex: Int): HueFamily = HueFamily.of(
            red = ((hex shr 16) and 0xFF) / 255f,
            green = ((hex shr 8) and 0xFF) / 255f,
            blue = (hex and 0xFF) / 255f,
        )

        @Test
        fun `saturated colours land in the family of their hue`() {
            assertEquals(HueFamily.RED, family(0xC8443C))
            assertEquals(HueFamily.ORANGE, family(0xCB712D))
            assertEquals(HueFamily.YELLOW, family(0xDDBE3F))
            assertEquals(HueFamily.GREEN, family(0x3E6B52))
            assertEquals(HueFamily.TEAL, family(0x3F9C98))
            assertEquals(HueFamily.BLUE, family(0x3F6FB0))
            assertEquals(HueFamily.PURPLE, family(0x7A5AA6))
            assertEquals(HueFamily.PINK, family(0xB94367))
        }

        @Test
        fun `hue wraps around so a red just below 360 degrees is still red`() {
            assertEquals(HueFamily.RED, family(0xC83C50))
        }

        @Test
        fun `greys, near-black and near-white are neutral whatever their hue`() {
            assertEquals(HueFamily.NEUTRAL, family(0x808080))
            assertEquals(HueFamily.NEUTRAL, family(0xA9A49C))
            assertEquals(HueFamily.NEUTRAL, family(0x0A0505))
            assertEquals(HueFamily.NEUTRAL, family(0xFAF4F4))
        }
    }

    @Nested
    inner class LongestStreak {

        @Test
        fun `no weeks is a streak of zero`() {
            assertEquals(0, longestWeekStreak(emptyList()))
        }

        @Test
        fun `counts the longest run of back-to-back weeks, in any order`() {
            // 3 in a row, a gap, then 2 in a row
            assertEquals(3, longestWeekStreak(listOf(35L, 7L, 14L, 0L, 42L)))
        }

        @Test
        fun `a single week is a streak of one`() {
            assertEquals(1, longestWeekStreak(listOf(700L)))
        }
    }
}

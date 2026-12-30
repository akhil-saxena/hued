package app.hued.ui

import androidx.compose.ui.graphics.Color
import app.hued.ui.browse.HueFamily
import app.hued.ui.insights.InsightsMath
import app.hued.ui.insights.WeekColors
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import java.time.LocalDate

class InsightsMathTest {

    private val thisWeek = LocalDate.of(2026, 6, 15) // a Monday
    private val orange = Color(0xFFD98236)
    private val blue = Color(0xFF3F6FB0)
    private val green = Color(0xFF5B9A57)
    private val grey = Color(0xFF8A8A8A)
    private val vivid = Color(0xFF20C020)
    private val dull = Color(0xFF6E8F6E)

    private fun week(weeksAgo: Long, color: Color, photos: Int = 20) =
        WeekColors(thisWeek.minusWeeks(weeksAgo), listOf(color), color, photos)

    @Test
    fun `warm share counts the weeks that lean warm`() {
        val weeks = listOf(week(0, orange), week(1, orange), week(2, orange), week(3, blue))
        assertEquals(0.75f, InsightsMath.warmShare(weeks))
        assertNull(InsightsMath.warmShare(emptyList()))
    }

    @Test
    fun `the brightest and quietest weeks are the most and least vivid`() {
        val weeks = listOf(week(0, vivid), week(1, dull), week(2, green))
        val (brightest, quietest) = InsightsMath.extremes(weeks)!!
        assertEquals(thisWeek, brightest.start)
        assertEquals(thisWeek.minusWeeks(1), quietest.start)
    }

    @Test
    fun `a week with hardly any photos does not decide the extremes`() {
        val weeks = listOf(week(0, vivid, photos = 1), week(1, dull), week(2, green))
        assertEquals(thisWeek.minusWeeks(2), InsightsMath.extremes(weeks)!!.first.start)
    }

    @Test
    fun `one week has no extremes`() {
        assertNull(InsightsMath.extremes(listOf(week(0, vivid))))
    }

    @Test
    fun `a colour that led weeks before but not lately is missed`() {
        val weeks = listOf(week(0, orange), week(1, orange), week(9, green), week(12, green), week(20, blue), week(21, blue))
        // Blue has been away longest.
        assertEquals(HueFamily.BLUE to 20, InsightsMath.missingHue(weeks, thisWeek))
    }

    @Test
    fun `nothing is missed when every colour was seen recently, or only once, or is grey`() {
        assertNull(InsightsMath.missingHue(listOf(week(0, orange), week(2, green), week(3, green)), thisWeek))
        assertNull(InsightsMath.missingHue(listOf(week(0, orange), week(30, blue)), thisWeek))
        assertNull(InsightsMath.missingHue(listOf(week(0, orange), week(30, grey), week(31, grey)), thisWeek))
    }

    @Test
    fun `the streak runs back from this week, or from last week if this one is empty`() {
        fun days(vararg weeksAgo: Long) = weeksAgo.map { thisWeek.minusWeeks(it).toEpochDay() }.toSet()
        assertEquals(3, InsightsMath.currentStreak(days(0, 1, 2, 4), thisWeek))
        assertEquals(2, InsightsMath.currentStreak(days(1, 2, 4), thisWeek))
        assertEquals(0, InsightsMath.currentStreak(days(2, 3), thisWeek))
        assertEquals(0, InsightsMath.currentStreak(emptySet(), thisWeek))
    }

    @Test
    fun `stripes have one entry per week, with gaps where there were no photos`() {
        val from = thisWeek.minusWeeks(3)
        val stripes = InsightsMath.stripes(
            mapOf(from.toEpochDay() to orange, thisWeek.toEpochDay() to blue),
            from,
            thisWeek,
        )
        assertEquals(listOf(orange, null, null, blue), stripes)
    }
}

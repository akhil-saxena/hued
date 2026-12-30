package app.hued.ui.insights

import androidx.compose.ui.graphics.Color
import app.hued.ui.browse.HueFamily
import app.hued.ui.main.PaletteMath
import java.time.LocalDate

/** One week's palette, reduced to what the insights are worked out from. */
data class WeekColors(
    val start: LocalDate,
    val colors: List<Color>,
    val dominant: Color,
    val photoCount: Int,
)

/** Observations drawn from the weekly palettes already stored. Pure, so they can be unit tested. */
object InsightsMath {

    // A week needs this many photos before it can be called the brightest or the quietest.
    private const val MIN_PHOTOS_FOR_EXTREMES = 5

    /** The share of weeks, 0 to 1, whose palette leans warm rather than cool. Null with no weeks. */
    fun warmShare(weeks: List<WeekColors>): Float? {
        if (weeks.isEmpty()) return null
        return weeks.count { PaletteMath.warmth(it.colors) > 0f }.toFloat() / weeks.size
    }

    /** The most and least vivid weeks, or null when there are not two different weeks to name. */
    fun extremes(weeks: List<WeekColors>): Pair<WeekColors, WeekColors>? {
        val trusted = weeks.filter { it.photoCount >= MIN_PHOTOS_FOR_EXTREMES }.ifEmpty { weeks }
        if (trusted.size < 2) return null
        val brightest = trusted.maxBy { PaletteMath.vividness(it.colors) }
        val quietest = trusted.minBy { PaletteMath.vividness(it.colors) }
        return if (brightest.start == quietest.start) null else brightest to quietest
    }

    /**
     * A colour family that used to lead weeks but has not led one lately: the family and how many
     * weeks it has been. Only families that led at least [minWeeksLed] weeks count, and only an
     * absence of at least [minGapWeeks]; the longest absence wins. Greys are not a colour to miss.
     */
    fun missingHue(
        weeks: List<WeekColors>,
        thisWeek: LocalDate,
        minGapWeeks: Int = 6,
        minWeeksLed: Int = 2,
    ): Pair<HueFamily, Int>? = weeks
        .groupBy { HueFamily.of(it.dominant) }
        .filterKeys { it != HueFamily.NEUTRAL }
        .filterValues { it.size >= minWeeksLed }
        .mapValues { (_, led) ->
            val last = led.maxOf { it.start }
            ((thisWeek.toEpochDay() - last.toEpochDay()) / 7).toInt()
        }
        .filterValues { it >= minGapWeeks }
        .maxByOrNull { it.value }
        ?.toPair()

    /**
     * Weeks in a row with photos, ending now. The running week may not have any yet, so a streak
     * that reached last week still counts.
     */
    fun currentStreak(weekStartDays: Set<Long>, thisWeek: LocalDate): Int {
        var cursor = thisWeek
        if (cursor.toEpochDay() !in weekStartDays) cursor = cursor.minusWeeks(1)
        var streak = 0
        while (cursor.toEpochDay() in weekStartDays) {
            streak++
            cursor = cursor.minusWeeks(1)
        }
        return streak
    }

    /** One entry per week from [from] up to and including [to]: that week's colour, or null. */
    fun stripes(byWeekStart: Map<Long, Color>, from: LocalDate, to: LocalDate): List<Color?> {
        val stripes = mutableListOf<Color?>()
        var week = from
        while (!week.isAfter(to)) {
            stripes += byWeekStart[week.toEpochDay()]
            week = week.plusWeeks(1)
        }
        return stripes
    }
}

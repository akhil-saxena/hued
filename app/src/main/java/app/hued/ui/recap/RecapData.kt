package app.hued.ui.recap

import androidx.compose.ui.graphics.Color
import app.hued.ui.main.PaletteMath
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/** One week or month of the year being recapped. */
data class RecapPeriod(
    val start: LocalDate,
    val label: String,
    val colors: List<Color>,
    val colorNames: List<String>,
    val dominant: Color,
    val dominantHex: String,
    val line: String,
    val photoCount: Int,
)

/** Everything the recap shows for one year. */
data class RecapData(
    val year: Int,
    val yearColors: List<Color>,
    val yearColorNames: List<String>,
    val yearColorWeights: List<Float>,
    val totalPhotos: Int,
    val weeksWithPhotos: Int,
    // One entry per Monday of the year so far, oldest first. Null marks a week with no photos.
    val weeklyStripes: List<Color?>,
    val topColor: Color,
    val topColorName: String,
    val topColorWeeks: Int,
    val brightestWeek: RecapPeriod,
    val softestWeek: RecapPeriod,
    val months: List<RecapPeriod>,
)

object RecapMath {

    // A week needs at least this many photos before it can be called the brightest or softest;
    // one odd photo should not decide the year's extremes.
    const val MIN_PHOTOS_FOR_EXTREMES = 5

    /** Every Monday that falls in [year], oldest first; none after [today], for a year still running. */
    fun mondaysOf(year: Int, today: LocalDate): List<LocalDate> {
        var day = LocalDate.of(year, 1, 1).with(TemporalAdjusters.nextOrSame(DayOfWeek.MONDAY))
        val days = mutableListOf<LocalDate>()
        while (day.year == year && !day.isAfter(today)) {
            days += day
            day = day.plusWeeks(1)
        }
        return days
    }

    /**
     * The colour that led the most weeks, with how many weeks it led. Two weeks rarely share the
     * exact same hex, so weeks are grouped when their leading colours are near shades of each
     * other; the group's first week lends it its colour. Null if there are no weeks.
     */
    fun topColor(weeks: List<RecapPeriod>): Pair<RecapPeriod, Int>? {
        val groups = mutableListOf<MutableList<RecapPeriod>>()
        for (week in weeks) {
            val home = groups.firstOrNull { PaletteMath.distance(it.first().dominant, week.dominant) < PaletteMath.SAME_COLOR }
            if (home != null) home += week else groups += mutableListOf(week)
        }
        return groups.maxByOrNull { it.size }?.let { it.first() to it.size }
    }

    /** The most and least vivid weeks, preferring weeks with enough photos to be trusted. */
    fun extremes(weeks: List<RecapPeriod>): Pair<RecapPeriod, RecapPeriod>? {
        if (weeks.isEmpty()) return null
        val trusted = weeks.filter { it.photoCount >= MIN_PHOTOS_FOR_EXTREMES }.ifEmpty { weeks }
        val brightest = trusted.maxBy { PaletteMath.vividness(it.colors) }
        val softest = trusted.minBy { PaletteMath.vividness(it.colors) }
        return brightest to softest
    }
}

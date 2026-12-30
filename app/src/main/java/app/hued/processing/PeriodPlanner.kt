package app.hued.processing

import app.hued.data.model.TimePeriod
import app.hued.util.DateUtils
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** One stretch of time a palette is built for: [start, end). */
data class PeriodSpan(val type: TimePeriod, val start: LocalDate, val end: LocalDate)

/** Works out which palettes need rebuilding. Pure date arithmetic, so it can be unit tested. */
object PeriodPlanner {

    private fun span(type: TimePeriod, start: LocalDate) = PeriodSpan(
        type,
        start,
        when (type) {
            TimePeriod.WEEK -> start.plusDays(7)
            TimePeriod.MONTH -> start.plusMonths(1)
            TimePeriod.SEASON -> start.plusMonths(3)
            TimePeriod.YEAR -> start.plusYears(1)
        },
    )

    /** Every week, month and season that touches this calendar year, and the year itself. */
    fun currentYear(today: LocalDate): Set<PeriodSpan> {
        val yearStart = LocalDate.of(today.year, 1, 1)
        val spans = linkedSetOf<PeriodSpan>()

        var week = DateUtils.startOfWeek(today)
        while (!week.isBefore(yearStart)) {
            spans += span(TimePeriod.WEEK, week)
            week = week.minusWeeks(1)
        }
        var month = today.withDayOfMonth(1)
        while (month.year == today.year) {
            spans += span(TimePeriod.MONTH, month)
            month = month.minusMonths(1)
        }
        // Winter starts in December, so step back until a season ends before January.
        var season = DateUtils.startOfSeason(today)
        while (season.plusMonths(3).isAfter(yearStart)) {
            spans += span(TimePeriod.SEASON, season)
            season = season.minusMonths(3)
        }
        spans += span(TimePeriod.YEAR, yearStart)
        return spans
    }

    /** Everything the app keeps palettes for: 52 weeks, 24 months, 12 seasons and 3 years back. */
    fun everything(today: LocalDate): Set<PeriodSpan> {
        val spans = linkedSetOf<PeriodSpan>()
        spans += currentYear(today)

        var week = DateUtils.startOfWeek(today)
        repeat(52) {
            spans += span(TimePeriod.WEEK, week)
            week = week.minusWeeks(1)
        }
        var month = today.withDayOfMonth(1)
        repeat(24) {
            spans += span(TimePeriod.MONTH, month)
            month = month.minusMonths(1)
        }
        var season = DateUtils.startOfSeason(today)
        repeat(12) {
            spans += span(TimePeriod.SEASON, season)
            season = season.minusMonths(3)
        }
        var year = LocalDate.of(today.year, 1, 1)
        repeat(3) {
            spans += span(TimePeriod.YEAR, year)
            year = year.minusYears(1)
        }
        return spans
    }

    /**
     * Only the palettes that photos taken at [timestamps] belong to — a handful, where rebuilding
     * [everything] is about a hundred. Periods the app does not keep palettes for are left out.
     */
    fun touchedBy(timestamps: Collection<Long>, today: LocalDate, zone: ZoneId): Set<PeriodSpan> {
        val kept = everything(today)
        val spans = linkedSetOf<PeriodSpan>()
        for (timestamp in timestamps) {
            val date = Instant.ofEpochMilli(timestamp).atZone(zone).toLocalDate()
            TimePeriod.entries.forEach { type ->
                val candidate = span(type, DateUtils.startOf(type, date))
                if (candidate in kept) spans += candidate
            }
        }
        return spans
    }
}

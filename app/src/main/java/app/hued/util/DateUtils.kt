package app.hued.util

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.Month
import java.time.temporal.TemporalAdjusters

object DateUtils {

    // Weeks always start on Monday (ISO) regardless of device locale. A locale-dependent week start
    // (Sunday in the US, Monday in the EU) produced non-reproducible buckets that also disagreed with
    // the Monday weekly-notification cadence.
    fun startOfWeek(date: LocalDate = LocalDate.now()): LocalDate =
        date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

    // Exclusive upper bound: the start of the following week. Period queries are half-open
    // (timestamp < endTimestamp), so this never overlaps the next week.
    fun endOfWeek(date: LocalDate = LocalDate.now()): LocalDate =
        startOfWeek(date).plusDays(7)

    fun startOfMonth(date: LocalDate = LocalDate.now()): LocalDate =
        date.withDayOfMonth(1)

    fun endOfMonth(date: LocalDate = LocalDate.now()): LocalDate =
        date.withDayOfMonth(1).plusMonths(1)

    fun startOfYear(date: LocalDate = LocalDate.now()): LocalDate =
        LocalDate.of(date.year, 1, 1)

    fun endOfYear(date: LocalDate = LocalDate.now()): LocalDate =
        LocalDate.of(date.year + 1, 1, 1)

    fun formatMonth(date: LocalDate): String =
        "${date.month.name.lowercase().replaceFirstChar { it.uppercase() }} ${date.year}"

    /** The label of [date]'s period at the given grain. */
    fun formatPeriod(period: app.hued.data.model.TimePeriod, date: LocalDate): String = when (period) {
        app.hued.data.model.TimePeriod.WEEK -> formatWeek(date)
        app.hued.data.model.TimePeriod.MONTH -> formatMonth(date)
        app.hued.data.model.TimePeriod.YEAR -> "${date.year}"
    }

    /**
     * [formatPeriod] for a screen, where this year goes without saying: "10–16 August", "August".
     * A week keeps its year when it touches another one, unless it is the week [today] is in. What
     * leaves the app (a shared card, copied text) uses the full label.
     */
    fun formatPeriodShort(period: app.hued.data.model.TimePeriod, date: LocalDate, today: LocalDate): String {
        val full = formatPeriod(period, date)
        val plain = when (period) {
            app.hued.data.model.TimePeriod.WEEK ->
                (date.year == today.year && date.plusDays(6).year == today.year) || startOfWeek(today) == date
            app.hued.data.model.TimePeriod.MONTH -> date.year == today.year
            app.hued.data.model.TimePeriod.YEAR -> false
        }
        return if (plain) full.substringBeforeLast(' ') else full
    }

    /** The first day of [date]'s period at the given grain. */
    fun startOf(period: app.hued.data.model.TimePeriod, date: LocalDate = LocalDate.now()): LocalDate = when (period) {
        app.hued.data.model.TimePeriod.WEEK -> startOfWeek(date)
        app.hued.data.model.TimePeriod.MONTH -> startOfMonth(date)
        app.hued.data.model.TimePeriod.YEAR -> startOfYear(date)
    }

    /**
     * A week inside one month reads "10–16 August 2026". A week that crosses into another month
     * shortens both names ("31 Aug – 6 Sep 2026") so the label still fits on one line as a title.
     */
    fun formatWeek(startDate: LocalDate): String {
        val end = startDate.plusDays(6)
        val startMonth = startDate.month.name.lowercase().replaceFirstChar { it.uppercase() }
        val endMonth = end.month.name.lowercase().replaceFirstChar { it.uppercase() }
        return if (startDate.month == end.month) {
            "${startDate.dayOfMonth}–${end.dayOfMonth} $startMonth ${end.year}"
        } else {
            "${startDate.dayOfMonth} ${startMonth.take(3)} – ${end.dayOfMonth} ${endMonth.take(3)} ${end.year}"
        }
    }
}

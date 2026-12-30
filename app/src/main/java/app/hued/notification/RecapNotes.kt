package app.hued.notification

import java.time.LocalDate
import java.time.Month
import java.time.YearMonth

/** A note about a month or a year that has just closed. */
sealed interface RecapNote {
    data class MonthClosed(val month: YearMonth) : RecapNote
    data class YearClosed(val year: Int) : RecapNote
}

/** Which notes the user has asked for. */
data class NotePreferences(
    val weekly: Boolean = true,
    val monthly: Boolean = false,
    val yearly: Boolean = false,
)

/** Decides when a monthly or yearly note is due. Pure, so the calendar rules can be unit tested. */
object RecapNotes {

    // A note is sent on the first day the worker runs after the period closes. If the phone was
    // off, it may still go out for a few days — after that the moment has passed.
    private const val MONTH_GRACE_DAYS = 5
    private const val YEAR_GRACE_DAYS = 7

    /**
     * The one note due on [today], or null. A year closing is also a month closing; only the
     * year's note is sent then, so January never brings two.
     *
     * @param lastMonthNoted the month last noted, as "2026-11"; [lastYearNoted] likewise the year.
     */
    fun due(today: LocalDate, preferences: NotePreferences, lastMonthNoted: String?, lastYearNoted: Int?): RecapNote? {
        val closedYear = today.year - 1
        if (preferences.yearly && today.month == Month.JANUARY && today.dayOfMonth <= YEAR_GRACE_DAYS &&
            lastYearNoted != closedYear
        ) {
            return RecapNote.YearClosed(closedYear)
        }
        val closedMonth = YearMonth.from(today).minusMonths(1)
        val yearNoteCoversIt = preferences.yearly && today.month == Month.JANUARY
        if (preferences.monthly && !yearNoteCoversIt && today.dayOfMonth <= MONTH_GRACE_DAYS &&
            lastMonthNoted != closedMonth.toString()
        ) {
            return RecapNote.MonthClosed(closedMonth)
        }
        return null
    }
}

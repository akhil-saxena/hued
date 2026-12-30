package app.hued.notification

import app.hued.util.DateUtils
import java.time.LocalDate
import java.time.Month
import java.time.YearMonth

/** A note about a week, a month or a year that has just closed. */
sealed interface RecapNote {
    /** @param start the Monday the week began on. */
    data class WeekClosed(val start: LocalDate) : RecapNote
    data class MonthClosed(val month: YearMonth) : RecapNote
    data class YearClosed(val year: Int) : RecapNote
}

/** Which notes the user has asked for. */
data class NotePreferences(
    val weekly: Boolean = true,
    val monthly: Boolean = false,
    val yearly: Boolean = false,
)

/**
 * The newest of each period that has been noted: a week by the day it began, as an epoch day; a
 * month as "2026-11"; a year as itself. Null where there has been none yet.
 */
data class Noted(val week: Long? = null, val month: String? = null, val year: Int? = null)

/** Decides which note is due, if any. Pure, so the calendar rules can be unit tested. */
object RecapNotes {

    // A note is sent on the first day the worker runs after the period closes. If the phone was
    // off, it may still go out for a few days — after that the moment has passed.
    private const val WEEK_GRACE_DAYS = 2
    private const val MONTH_GRACE_DAYS = 5
    private const val YEAR_GRACE_DAYS = 7

    /**
     * The one note due on [today], or null. When several periods close together only the longest
     * is noted, so no day ever brings two; see [after] for how the others are settled.
     */
    fun due(today: LocalDate, preferences: NotePreferences, noted: Noted): RecapNote? {
        val closedYear = today.year - 1
        if (preferences.yearly && today.month == Month.JANUARY && today.dayOfMonth <= YEAR_GRACE_DAYS &&
            noted.year != closedYear
        ) {
            return RecapNote.YearClosed(closedYear)
        }
        val closedMonth = YearMonth.from(today).minusMonths(1)
        val yearNoteCoversIt = preferences.yearly && today.month == Month.JANUARY
        if (preferences.monthly && !yearNoteCoversIt && today.dayOfMonth <= MONTH_GRACE_DAYS &&
            noted.month != closedMonth.toString()
        ) {
            return RecapNote.MonthClosed(closedMonth)
        }
        val closedWeek = closedWeek(today)
        if (preferences.weekly && today.dayOfWeek.value <= WEEK_GRACE_DAYS && noted.week != closedWeek.toEpochDay()) {
            return RecapNote.WeekClosed(closedWeek)
        }
        return null
    }

    /** The week before the one [today] is in. */
    fun closedWeek(today: LocalDate): LocalDate = DateUtils.startOfWeek(today).minusWeeks(1)

    /** What counts as noted once [note] has been sent on [today]: it, and the shorter ones it stood in for. */
    fun after(note: RecapNote, today: LocalDate, noted: Noted): Noted {
        val week = closedWeek(today).toEpochDay()
        return when (note) {
            is RecapNote.WeekClosed -> noted.copy(week = note.start.toEpochDay())
            is RecapNote.MonthClosed -> noted.copy(week = week, month = note.month.toString())
            is RecapNote.YearClosed -> Noted(week = week, month = "${note.year}-12", year = note.year)
        }
    }
}

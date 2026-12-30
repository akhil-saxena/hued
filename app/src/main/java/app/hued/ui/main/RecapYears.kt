package app.hued.ui.main

import java.time.LocalDate

// Which years there is enough of to look back on.

/**
 * Whether [year] has enough weeks behind it to look back on. Someone who has just started, with a
 * week or two of photos, is not offered a recap of a year hued has hardly seen.
 *
 * @param weekStarts the first day of every week with a palette, as epoch days
 */
fun enoughForRecap(year: Int, weekStarts: List<Long>): Boolean =
    weekStarts.count { LocalDate.ofEpochDay(it).year == year } >= MIN_WEEKS_FOR_RECAP

/** Every year with enough weeks in [weekStarts] to look back on. */
fun recapYears(weekStarts: List<Long>): Set<Int> =
    weekStarts.mapTo(HashSet()) { LocalDate.ofEpochDay(it).year }.filterTo(HashSet()) { enoughForRecap(it, weekStarts) }

private const val MIN_WEEKS_FOR_RECAP = 8

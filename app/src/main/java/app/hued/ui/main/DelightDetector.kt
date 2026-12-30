package app.hued.ui.main

import android.content.Context
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.ColorUtils
import app.hued.R
import app.hued.data.model.TimePeriod
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.LocalDate
import javax.inject.Inject

/**
 * The recap is offered from mid-December (for the year ending) through January (for the year
 * just ended). Outside that window it lives only on the insights screen.
 */
fun recapYearOnOffer(today: LocalDate): Int? = when {
    today.monthValue == 12 && today.dayOfMonth >= 15 -> today.year
    today.monthValue == 1 -> today.year - 1
    else -> null
}

/**
 * Whether [year] has enough weeks behind it to look back on. Someone who has just started, with a
 * week or two of photos, is not offered a recap of a year hued has hardly seen.
 *
 * @param weekStarts the first day of every week with a palette, as epoch days
 */
fun enoughForRecap(year: Int, weekStarts: List<Long>): Boolean =
    weekStarts.count { LocalDate.ofEpochDay(it).year == year } >= MIN_WEEKS_FOR_RECAP

private const val MIN_WEEKS_FOR_RECAP = 8

/** A gentle, optional observation about a palette: a one-colour week, a quiet month, a new year. */
class DelightDetector @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    /** @return one short line, or null when nothing stands out. */
    fun detect(colors: List<Color>, startDate: LocalDate, period: TimePeriod): String? {
        if (period == TimePeriod.WEEK && startDate.monthValue == 1 && startDate.dayOfMonth <= 7) {
            return context.getString(R.string.delight_new_year)
        }
        if (colors.size < 3) return null
        val word = periodWord(period)
        return try {
            val hsls = colors.map { c ->
                FloatArray(3).also { ColorUtils.colorToHSL(c.toArgb(), it) }
            }
            val saturated = hsls.filter { it[1] >= 0.15f && it[2] in 0.12f..0.90f }
            when {
                saturated.size <= 1 -> context.getString(R.string.delight_neutral, word)
                saturated.size >= 3 -> {
                    val hues = saturated.map { it[0] }.sorted()
                    var maxGap = 360f - (hues.last() - hues.first())
                    for (i in 1 until hues.size) {
                        maxGap = maxOf(maxGap, hues[i] - hues[i - 1])
                    }
                    val arc = 360f - maxGap // angular span the hues occupy
                    when {
                        arc <= 45f -> context.getString(R.string.delight_monochrome, word)
                        arc >= 300f -> context.getString(R.string.delight_rainbow, word)
                        else -> null
                    }
                }
                else -> null
            }
        } catch (e: Exception) {
            null
        }
    }

    private fun periodWord(period: TimePeriod): String = when (period) {
        TimePeriod.WEEK -> context.getString(R.string.period_week)
        TimePeriod.MONTH -> context.getString(R.string.period_month)
        TimePeriod.YEAR -> context.getString(R.string.period_year)
    }
}

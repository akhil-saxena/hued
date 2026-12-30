package app.hued.ui.main

import androidx.annotation.StringRes
import app.hued.R
import app.hued.data.model.TimePeriod

/** The tabs of the home screen, in the pill at its foot. */
enum class HomeTab(@StringRes val labelRes: Int, val period: TimePeriod) {
    WEEK(R.string.period_week, TimePeriod.WEEK),
    MONTH(R.string.period_month, TimePeriod.MONTH),
    YEAR(R.string.period_year, TimePeriod.YEAR),
    ;

    companion object {
        fun of(period: TimePeriod): HomeTab = entries.first { it.period == period }
    }
}

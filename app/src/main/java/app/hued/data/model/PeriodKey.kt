package app.hued.data.model

/** One week, month or year, by the day it starts on. */
data class PeriodKey(val type: TimePeriod, val startEpochDay: Long)

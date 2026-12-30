package app.hued.data.local.entity

import androidx.room.Entity

/**
 * A name the user gave a week, a month or a year ("lisbon"). Kept apart from the palette rows:
 * those are deleted and rebuilt whenever photos change, and a name has to survive that.
 */
@Entity(tableName = "PeriodName", primaryKeys = ["periodType", "startDate"])
data class PeriodNameEntity(
    val periodType: String, // WEEK, MONTH, YEAR
    val startDate: Long, // epoch day the period starts
    val name: String,
)

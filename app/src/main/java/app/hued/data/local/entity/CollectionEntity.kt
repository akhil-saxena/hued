package app.hued.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * A palette the user asked for: any stretch of dates, one folder, or both — a trip, say. Only the
 * question is stored; the palette is built from the photos already read each time it is shown,
 * so it stays right as photos arrive or go.
 */
@Entity(tableName = "Collection")
data class CollectionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val startDate: Long?, // epoch day, inclusive; null = from the beginning
    val endDate: Long?, // epoch day, inclusive; null = up to now
    val folderPath: String?, // null = every folder
    val createdAt: Long, // epoch millis
)

package app.hued.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import app.hued.data.local.entity.PaletteResultEntity

@Dao
interface PaletteResultDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(result: PaletteResultEntity)

    @Query("SELECT * FROM PaletteResult WHERE timestamp >= :startTimestamp AND timestamp < :endTimestamp ORDER BY timestamp DESC")
    suspend fun getResultsForPeriod(startTimestamp: Long, endTimestamp: Long): List<PaletteResultEntity>

    @Query("SELECT COUNT(*) FROM PaletteResult")
    suspend fun getTotalCountOnce(): Int

    /** A batch in one transaction: far fewer disk syncs than one insert per photo. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(results: List<PaletteResultEntity>)

    @Query("SELECT imageUri FROM PaletteResult")
    suspend fun getAllImageUris(): List<String>

    @Query("DELETE FROM PaletteResult WHERE imageUri IN (:uris)")
    suspend fun deleteByUris(uris: List<String>)

    @Query("DELETE FROM PaletteResult")
    suspend fun deleteAll()
}

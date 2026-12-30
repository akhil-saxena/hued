package app.hued.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import app.hued.data.local.entity.PeriodNameEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface PeriodNameDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun save(name: PeriodNameEntity)

    @Query("DELETE FROM PeriodName WHERE periodType = :type AND startDate = :startDate")
    suspend fun delete(type: String, startDate: Long)

    @Query("SELECT * FROM PeriodName")
    fun observeAll(): Flow<List<PeriodNameEntity>>

    @Query("SELECT * FROM PeriodName")
    suspend fun getAll(): List<PeriodNameEntity>

    @Query("DELETE FROM PeriodName")
    suspend fun deleteAll()
}

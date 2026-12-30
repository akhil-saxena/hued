package app.hued.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import app.hued.data.local.entity.CollectionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface CollectionDao {

    @Insert
    suspend fun insert(collection: CollectionEntity): Long

    @Query("DELETE FROM Collection WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("SELECT * FROM Collection ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<CollectionEntity>>

    @Query("SELECT * FROM Collection ORDER BY createdAt DESC")
    suspend fun getAll(): List<CollectionEntity>

    @Query("DELETE FROM Collection")
    suspend fun deleteAll()
}

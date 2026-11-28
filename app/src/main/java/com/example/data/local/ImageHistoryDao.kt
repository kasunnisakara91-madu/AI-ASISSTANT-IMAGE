package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ImageHistoryDao {
  @Query("SELECT * FROM image_history ORDER BY createdAtMs DESC")
  fun observeAll(): Flow<List<ImageHistoryEntity>>

  @Query("SELECT * FROM image_history ORDER BY createdAtMs DESC")
  suspend fun getAllOnce(): List<ImageHistoryEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertAll(items: List<ImageHistoryEntity>)

  @Query("DELETE FROM image_history WHERE id = :id")
  suspend fun deleteById(id: String)

  @Query("DELETE FROM image_history")
  suspend fun clearAll()
}

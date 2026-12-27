package com.example.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ParseHistoryDao {

    @Query("SELECT * FROM parse_history ORDER BY timestamp DESC")
    fun getAllHistory(): Flow<List<ParseHistoryEntity>>

    @Query("SELECT * FROM parse_history WHERE isFavorite = 1 ORDER BY timestamp DESC")
    fun getFavorites(): Flow<List<ParseHistoryEntity>>

    @Query("SELECT * FROM parse_history WHERE title LIKE '%' || :query || '%' OR authorName LIKE '%' || :query || '%' OR platform LIKE '%' || :query || '%' ORDER BY timestamp DESC")
    fun searchHistory(query: String): Flow<List<ParseHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: ParseHistoryEntity): Long

    @Update
    suspend fun update(item: ParseHistoryEntity)

    @Delete
    suspend fun delete(item: ParseHistoryEntity)

    @Query("DELETE FROM parse_history WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("UPDATE parse_history SET isFavorite = :isFavorite WHERE id = :id")
    suspend fun setFavorite(id: Long, isFavorite: Boolean)

    @Query("DELETE FROM parse_history")
    suspend fun clearAll()
}

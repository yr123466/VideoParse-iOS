package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface DownloadDao {

    @Query("SELECT * FROM downloads ORDER BY createdAt DESC")
    fun getAll(): Flow<List<DownloadEntity>>

    @Query("SELECT * FROM downloads WHERE mediaType = :mediaType ORDER BY createdAt DESC")
    fun getByType(mediaType: String): Flow<List<DownloadEntity>>

    @Query("SELECT mediaType, COUNT(*) AS count FROM downloads GROUP BY mediaType")
    fun countByType(): Flow<List<TypeCount>>

    @Query("SELECT DISTINCT sourceUrl FROM downloads WHERE sourceUrl IS NOT NULL AND sourceUrl != ''")
    suspend fun allSourceUrls(): List<String>

    @Query("SELECT * FROM downloads WHERE sourceUrl = :sourceUrl AND sourceUrl != '' ORDER BY createdAt DESC")
    suspend fun getBySourceUrl(sourceUrl: String): List<DownloadEntity>

    @Insert
    suspend fun insert(entity: DownloadEntity): Long

    @Query("DELETE FROM downloads WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM downloads")
    suspend fun deleteAll()

    @Query("DELETE FROM downloads WHERE localUri = :localUri")
    suspend fun deleteByLocalUri(localUri: String)

    @Query("SELECT COUNT(*) FROM downloads WHERE localUri = :localUri")
    suspend fun countByLocalUri(localUri: String): Int
}

data class TypeCount(val mediaType: String, val count: Int)

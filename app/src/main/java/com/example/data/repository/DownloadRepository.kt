package com.example.data.repository

import android.content.Context
import com.example.data.local.AppDatabase
import com.example.data.local.DownloadEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class DownloadRepository(context: Context) {

    private val dao = AppDatabase.getDatabase(context).downloadDao()

    fun getAll(): Flow<List<DownloadEntity>> = dao.getAll()

    fun getByType(mediaType: String?): Flow<List<DownloadEntity>> {
        return if (mediaType.isNullOrEmpty()) dao.getAll() else dao.getByType(mediaType)
    }

    suspend fun downloadedSourceUrls(): Set<String> {
        return try {
            dao.allSourceUrls().filter { it.isNotEmpty() }.toSet()
        } catch (e: Exception) {
            emptySet()
        }
    }

    fun countByType(): Flow<Map<String, Int>> {
        return dao.countByType().map { rows -> rows.associate { it.mediaType to it.count } }
    }

    suspend fun getBySourceUrl(sourceUrl: String?): List<DownloadEntity> {
        if (sourceUrl.isNullOrEmpty()) return emptyList()
        return try {
            dao.getBySourceUrl(sourceUrl)
        } catch (e: Exception) {
            emptyList()
        }
    }

    suspend fun add(entity: DownloadEntity): Long {
        if (entity.localUri.isEmpty()) return -1L
        return try {
            if (dao.countByLocalUri(entity.localUri) > 0) {
                dao.deleteByLocalUri(entity.localUri)
            }
            dao.insert(entity)
        } catch (e: Exception) {
            -1L
        }
    }

    suspend fun deleteById(id: Long) {
        try {
            dao.deleteById(id)
        } catch (_: Exception) {
        }
    }

    suspend fun deleteAll() {
        try {
            dao.deleteAll()
        } catch (_: Exception) {
        }
    }
}

package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "downloads")
data class DownloadEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val localUri: String = "",
    val fileName: String = "",
    val mediaType: String = "video",
    val mimeType: String = "video/mp4",
    val title: String = "",
    val author: String = "",
    val cover: String = "",
    val sourceUrl: String = "",
    val sizeBytes: Long = 0L,
    val createdAt: Long = System.currentTimeMillis()
) {
    fun isPlayable(): Boolean =
        mediaType == "video" || mediaType == "live" || mediaType == "music"

    fun isImage(): Boolean = mediaType == "image" || mediaType == "live"
}

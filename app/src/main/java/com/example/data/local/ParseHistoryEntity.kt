package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "parse_history")
data class ParseHistoryEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val originalInput: String,
    val targetUrl: String,
    val title: String,
    val desc: String,
    val coverUrl: String,
    val videoUrl: String,
    val audioUrl: String,
    val authorName: String,
    val authorAvatar: String,
    val platform: String,
    val mediaType: String = "video",
    val duration: Double = 0.0,
    val sizeLabel: String = "",
    val quality: String = "",
    val imagesJson: String = "",
    val isFavorite: Boolean = false,
    val timestamp: Long = System.currentTimeMillis()
) {
    fun getImageList(): List<String> {
        if (imagesJson.isBlank()) {
            return if (coverUrl.isNotBlank() && (mediaType == "image" || mediaType == "live")) listOf(coverUrl) else emptyList()
        }
        return imagesJson.split(",").map { it.trim() }.filter { it.startsWith("http") }.distinct()
    }

    fun isImageMedia(): Boolean {
        if (mediaType == "audio") return false
        return mediaType == "image" || mediaType == "live" || getImageList().isNotEmpty() || (videoUrl.isBlank() && coverUrl.isNotBlank())
    }
}

package com.example.data.download

enum class DownloadStatus {
    IDLE,
    DOWNLOADING,
    COMPLETED,
    FAILED,
    CANCELLED
}

data class DownloadItem(
    val url: String,
    val fileName: String,
    val mimeType: String,
    val index: Int,
    var progress: Float = 0f,
    var status: DownloadStatus = DownloadStatus.IDLE,
    var error: String? = null
)

data class DownloadProgressState(
    val isVisible: Boolean = false,
    val title: String = "",
    val items: List<DownloadItem> = emptyList(),
    val totalCount: Int = 0,
    val completedCount: Int = 0,
    val failedCount: Int = 0,
    val currentItemIndex: Int = 0,
    val currentItemName: String = "",
    val currentItemProgress: Float = 0f,
    val overallProgress: Float = 0f,
    val status: DownloadStatus = DownloadStatus.IDLE,
    val saveLocationText: String = "",
    val errorMessage: String? = null,
    val expiredSource: String? = null,
    val restricted: Boolean = false
)

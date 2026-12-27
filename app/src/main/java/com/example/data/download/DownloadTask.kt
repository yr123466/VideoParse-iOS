package com.example.data.download

import com.example.data.model.LivePhotoItem
import com.example.data.download.DownloadManager.SavedFile

/**
 * 一条待下载的任务。可变字段只由 DownloadService 的下载线程写入，界面只读 snapshot()。
 */
class DownloadTask private constructor(
    val id: Int,
    val kind: Kind,
    val title: String,
    val author: String,
    val url: String?,
    val imageUrls: List<String>,
    val livePhotos: List<LivePhotoItem>,
    val mediaType: String,
    val cover: String,
    val sourceUrl: String
) {
    enum class Kind { VIDEO, IMAGES, SINGLE_IMAGE, MUSIC, LIVE_PHOTO }

    @Volatile var subIndex: Int = 1
    @Volatile var subTotal: Int = 1
    @Volatile var bytesDone: Long = 0L
    @Volatile var bytesTotal: Long = 0L
    @Volatile var saved: List<SavedFile> = emptyList()
    @Volatile var error: String? = null
    @Volatile var success: Boolean = false

    init {
        when (kind) {
            Kind.IMAGES -> subTotal = maxOf(1, imageUrls.size)
            Kind.LIVE_PHOTO -> subTotal = maxOf(1, livePhotos.size)
            else -> subTotal = 1
        }
    }

    fun withMeta(mediaType: String, cover: String, sourceUrl: String): DownloadTask {
        return DownloadTask(id, kind, title, author, url, imageUrls, livePhotos, mediaType, cover, sourceUrl)
    }

    fun subRatio(): Float {
        if (bytesTotal <= 0) return -1f
        return minOf(1f, bytesDone.toFloat() / bytesTotal.toFloat())
    }

    fun ratio(): Float {
        if (subTotal <= 0) return 0f
        val sub = subRatio().let { if (it < 0f) 0f else it }
        return minOf(1f, (subIndex - 1 + sub) / subTotal.toFloat())
    }

    fun snapshot(): Snapshot = Snapshot(
        id, kind, title, subIndex, subTotal, bytesDone, bytesTotal, success, error, saved
    )

    class Snapshot(
        val id: Int,
        val kind: Kind,
        val title: String,
        val subIndex: Int,
        val subTotal: Int,
        val bytesDone: Long,
        val bytesTotal: Long,
        val success: Boolean,
        val error: String?,
        val saved: List<SavedFile>
    ) {
        fun subProgressText(): String = if (subTotal > 1) "$subIndex/$subTotal" else ""
    }

    companion object {
        fun video(id: Int, url: String, author: String, title: String): DownloadTask =
            DownloadTask(id, Kind.VIDEO, title, author, url, emptyList(), emptyList(), "video", "", "")

        fun images(id: Int, urls: List<String>, author: String, title: String): DownloadTask =
            DownloadTask(id, Kind.IMAGES, title, author, null, urls, emptyList(), "image", "", "")

        fun singleImage(id: Int, url: String, author: String, title: String): DownloadTask =
            DownloadTask(id, Kind.SINGLE_IMAGE, title, author, url, emptyList(), emptyList(), "image", "", "")

        fun music(id: Int, url: String, author: String, title: String): DownloadTask =
            DownloadTask(id, Kind.MUSIC, title, author, url, emptyList(), emptyList(), "music", "", "")

        fun livePhoto(id: Int, items: List<LivePhotoItem>, author: String, title: String): DownloadTask =
            DownloadTask(id, Kind.LIVE_PHOTO, title, author, null, emptyList(), items, "live", "", "")
    }
}

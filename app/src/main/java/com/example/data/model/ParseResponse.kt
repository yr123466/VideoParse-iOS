package com.example.data.model

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class ParseResponse(
    @Json(name = "code") var code: Int = 0,
    @Json(name = "msg") var msg: String? = null,
    @Json(name = "message") var message: String? = null,
    @Json(name = "error") var error: String? = null,
    @Json(name = "platform") var platform: String? = null,
    @Json(name = "data") var data: ParseData? = null,
    @Json(name = "requestId") var requestId: String? = null
) {
    fun errorMessage(): String {
        if (!msg.isNullOrEmpty()) return msg!!
        if (!message.isNullOrEmpty()) return message!!
        if (!error.isNullOrEmpty()) return error!!
        return "解析失败，请检查链接或接口状态"
    }
}

@JsonClass(generateAdapter = true)
data class ParseData(
    @Json(name = "type") var type: String? = "video",
    @Json(name = "title") var title: String? = null,
    @Json(name = "desc") var desc: String? = null,
    @Json(name = "cover") var cover: String? = null,
    @Json(name = "url") var url: String? = null,
    @Json(name = "quality") var quality: String? = null,
    @Json(name = "duration") var duration: Double? = null,
    @Json(name = "size") var size: Long? = null,
    @Json(name = "size_label") var sizeLabel: String? = null,
    @Json(name = "publish_time") var publishTime: String? = null,
    @Json(name = "author") var author: AuthorInfo? = null,
    @Json(name = "music") var music: MusicInfo? = null,
    @Json(name = "urls") var urls: List<String>? = null,
    @Json(name = "images") var images: List<String>? = null,
    @Json(name = "pics") var pics: List<String>? = null,
    @Json(name = "photos") var photos: List<String>? = null,
    @Json(name = "image_list") var imageList: List<String>? = null,
    @Json(name = "img_list") var imgList: List<String>? = null,
    @Json(name = "video_backup") var videoBackup: List<VideoBackupItem>? = null,
    @Json(name = "audio_backup") var audioBackup: List<AudioBackupItem>? = null,
    @Json(name = "live_photo") var livePhoto: List<LivePhotoItem>? = null,
    @Json(name = "extra") var extra: ExtraInfo? = null,
    @Json(name = "label") var label: String? = null,
    @Json(name = "width") var width: Int? = null,
    @Json(name = "height") var height: Int? = null,
    @Json(name = "platform") var platform: String? = null,
    @Json(name = "author_sec_uid") var authorSecUid: String? = null,
    @Json(name = "aweme_id") var awemeId: String? = null
) {
    fun extractAllImages(): List<String> {
        val list = mutableListOf<String>()
        images?.let { list.addAll(it) }
        urls?.let { list.addAll(it) }
        pics?.let { list.addAll(it) }
        photos?.let { list.addAll(it) }
        imageList?.let { list.addAll(it) }
        imgList?.let { list.addAll(it) }
        livePhoto?.mapNotNull { it.image }?.let { list.addAll(it) }
        val filtered = list.map { it.trim() }.filter { it.startsWith("http") }.distinct()
        if (filtered.isEmpty() && !cover.isNullOrBlank() && cover!!.startsWith("http") && url.isNullOrBlank()) {
            return listOf(cover!!)
        }
        return filtered
    }

    fun extractAudioUrl(): String? {
        if (!music?.url.isNullOrBlank()) return music?.url
        val backup = audioBackup?.firstOrNull()?.url
        if (!backup.isNullOrBlank()) return backup
        return null
    }

    fun getEffectiveMusic(): MusicInfo? {
        if (music != null && !music?.url.isNullOrBlank()) return music
        val backup = audioBackup?.firstOrNull()?.url
        if (!backup.isNullOrBlank()) {
            return MusicInfo(
                title = title?.let { "$it (原声音频)" } ?: "背景原声音频",
                author = author?.name ?: "佚名",
                url = backup,
                cover = cover
            )
        }
        return null
    }

    fun captionText(): String {
        if (!desc.isNullOrBlank()) return desc!!.trim()
        if (!title.isNullOrBlank()) return title!!.trim()
        return ""
    }

    fun displayTitle(): String {
        if (!title.isNullOrBlank()) return title!!.trim()
        if (!desc.isNullOrBlank()) return desc!!.trim()
        return ""
    }

    fun authorName(): String = author?.name ?: ""

    fun authorId(): String {
        if (!author?.id.isNullOrBlank()) return author!!.id ?: ""
        return ""
    }

    fun authorAvatar(): String = author?.avatar ?: ""

    fun likeCount(): String {
        val count = extra?.statistics?.diggCount ?: extra?.statistics?.likeCount
        return count?.toString() ?: "0"
    }

    fun timestamp(): Long {
        val t = extra?.createTime
        if (t != null && t > 0) return t
        return publishTime?.toLongOrNull() ?: 0L
    }

    fun isImageGallery(): Boolean {
        return type == "image" || type == "live" ||
            (extractAllImages().isNotEmpty() && url.isNullOrEmpty())
    }

    fun isLiveType(): Boolean = type == "live"

    fun isLivePhotoGallery(): Boolean {
        if ((type == "image" || type == "live") && !livePhoto.isNullOrEmpty()) return true
        return livePhoto?.any { !it.video.isNullOrEmpty() } == true
    }

    fun hasVideo(): Boolean {
        if (!url.isNullOrEmpty()) return true
        return !videoBackup.isNullOrEmpty()
    }

    fun imageCount(): Int = extractAllImages().size

    data class VideoEntry(
        val label: String,
        val url: String,
        val size: Long? = null,
        val format: String? = null,
        val resolution: String? = null,
        val bitRate: Long? = null
    )

    fun allVideoEntries(): List<VideoEntry> {
        val entries = mutableListOf<VideoEntry>()
        videoBackup?.forEachIndexed { index, item ->
            if (item.url.isNullOrEmpty()) return@forEachIndexed
            val label = item.quality?.takeIf { it.isNotEmpty() }
                ?: item.label?.takeIf { it.isNotEmpty() }
                ?: "视频 ${index + 1}"
            entries.add(VideoEntry(label, item.url!!, item.size, item.format, item.resolution, item.bitRate))
        }
        if (!url.isNullOrEmpty()) {
            entries.add(0, VideoEntry("默认视频", url!!))
        }
        val seen = HashSet<String>()
        return entries.filter { seen.add(it.url) }
    }

    fun stableKey(index: Int): String {
        if (!awemeId.isNullOrBlank()) return awemeId!!
        if (!url.isNullOrBlank()) return url!!
        return "idx-$index"
    }
}

@JsonClass(generateAdapter = true)
data class AuthorInfo(
    @Json(name = "name") var name: String? = null,
    @Json(name = "id") var id: String? = null,
    @Json(name = "avatar") var avatar: String? = null
)

@JsonClass(generateAdapter = true)
data class MusicInfo(
    @Json(name = "title") var title: String? = null,
    @Json(name = "author") var author: String? = null,
    @Json(name = "url") var url: String? = null,
    @Json(name = "cover") var cover: String? = null,
    @Json(name = "avatar") var avatar: String? = null
) {
    fun coverUrl(): String = cover?.takeIf { it.isNotEmpty() } ?: avatar ?: ""
    fun displayTitle(): String = title?.takeIf { it.isNotEmpty() } ?: author ?: ""
    fun playUrl(): String = url ?: ""
}

@JsonClass(generateAdapter = true)
data class VideoBackupItem(
    @Json(name = "label") var label: String? = null,
    @Json(name = "quality") var quality: String? = null,
    @Json(name = "url") var url: String? = null,
    @Json(name = "size_label") var sizeLabel: String? = null,
    @Json(name = "size") var size: Long? = null,
    @Json(name = "format") var format: String? = null,
    @Json(name = "codec") var codec: String? = null,
    @Json(name = "bit_rate") var bitRate: Long? = null,
    @Json(name = "width") var width: Int? = null,
    @Json(name = "height") var height: Int? = null,
    @Json(name = "resolution") var resolution: String? = null
)

@JsonClass(generateAdapter = true)
data class AudioBackupItem(
    @Json(name = "label") var label: String? = null,
    @Json(name = "quality") var quality: String? = null,
    @Json(name = "url") var url: String? = null,
    @Json(name = "format") var format: String? = null,
    @Json(name = "codec") var codec: String? = null,
    @Json(name = "bit_rate") var bitRate: Long? = null
)

@JsonClass(generateAdapter = true)
data class ExtraInfo(
    @Json(name = "statistics") var statistics: StatisticsInfo? = null,
    @Json(name = "share_url") var shareUrl: String? = null,
    @Json(name = "aweme_id") var awemeId: String? = null,
    @Json(name = "sec_item_id") var secItemId: String? = null,
    @Json(name = "create_time") var createTime: Long? = null,
    @Json(name = "duration_ms") var durationMs: Long? = null,
    @Json(name = "region") var region: String? = null,
    @Json(name = "author_extra") var authorExtra: AuthorExtra? = null
)

@JsonClass(generateAdapter = true)
data class StatisticsInfo(
    @Json(name = "digg_count") var diggCount: Long? = null,
    @Json(name = "like_count") var likeCount: Long? = null,
    @Json(name = "comment_count") var commentCount: Long? = null,
    @Json(name = "collect_count") var collectCount: Long? = null,
    @Json(name = "share_count") var shareCount: Long? = null,
    @Json(name = "play_count") var playCount: Long? = null,
    @Json(name = "admire_count") var admireCount: Long? = null
)

@JsonClass(generateAdapter = true)
data class AuthorExtra(
    @Json(name = "uid") var uid: String? = null,
    @Json(name = "sec_uid") var secUid: String? = null,
    @Json(name = "unique_id") var uniqueId: String? = null,
    @Json(name = "short_id") var shortId: String? = null,
    @Json(name = "follower_count") var followerCount: Long? = null
)

@JsonClass(generateAdapter = true)
data class LivePhotoItem(
    @Json(name = "image") var image: String? = null,
    @Json(name = "video") var video: String? = null
)

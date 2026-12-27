package com.example.data.remote

import com.example.data.model.LivePhotoItem
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

/**
 * BugPk-Api 公开网关统一返回结构。
 * 成功：{"code":200,"msg":"解析成功","platform":"douyin","data":{...}}
 * 失败：{"code":-1,"data":null,"error":"原因","message":"提示"}
 */
@JsonClass(generateAdapter = true)
data class BugpkResponse(
    @Json(name = "code") val code: Int = -1,
    @Json(name = "msg") val msg: String? = null,
    @Json(name = "message") val message: String? = null,
    @Json(name = "error") val error: String? = null,
    @Json(name = "platform") val platform: String? = null,
    @Json(name = "data") val data: BugpkData? = null
) {
    fun isSuccess(): Boolean = code == 200 && data != null

    fun errorMessage(): String {
        if (!msg.isNullOrEmpty()) return msg
        if (!message.isNullOrEmpty()) return message
        if (!error.isNullOrEmpty()) return error
        return "解析失败"
    }
}

@JsonClass(generateAdapter = true)
data class BugpkData(
    @Json(name = "type") val type: String? = null,
    @Json(name = "title") val title: String? = null,
    @Json(name = "desc") val desc: String? = null,
    @Json(name = "author") val author: BugpkAuthor? = null,
    @Json(name = "cover") val cover: String? = null,
    @Json(name = "url") val url: String? = null,
    @Json(name = "quality") val quality: String? = null,
    @Json(name = "duration") val duration: Double? = null,
    @Json(name = "size") val size: Long? = null,
    @Json(name = "size_label") val sizeLabel: String? = null,
    @Json(name = "create_time") val createTime: Long? = null,
    @Json(name = "publish_time") val publishTime: String? = null,
    @Json(name = "urls") val urls: List<String>? = null,
    @Json(name = "images") val images: List<LivePhotoItem>? = null,
    @Json(name = "live_photo") val livePhoto: List<LivePhotoItem>? = null,
    @Json(name = "music") val music: BugpkMusic? = null,
    @Json(name = "extra") val extra: BugpkExtra? = null,
    @Json(name = "video_backup") val videoBackup: List<BugpkBackup>? = null,
    @Json(name = "bit_rate") val bitRate: Long? = null
)

@JsonClass(generateAdapter = true)
data class BugpkAuthor(
    @Json(name = "name") val name: String? = null,
    @Json(name = "id") val id: String? = null,
    @Json(name = "avatar") val avatar: String? = null
)

@JsonClass(generateAdapter = true)
data class BugpkMusic(
    @Json(name = "title") val title: String? = null,
    @Json(name = "author") val author: String? = null,
    @Json(name = "url") val url: String? = null,
    @Json(name = "cover") val cover: String? = null
)

@JsonClass(generateAdapter = true)
data class BugpkExtra(
    @Json(name = "aweme_id") val awemeId: String? = null,
    @Json(name = "sec_item_id") val secItemId: String? = null,
    @Json(name = "create_time") val createTime: Long? = null,
    @Json(name = "duration_ms") val durationMs: Long? = null,
    @Json(name = "share_url") val shareUrl: String? = null,
    @Json(name = "region") val region: String? = null,
    @Json(name = "statistics") val statistics: BugpkStatistics? = null,
    @Json(name = "author_extra") val authorExtra: BugpkAuthorExtra? = null
)

@JsonClass(generateAdapter = true)
data class BugpkStatistics(
    @Json(name = "digg_count") val diggCount: Long? = null,
    @Json(name = "comment_count") val commentCount: Long? = null,
    @Json(name = "collect_count") val collectCount: Long? = null,
    @Json(name = "share_count") val shareCount: Long? = null,
    @Json(name = "play_count") val playCount: Long? = null,
    @Json(name = "admire_count") val admireCount: Long? = null
)

@JsonClass(generateAdapter = true)
data class BugpkAuthorExtra(
    @Json(name = "uid") val uid: String? = null,
    @Json(name = "sec_uid") val secUid: String? = null,
    @Json(name = "unique_id") val uniqueId: String? = null,
    @Json(name = "short_id") val shortId: String? = null,
    @Json(name = "follower_count") val followerCount: Long? = null
)

@JsonClass(generateAdapter = true)
data class BugpkBackup(
    @Json(name = "label") val label: String? = null,
    @Json(name = "quality") val quality: String? = null,
    @Json(name = "bit_rate") val bitRate: Long? = null,
    @Json(name = "width") val width: Int? = null,
    @Json(name = "height") val height: Int? = null,
    @Json(name = "size") val size: Long? = null,
    @Json(name = "size_label") val sizeLabel: String? = null,
    @Json(name = "format") val format: String? = null,
    @Json(name = "codec") val codec: String? = null,
    @Json(name = "quality_type") val qualityType: Int? = null,
    @Json(name = "gear_name") val gearName: String? = null,
    @Json(name = "url") val url: String? = null
)

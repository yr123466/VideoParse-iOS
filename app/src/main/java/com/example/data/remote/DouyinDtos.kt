package com.example.data.remote

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class DouyinUrlList(
    @Json(name = "url_list") val urlList: List<String>? = null,
    @Json(name = "width") val width: Int? = null,
    @Json(name = "height") val height: Int? = null,
    @Json(name = "res_enum") val resEnum: Int? = null
)

@JsonClass(generateAdapter = true)
data class AwemeDetail(
    @Json(name = "aweme_id") val awemeId: String? = "",
    @Json(name = "desc") val desc: String? = "",
    @Json(name = "create_time") val createTime: Long? = 0L,
    @Json(name = "media_type") val mediaType: Int? = 1,
    @Json(name = "author") val author: DouyinAuthor? = null,
    @Json(name = "statistics") val statistics: DouyinStatistics? = null,
    @Json(name = "video") val video: DouyinVideo? = null,
    @Json(name = "images") val images: List<DouyinImage>? = null,
    @Json(name = "music") val music: DouyinMusic? = null,
    @Json(name = "cover") val cover: DouyinUrlList? = null
)

@JsonClass(generateAdapter = true)
data class DouyinAuthor(
    @Json(name = "uid") val uid: String? = "",
    @Json(name = "short_id") val shortId: String? = "",
    @Json(name = "unique_id") val uniqueId: String? = "",
    @Json(name = "nickname") val nickname: String? = "",
    @Json(name = "signature") val signature: String? = "",
    @Json(name = "sec_uid") val secUid: String? = "",
    @Json(name = "avatar_thumb") val avatarThumb: DouyinUrlList? = null
)

@JsonClass(generateAdapter = true)
data class DouyinBitRate(
    @Json(name = "bit_rate") val bitRate: Long? = 0L,
    @Json(name = "gear_name") val gearName: String? = "",
    @Json(name = "quality_type") val qualityType: Long? = 0L,
    @Json(name = "format") val format: String? = "",
    @Json(name = "width") val width: Int? = 0,
    @Json(name = "height") val height: Int? = 0,
    @Json(name = "play_addr") val playAddr: DouyinUrlList? = null
)

@JsonClass(generateAdapter = true)
data class DouyinImage(
    @Json(name = "url_list") val urlList: List<String>? = null,
    @Json(name = "download_url_list") val downloadUrlList: List<String>? = null,
    @Json(name = "width") val width: Int? = 0,
    @Json(name = "height") val height: Int? = 0,
    @Json(name = "live_photo_type") val livePhotoType: Int? = null,
    @Json(name = "video") val video: DouyinLivePhotoVideo? = null
)

@JsonClass(generateAdapter = true)
data class DouyinLivePhotoVideo(
    @Json(name = "cover") val cover: DouyinUrlList? = null,
    @Json(name = "duration") val duration: Long? = 0L,
    @Json(name = "play_addr") val playAddr: DouyinUrlList? = null,
    @Json(name = "bit_rate") val bitRate: List<DouyinBitRate>? = null
)

@JsonClass(generateAdapter = true)
data class DouyinMusic(
    @Json(name = "title") val title: String? = "",
    @Json(name = "author") val author: String? = "",
    @Json(name = "id") val id: Long? = null,
    @Json(name = "play_url") val playUrl: DouyinUrlList? = null,
    @Json(name = "cover") val cover: DouyinUrlList? = null,
    @Json(name = "cover_hd") val coverHd: DouyinUrlList? = null
)

@JsonClass(generateAdapter = true)
data class DouyinStatistics(
    @Json(name = "play_count") val playCount: Long? = 0L,
    @Json(name = "digg_count") val diggCount: Long? = 0L,
    @Json(name = "share_count") val shareCount: Long? = 0L,
    @Json(name = "comment_count") val commentCount: Long? = 0L,
    @Json(name = "collect_count") val collectCount: Long? = 0L,
    @Json(name = "admire_count") val admireCount: Long? = 0L
)

@JsonClass(generateAdapter = true)
data class DouyinVideo(
    @Json(name = "duration") val duration: Long? = 0L,
    @Json(name = "width") val width: Int? = 0,
    @Json(name = "height") val height: Int? = 0,
    @Json(name = "cover") val cover: DouyinUrlList? = null,
    @Json(name = "download_addr") val downloadAddr: DouyinUrlList? = null,
    @Json(name = "play_addr") val playAddr: DouyinUrlList? = null,
    @Json(name = "bit_rate") val bitRate: List<DouyinBitRate>? = null
)

@JsonClass(generateAdapter = true)
data class RedirectRequest(
    @Json(name = "url") val url: String? = ""
)

@JsonClass(generateAdapter = true)
data class RedirectData(
    @Json(name = "aweme_id") val awemeId: String? = "",
    @Json(name = "sec_uid") val secUid: String? = "",
    @Json(name = "media_type") val mediaType: String? = "",
    @Json(name = "collection") val collection: String? = "",
    @Json(name = "link_type") val linkType: String? = ""
)

@JsonClass(generateAdapter = true)
data class RedirectResponse(
    @Json(name = "code") val code: Int = 0,
    @Json(name = "msg") val msg: String? = "",
    @Json(name = "data") val data: RedirectData? = null
)

@JsonClass(generateAdapter = true)
data class VideoDetailRequest(
    @Json(name = "aweme_id") val awemeId: String? = "",
    @Json(name = "quality") val quality: Boolean = true
)

@JsonClass(generateAdapter = true)
data class VideoDetailData(
    @Json(name = "aweme_detail") val awemeDetail: AwemeDetail? = null
)

@JsonClass(generateAdapter = true)
data class VideoDetailResponse(
    @Json(name = "code") val code: Int = 0,
    @Json(name = "msg") val msg: String? = "",
    @Json(name = "data") val data: VideoDetailData? = null
)

@JsonClass(generateAdapter = true)
data class UserPostItem(
    @Json(name = "aweme_detail") val awemeDetail: AwemeDetail? = null
)

@JsonClass(generateAdapter = true)
data class UserPostsRequest(
    @Json(name = "sec_id") val secId: String? = "",
    @Json(name = "count") val count: Int = 20,
    @Json(name = "max_cursor") val maxCursor: Long = 0L,
    @Json(name = "min_cursor") val minCursor: Long = 0L
)

@JsonClass(generateAdapter = true)
data class UserPostsData(
    @Json(name = "aweme_list") val awemeList: List<UserPostItem>? = null,
    @Json(name = "has_more") val hasMore: Boolean? = false,
    @Json(name = "max_cursor") val maxCursor: Long? = 0L,
    @Json(name = "min_cursor") val minCursor: Long? = 0L
)

@JsonClass(generateAdapter = true)
data class UserPostsResponse(
    @Json(name = "code") val code: Int = 0,
    @Json(name = "msg") val msg: String? = "",
    @Json(name = "data") val data: UserPostsData? = null
)

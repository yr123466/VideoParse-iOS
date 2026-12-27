package com.example.data.remote

import com.example.data.model.AuthorInfo
import com.example.data.model.AuthorExtra
import com.example.data.model.ExtraInfo
import com.example.data.model.LivePhotoItem
import com.example.data.model.MusicInfo
import com.example.data.model.ParseData
import com.example.data.model.StatisticsInfo
import com.example.data.model.VideoBackupItem
import java.util.Locale

object BugpkMapper {

    fun toParseData(d: BugpkData?, platform: String?): ParseData {
        val v = ParseData()
        if (d == null) return v

        val hasVideo = !d.url.isNullOrEmpty()
        val hasImages = !d.images.isNullOrEmpty()

        v.type = d.type?.takeIf { it.isNotEmpty() }
            ?: (if (hasVideo) "video" else if (hasImages) "image" else "video")

        v.title = firstNonEmpty(d.title, d.desc)
        v.desc = firstNonEmpty(d.desc, d.title)
        v.cover = safe(d.cover)
        v.url = safe(d.url)
        v.platform = platform ?: ""
        v.quality = d.quality
        v.duration = d.duration
        v.size = d.size
        v.sizeLabel = d.sizeLabel
        v.publishTime = d.publishTime

        d.author?.let { a ->
            v.author = AuthorInfo(safe(a.name), safe(a.id), safe(a.avatar))
        }

        val imageList = mutableListOf<String>()
        d.images?.forEach { m ->
            val u = m.image
            if (!u.isNullOrEmpty()) imageList.add(u)
        }
        if (imageList.isNotEmpty()) v.images = imageList

        val livePhotos = mutableListOf<LivePhotoItem>()
        d.livePhoto?.forEach { m ->
            val img = m.image
            val vid = m.video
            if (!img.isNullOrEmpty() && !vid.isNullOrEmpty()) {
                livePhotos.add(LivePhotoItem().apply { image = img; video = vid })
            }
        }
        if (livePhotos.isNotEmpty()) {
            v.livePhoto = livePhotos
            if (imageList.isEmpty()) {
                v.images = livePhotos.mapNotNull { it.image }
            }
        }

        val items = mutableListOf<VideoBackupItem>()
        d.videoBackup?.forEach { b ->
            if (b.url.isNullOrEmpty()) return@forEach
            items.add(
                VideoBackupItem().apply {
                    url = b.url
                    quality = b.quality ?: ""
                    label = b.label ?: quality
                    size = b.size ?: 0L
                    sizeLabel = b.sizeLabel
                    format = b.format?.takeIf { it.isNotEmpty() }
                        ?: (b.codec?.takeIf { it.isNotEmpty() } ?: "mp4")
                    resolution = formatResolution(b.width, b.height)
                    bitRate = b.bitRate ?: 0L
                }
            )
        }
        d.urls?.forEachIndexed { index, u ->
            if (u.isNullOrEmpty()) return@forEachIndexed
            items.add(
                VideoBackupItem().apply {
                    url = u
                    quality = "备用 ${index + 1}"
                    label = quality
                    size = 0L
                    format = "mp4"
                    bitRate = 0L
                }
            )
        }
        if (items.isNotEmpty()) v.videoBackup = items

        d.music?.let { m ->
            v.music = MusicInfo(
                title = safe(m.title),
                author = safe(m.author),
                url = safe(m.url),
                cover = safe(m.cover)
            )
        }

        d.extra?.let { e ->
            val extra = ExtraInfo()
            extra.awemeId = e.awemeId
            extra.secItemId = e.secItemId
            extra.createTime = e.createTime
            extra.durationMs = e.durationMs
            extra.shareUrl = e.shareUrl
            extra.region = e.region
            e.statistics?.let { s ->
                extra.statistics = StatisticsInfo().apply {
                    diggCount = s.diggCount
                    likeCount = s.diggCount
                    commentCount = s.commentCount
                    collectCount = s.collectCount
                    shareCount = s.shareCount
                    playCount = s.playCount
                    admireCount = s.admireCount
                }
            }
            e.authorExtra?.let { a ->
                extra.authorExtra = AuthorExtra().apply {
                    uid = a.uid
                    secUid = a.secUid
                    uniqueId = a.uniqueId
                    shortId = a.shortId
                    followerCount = a.followerCount
                }
            }
            v.extra = extra
            val eAwemeId = e.awemeId
            if (!eAwemeId.isNullOrEmpty()) v.awemeId = eAwemeId
            val eSecUid = e.authorExtra?.secUid
            if (!eSecUid.isNullOrEmpty()) v.authorSecUid = eSecUid
        }
        val extraAwemeId = d.extra?.awemeId
        if (v.awemeId.isNullOrEmpty()) v.awemeId = extraAwemeId
        val extraSecUid = d.extra?.authorExtra?.secUid
        if (v.authorSecUid.isNullOrEmpty()) v.authorSecUid = extraSecUid
        return v
    }

    private fun formatResolution(width: Int?, height: Int?): String? {
        val w = width ?: 0
        val h = height ?: 0
        if (w <= 0 || h <= 0) return null
        return "${w}×$h"
    }

    private fun safe(s: String?): String = s ?: ""

    private fun firstNonEmpty(vararg values: String?): String {
        for (v in values) {
            if (!v.isNullOrBlank()) return v
        }
        return ""
    }
}

object AwemeDetailMapper {

    fun toParseData(d: AwemeDetail?): ParseData {
        val v = ParseData()
        if (d == null) return v
        val isImage = d.mediaType == 2

        var coverUrl = firstUrl(d.video?.cover)
        if (coverUrl.isEmpty()) coverUrl = firstUrl(d.cover)
        val imagesList = d.images
        if (coverUrl.isEmpty() && !imagesList.isNullOrEmpty()) {
            coverUrl = firstUrl(imagesList[0].urlList)
        }

        var downloadUrl = firstUrl(d.video?.downloadAddr)
        if (downloadUrl.isEmpty() && d.video != null) downloadUrl = firstUrl(d.video.playAddr)

        val backupItems = mutableListOf<VideoBackupItem>()
        d.video?.bitRate?.forEach { br ->
            val u = firstUrl(br.playAddr)
            if (u.isEmpty()) return@forEach
            val resText = formatResolution(
                br.width?.takeIf { it > 0 } ?: br.playAddr?.width,
                br.height?.takeIf { it > 0 } ?: br.playAddr?.height
            ).ifEmpty {
                val res = br.playAddr?.resEnum ?: 0
                if (res > 0) "${res}P" else ""
            }
            val bitrate = formatBitrate(br.bitRate)
            val qualityLabel = if (resText.isNotEmpty()) {
                if (bitrate.isEmpty()) resText else "$resText($bitrate)"
            } else {
                br.gearName?.takeIf { it.isNotEmpty() } ?: bitrate
            }
            backupItems.add(
                VideoBackupItem().apply {
                    url = u
                    quality = qualityLabel
                    label = qualityLabel
                    size = 0L
                    format = br.format?.takeIf { it.isNotEmpty() } ?: "mp4"
                    resolution = resText.takeIf { it.isNotEmpty() }
                    bitRate = br.bitRate
                }
            )
        }
        if (backupItems.isNotEmpty()) v.videoBackup = backupItems

        val livePhotos = mutableListOf<LivePhotoItem>()
        d.images?.forEach { img ->
            val imageUrl = firstUrl(img.urlList)
            if (imageUrl.isEmpty()) return@forEach
            val liveVideoUrl = firstUrl(img.video?.bitRate?.firstOrNull()?.playAddr)
                .ifEmpty { firstUrl(img.video?.playAddr) }
            if (liveVideoUrl.isNotEmpty()) {
                livePhotos.add(LivePhotoItem().apply { image = imageUrl; video = liveVideoUrl })
            }
        }

        v.type = if (isImage) "image" else "video"
        v.title = d.desc.orEmpty()
        v.desc = d.desc.orEmpty()
        d.author?.let { a ->
            v.author = AuthorInfo(
                name = a.nickname.orEmpty(),
                id = a.uid?.takeIf { it.isNotEmpty() }
                    ?: a.uniqueId?.takeIf { it.isNotEmpty() }
                    ?: a.shortId?.takeIf { it.isNotEmpty() }
                    ?: "",
                avatar = firstUrl(a.avatarThumb)
            )
        }
        v.cover = coverUrl
        v.url = downloadUrl
        d.images?.let { imgs ->
            val images = mutableListOf<String>()
            imgs.forEach { img ->
                val u = firstUrl(img.urlList)
                if (u.isNotEmpty()) images.add(u)
            }
            v.images = images
        }
        v.platform = "douyin"
        d.music?.let { m ->
            var cover = firstUrl(m.coverHd)
            if (cover.isEmpty()) cover = firstUrl(m.cover)
            v.music = MusicInfo(
                title = m.title.orEmpty(),
                author = m.author.orEmpty(),
                url = firstUrl(m.playUrl),
                cover = cover
            )
        }
        val digg = d.statistics?.diggCount ?: 0L
        v.extra = ExtraInfo().apply {
            statistics = StatisticsInfo().apply {
                diggCount = digg
                likeCount = digg
            }
            createTime = d.createTime
        }
        d.author?.let { a ->
            if (!a.secUid.isNullOrEmpty()) v.authorSecUid = a.secUid
        }
        if (!d.awemeId.isNullOrEmpty()) v.awemeId = d.awemeId
        if (livePhotos.isNotEmpty()) v.livePhoto = livePhotos
        return v
    }

    private fun firstUrl(list: DouyinUrlList?): String {
        val urls = list?.urlList ?: return ""
        return urls.firstOrNull { !it.isBlank() } ?: ""
    }

    private fun firstUrl(urls: List<String>?): String {
        if (urls == null) return ""
        return urls.firstOrNull { !it.isBlank() } ?: ""
    }

    private fun formatResolution(width: Int?, height: Int?): String {
        val w = width ?: 0
        val h = height ?: 0
        if (w <= 0 || h <= 0) return ""
        return "${w}×$h"
    }

    private fun formatBitrate(bitRate: Long?): String {
        val b = bitRate ?: 0L
        if (b <= 0L) return ""
        if (b >= 1_000_000) return String.format(Locale.US, "%.1fMbps", b / 1_000_000.0)
        if (b >= 1_000) return String.format(Locale.US, "%.0fKbps", b / 1_000.0)
        return "${b}bps"
    }
}

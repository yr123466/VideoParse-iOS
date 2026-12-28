package com.example.data.repository

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import com.example.data.local.AppDatabase
import com.example.data.local.ParseHistoryEntity
import com.example.data.model.AppUpdateInfo
import com.example.data.model.ParseData
import com.example.data.model.ParseResponse
import com.example.data.remote.OpenMedia
import com.example.data.remote.ApiClient
import com.example.data.remote.AwemeDetailMapper
import com.example.data.remote.BugpkClient
import com.example.data.remote.BugpkMapper
import com.example.data.remote.RedirectRequest
import com.example.data.remote.UserPostsRequest
import com.example.data.remote.VideoDetailRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.regex.Pattern
import kotlinx.coroutines.ensureActive

class VideoParseRepository(private val context: Context) {

    private val dao = AppDatabase.getDatabase(context).parseHistoryDao()

    companion object {
        const val SPONSOR_URL = "https://zs.69yr.cn"
        const val UPDATE_CHECK_URL = "https://raw.githubusercontent.com/yr123466/JSON/refs/heads/main/bugpkmini.json"
        const val FEEDBACK_EMAIL = "3176210846@qq.com"

    }

    fun getApiKey(): String {
        val customKey = AppPreferences.getCustomApiKey()
        return if (!customKey.isNullOrBlank()) customKey else AppPreferences.getBugpkApiKey()
    }

    fun hasCustomApiKey(): Boolean = AppPreferences.hasCustomApiKey()

    fun getCustomApiKeyForDisplay(): String = AppPreferences.getCustomApiKey() ?: ""

    fun setCustomApiKey(key: String) = AppPreferences.setCustomApiKey(key)

    fun resetApiKey() = AppPreferences.resetApiKey()

    fun isDisclaimerAccepted(): Boolean = AppPreferences.isDisclaimerAccepted()
    fun setDisclaimerAccepted(accepted: Boolean) = AppPreferences.setDisclaimerAccepted(accepted)

    fun isAutoParseClipboard(): Boolean = AppPreferences.isAutoParseClipboard()
    fun setAutoParseClipboard(enabled: Boolean) = AppPreferences.setAutoParseClipboard(enabled)

    fun isPreferHighQuality(): Boolean = AppPreferences.isPreferHighQuality()
    fun setPreferHighQuality(enabled: Boolean) = AppPreferences.setPreferHighQuality(enabled)

    fun getCustomSaveDirUri(): String? = AppPreferences.getCustomSaveDirUri()
    fun getCustomSaveDirName(): String = AppPreferences.getCustomSaveDirName()
    fun setCustomSaveDir(uriStr: String, displayName: String) = AppPreferences.setCustomSaveDir(uriStr, displayName)
    fun resetCustomSaveDir() = AppPreferences.resetCustomSaveDir()

    private val downloadOkHttpClient: okhttp3.OkHttpClient by lazy {
        com.example.data.remote.NetHeaders.downloadClient
    }

    suspend fun writeStreamToUri(sourceUrl: String, targetUri: Uri): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val request = okhttp3.Request.Builder().url(sourceUrl).build()
            downloadOkHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) throw IOException("下载失败 HTTP ${response.code}")
                val body = response.body ?: throw IOException("响应内容为空")
                context.contentResolver.openOutputStream(targetUri)?.use { output ->
                    body.byteStream().copyTo(output)
                } ?: throw IOException("无法写入目标位置")
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun downloadToConfiguredDir(
        sourceUrl: String,
        filename: String,
        mimeType: String
    ): Result<String> = withContext(Dispatchers.IO) {
        val customUriStr = getCustomSaveDirUri()
        if (customUriStr.isNullOrBlank()) {
            return@withContext Result.failure(IllegalStateException("未配置自定义目录"))
        }
        try {
            val treeUri = Uri.parse(customUriStr)
            val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(
                treeUri,
                DocumentsContract.getTreeDocumentId(treeUri)
            )
            val docUri = DocumentsContract.createDocument(
                context.contentResolver,
                parentDocUri,
                mimeType,
                filename
            ) ?: throw IOException("无法在所选目录中创建文件")
            writeStreamToUri(sourceUrl, docUri).getOrThrow()
            Result.success("已成功保存至自定义目录：${getCustomSaveDirName()}")
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun downloadBatchImages(
        images: List<String>,
        baseTitle: String
    ): Result<Int> = withContext(Dispatchers.IO) {
        val customUriStr = getCustomSaveDirUri()
        if (customUriStr.isNullOrBlank()) {
            return@withContext Result.failure(IllegalStateException("未配置自定义目录"))
        }
        try {
            val treeUri = Uri.parse(customUriStr)
            val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(
                treeUri,
                DocumentsContract.getTreeDocumentId(treeUri)
            )
            var successCount = 0
            val timestamp = System.currentTimeMillis()
            for ((index, imgUrl) in images.withIndex()) {
                try {
                    val fileName = "${baseTitle}_${index + 1}_$timestamp.jpg"
                    val docUri = DocumentsContract.createDocument(
                        context.contentResolver,
                        parentDocUri,
                        "image/jpeg",
                        fileName
                    ) ?: continue
                    writeStreamToUri(imgUrl, docUri).getOrThrow()
                    successCount++
                } catch (_: Exception) {
                }
            }
            if (successCount > 0) {
                Result.success(successCount)
            } else {
                Result.failure(IOException("未能写入自定义目录，请检查文件夹读写授权"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun fetchUserPosts(
        secId: String,
        maxCursor: Long,
        count: Int = 20
    ): Result<Pair<List<ParseData>, Pair<Boolean, Long>>> = withContext(Dispatchers.IO) {
        val request = UserPostsRequest(secId = secId, count = count, maxCursor = maxCursor)
        var lastError = "作品列表获取失败"
        try {
            for (api in userPostApisInOrder()) {
                try {
                    val resp = api.userPosts(request).execute()
                    val body = resp.body()
                    if (body == null) {
                        lastError = "作品列表获取失败：HTTP ${resp.code()}"
                        continue
                    }
                    if (body.code != 200) {
                        lastError = body.msg?.takeIf { it.isNotEmpty() } ?: "作品列表获取失败"
                        continue
                    }
                    val items = mutableListOf<ParseData>()
                    body.data?.awemeList?.forEach { item ->
                        item.awemeDetail?.let { items.add(AwemeDetailMapper.toParseData(it)) }
                    }
                    val seen = HashSet<String>()
                    val dedup = items.filter { v ->
                        val key = v.awemeId?.takeIf { it.isNotBlank() } ?: v.stableKey(-1)
                        seen.add(key)
                    }
                    val hasMore = body.data?.hasMore == true
                    val cursor = body.data?.maxCursor ?: 0L
                    return@withContext Result.success(Pair(dedup, Pair(hasMore, cursor)))
                } catch (e: IOException) {
                    lastError = e.message ?: "作品列表获取失败"
                }
            }
        } catch (e: Exception) {
            lastError = e.message ?: "作品列表获取失败"
        }
        Result.failure(Exception(OpenMedia.safeMessage(lastError,"作品列表获取失败")))
    }

    private fun userPostApisInOrder(): List<com.example.data.remote.DouyinApi> {
        val preferred = ApiClient.videoApiById(AppPreferences.getApiSelection())
        val list = mutableListOf(preferred)
        ApiClient.nodes.forEach { node ->
            if (node.api !== preferred) list.add(node.api)
        }
        return list
    }

    fun buildAwemeUrl(awemeId: String): String = "https://www.douyin.com/video/$awemeId"

    fun extractUrl(text: String): String = com.example.data.remote.ShareLink.first(text).orEmpty()

    suspend fun parseVideo(input: String, backupOnly: Boolean = false): Result<ParseResponse> = withContext(Dispatchers.IO) {
        try {
            val extracted = extractUrl(input)
            if (extracted.isBlank() || !extracted.startsWith("http")) {
                return@withContext Result.failure(IllegalArgumentException("没有找到作品链接，请重新粘贴"))
            }

            val engine = AppPreferences.getParseEngine()
            val backup = OpenMedia.route(extracted)
            val response = if (backupOnly) {
                requireNotNull(backup) { "这条链接暂时没有备用线路" }.fetch(context)
            } else if (backup != null && getApiKey().isBlank()) {
                backup.fetch(context)
            } else if (backup != null) OpenMedia.resolve(
                { parseByGateway(extracted, BugpkClient.API_SVPARSE) },
                { backup.fetch(context) }
            ) else when (engine) {
                AppPreferences.ENGINE_SELF -> parseBySelfHosted(extracted)
                else -> parseByGateway(extracted, if (engine == AppPreferences.ENGINE_DYJX) BugpkClient.API_DYJX else BugpkClient.API_SVPARSE)
            }

            val data = response.data ?: return@withContext Result.failure(Exception("解析结果为空"))
            kotlinx.coroutines.currentCoroutineContext().ensureActive()
            saveToHistory(response, extracted, data)
            Result.success(response)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            if (e is OpenMedia.Restricted) Result.failure(e)
            else Result.failure(IOException(OpenMedia.safeMessage(e.message, "解析失败，请检查链接或网络")))
        }
    }

    private fun parseByGateway(url: String, apiCode: String): ParseResponse {
        val remote = BugpkClient.parse(url, apiCode)
        if (!remote.isSuccess()) {
            if (OpenMedia.accessRestricted(remote.errorMessage()) || remote.code in setOf(401, 402, 403, 429, 451))
                throw OpenMedia.Restricted()
            throw Exception(remote.errorMessage())
        }
        val data = BugpkMapper.toParseData(remote.data, remote.platform)
        if (!data.hasVideo() && data.imageCount() == 0) {
            throw Exception("没有解析到可下载的内容，换个链接或换个接口试试")
        }
        return ParseResponse().apply {
            code = 200
            msg = "解析成功"
            this.data = data
            platform = data.platform
        }
    }

    private fun parseBySelfHosted(url: String): ParseResponse {
        val awemeId = resolveAwemeId(url)
        val detail = fetchDetail(awemeId)
        if (detail.code != 200) {
            throw Exception(detail.msg?.takeIf { it.isNotEmpty() } ?: "作品详情获取失败")
        }
        val awemeDetail = detail.data?.awemeDetail ?: throw Exception("作品详情为空")
        return ParseResponse().apply {
            code = 200
            msg = "解析成功"
            data = AwemeDetailMapper.toParseData(awemeDetail)
            platform = "douyin"
        }
    }

    private fun resolveAwemeId(url: String): String {
        extractAwemeId(url)?.let { return it }
        val response = ApiClient.redirectApi.redirect(RedirectRequest(url)).execute()
        val body = response.body() ?: throw IOException("短链接解析失败：HTTP ${response.code()}")
        if (body.code != 200) {
            throw IOException(body.msg?.takeIf { it.isNotEmpty() } ?: "短链接解析失败")
        }
        val awemeId = body.data?.awemeId
        if (awemeId.isNullOrEmpty()) throw IOException("未获取到 aweme_id")
        return awemeId
    }

    private fun fetchDetail(awemeId: String): com.example.data.remote.VideoDetailResponse {
        val api = currentVideoApi()
        val response = api.videoDetail(VideoDetailRequest(awemeId, true)).execute()
        return response.body() ?: throw IOException("作品详情获取失败：HTTP ${response.code()}")
    }

    private fun currentVideoApi(): com.example.data.remote.DouyinApi {
        val pinned = AppPreferences.getNodePinned()
        if (pinned >= 0) return ApiClient.videoApiById(pinned)
        if (AppPreferences.isAutoPickFastest()) {
            val result = ApiClient.pingAllNodes()
            var bestId = -1
            var bestMs = Int.MAX_VALUE
            for ((id, ms) in result) {
                AppPreferences.setNodeLatency(id, ms)
                if (ms > 0 && ms < bestMs) {
                    bestMs = ms
                    bestId = id
                }
            }
            if (bestId >= 0) return ApiClient.videoApiById(bestId)
        }
        return ApiClient.videoApiById(AppPreferences.getApiSelection())
    }

    private fun extractAwemeId(url: String): String? {
        var m = Pattern.compile("(?:video|note)/(\\d+)").matcher(url)
        if (m.find()) return m.group(1)
        m = Pattern.compile("(?:aweme_id|modal_id|item_id)=(\\d+)").matcher(url)
        if (m.find()) return m.group(1)
        return null
    }

    suspend fun testApiKey(key: String): Result<String> = withContext(Dispatchers.IO) {
        try {
            val apiCode = if (AppPreferences.getParseEngine() == AppPreferences.ENGINE_DYJX) {
                BugpkClient.API_DYJX
            } else {
                BugpkClient.API_SVPARSE
            }
            val remote = BugpkClient.testConnection(key, apiCode)
            if (remote.code == 200 || remote.isSuccess()) {
                val msg = remote.msg?.takeIf { it.isNotEmpty() } ?: "解析成功"
                Result.success(OpenMedia.safeMessage("密钥可用，$msg", "密钥可用"))
            } else {
                Result.failure(Exception(OpenMedia.safeMessage(remote.errorMessage(), "综合接口暂不可用")))
            }
        } catch (e: Exception) {
            Result.failure(Exception(OpenMedia.safeMessage(e.message, "连接失败")))
        }
    }

    internal suspend fun saveToHistory(response: ParseResponse, sourceUrl: String, data: ParseData) {
        try {
            val liveVideo = data.livePhoto?.firstOrNull()?.video
            val effectiveVideoUrl = data.url ?: liveVideo ?: ""
            val allImages = data.extractAllImages()
            val hasImages = allImages.isNotEmpty()
            val isImagePost = hasImages && (effectiveVideoUrl.isBlank() || data.type == "image" || data.type == "live" || allImages.size > 1)

            val entity = ParseHistoryEntity(
                originalInput = sourceUrl,
                targetUrl = sourceUrl,
                title = data.title?.takeIf { it.isNotBlank() } ?: data.desc?.takeIf { it.isNotBlank() } ?: "未命名作品",
                desc = data.desc ?: "",
                coverUrl = data.cover ?: allImages.firstOrNull() ?: "",
                videoUrl = effectiveVideoUrl,
                audioUrl = data.extractAudioUrl() ?: data.music?.url ?: "",
                authorName = data.author?.name ?: "佚名",
                authorAvatar = data.author?.avatar ?: "",
                platform = response.platform ?: data.platform ?: detectPlatform(sourceUrl),
                mediaType = when {
                    data.isLivePhotoGallery() -> "live"
                    isImagePost || hasImages -> "image"
                    data.type == "audio" || (effectiveVideoUrl.isBlank() && !data.extractAudioUrl().isNullOrBlank()) -> "audio"
                    else -> "video"
                },
                duration = data.duration ?: 0.0,
                sizeLabel = data.sizeLabel ?: "",
                quality = data.quality ?: data.label ?: "原画",
                imagesJson = allImages.joinToString(","),
                isFavorite = false,
                timestamp = System.currentTimeMillis()
            )
            dao.insert(entity)
        } catch (_: Exception) {
        }
    }

    private fun detectPlatform(url: String): String {
        val lower = url.lowercase()
        return when {
            OpenMedia.route(url)?.channel == "twitter" -> "twitter"
            "douyin" in lower || "iesdouyin" in lower -> "douyin"
            "kuaishou" in lower || "kwai" in lower -> "kuaishou"
            "bilibili" in lower || "b23.tv" in lower -> "bilibili"
            "xiaohongshu" in lower || "xhslink" in lower -> "xiaohongshu"
            "weixin" in lower || "wechat" in lower || "finder" in lower -> "wx_channels"
            "weishi" in lower -> "weishi"
            "tiktok" in lower -> "tiktok"
            "youtube" in lower || "youtu.be" in lower -> "youtube"
            "weibo" in lower -> "weibo"
            "ixigua" in lower -> "xigua"
            "pipix" in lower -> "pipixia"
            "zhihu" in lower -> "zhihu"
            else -> "other"
        }
    }

    suspend fun checkApiStatus(): Result<Pair<Long, String>> = withContext(Dispatchers.IO) {
        val start = System.currentTimeMillis()
        try {
            val body = com.example.data.MiscApiClient.service.checkApiStatus()
            val latency = System.currentTimeMillis() - start
            Result.success(Pair(latency, body.string()))
        } catch (e: Exception) {
            val latency = System.currentTimeMillis() - start
            Result.failure(Exception("连接超时或失败 (${latency}ms): ${e.localizedMessage}"))
        }
    }

    suspend fun checkAppUpdate(): Result<AppUpdateInfo> = withContext(Dispatchers.IO) {
        try {
            Result.success(com.example.data.MiscApiClient.service.checkUpdate(UPDATE_CHECK_URL))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun getAllHistory(): Flow<List<ParseHistoryEntity>> = dao.getAllHistory()
    fun getFavorites(): Flow<List<ParseHistoryEntity>> = dao.getFavorites()
    fun searchHistory(query: String): Flow<List<ParseHistoryEntity>> = dao.searchHistory(query)

    suspend fun toggleFavorite(id: Long, current: Boolean) = withContext(Dispatchers.IO) {
        dao.setFavorite(id, !current)
    }

    suspend fun deleteHistory(id: Long) = withContext(Dispatchers.IO) {
        dao.deleteById(id)
    }

    suspend fun saveAudioMaterial(
        title: String,
        author: String,
        audioUrl: String,
        coverUrl: String,
        platform: String,
        originalInput: String
    ): Result<Long> = withContext(Dispatchers.IO) {
        try {
            val entity = ParseHistoryEntity(
                originalInput = originalInput,
                targetUrl = audioUrl,
                title = title.ifBlank { "背景原声音乐" },
                desc = "背景原声音乐 · $author",
                coverUrl = coverUrl,
                videoUrl = "",
                audioUrl = audioUrl,
                authorName = author.ifBlank { "未知作者" },
                authorAvatar = coverUrl,
                platform = platform,
                mediaType = "audio",
                duration = 0.0,
                sizeLabel = "MP3音频",
                quality = "高清音频",
                imagesJson = "",
                isFavorite = false,
                timestamp = System.currentTimeMillis()
            )
            Result.success(dao.insert(entity))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun clearAllHistory() = withContext(Dispatchers.IO) {
        dao.clearAll()
    }
}

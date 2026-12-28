package com.example.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.download.DownloadProgressBus
import com.example.data.download.DownloadProgressState
import com.example.data.download.DownloadService
import com.example.data.download.DownloadStatus
import com.example.data.local.ParseHistoryEntity
import com.example.data.model.AppUpdateInfo
import com.example.data.model.ParseData
import com.example.data.model.ParseResponse
import com.example.data.remote.ApiClient
import com.example.data.repository.AppPreferences
import com.example.data.repository.ServiceLocator
import com.example.data.repository.VideoParseRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import com.example.data.remote.OpenMedia
import com.example.data.model.AuthorInfo
import com.example.data.model.MusicInfo

sealed interface ParseUiState {
    data object Idle : ParseUiState
    data object Loading : ParseUiState
    data class Success(
        val response: ParseResponse,
        val activeVideoUrl: String,
        val activeQualityLabel: String,
        val source: String = "",
        val recordId: Long? = null,
        val fromBackup: Boolean = false
    ) : ParseUiState
    data class Error(val message: String, val invalid: Boolean = false, val restricted: Boolean = false) : ParseUiState
}

sealed interface ApiStatusUiState {
    data object Idle : ApiStatusUiState
    data object Checking : ApiStatusUiState
    data class Success(val latencyMs: Long, val message: String) : ApiStatusUiState
    data class Error(val message: String) : ApiStatusUiState
}

sealed interface UpdateUiState {
    data object Idle : UpdateUiState
    data object Checking : UpdateUiState
    data class Available(val updateInfo: AppUpdateInfo) : UpdateUiState
    data class UpToDate(val message: String) : UpdateUiState
    data class Error(val message: String) : UpdateUiState
}

class VideoParseViewModel(application: Application) : AndroidViewModel(application) {

    private val repository: VideoParseRepository = ServiceLocator.parseRepository()

    private val _inputText = MutableStateFlow("")
    val inputText: StateFlow<String> = _inputText.asStateFlow()

    private val _parseState = MutableStateFlow<ParseUiState>(ParseUiState.Idle)
    val parseState: StateFlow<ParseUiState> = _parseState.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedPlatformFilter = MutableStateFlow<String?>(null)
    val selectedPlatformFilter: StateFlow<String?> = _selectedPlatformFilter.asStateFlow()

    private val _historyTab = MutableStateFlow(0)
    val historyTab: StateFlow<Int> = _historyTab.asStateFlow()

    private val _customApiKey = MutableStateFlow(repository.getCustomApiKeyForDisplay())
    val customApiKey: StateFlow<String> = _customApiKey.asStateFlow()

    private val _hasCustomApiKey = MutableStateFlow(repository.hasCustomApiKey())
    val hasCustomApiKey: StateFlow<Boolean> = _hasCustomApiKey.asStateFlow()

    private val _apiStatusState = MutableStateFlow<ApiStatusUiState>(ApiStatusUiState.Idle)
    val apiStatusState: StateFlow<ApiStatusUiState> = _apiStatusState.asStateFlow()

    private val _autoParseClipboard = MutableStateFlow(repository.isAutoParseClipboard())
    val autoParseClipboard: StateFlow<Boolean> = _autoParseClipboard.asStateFlow()

    private val _detectedClipboardUrl = MutableStateFlow<String?>(null)
    val detectedClipboardUrl: StateFlow<String?> = _detectedClipboardUrl.asStateFlow()

    private val _isDisclaimerAccepted = MutableStateFlow(repository.isDisclaimerAccepted())
    val isDisclaimerAccepted: StateFlow<Boolean> = _isDisclaimerAccepted.asStateFlow()

    private val _showDisclaimerDialog = MutableStateFlow(!repository.isDisclaimerAccepted())
    val showDisclaimerDialog: StateFlow<Boolean> = _showDisclaimerDialog.asStateFlow()

    private val _updateUiState = MutableStateFlow<UpdateUiState>(UpdateUiState.Idle)
    val updateUiState: StateFlow<UpdateUiState> = _updateUiState.asStateFlow()

    private val _showUpdateDialog = MutableStateFlow(false)
    val showUpdateDialog: StateFlow<Boolean> = _showUpdateDialog.asStateFlow()

    private val _currentUpdateInfo = MutableStateFlow<AppUpdateInfo?>(null)
    val currentUpdateInfo: StateFlow<AppUpdateInfo?> = _currentUpdateInfo.asStateFlow()

    // 解析引擎 / 节点设置
    private val _parseEngine = MutableStateFlow(AppPreferences.getParseEngine())
    val parseEngine: StateFlow<Int> = _parseEngine.asStateFlow()

    private val _apiSelection = MutableStateFlow(AppPreferences.getApiSelection())
    val apiSelection: StateFlow<Int> = _apiSelection.asStateFlow()

    private val _autoPickFastest = MutableStateFlow(AppPreferences.isAutoPickFastest())
    val autoPickFastest: StateFlow<Boolean> = _autoPickFastest.asStateFlow()

    private val _nodeLatency = MutableStateFlow<Map<Int, Int>>(emptyMap())
    val nodeLatency: StateFlow<Map<Int, Int>> = _nodeLatency.asStateFlow()

    val allHistory: StateFlow<List<ParseHistoryEntity>> = repository.getAllHistory()
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    val filteredHistory: StateFlow<List<ParseHistoryEntity>> = combine(
        repository.getAllHistory(),
        _searchQuery,
        _historyTab,
        _selectedPlatformFilter
    ) { all, query, tab, platform ->
        all.filter { item ->
            val matchesQuery = query.isBlank() ||
                item.title.contains(query, ignoreCase = true) ||
                item.authorName.contains(query, ignoreCase = true) ||
                item.platform.contains(query, ignoreCase = true)

            val matchesTab = when (tab) {
                1 -> (item.mediaType == "video" || item.videoUrl.isNotBlank()) && !item.isImageMedia() && item.mediaType != "audio"
                2 -> item.isImageMedia() && item.mediaType != "live"
                3 -> item.mediaType == "audio" || (item.audioUrl.isNotBlank() && item.videoUrl.isBlank())
                4 -> item.isFavorite
                5 -> item.mediaType == "live"
                else -> true
            }

            val matchesPlatform = platform == null || item.platform.equals(platform, ignoreCase = true)
            matchesQuery && matchesTab && matchesPlatform
        }
    }.stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    val favoriteCount: StateFlow<Int> = repository.getFavorites()
        .combine(MutableStateFlow(Unit)) { favs, _ -> favs.size }
        .stateIn(viewModelScope, SharingStarted.Lazily, 0)

    private val _downloadState = MutableStateFlow(DownloadProgressState())
    val downloadState: StateFlow<DownloadProgressState> = _downloadState.asStateFlow()

    init {
        if (isDisclaimerAccepted.value) checkAppUpdate(manual = false)
    }

    private var parseJob: Job? = null
    // Preserve rich metadata when reopening a recent item, without persisting temporary CDN links twice.
    private val recent = android.util.LruCache<String, ParseUiState.Success>(12)
    private fun cacheKey(url: String, media: String) = "$url\u0000$media"

    fun closePreview(clear: Boolean = false) {
        parseJob?.cancel()
        _parseState.value = ParseUiState.Idle
        if (clear) _inputText.value = ""
    }

    fun onInputChanged(text: String) {
        if (text != _inputText.value) closePreview()
        _inputText.value = text
    }
    fun clearInput() { closePreview(true) }

    fun pasteText(text: String) {
        onInputChanged(text)
        _detectedClipboardUrl.value = null
    }

    fun setDetectedClipboardUrl(url: String?) { _detectedClipboardUrl.value = url }
    fun dismissClipboardBanner() { _detectedClipboardUrl.value = null }

    fun setSearchQuery(query: String) { _searchQuery.value = query }
    fun setHistoryTab(tab: Int) { _historyTab.value = tab }
    fun setPlatformFilter(platform: String?) { _selectedPlatformFilter.value = platform }

    fun parse(urlOverride: String? = null) = resolve(urlOverride ?: _inputText.value, false)

    private fun resolve(text: String, backupOnly: Boolean) {
        if (!isDisclaimerAccepted.value) {
            openDisclaimerModal()
            return
        }
        parseJob?.cancel()
        val target = repository.extractUrl(text)
        _inputText.value = text
        _detectedClipboardUrl.value = null
        if (target.isBlank()) {
            _parseState.value = ParseUiState.Error("没有找到作品链接，请重新粘贴", invalid = true)
            return
        }
        _parseState.value = ParseUiState.Loading
        parseJob = viewModelScope.launch {
            val result = repository.parseVideo(target, backupOnly)
            ensureActive()
            result.onSuccess { response ->
                present(target, response, fromBackup = backupOnly || response.requestId == OpenMedia.BACKUP_ID)
            }.onFailure { err ->
                _parseState.value = ParseUiState.Error(
                    OpenMedia.safeMessage(err.message, "暂时无法解析，请检查网络或更换链接"),
                    restricted = err is OpenMedia.Restricted
                )
            }
        }
    }

    private fun present(link: String, response: ParseResponse, id: Long? = null, fromBackup: Boolean = false) {
        val data = response.data ?: return
        val video = data.url?.takeIf { it.isNotBlank() } ?: data.livePhoto?.firstOrNull()?.video
            ?: data.videoBackup?.firstOrNull()?.url.orEmpty()
        val quality = data.quality ?: data.videoBackup?.firstOrNull()?.label ?: "原画"
        val state = ParseUiState.Success(response, video, quality, link, id, fromBackup)
        _parseState.value = state
        val key = data.url ?: data.livePhoto?.firstOrNull()?.video ?: data.extractAllImages().firstOrNull().orEmpty()
        recent.put(cacheKey(link, key), state)
    }

    fun importLocal(link: String, response: ParseResponse) {
        val data = response.data ?: return
        parseJob?.cancel()
        _inputText.value = link
        _detectedClipboardUrl.value = null
        present(link, response)
        viewModelScope.launch { repository.saveToHistory(response, link, data) }
    }

    fun previewHistory(item: ParseHistoryEntity) {
        parseJob?.cancel()
        _inputText.value = item.targetUrl
        _detectedClipboardUrl.value = null
        val key = cacheKey(item.targetUrl, item.videoUrl.ifBlank { item.getImageList().firstOrNull().orEmpty() })
        val cached = recent.get(key)
        if (cached != null) {
            _parseState.value = cached.copy(recordId = item.id)
            return
        }
        val data = ParseData(type = item.mediaType, title = item.title, desc = item.desc,
            cover = item.coverUrl.ifBlank { null }, url = item.videoUrl.ifBlank { null },
            images = item.getImageList(), platform = item.platform, quality = item.quality,
            author = AuthorInfo(name = item.authorName, avatar = item.authorAvatar),
            music = item.audioUrl.takeIf { it.isNotBlank() }?.let { MusicInfo(title = item.title, url = it) },
            duration = item.duration, sizeLabel = item.sizeLabel)
        present(item.targetUrl, ParseResponse(code = 200, data = data, platform = item.platform), item.id)
    }

    fun selectQuality(url: String, qualityLabel: String) {
        val current = _parseState.value
        if (current is ParseUiState.Success) {
            _parseState.value = current.copy(
                activeVideoUrl = url,
                activeQualityLabel = qualityLabel
            )
        }
    }

    fun toggleFavorite(id: Long, currentFavorite: Boolean) {
        viewModelScope.launch { repository.toggleFavorite(id, currentFavorite) }
    }

    fun deleteHistory(id: Long) {
        viewModelScope.launch { repository.deleteHistory(id) }
    }

    fun clearAllHistory() {
        viewModelScope.launch { repository.clearAllHistory() }
    }

    fun saveAudioToLibrary(
        title: String,
        author: String,
        audioUrl: String,
        coverUrl: String,
        platform: String,
        originalInput: String
    ) {
        viewModelScope.launch {
            repository.saveAudioMaterial(
                title = title,
                author = author,
                audioUrl = audioUrl,
                coverUrl = coverUrl,
                platform = platform,
                originalInput = originalInput
            )
        }
    }

    fun reparseFromHistory(item: ParseHistoryEntity) {
        _inputText.value = item.targetUrl
        parse(item.targetUrl)
    }

    fun fillSampleUrl(url: String) {
        _inputText.value = url
        parse(url)
    }

    fun saveCustomApiKey(key: String) {
        repository.setCustomApiKey(key)
        _customApiKey.value = repository.getCustomApiKeyForDisplay()
        _hasCustomApiKey.value = repository.hasCustomApiKey()
    }

    fun resetToBuiltInKey() {
        repository.resetApiKey()
        _customApiKey.value = repository.getCustomApiKeyForDisplay()
        _hasCustomApiKey.value = repository.hasCustomApiKey()
    }

    fun toggleAutoParseClipboard(enabled: Boolean) {
        repository.setAutoParseClipboard(enabled)
        _autoParseClipboard.value = enabled
    }

    fun acceptDisclaimer() {
        val first = !isDisclaimerAccepted.value
        repository.setDisclaimerAccepted(true)
        _isDisclaimerAccepted.value = true
        _showDisclaimerDialog.value = false
        if (first) checkAppUpdate(manual = false)
    }

    fun openDisclaimerModal() { _showDisclaimerDialog.value = true }

    fun dismissDisclaimerModal() {
        if (_isDisclaimerAccepted.value) _showDisclaimerDialog.value = false
    }

    fun testApiConnection() {
        viewModelScope.launch {
            _apiStatusState.value = ApiStatusUiState.Checking
            val result = repository.checkApiStatus()
            result.onSuccess { (latency, _) ->
                _apiStatusState.value = ApiStatusUiState.Success(
                    latencyMs = latency,
                    message = "接口连接正常，响应延迟 ${latency}ms"
                )
            }.onFailure { err ->
                _apiStatusState.value = ApiStatusUiState.Error(err.message ?: "连接失败")
            }
        }
    }

    fun checkAppUpdate(manual: Boolean = false) {
        viewModelScope.launch {
            if (manual) _updateUiState.value = UpdateUiState.Checking
            val result = repository.checkAppUpdate()
            result.onSuccess { info ->
                val isNew = isNewerVersion(info.version, info.versionCode)
                if (isNew) {
                    _currentUpdateInfo.value = info
                    _updateUiState.value = UpdateUiState.Available(info)
                    _showUpdateDialog.value = true
                } else {
                    if (manual) {
                        _updateUiState.value = UpdateUiState.UpToDate("当前已是最新版本 (v${info.version ?: "1.0.0"})")
                    } else {
                        _updateUiState.value = UpdateUiState.Idle
                    }
                }
            }.onFailure { err ->
                if (manual) {
                    _updateUiState.value = UpdateUiState.Error("检查更新失败: ${err.message}")
                }
            }
        }
    }

    private fun isNewerVersion(serverVersion: String?, serverCode: Int?): Boolean {
        val currentCode = com.example.BuildConfig.VERSION_CODE
        val currentVersion = com.example.BuildConfig.VERSION_NAME
        if ((serverCode ?: 1) > currentCode) return true
        if (serverVersion.isNullOrBlank()) return false

        val sParts = serverVersion.split(".").mapNotNull { it.toIntOrNull() }
        val cParts = currentVersion.split(".").mapNotNull { it.toIntOrNull() }
        val maxLen = maxOf(sParts.size, cParts.size)
        for (i in 0 until maxLen) {
            val s = sParts.getOrElse(i) { 0 }
            val c = cParts.getOrElse(i) { 0 }
            if (s > c) return true
            if (s < c) return false
        }
        return false
    }

    fun dismissUpdateDialog() { _showUpdateDialog.value = false }

    val feedbackEmail: String = VideoParseRepository.FEEDBACK_EMAIL

    private val _customSaveDirName = MutableStateFlow(repository.getCustomSaveDirName())
    val customSaveDirName: StateFlow<String> = _customSaveDirName.asStateFlow()

    private val _customSaveDirUri = MutableStateFlow(repository.getCustomSaveDirUri())
    val customSaveDirUri: StateFlow<String?> = _customSaveDirUri.asStateFlow()

    fun updateSaveDir(uriStr: String, displayName: String) {
        repository.setCustomSaveDir(uriStr, displayName)
        _customSaveDirUri.value = uriStr
        _customSaveDirName.value = displayName
    }

    fun resetSaveDir() {
        repository.resetCustomSaveDir()
        _customSaveDirUri.value = null
        _customSaveDirName.value = repository.getCustomSaveDirName()
    }

    fun saveToSpecificUri(sourceUrl: String, targetUri: android.net.Uri, onComplete: (Boolean, String) -> Unit) {
        viewModelScope.launch {
            val result = repository.writeStreamToUri(sourceUrl, targetUri)
            result.onSuccess { onComplete(true, "已成功保存到指定文件位置") }
                .onFailure { err -> onComplete(false, err.message ?: "保存失败") }
        }
    }

    /* ---------- 解析引擎与节点 ---------- */

    fun setParseEngine(engine: Int) {
        AppPreferences.setParseEngine(engine)
        _parseEngine.value = engine
    }

    fun setApiSelection(id: Int) {
        AppPreferences.setApiSelection(id)
        _apiSelection.value = id
    }

    fun setAutoPickFastest(enabled: Boolean) {
        AppPreferences.setAutoPickFastest(enabled)
        _autoPickFastest.value = enabled
    }

    fun pingAllNodes() {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val result = ApiClient.pingAllNodes()
            result.forEach { (id, ms) -> AppPreferences.setNodeLatency(id, ms) }
            _nodeLatency.value = result
        }
    }

    /* ---------- 作者主页作品列表 ---------- */

    private val _authorPostsSecId = MutableStateFlow<String?>(null)
    val authorPostsSecId: StateFlow<String?> = _authorPostsSecId.asStateFlow()

    fun openAuthorPosts(secId: String) {
        _authorPostsSecId.value = secId
    }

    fun closeAuthorPosts() {
        _authorPostsSecId.value = null
    }

    private val _userPosts = MutableStateFlow<List<ParseData>>(emptyList())
    val userPosts: StateFlow<List<ParseData>> = _userPosts.asStateFlow()

    private val _userPostsLoading = MutableStateFlow(false)
    val userPostsLoading: StateFlow<Boolean> = _userPostsLoading.asStateFlow()

    private val _userPostsHasMore = MutableStateFlow(false)
    val userPostsHasMore: StateFlow<Boolean> = _userPostsHasMore.asStateFlow()

    private val _userPostsError = MutableStateFlow<String?>(null)
    val userPostsError: StateFlow<String?> = _userPostsError.asStateFlow()

    private var userPostsCursor = 0L
    private var userPostsSecId = ""

    fun loadUserPosts(secId: String, reset: Boolean = true) {
        if (reset) {
            userPostsCursor = 0L
            userPostsSecId = secId
            _userPosts.value = emptyList()
        }
        viewModelScope.launch {
            _userPostsLoading.value = true
            _userPostsError.value = null
            val result = repository.fetchUserPosts(userPostsSecId, userPostsCursor, 20)
            result.onSuccess { (items, more) ->
                val (hasMore, cursor) = more
                _userPosts.value = _userPosts.value + items
                _userPostsHasMore.value = hasMore
                userPostsCursor = cursor
            }.onFailure { err ->
                _userPostsError.value = err.message ?: "作品列表获取失败"
            }
            _userPostsLoading.value = false
        }
    }

    fun loadMoreUserPosts() {
        if (_userPostsHasMore.value && !_userPostsLoading.value) {
            loadUserPosts(userPostsSecId, reset = false)
        }
    }

    /* ---------- 下载（前台 Service） ---------- */

    private fun syncDownloadBus() {
        viewModelScope.launch {
            DownloadProgressBus.state.collect { state ->
                val active = state.active
                if (active == null && state.queued == 0 && state.finished == 0 && state.failed == 0) {
                    _downloadState.value = DownloadProgressState()
                    return@collect
                }
                val status = when {
                    active != null || state.queued > 0 -> DownloadStatus.DOWNLOADING
                    state.failed > 0 -> DownloadStatus.FAILED
                    else -> DownloadStatus.COMPLETED
                }
                _downloadState.value = DownloadProgressState(
                    isVisible = true,
                    title = active?.title ?: "下载任务",
                    totalCount = state.total,
                    completedCount = state.finished,
                    failedCount = state.failed,
                    currentItemIndex = active?.subIndex ?: 0,
                    currentItemName = active?.title ?: "",
                    currentItemProgress = active?.let { snap ->
                        if (snap.bytesTotal > 0) {
                            (snap.bytesDone.toFloat() / snap.bytesTotal.toFloat()).coerceIn(0f, 1f)
                        } else 0f
                    } ?: 0f,
                    overallProgress = state.ratio,
                    status = status,
                    saveLocationText = _customSaveDirName.value,
                    errorMessage = state.failure ?: active?.error,
                    expiredSource = state.expiredSource?.takeIf {
                        state.failed == 1 && !state.restricted && OpenMedia.route(it) != null
                    },
                    restricted = state.restricted
                )
            }
        }
    }

    init {
        syncDownloadBus()
    }

    private var lastDownloadAction: (() -> Unit)? = null

    private fun sourceFor(media: String?): String {
        val preview = _parseState.value as? ParseUiState.Success ?: return ""
        val data = preview.response.data ?: return ""
        if (media.isNullOrBlank() || preview.fromBackup || OpenMedia.route(preview.source) == null) return ""
        return if (media == preview.activeVideoUrl || media in data.extractAllImages()) preview.source else ""
    }

    fun recoverExpiredMedia() {
        val source = _downloadState.value.expiredSource ?: return
        _downloadState.value = DownloadProgressState()
        lastDownloadAction = null
        closeAuthorPosts()
        resolve(source, backupOnly = true)
    }

    fun downloadVideo(url: String, title: String) {
        val source = sourceFor(url)
        lastDownloadAction = { DownloadService.enqueueVideo(getApplication<Application>(), url, "", title, sourceUrl = source) }
        lastDownloadAction?.invoke()
    }

    fun downloadBatchImages(images: List<String>, title: String) {
        val source = sourceFor(images.firstOrNull())
        lastDownloadAction = { DownloadService.enqueueImages(getApplication<Application>(), images, "", title, sourceUrl = source) }
        lastDownloadAction?.invoke()
    }

    fun downloadSingleImage(url: String, title: String, index: Int = 1) {
        val source = sourceFor(url)
        lastDownloadAction = { DownloadService.enqueueSingleImage(getApplication<Application>(), url, "", title, sourceUrl = source) }
        lastDownloadAction?.invoke()
    }

    fun downloadLivePhotos(items: List<com.example.data.model.LivePhotoItem>, title: String) {
        val source = sourceFor(items.firstOrNull()?.image)
        lastDownloadAction = { DownloadService.enqueueLivePhotos(getApplication(), items, "", title, sourceUrl = source) }
        lastDownloadAction?.invoke()
    }

    fun downloadAudio(url: String, title: String, author: String, coverUrl: String) {
        lastDownloadAction = { DownloadService.enqueueMusic(getApplication<Application>(), url, author, title, coverUrl) }
        lastDownloadAction?.invoke()
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            repository.saveAudioMaterial(
                title = title,
                author = author,
                audioUrl = url,
                coverUrl = coverUrl,
                platform = "music",
                originalInput = url
            )
        }
    }

    /* ---------- 作者主页作品下载 ---------- */

    private fun postSourceUrl(post: ParseData): String {
        val id = post.awemeId
        return if (!id.isNullOrBlank()) "https://www.douyin.com/video/$id" else ""
    }

    /** 投递单个作者作品，返回是否成功入队。按图集/实况/视频分流，并带上源链接用于「已下载」标记。 */
    private fun enqueuePostDownload(post: ParseData): Boolean {
        val app = getApplication<Application>()
        val author = post.authorName()
        val title = post.displayTitle()
        val cover = post.cover ?: ""
        val sourceUrl = postSourceUrl(post)
        val isImage = post.type == "image" || post.type == "live"
        if (isImage) {
            val live = post.livePhoto
            if (!live.isNullOrEmpty()) {
                DownloadService.enqueueLivePhotos(app, live, author, title, cover, sourceUrl)
                return true
            }
            val urls = post.extractAllImages()
            if (urls.isNotEmpty()) {
                DownloadService.enqueueImages(app, urls, author, title, cover, sourceUrl)
                return true
            }
            return false
        }
        var url = post.url ?: ""
        if (url.isEmpty()) url = post.allVideoEntries().firstOrNull()?.url ?: ""
        if (url.isEmpty()) return false
        DownloadService.enqueueVideo(app, url, author, title, cover, sourceUrl)
        return true
    }

    fun downloadPost(post: ParseData) {
        lastDownloadAction = { enqueuePostDownload(post) }
        enqueuePostDownload(post)
    }

    fun downloadPosts(posts: List<ParseData>): Int {
        lastDownloadAction = null
        var queued = 0
        for (post in posts) {
            if (enqueuePostDownload(post)) queued++
        }
        return queued
    }

    fun retryFailedDownloads() {
        if (_downloadState.value.failedCount > 0) {
            _downloadState.value = DownloadProgressState()
            lastDownloadAction?.invoke()
        }
    }

    fun cancelDownload() {
        DownloadService.cancel(getApplication<Application>())
        _downloadState.value = _downloadState.value.copy(
            status = DownloadStatus.CANCELLED,
            isVisible = false
        )
    }

    fun dismissDownloadDialog() {
        _downloadState.value = _downloadState.value.copy(isVisible = false)
    }
}

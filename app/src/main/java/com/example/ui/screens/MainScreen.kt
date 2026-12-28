package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalDensity
import com.example.ui.viewmodel.ParseUiState
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.components.DisclaimerDialog
import com.example.ui.components.DownloadProgressDialog
import com.example.ui.components.UpdateDialog
import com.example.ui.viewmodel.VideoParseViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    viewModel: VideoParseViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var selectedNavIndex by rememberSaveable { mutableIntStateOf(0) }

    // States from ViewModel
    val inputText by viewModel.inputText.collectAsStateWithLifecycle()
    val parseState by viewModel.parseState.collectAsStateWithLifecycle()
    val detectedClipboardUrl by viewModel.detectedClipboardUrl.collectAsStateWithLifecycle()
    val historyList by viewModel.filteredHistory.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val historyTab by viewModel.historyTab.collectAsStateWithLifecycle()
    val selectedPlatformFilter by viewModel.selectedPlatformFilter.collectAsStateWithLifecycle()
    val customApiKey by viewModel.customApiKey.collectAsStateWithLifecycle()
    val hasCustomApiKey by viewModel.hasCustomApiKey.collectAsStateWithLifecycle()
    val apiStatusState by viewModel.apiStatusState.collectAsStateWithLifecycle()
    val updateUiState by viewModel.updateUiState.collectAsStateWithLifecycle()
    val showUpdateDialog by viewModel.showUpdateDialog.collectAsStateWithLifecycle()
    val currentUpdateInfo by viewModel.currentUpdateInfo.collectAsStateWithLifecycle()
    val autoParseClipboard by viewModel.autoParseClipboard.collectAsStateWithLifecycle()
    val isDisclaimerAccepted by viewModel.isDisclaimerAccepted.collectAsStateWithLifecycle()
    val showDisclaimerDialog by viewModel.showDisclaimerDialog.collectAsStateWithLifecycle()
    val customSaveDirName by viewModel.customSaveDirName.collectAsStateWithLifecycle()
    val customSaveDirUri by viewModel.customSaveDirUri.collectAsStateWithLifecycle()
    val feedbackEmail = viewModel.feedbackEmail
    val authorPostsSecId by viewModel.authorPostsSecId.collectAsStateWithLifecycle()

    var previous by rememberSaveable { mutableIntStateOf(0) }
    val currentInput by rememberUpdatedState(inputText)
    DisposableEffect(lifecycleOwner, autoParseClipboard, isDisclaimerAccepted) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && autoParseClipboard && isDisclaimerAccepted) {
                val url = com.example.data.remote.ShareLink.first(clipboardText(context))
                if (url != null && url != currentInput) viewModel.setDetectedClipboardUrl(url)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun go(index: Int) {
        if (index >= 3 && selectedNavIndex < 3) previous = selectedNavIndex
        viewModel.closeAuthorPosts()
        selectedNavIndex = index
    }

    val preview = parseState as? ParseUiState.Success
    fun back() {
        when {
            authorPostsSecId != null -> viewModel.closeAuthorPosts()
            selectedNavIndex >= 3 -> go(previous)
            selectedNavIndex != 0 -> go(0)
            else -> viewModel.closePreview()
        }
    }
    BackHandler(authorPostsSecId != null || selectedNavIndex != 0 || parseState !is ParseUiState.Idle) { back() }

    val colors = MaterialTheme.colorScheme
    BoxWithConstraints(modifier.fillMaxSize().background(colors.background)) {
        val wide = twoPanes(maxWidth, LocalDensity.current.fontScale)
        val rail = wide && maxWidth >= 980.dp && maxHeight >= 430.dp && maxWidth > maxHeight
        val result = selectedNavIndex == 0 && preview != null && !wide
        val subpage = authorPostsSecId != null || selectedNavIndex > 2
        val ime = WindowInsets.ime.getBottom(LocalDensity.current) > 0
        Scaffold(
            containerColor = colors.background,
            topBar = {
                Row(Modifier.statusBarsPadding().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                    .fillMaxWidth().heightIn(min = 66.dp).padding(start = if (subpage || result) 6.dp else 20.dp, end = 10.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    if (subpage || result) {
                        IconButton(onClick = { back() }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回")
                        }
                    } else if (selectedNavIndex == 0) {
                        Surface(shape = RoundedCornerShape(11.dp), color = colors.primary) {
                            Box(Modifier.size(34.dp), contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.Bolt, null, tint = colors.onPrimary, modifier = Modifier.size(26.dp))
                            }
                        }
                        Spacer(Modifier.width(10.dp))
                    }
                    val title = when {
                        authorPostsSecId != null -> "作者主页"
                        result -> "作品预览"
                        else -> listOf("快析", "素材库", "下载", "支持平台", "设置")[selectedNavIndex]
                    }
                    Text(title, fontWeight = FontWeight.Bold, fontSize = if (result || subpage) 20.sp else 26.sp,
                        maxLines = 1, modifier = Modifier.weight(1f))
                    if (!subpage) {
                        if (selectedNavIndex == 1 || result) {
                            TextButton(onClick = { viewModel.clearInput(); go(0) }) { Text("新解析") }
                        }
                        IconButton(onClick = { go(4) }, modifier = Modifier.testTag("nav_settings_tab")) {
                            Icon(Icons.Default.Settings, "设置", tint = colors.onSurfaceVariant)
                        }
                    }
                }
            },
            bottomBar = {
                if (!rail && !subpage && !ime) Destinations(selectedNavIndex, false) { go(it) }
            }
        ) { inner ->
            Row(Modifier.fillMaxSize().padding(inner).consumeWindowInsets(inner).imePadding()) {
                if (rail && !subpage) Destinations(selectedNavIndex, true) { go(it) }
                Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.TopCenter) {
                    val max = when {
                        selectedNavIndex <= 1 && authorPostsSecId == null -> 1360.dp
                        else -> 880.dp
                    }
                    Box(Modifier.widthIn(max = max).fillMaxSize()) {
                        val secId = authorPostsSecId
                        if (secId != null) {
                            UserPostsScreen(
                                secId = secId,
                                viewModel = viewModel,
                                onOpenPost = { post ->
                                    val id = post.awemeId
                                    if (!id.isNullOrBlank()) {
                                        viewModel.closeAuthorPosts()
                                        viewModel.parse("https://www.douyin.com/video/$id")
                                    }
                                }
                            )
                        } else when (selectedNavIndex) {
                            0 -> ParseScreen(
                                viewModel = viewModel,
                                inputText = inputText,
                                parseState = parseState,
                                detectedClipboardUrl = detectedClipboardUrl,
                                onNavigateToMaterialLibrary = {
                                    viewModel.setSearchQuery("")
                                    viewModel.setHistoryTab(0)
                                    viewModel.setPlatformFilter(null)
                                    go(1)
                                },
                                onPlatforms = { go(3) }
                            )
                            1 -> MaterialLibraryScreen(
                                viewModel = viewModel,
                                materialsList = historyList,
                                searchQuery = searchQuery,
                                selectedTab = historyTab,
                                selectedPlatform = selectedPlatformFilter,
                                onNavigateToParse = { selectedNavIndex = 0 }
                            )
                            2 -> DownloadsScreen()
                            3 -> PlatformsScreen(
                                viewModel = viewModel,
                                onNavigateToParse = { selectedNavIndex = 0 }
                            )
                            4 -> SettingsScreen(
                                viewModel = viewModel,
                                customApiKey = customApiKey,
                                hasCustomApiKey = hasCustomApiKey,
                                customSaveDirName = customSaveDirName,
                                customSaveDirUri = customSaveDirUri,
                                feedbackEmail = feedbackEmail,
                                apiStatusState = apiStatusState,
                                updateUiState = updateUiState,
                                autoParseClipboard = autoParseClipboard,
                                onOpenDisclaimer = { viewModel.openDisclaimerModal() }
                            )
                            else -> {}
                        }
                    }
                }
            }
        }
    }

    // Disclaimer Dialog (On first launch or manual view)
    if (showDisclaimerDialog) {
        DisclaimerDialog(
            isFirstLaunch = !isDisclaimerAccepted,
            onAccept = { viewModel.acceptDisclaimer() },
            onDismiss = { viewModel.dismissDisclaimerModal() }
        )
    }

    // Version Update Dialog
    if (showUpdateDialog && currentUpdateInfo != null) {
        UpdateDialog(
            updateInfo = currentUpdateInfo!!,
            onDismiss = { viewModel.dismissUpdateDialog() }
        )
    }

    // Real-time Download Progress Dialog
    val downloadState by viewModel.downloadState.collectAsStateWithLifecycle()
    if (downloadState.isVisible) {
        DownloadProgressDialog(
            state = downloadState,
            onRecover = { go(0); viewModel.recoverExpiredMedia() },
            onRetryFailed = { viewModel.retryFailedDownloads() },
            onCancel = { viewModel.cancelDownload() },
            onDismiss = { viewModel.dismissDownloadDialog() }
        )
    }
}

internal fun clipboardText(context: Context): String = runCatching {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    val clip = clipboard.primaryClip
    if (clip == null || clip.itemCount == 0) "" else clip.getItemAt(0).text?.toString().orEmpty()
}.getOrDefault("")

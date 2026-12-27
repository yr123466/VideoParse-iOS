package com.example.ui.screens

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.repository.VideoParseRepository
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
    val favoriteCount by viewModel.favoriteCount.collectAsStateWithLifecycle()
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

    // Listen for clipboard changes when app is resumed
    DisposableEffect(lifecycleOwner, autoParseClipboard) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && autoParseClipboard) {
                val clipMgr = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                val clip = clipMgr.primaryClip
                if (clip != null && clip.itemCount > 0) {
                    val text = clip.getItemAt(0).text?.toString().orEmpty()
                    if (text.isNotBlank() && (text.contains("http://") || text.contains("https://"))) {
                        val extracted = viewModel.run {
                            com.example.data.repository.VideoParseRepository(context).extractUrl(text)
                        }
                        if (extracted.isNotBlank() && extracted != inputText) {
                            viewModel.setDetectedClipboardUrl(extracted)
                        }
                    }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // BackHandler: close author posts first, then return to parse tab
    BackHandler(enabled = authorPostsSecId != null) {
        viewModel.closeAuthorPosts()
    }
    BackHandler(enabled = authorPostsSecId == null && selectedNavIndex != 0) {
        selectedNavIndex = 0
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    if (authorPostsSecId != null) {
                        IconButton(onClick = { viewModel.closeAuthorPosts() }) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "返回解析"
                            )
                        }
                    }
                },
                title = {
                    Text(
                        text = if (authorPostsSecId != null) "作者主页" else when (selectedNavIndex) {
                            0 -> "VideoParse 快析"
                            1 -> "素材库"
                            2 -> "已下载"
                            3 -> "主流平台支持"
                            else -> "系统与接口设置"
                        },
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp
                    )
                },
                actions = {
                    // Quick Sponsor / Donate button in top bar
                    IconButton(
                        onClick = {
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(VideoParseRepository.SPONSOR_URL)).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            context.startActivity(intent)
                        },
                        modifier = Modifier.testTag("top_bar_sponsor_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Favorite,
                            contentDescription = "赞赏支持",
                            tint = Color(0xFFEF4444),
                            modifier = Modifier.size(22.dp)
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface
                )
            )
        },
        bottomBar = {
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surface,
                tonalElevation = 6.dp
            ) {
                // Tab 0: 解析
                NavigationBarItem(
                    selected = selectedNavIndex == 0,
                    onClick = { viewModel.closeAuthorPosts(); selectedNavIndex = 0 },
                    icon = {
                        Icon(
                            imageVector = Icons.Default.Bolt,
                            contentDescription = "解析",
                            modifier = Modifier.size(24.dp)
                        )
                    },
                    label = { Text("解析", fontSize = 12.sp) },
                    modifier = Modifier.testTag("nav_parse_tab")
                )

                // Tab 1: 素材库
                NavigationBarItem(
                    selected = selectedNavIndex == 1,
                    onClick = { viewModel.closeAuthorPosts(); selectedNavIndex = 1 },
                    icon = {
                        BadgedBox(
                            badge = {
                                if (favoriteCount > 0) {
                                    Badge { Text(favoriteCount.toString()) }
                                }
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Default.PhotoLibrary,
                                contentDescription = "素材库",
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    },
                    label = { Text("素材库", fontSize = 12.sp) },
                    modifier = Modifier.testTag("nav_materials_tab")
                )

                // Tab 2: 已下载
                NavigationBarItem(
                    selected = selectedNavIndex == 2,
                    onClick = { viewModel.closeAuthorPosts(); selectedNavIndex = 2 },
                    icon = {
                        Icon(
                            imageVector = Icons.Default.Download,
                            contentDescription = "已下载",
                            modifier = Modifier.size(24.dp)
                        )
                    },
                    label = { Text("已下载", fontSize = 12.sp) },
                    modifier = Modifier.testTag("nav_downloads_tab")
                )

                // Tab 3: 平台
                NavigationBarItem(
                    selected = selectedNavIndex == 3,
                    onClick = { viewModel.closeAuthorPosts(); selectedNavIndex = 3 },
                    icon = {
                        Icon(
                            imageVector = Icons.Default.GridView,
                            contentDescription = "平台",
                            modifier = Modifier.size(24.dp)
                        )
                    },
                    label = { Text("平台", fontSize = 12.sp) },
                    modifier = Modifier.testTag("nav_platforms_tab")
                )

                // Tab 4: 设置
                NavigationBarItem(
                    selected = selectedNavIndex == 4,
                    onClick = { viewModel.closeAuthorPosts(); selectedNavIndex = 4 },
                    icon = {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = "设置",
                            modifier = Modifier.size(24.dp)
                        )
                    },
                    label = { Text("设置", fontSize = 12.sp) },
                    modifier = Modifier.testTag("nav_settings_tab")
                )
            }
        },
        modifier = modifier.fillMaxSize()
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = androidx.compose.ui.Alignment.TopCenter
        ) {
          Box(Modifier.widthIn(max = if (selectedNavIndex == 0 && authorPostsSecId == null) 1360.dp else 880.dp).fillMaxSize()) {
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
                    onNavigateToMaterialLibrary = { selectedNavIndex = 1 }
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
            onRetryFailed = { viewModel.retryFailedDownloads() },
            onCancel = { viewModel.cancelDownload() },
            onDismiss = { viewModel.dismissDownloadDialog() }
        )
    }
}

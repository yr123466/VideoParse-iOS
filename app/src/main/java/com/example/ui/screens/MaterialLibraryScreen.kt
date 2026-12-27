package com.example.ui.screens

import android.content.Context
import android.media.MediaPlayer
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.local.ParseHistoryEntity
import com.example.ui.components.FullscreenImageDialog
import com.example.ui.components.FullscreenVideoDialog
import com.example.ui.components.PlatformBadge
import com.example.ui.components.copyToClipboard
import com.example.ui.viewmodel.VideoParseViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun MaterialLibraryScreen(
    viewModel: VideoParseViewModel,
    materialsList: List<ParseHistoryEntity>,
    selectedTab: Int,
    selectedPlatform: String?,
    searchQuery: String = "",
    onNavigateToParse: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var searchQueryText by remember(searchQuery) { mutableStateOf(searchQuery) }
    var isSearchActive by remember(searchQuery) { mutableStateOf(searchQuery.isNotBlank()) }
    var showClearDialog by remember { mutableStateOf(false) }

    // Dialog viewers: Video player & Image gallery
    var playingVideoItem by remember { mutableStateOf<Pair<String, String>?>(null) }
    var viewingGalleryImages by remember { mutableStateOf<List<String>?>(null) }
    var viewingGalleryInitialIndex by remember { mutableIntStateOf(0) }

    // Audio player state for in-library playback
    var activePlayingAudioUrl by remember { mutableStateOf<String?>(null) }
    var audioPlayer by remember { mutableStateOf<MediaPlayer?>(null) }
    var isAudioBuffering by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        onDispose {
            audioPlayer?.release()
            audioPlayer = null
        }
    }

    fun playOrPauseAudio(url: String) {
        if (url.isBlank()) return
        if (activePlayingAudioUrl == url && audioPlayer?.isPlaying == true) {
            audioPlayer?.pause()
            activePlayingAudioUrl = null
        } else {
            audioPlayer?.release()
            audioPlayer = null
            isAudioBuffering = true
            activePlayingAudioUrl = url
            try {
                val player = MediaPlayer().apply {
                    setDataSource(url)
                    setOnPreparedListener { mp ->
                        isAudioBuffering = false
                        mp.start()
                    }
                    setOnCompletionListener {
                        activePlayingAudioUrl = null
                    }
                    setOnErrorListener { _, _, _ ->
                        isAudioBuffering = false
                        activePlayingAudioUrl = null
                        true
                    }
                    prepareAsync()
                }
                audioPlayer = player
            } catch (_: Exception) {
                isAudioBuffering = false
                activePlayingAudioUrl = null
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        // Top Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.VideoLibrary,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "素材库",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.padding(2.dp)
                        ) {
                            Text(
                                text = "${materialsList.size}",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(
                        text = "一键直放视频 · 图集缩放预览 · 背景音乐收藏",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row {
                IconButton(onClick = { isSearchActive = !isSearchActive }) {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = "搜索素材",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                if (materialsList.isNotEmpty()) {
                    IconButton(onClick = { showClearDialog = true }) {
                        Icon(
                            imageVector = Icons.Default.DeleteSweep,
                            contentDescription = "清空素材库",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }

        // Search Bar (Expandable)
        AnimatedVisibility(visible = isSearchActive) {
            OutlinedTextField(
                value = searchQueryText,
                onValueChange = {
                    searchQueryText = it
                    viewModel.setSearchQuery(it)
                },
                placeholder = { Text("搜索素材标题、作者或平台…", fontSize = 13.sp) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
                    .testTag("material_search_input"),
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                ),
                trailingIcon = {
                    if (searchQueryText.isNotEmpty()) {
                        IconButton(onClick = {
                            searchQueryText = ""
                            viewModel.setSearchQuery("")
                        }) {
                            Icon(Icons.Default.Clear, contentDescription = "清除")
                        }
                    }
                }
            )
        }

        // Category Tabs: 全部, 视频, 图文图集, 背景音乐, 我的收藏
        val tabs = listOf("全部素材", "视频", "图文图集", "背景音乐", "我的收藏")
        ScrollableTabRow(
            selectedTabIndex = selectedTab,
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.primary,
            edgePadding = 0.dp
        ) {
            tabs.forEachIndexed { index, title ->
                Tab(
                    selected = selectedTab == index,
                    onClick = { viewModel.setHistoryTab(index) },
                    text = {
                        Text(
                            text = title,
                            fontSize = 13.sp,
                            fontWeight = if (selectedTab == index) FontWeight.Bold else FontWeight.Normal
                        )
                    }
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Platform Filter Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val platforms = listOf(
                Pair(null, "全部平台"),
                Pair("douyin", "抖音"),
                Pair("bilibili", "B站"),
                Pair("kuaishou", "快手"),
                Pair("xiaohongshu", "小红书"),
                Pair("music", "音乐库"),
                Pair("tiktok", "TikTok")
            )
            platforms.forEach { (id, label) ->
                val isSelected = selectedPlatform == id
                FilterChip(
                    selected = isSelected,
                    onClick = { viewModel.setPlatformFilter(if (isSelected) null else id) },
                    label = { Text(label, fontSize = 11.sp) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Materials List
        if (materialsList.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Default.VideoLibrary,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.outlineVariant,
                        modifier = Modifier.size(56.dp)
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "暂无匹配的媒体素材",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "在解析界面解析视频、图集或下载音乐后即可在此集中查看",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(materialsList, key = { it.id }) { item ->
                    MaterialItemCard(
                        item = item,
                        isPlayingAudio = activePlayingAudioUrl == item.audioUrl && item.mediaType == "audio",
                        isAudioBuffering = isAudioBuffering && activePlayingAudioUrl == item.audioUrl,
                        onPlayAudio = { url -> playOrPauseAudio(url) },
                        onPlayVideo = { url, title -> playingVideoItem = Pair(url, title) },
                        onViewImages = { images, idx ->
                            viewingGalleryImages = images
                            viewingGalleryInitialIndex = idx
                        },
                        onToggleFavorite = { viewModel.toggleFavorite(item.id, item.isFavorite) },
                        onDelete = { viewModel.deleteHistory(item.id) },
                        onCopyLink = {
                            val link = if (item.videoUrl.isNotBlank()) item.videoUrl
                            else if (item.audioUrl.isNotBlank()) item.audioUrl
                            else item.getImageList().firstOrNull() ?: item.targetUrl
                            copyToClipboard(context, "素材直链", link)
                        },
                        onReparse = {
                            viewModel.reparseFromHistory(item)
                            onNavigateToParse()
                        }
                    )
                }
            }
        }
    }

    // In-app Fullscreen Video Player Dialog
    if (playingVideoItem != null) {
        val (videoUrl, title) = playingVideoItem!!
        FullscreenVideoDialog(
            videoUrl = videoUrl,
            title = title,
            onDismiss = { playingVideoItem = null },
            viewModel = viewModel
        )
    }

    // In-app Fullscreen Lightbox for Images
    if (viewingGalleryImages != null) {
        FullscreenImageDialog(
            images = viewingGalleryImages!!,
            initialIndex = viewingGalleryInitialIndex,
            onDismiss = { viewingGalleryImages = null },
            viewModel = viewModel
        )
    }

    // Clear confirmation dialog
    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text("清空素材库") },
            text = { Text("确定要清除素材库中所有媒体记录吗？此操作不可撤销。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.clearAllHistory()
                        showClearDialog = false
                    }
                ) {
                    Text("清空", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) {
                    Text("取消")
                }
            }
        )
    }
}

@Composable
fun MaterialItemCard(
    item: ParseHistoryEntity,
    isPlayingAudio: Boolean,
    isAudioBuffering: Boolean,
    onPlayAudio: (String) -> Unit,
    onPlayVideo: (String, String) -> Unit,
    onViewImages: (List<String>, Int) -> Unit,
    onToggleFavorite: () -> Unit,
    onDelete: () -> Unit,
    onCopyLink: () -> Unit,
    onReparse: () -> Unit
) {
    val dateFormat = remember { SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()) }
    val imageList = remember(item.imagesJson, item.coverUrl) { item.getImageList() }
    val isImage = item.isImageMedia() && item.mediaType != "audio"
    val isAudio = item.mediaType == "audio"
    val isVideo = !isAudio && !isImage && item.videoUrl.isNotBlank()

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable {
                // One-click action depending on media type
                when {
                    isVideo -> onPlayVideo(item.videoUrl, item.title)
                    isImage -> onViewImages(imageList, 0)
                    isAudio -> onPlayAudio(item.audioUrl)
                    item.videoUrl.isNotBlank() -> onPlayVideo(item.videoUrl, item.title)
                    imageList.isNotEmpty() -> onViewImages(imageList, 0)
                }
            }
            .testTag("material_item_${item.id}")
    ) {
        Row(
            modifier = Modifier
                .padding(12.dp)
                .fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Thumbnail with quick play indicator
            Box(
                modifier = Modifier
                    .size(width = 86.dp, height = 86.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            ) {
                AsyncImage(
                    model = item.coverUrl.ifBlank { imageList.firstOrNull() ?: "" },
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )

                // Dark gradient overlay
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.25f))
                )

                // Central Icon overlay
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.6f),
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(32.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (isAudioBuffering) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
                        } else {
                            Icon(
                                imageVector = when {
                                    isAudio -> if (isPlayingAudio) Icons.Default.Pause else Icons.Default.PlayArrow
                                    isImage -> Icons.Default.PhotoLibrary
                                    else -> Icons.Default.PlayArrow
                                },
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                // Type Badge on Bottom End
                Surface(
                    shape = RoundedCornerShape(topStart = 6.dp),
                    color = Color.Black.copy(alpha = 0.75f),
                    modifier = Modifier.align(Alignment.BottomEnd)
                ) {
                    Text(
                        text = when {
                            isAudio -> "MP3"
                            isImage -> "图集(${imageList.size})"
                            else -> "视频"
                        },
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            // Details
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PlatformBadge(platform = item.platform)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = item.authorName.ifBlank { "佚名" },
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = item.title.ifBlank { "未命名素材" },
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(modifier = Modifier.height(4.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = dateFormat.format(Date(item.timestamp)),
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                    )

                    // Quick Preview Action Pill
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.clickable {
                            when {
                                isVideo -> onPlayVideo(item.videoUrl, item.title)
                                isImage -> onViewImages(imageList, 0)
                                isAudio -> onPlayAudio(item.audioUrl)
                                item.videoUrl.isNotBlank() -> onPlayVideo(item.videoUrl, item.title)
                                imageList.isNotEmpty() -> onViewImages(imageList, 0)
                            }
                        }
                    ) {
                        Text(
                            text = when {
                                isAudio -> if (isPlayingAudio) "暂停播放" else "直接试听"
                                isImage -> "看大图(${imageList.size})"
                                else -> "直接播放"
                            },
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            // Quick Actions: Favorite, Copy, Delete
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(
                    onClick = onToggleFavorite,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = if (item.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                        contentDescription = "收藏",
                        tint = if (item.isFavorite) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }

                Row {
                    IconButton(
                        onClick = onReparse,
                        modifier = Modifier.size(30.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Bolt,
                            contentDescription = "载入解析",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                    IconButton(
                        onClick = onCopyLink,
                        modifier = Modifier.size(30.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.ContentCopy,
                            contentDescription = "复制直链",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.size(30.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = "删除素材",
                            tint = MaterialTheme.colorScheme.outlineVariant,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}

package com.example.ui.screens

import android.media.MediaPlayer
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.staggeredgrid.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.local.ParseHistoryEntity
import com.example.ui.components.FullscreenImageDialog
import com.example.ui.components.FullscreenVideoDialog
import com.example.ui.components.copyToClipboard
import com.example.ui.viewmodel.VideoParseViewModel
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
    var isSearchActive by rememberSaveable { mutableStateOf(searchQuery.isNotBlank()) }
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


    val c = MaterialTheme.colorScheme
    var menu by remember { mutableStateOf(false) }
    Column(modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            WorkFilters(selectedTab, viewModel::setHistoryTab, Modifier.weight(1f))
            IconButton(onClick = {
                if (isSearchActive) viewModel.setSearchQuery("")
                isSearchActive = !isSearchActive
            }) {
                Icon(if (isSearchActive) Icons.Outlined.Close else Icons.Outlined.Search,
                    if (isSearchActive) "关闭搜索" else "搜索")
            }
            Box {
                IconButton(onClick = { menu = true }) {
                    Icon(Icons.Outlined.Tune, "按平台筛选", tint = if (selectedPlatform == null) c.onSurface else c.primary)
                }
                DropdownMenu(menu, onDismissRequest = { menu = false }) {
                    listOf(null, "douyin", "xiaohongshu", "kuaishou", "twitter", "bilibili", "tiktok", "music").forEach { id ->
                        DropdownMenuItem(text = { Text(if (id == null) "全部平台" else platformName(id)) },
                            trailingIcon = { if (id == selectedPlatform) Icon(Icons.Outlined.Check, "已选择") },
                            onClick = { viewModel.setPlatformFilter(id); menu = false })
                    }
                    HorizontalDivider()
                    DropdownMenuItem(text = { Text("清空素材库", color = c.error) },
                        onClick = { menu = false; showClearDialog = true })
                }
            }
        }
        if (selectedPlatform != null) {
            InputChip(selected = true, onClick = { viewModel.setPlatformFilter(null) },
                label = { Text(platformName(selectedPlatform)) },
                trailingIcon = { Icon(Icons.Outlined.Close, "移除筛选", Modifier.size(16.dp)) })
        }
        AnimatedVisibility(isSearchActive) {
            OutlinedTextField(value = searchQuery, onValueChange = viewModel::setSearchQuery, singleLine = true,
                placeholder = { Text("搜索作品或作者") }, shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                trailingIcon = { if (searchQuery.isNotBlank()) IconButton(onClick = { viewModel.setSearchQuery("") }) {
                    Icon(Icons.Outlined.Clear, "清空搜索")
                } })
        }
        if (materialsList.isEmpty()) {
            val filtered = selectedTab != 0 || selectedPlatform != null || searchQuery.isNotBlank()
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Outlined.PhotoLibrary, null, Modifier.size(52.dp), tint = c.primary)
                Spacer(Modifier.height(16.dp))
                Text(if (filtered) "没有匹配的作品" else "还没有素材", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                TextButton(onClick = {
                    if (filtered) {
                        viewModel.setHistoryTab(0)
                        viewModel.setPlatformFilter(null)
                        viewModel.setSearchQuery("")
                    } else {
                        viewModel.clearInput()
                        onNavigateToParse()
                    }
                }) { Text(if (filtered) "清除筛选" else "去解析") }
            }
        } else {
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                val cols = when {
                    maxWidth < 300.dp || LocalDensity.current.fontScale > 1.6f -> 1
                    maxWidth < 580.dp -> 2
                    else -> (maxWidth / 200.dp).toInt().coerceIn(3, 6)
                }
                key(selectedTab, selectedPlatform, searchQuery) {
                    LazyVerticalStaggeredGrid(
                        columns = StaggeredGridCells.Fixed(cols), modifier = Modifier.fillMaxSize().testTag("works"),
                        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalItemSpacing = 14.dp,
                        contentPadding = PaddingValues(top = 10.dp, bottom = 30.dp)
                    ) {
                        items(materialsList, key = { it.id }) { item ->
                            val images = item.getImageList()
                            val music = item.mediaType == "audio"
                            val playing = music && activePlayingAudioUrl == item.audioUrl
                            val preview = { viewModel.previewHistory(item); onNavigateToParse() }
                            Column {
                                Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(19.dp)).clickable {
                                    when {
                                        music -> playOrPauseAudio(item.audioUrl)
                                        item.mediaType == "live" -> preview()
                                        images.isNotEmpty() -> { viewingGalleryImages = images; viewingGalleryInitialIndex = 0 }
                                        item.videoUrl.isNotBlank() -> playingVideoItem = item.videoUrl to item.title
                                        else -> preview()
                                    }
                                }) {
                                    Artwork(item, Modifier.fillMaxWidth().aspectRatio(when {
                                        item.isImageMedia() -> .82f
                                        music -> 1f
                                        else -> 1.22f
                                    }))
                                    if (item.isFavorite) {
                                        Icon(Icons.Filled.Favorite, "已收藏", Modifier.align(Alignment.TopStart)
                                            .padding(8.dp).background(Color.Black.copy(alpha = .42f), CircleShape)
                                            .padding(6.dp).size(16.dp), tint = Color.White)
                                    }
                                    val badge = when {
                                        playing && isAudioBuffering -> "缓冲中"
                                        playing -> "暂停"
                                        music -> "音乐"
                                        item.mediaType == "live" -> "实况"
                                        images.isNotEmpty() -> "${images.size} 张"
                                        else -> durationLabel(item.duration).ifBlank { "视频" }
                                    }
                                    Text(badge, color = Color.White, fontSize = 11.sp, lineHeight = 16.sp,
                                        modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp)
                                            .background(Color.Black.copy(alpha = .66f), RoundedCornerShape(7.dp))
                                            .padding(horizontal = 7.dp, vertical = 3.dp))
                                }
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f).clickable { preview() }.padding(vertical = 6.dp)) {
                                        Text(item.title, fontWeight = FontWeight.SemiBold, fontSize = 14.sp,
                                            lineHeight = 19.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                        Text(platformName(item.platform), color = c.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                                    }
                                    WorkMenu(item, { viewModel.toggleFavorite(item.id, item.isFavorite) },
                                        { viewModel.reparseFromHistory(item); onNavigateToParse() },
                                        {
                                            val url = item.videoUrl.ifBlank { item.audioUrl.ifBlank { images.firstOrNull() ?: item.targetUrl } }
                                            copyToClipboard(context, "素材直链", url)
                                        }, { viewModel.deleteHistory(item.id) }, preview)
                                }
                            }
                        }
                    }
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
internal fun WorkFilters(active: Int, change: (Int) -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Row(modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(0 to "全部", 1 to "视频", 2 to "图集", 5 to "实况", 3 to "音乐", 4 to "收藏").forEach { (id, name) ->
            FilterChip(selected = id == active, onClick = { change(id) },
                label = { Text(name, fontWeight = if (id == active) FontWeight.Bold else FontWeight.Medium) },
                shape = CircleShape, border = null,
                colors = FilterChipDefaults.filterChipColors(containerColor = colors.surface,
                    selectedContainerColor = colors.primaryContainer, selectedLabelColor = colors.onPrimaryContainer))
        }
    }
}

@Composable
internal fun WorkMenu(
    item: ParseHistoryEntity,
    star: () -> Unit,
    reparse: () -> Unit,
    copy: () -> Unit,
    delete: () -> Unit,
    preview: (() -> Unit)? = null,
    copyLabel: String = "复制直链"
) {
    var open by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }, modifier = Modifier.testTag("work-menu-${item.id}")) {
            Icon(Icons.Outlined.MoreHoriz, "更多操作", tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            if (preview != null) DropdownMenuItem(text = { Text("作品详情") }, onClick = { open = false; preview() })
            DropdownMenuItem(text = { Text(if (item.isFavorite) "取消收藏" else "收藏") }, onClick = { open = false; star() })
            DropdownMenuItem(text = { Text(copyLabel) }, onClick = { open = false; copy() })
            if (item.mediaType != "audio" && item.videoUrl != item.targetUrl && item.targetUrl !in item.getImageList()) {
                DropdownMenuItem(text = { Text("重新解析") }, onClick = { open = false; reparse() })
            }
            DropdownMenuItem(text = { Text("移除记录", color = MaterialTheme.colorScheme.error) },
                onClick = { open = false; confirm = true })
        }
    }
    if (confirm) AlertDialog(onDismissRequest = { confirm = false },
        title = { Text("移除这条记录？") }, text = { Text("已经保存的文件会保留。") },
        confirmButton = { TextButton(onClick = { confirm = false; delete() }) { Text("移除") } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text("取消") } })
}

@Composable
internal fun Artwork(item: ParseHistoryEntity, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val icon = when {
        item.mediaType == "audio" -> Icons.Outlined.MusicNote
        item.isImageMedia() -> Icons.Outlined.PhotoLibrary
        else -> Icons.Outlined.PlayCircle
    }
    Box(modifier.clip(RoundedCornerShape(16.dp)).background(Brush.linearGradient(
        listOf(colors.primaryContainer, colors.secondaryContainer))), contentAlignment = Alignment.Center) {
        Icon(icon, null, Modifier.size(30.dp), tint = colors.onPrimaryContainer)
        val cover = item.coverUrl.ifBlank { item.getImageList().firstOrNull().orEmpty() }
        if (cover.isNotBlank()) AsyncImage(cover, item.title, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
    }
}

internal fun platformName(id: String) = when (id.lowercase()) {
    "twitter", "x" -> "X"
    "douyin" -> "抖音"
    "kuaishou" -> "快手"
    "xiaohongshu", "xhs" -> "小红书"
    "bilibili" -> "哔哩哔哩"
    "tiktok" -> "TikTok"
    "weibo" -> "微博"
    "music" -> "音乐"
    "wx_channels" -> "视频号"
    "other", "" -> "本地导入"
    else -> id
}

internal fun durationLabel(seconds: Double): String {
    if (!seconds.isFinite() || seconds <= 0.0) return ""
    return String.format(Locale.ROOT, "%02d:%02d", seconds.toInt() / 60, seconds.toInt() % 60)
}

internal fun workInfo(item: ParseHistoryEntity): String {
    val type = when (item.mediaType) {
        "audio" -> "音乐"
        "live" -> "实况"
        "image" -> "图集"
        else -> "视频"
    }
    val detail = if (item.isImageMedia()) "${item.getImageList().size} 张" else durationLabel(item.duration)
    return listOf(platformName(item.platform), type, detail).filter { it.isNotBlank() }.distinct().joinToString(" · ")
}

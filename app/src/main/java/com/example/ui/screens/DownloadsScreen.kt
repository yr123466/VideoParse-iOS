package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.TabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.data.download.DownloadManager
import com.example.data.local.DownloadEntity
import com.example.data.repository.ServiceLocator
import com.example.ui.components.FullscreenImageDialog
import com.example.ui.components.FullscreenVideoDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val downloadTabs = listOf("全部", "视频", "图片", "实况", "音乐")
private val downloadTabTypes = listOf("", "video", "image", "live", "music")

@Composable
fun DownloadsScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repo = remember { ServiceLocator.downloadRepository() }
    var selectedTab by remember { mutableIntStateOf(0) }
    var previewImageUri by remember { mutableStateOf<String?>(null) }
    var previewVideo by remember { mutableStateOf<Pair<String, String>?>(null) }
    val allFlow = remember(repo) { repo.getAll() }
    val all by allFlow.collectAsStateWithLifecycle(emptyList())

    val filtered = remember(all, selectedTab) {
        val type = downloadTabTypes[selectedTab]
        if (type.isEmpty()) all else all.filter { it.mediaType == type }
    }

    Column(modifier = modifier.fillMaxSize()) {
        androidx.compose.material3.ScrollableTabRow(selectedTabIndex = selectedTab, edgePadding = 8.dp) {
            downloadTabs.forEachIndexed { index, title ->
                Tab(
                    selected = selectedTab == index,
                    onClick = { selectedTab = index },
                    text = { Text(title, fontSize = 13.sp) }
                )
            }
        }

        if (filtered.isEmpty()) {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = Icons.Default.DownloadDone,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(48.dp)
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text("暂无下载记录", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 10.dp)
            ) {
                items(filtered, key = { it.id }) { item ->
                    DownloadRow(
                        item = item,
                        onOpen = {
                            when {
                                item.mimeType.startsWith("image/") -> previewImageUri = item.localUri
                                item.mimeType.startsWith("video/") -> previewVideo = item.localUri to item.title
                                else -> DownloadManager.openWithSystem(context, item.localUri, item.mimeType)
                            }
                        },
                        onDelete = {
                            scope.launch(Dispatchers.IO) {
                                DownloadManager.deleteLocalFile(context, item.localUri)
                                repo.deleteById(item.id)
                            }
                        }
                    )
                }
            }
        }
    }

    val imageUri = previewImageUri
    if (imageUri != null) {
        FullscreenImageDialog(
            images = listOf(imageUri),
            initialIndex = 0,
            onDismiss = { previewImageUri = null },
            remoteActionsEnabled = false
        )
    }
    val video = previewVideo
    if (video != null) {
        FullscreenVideoDialog(
            videoUrl = video.first,
            title = video.second,
            onDismiss = { previewVideo = null },
            localFile = true
        )
    }
}

@Composable
private fun DownloadRow(item: DownloadEntity, onOpen: () -> Unit, onDelete: () -> Unit) {
    val context = LocalContext.current
    val thumb by produceState<Any?>(
        initialValue = item.cover.ifBlank { null },
        key1 = item.localUri,
        key2 = item.mimeType,
        key3 = item.cover
    ) {
        value = withContext(Dispatchers.IO) {
            val cover = item.cover.ifBlank { null }
            when {
                item.mimeType.startsWith("video/") -> {
                    val local = DownloadManager.videoThumbnail(context, item.localUri)
                    if (local.isNotBlank()) local else cover
                }
                item.mimeType.startsWith("image/") -> item.localUri.ifBlank { item.cover }.ifBlank { null }
                else -> cover
            }
        }
    }
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .clickable(onClick = onOpen),
                contentAlignment = Alignment.Center
            ) {
                if (thumb != null) {
                    AsyncImage(
                        model = thumb,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.DownloadDone,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.title.ifBlank { item.fileName },
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${item.fileName} · ${formatSize(item.sizeBytes)}",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            OutlinedButton(onClick = onOpen) {
                Text("打开", fontSize = 12.sp)
            }
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = "删除",
                    tint = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

private fun formatSize(bytes: Long): String {
    if (bytes <= 0) return "未知大小"
    if (bytes >= 1024 * 1024) return String.format("%.1f MB", bytes / 1024.0 / 1024.0)
    return String.format("%.0f KB", bytes / 1024.0)
}

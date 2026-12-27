package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.filled.Download
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.data.download.DownloadProgressBus
import com.example.data.download.DownloadStatus
import com.example.data.model.ParseData
import com.example.data.repository.ServiceLocator
import com.example.ui.viewmodel.VideoParseViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 作者主页作品列表：数据来自自建节点（公开网关没有主页列表接口）。
 * 支持 全部/视频/图集 分类、仅看未下载、多选与批量下载。
 */
@Composable
fun UserPostsScreen(
    secId: String,
    viewModel: VideoParseViewModel,
    onOpenPost: (ParseData) -> Unit,
    modifier: Modifier = Modifier
) {
    val posts by viewModel.userPosts.collectAsStateWithLifecycle()
    val loading by viewModel.userPostsLoading.collectAsStateWithLifecycle()
    val hasMore by viewModel.userPostsHasMore.collectAsStateWithLifecycle()
    val error by viewModel.userPostsError.collectAsStateWithLifecycle()
    val downloadState by viewModel.downloadState.collectAsStateWithLifecycle()

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val downloadRepo = remember { ServiceLocator.downloadRepository() }

    var tab by remember { mutableIntStateOf(0) } // 0 全部 1 视频 2 图集
    var onlyUndownloaded by remember { mutableStateOf(false) }
    var downloadedUrls by remember { mutableStateOf<Set<String>>(emptySet()) }
    var selectionMode by remember { mutableStateOf(false) }
    var selectedKeys by remember { mutableStateOf<Set<String>>(emptySet()) }
    var batchRunning by remember { mutableStateOf(false) }
    var showConfirm by remember { mutableStateOf(false) }
    var refreshTick by remember { mutableIntStateOf(0) }

    LaunchedEffect(secId) {
        viewModel.loadUserPosts(secId, reset = true)
    }

    // 作品加载/分页/批量下载结束后，重新读取「已下载」记录
    LaunchedEffect(posts.size, loading, refreshTick) {
        if (!loading) {
            downloadedUrls = withContext(Dispatchers.IO) { downloadRepo.downloadedSourceUrls() }
        }
    }

    val filtered = remember(posts, tab, onlyUndownloaded, downloadedUrls) {
        posts.mapIndexedNotNull { index, post ->
            val tabOk = when (tab) {
                1 -> !isImagePost(post)
                2 -> isImagePost(post)
                else -> true
            }
            if (!tabOk) return@mapIndexedNotNull null
            if (onlyUndownloaded && isPostDownloaded(post, downloadedUrls)) return@mapIndexedNotNull null
            index to post
        }
    }

    val selectedPosts = remember(filtered, selectedKeys) {
        filtered.filter { (idx, post) -> selectedKeys.contains(post.stableKey(idx)) }.map { it.second }
    }

    // 切换分类/过滤后，清理已不在列表内的勾选项，避免计数与实际不符
    LaunchedEffect(filtered) {
        val alive = filtered.map { (idx, post) -> post.stableKey(idx) }.toSet()
        if (selectedKeys.any { it !in alive }) {
            selectedKeys = selectedKeys.filter { it in alive }.toSet()
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(selected = tab == 0, onClick = { tab = 0 }, label = { Text("全部") })
            FilterChip(selected = tab == 1, onClick = { tab = 1 }, label = { Text("视频") })
            FilterChip(selected = tab == 2, onClick = { tab = 2 }, label = { Text("图集") })
            Spacer(modifier = Modifier.weight(1f))
            TextButton(
                onClick = {
                    selectionMode = !selectionMode
                    if (!selectionMode) selectedKeys = emptySet()
                }
            ) {
                Text(if (selectionMode) "退出多选" else "多选")
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilterChip(
                selected = onlyUndownloaded,
                onClick = { onlyUndownloaded = !onlyUndownloaded },
                label = { Text(if (onlyUndownloaded) "仅看未下载" else "全部作品", fontSize = 12.sp) }
            )
            Spacer(modifier = Modifier.weight(1f))
            Text(
                text = "共 ${filtered.size} 个",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when {
                error != null && posts.isEmpty() && !loading -> {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(error ?: "作品列表获取失败", color = MaterialTheme.colorScheme.error)
                        Spacer(modifier = Modifier.height(8.dp))
                        Button(onClick = { viewModel.loadUserPosts(secId, reset = true) }) {
                            Text("重试")
                        }
                    }
                }
                posts.isEmpty() && loading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                posts.isEmpty() -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("该作者暂无作品", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                filtered.isEmpty() -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("没有符合条件的作品", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(vertical = 10.dp)
                    ) {
                        items(
                            items = filtered,
                            key = { (idx, post) -> post.stableKey(idx) }
                        ) { (idx, post) ->
                            val key = post.stableKey(idx)
                            UserPostRow(
                                post = post,
                                downloaded = isPostDownloaded(post, downloadedUrls),
                                selectionMode = selectionMode,
                                selected = selectedKeys.contains(key),
                                onOpen = { onOpenPost(post) },
                                onToggleSelect = {
                                    selectedKeys = if (selectedKeys.contains(key)) {
                                        selectedKeys - key
                                    } else {
                                        selectedKeys + key
                                    }
                                },
                                onDownload = { viewModel.downloadPost(post) }
                            )
                        }
                        if (hasMore) {
                            item {
                                Box(
                                    modifier = Modifier.fillMaxWidth().padding(8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (loading) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(20.dp),
                                            strokeWidth = 2.dp
                                        )
                                    } else {
                                        Button(onClick = { viewModel.loadMoreUserPosts() }) {
                                            Text("加载更多")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (selectionMode) {
            Surface(
                tonalElevation = 3.dp,
                shadowElevation = 6.dp,
                color = MaterialTheme.colorScheme.surface
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
                    val activeDownloading = batchRunning && downloadState.status == DownloadStatus.DOWNLOADING
                    if (activeDownloading) {
                        Text(
                            text = "正在下载：${downloadState.completedCount}/${downloadState.totalCount}" +
                                if (downloadState.currentItemName.isNotBlank()) " · ${downloadState.currentItemName}" else "",
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        LinearProgressIndicator(
                            progress = { downloadState.overallProgress.coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth().height(6.dp)
                        )
                    } else {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            val allSelected = filtered.isNotEmpty() &&
                                filtered.all { (idx, post) -> selectedKeys.contains(post.stableKey(idx)) }
                            Checkbox(
                                checked = allSelected,
                                onCheckedChange = {
                                    selectedKeys = if (allSelected) {
                                        emptySet()
                                    } else {
                                        filtered.map { (idx, post) -> post.stableKey(idx) }.toSet()
                                    }
                                }
                            )
                            Text("全选", fontSize = 13.sp)
                            Spacer(modifier = Modifier.weight(1f))
                            Text(
                                text = "已选 ${selectedPosts.size} 个",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Button(
                                onClick = { showConfirm = true },
                                enabled = selectedPosts.isNotEmpty() && !batchRunning
                            ) {
                                Text(if (selectedPosts.isNotEmpty()) "批量下载(${selectedPosts.size})" else "批量下载")
                            }
                        }
                    }
                }
            }
        }
    }

    if (showConfirm) {
        AlertDialog(
            onDismissRequest = { showConfirm = false },
            title = { Text("批量下载") },
            text = { Text("将批量下载 ${selectedPosts.size} 个作品（视频/图集），确定继续吗？") },
            confirmButton = {
                TextButton(onClick = {
                    showConfirm = false
                    val queued = viewModel.downloadPosts(selectedPosts)
                    if (queued > 0) {
                        batchRunning = true
                        Toast.makeText(context, "已加入下载队列：$queued 个", Toast.LENGTH_SHORT).show()
                        scope.launch {
                            waitForBatchFinish()
                            batchRunning = false
                            selectionMode = false
                            selectedKeys = emptySet()
                            refreshTick++
                        }
                    } else {
                        Toast.makeText(context, "所选作品没有可下载内容", Toast.LENGTH_SHORT).show()
                    }
                }) {
                    Text("继续")
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirm = false }) { Text("取消") }
            }
        )
    }
}

/** 等待本批投递的任务从忙碌回到空闲：先等 Service 开始干活，再等队列排空 */
private suspend fun waitForBatchFinish() {
    var guard = 0
    while (guard < 60) {
        val st = DownloadProgressBus.currentState()
        if (st.active != null || st.queued > 0) break
        delay(100)
        guard++
    }
    while (true) {
        val st = DownloadProgressBus.currentState()
        if (st.active == null && st.queued == 0) break
        delay(200)
    }
    delay(300)
}

private fun isImagePost(post: ParseData): Boolean = post.type == "image" || post.type == "live"

private fun postSourceUrl(post: ParseData): String {
    val id = post.awemeId
    return if (!id.isNullOrBlank()) "https://www.douyin.com/video/$id" else ""
}

private fun isPostDownloaded(post: ParseData, downloadedUrls: Set<String>): Boolean {
    val url = postSourceUrl(post)
    return url.isNotEmpty() && downloadedUrls.contains(url)
}

@Composable
private fun UserPostRow(
    post: ParseData,
    downloaded: Boolean,
    selectionMode: Boolean,
    selected: Boolean,
    onOpen: () -> Unit,
    onToggleSelect: () -> Unit,
    onDownload: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier.fillMaxWidth().clickable {
            if (selectionMode) onToggleSelect() else onOpen()
        }
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (selectionMode) {
                Checkbox(checked = selected, onCheckedChange = { onToggleSelect() })
                Spacer(modifier = Modifier.width(4.dp))
            }
            val cover = post.cover?.takeIf { it.isNotBlank() }
                ?: post.extractAllImages().firstOrNull()
            if (!cover.isNullOrBlank()) {
                AsyncImage(
                    model = cover,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(64.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = post.displayTitle().ifBlank { "未命名作品" },
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = if (isImagePost(post)) "图集 · ${post.imageCount()} 张" else "视频",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (downloaded) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "已下载",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
            if (!selectionMode) {
                IconButton(onClick = onDownload) {
                    Icon(
                        imageVector = Icons.Default.Download,
                        contentDescription = "下载"
                    )
                }
            }
        }
    }
}

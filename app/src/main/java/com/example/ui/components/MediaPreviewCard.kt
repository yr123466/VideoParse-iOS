package com.example.ui.components

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.media.MediaPlayer
import android.net.Uri
import android.widget.MediaController
import android.widget.Toast
import android.widget.VideoView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ViewCarousel
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import androidx.compose.runtime.LaunchedEffect
import coil.compose.AsyncImage
import com.example.data.model.MusicInfo
import com.example.data.remote.NetHeaders
import com.example.data.repository.VideoParseRepository
import com.example.ui.viewmodel.VideoParseViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun MediaPreviewCard(
    videoUrl: String?,
    coverUrl: String?,
    images: List<String>,
    music: MusicInfo?,
    onDownloadMusic: (() -> Unit)? = null,
    viewModel: VideoParseViewModel? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var isPlayingVideo by remember { mutableStateOf(false) }

    val hasImages = images.isNotEmpty()
    val hasVideo = !videoUrl.isNullOrBlank()

    // When both exist (e.g. Douyin LivePhoto), default to image gallery so multi-images are immediately visible
    var selectedMediaTab by remember(videoUrl, images) {
        mutableIntStateOf(if (hasImages) 0 else 1)
    }

    Column(modifier = modifier.fillMaxWidth()) {
        // Toggle switcher when both images and video are present
        if (hasImages && hasVideo) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = selectedMediaTab == 0,
                    onClick = { selectedMediaTab = 0 },
                    label = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.PhotoLibrary,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("高清图集 (${images.size}张)", fontSize = 12.sp)
                        }
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                    ),
                    modifier = Modifier.testTag("tab_switch_gallery")
                )

                FilterChip(
                    selected = selectedMediaTab == 1,
                    onClick = { selectedMediaTab = 1 },
                    label = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Videocam,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("动态视频 / 动图", fontSize = 12.sp)
                        }
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                    ),
                    modifier = Modifier.testTag("tab_switch_video")
                )
            }
        }

        // Content Display: In-App Multi-Image Gallery or Video Player
        if (hasImages && (selectedMediaTab == 0 || !hasVideo)) {
            ImageGalleryView(images = images, viewModel = viewModel)
        } else if (hasVideo) {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(16.dp))
                    .testTag("video_preview_card")
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    if (isPlayingVideo) {
                        AndroidView(
                            factory = { ctx ->
                                VideoView(ctx).apply {
                                    setVideoURI(Uri.parse(videoUrl))
                                    val controller = MediaController(ctx)
                                    controller.setAnchorView(this)
                                    setMediaController(controller)
                                    setOnPreparedListener { mp ->
                                        mp.isLooping = true
                                        start()
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        // Thumbnail with play button overlay
                        AsyncImage(
                            model = coverUrl ?: "",
                            contentDescription = "视频封面",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )

                        // Dark gradient overlay
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = 0.35f))
                        )

                        // Play Button
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primary,
                            shadowElevation = 6.dp,
                            modifier = Modifier
                                .align(Alignment.Center)
                                .size(64.dp)
                                .clickable { isPlayingVideo = true }
                                .testTag("play_video_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.PlayArrow,
                                    contentDescription = "播放视频",
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(36.dp)
                                )
                            }
                        }

                        // Top right external open button
                        IconButton(
                            onClick = {
                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(videoUrl)).apply {
                                    setDataAndType(Uri.parse(videoUrl), "video/*")
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                                try {
                                    context.startActivity(intent)
                                } catch (_: Exception) {
                                    val browserIntent = Intent(Intent.ACTION_VIEW, Uri.parse(videoUrl))
                                    context.startActivity(browserIntent)
                                }
                            },
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(8.dp)
                                .background(Color.Black.copy(alpha = 0.5f), CircleShape)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                contentDescription = "外部播放",
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }

        // Music player preview if available
        if (music != null && !music.url.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(10.dp))
            MusicPreviewBar(music = music, onDownloadMusic = onDownloadMusic)
        }
    }
}

@Composable
fun ImageGalleryView(
    images: List<String>,
    viewModel: VideoParseViewModel? = null
) {
    val pagerState = rememberPagerState(pageCount = { images.size })
    val coroutineScope = rememberCoroutineScope()
    var isFullscreenOpen by remember { mutableStateOf(false) }
    var initialFullscreenIndex by remember { mutableIntStateOf(0) }
    var isGridView by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
    ) {
        // Mode Header Strip (Carousel vs Grid View)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.PhotoLibrary,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "高清作品图集 · 共 ${images.size} 张",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            if (images.size > 1) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.clickable { isGridView = !isGridView }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (isGridView) Icons.Default.ViewCarousel else Icons.Default.GridView,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (isGridView) "画廊视图" else "九宫格视图",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }

        if (isGridView && images.size > 1) {
            // Grid Layout for multi-images (2 columns if 2/4 images, else 3 columns)
            val columns = if (images.size == 2 || images.size == 4) 2 else 3
            val rows = images.chunked(columns)

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                    .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                rows.forEachIndexed { rowIndex, rowImages ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        rowImages.forEachIndexed { colIndex, imgUrl ->
                            val itemIndex = rowIndex * columns + colIndex
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .aspectRatio(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                                    .clickable {
                                        initialFullscreenIndex = itemIndex
                                        isFullscreenOpen = true
                                    }
                            ) {
                                AsyncImage(
                                    model = imgUrl,
                                    contentDescription = "图集第 ${itemIndex + 1} 张",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )

                                // Number Badge
                                Surface(
                                    shape = RoundedCornerShape(bottomEnd = 8.dp),
                                    color = Color.Black.copy(alpha = 0.65f),
                                    modifier = Modifier.align(Alignment.TopStart)
                                ) {
                                    Text(
                                        text = "${itemIndex + 1}",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                        // Fill empty cells in last row
                        val remaining = columns - rowImages.size
                        repeat(remaining) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        } else {
            // Main Carousel Pager Card
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(4f / 3f)
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            ) {
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxSize()
                ) { page ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clickable {
                                initialFullscreenIndex = page
                                isFullscreenOpen = true
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        AsyncImage(
                            model = images[page],
                            contentDescription = "图片第 ${page + 1} 张",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }

                // Navigation Arrows for Carousel
                if (images.size > 1 && pagerState.currentPage > 0) {
                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.5f),
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .padding(start = 8.dp)
                            .size(34.dp)
                            .clickable {
                                coroutineScope.launch {
                                    pagerState.animateScrollToPage(pagerState.currentPage - 1)
                                }
                            }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "上一张",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                if (images.size > 1 && pagerState.currentPage < images.size - 1) {
                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.5f),
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .padding(end = 8.dp)
                            .size(34.dp)
                            .clickable {
                                coroutineScope.launch {
                                    pagerState.animateScrollToPage(pagerState.currentPage + 1)
                                }
                            }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = "下一张",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                // Top right: Fullscreen trigger chip
                Surface(
                    color = Color.Black.copy(alpha = 0.65f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(10.dp)
                        .clickable {
                            initialFullscreenIndex = pagerState.currentPage
                            isFullscreenOpen = true
                        }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Fullscreen,
                            contentDescription = "查看大图",
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "查看大图",
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }

                // Bottom right: Page indicator chip
                Surface(
                    color = Color.Black.copy(alpha = 0.65f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(12.dp)
                ) {
                    Text(
                        text = "${pagerState.currentPage + 1} / ${images.size}",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            // Horizontal thumbnail selector strip for quick in-app browsing
            if (images.size > 1) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    images.forEachIndexed { index, imgUrl ->
                        val isSelected = pagerState.currentPage == index
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .clickable {
                                    coroutineScope.launch {
                                        pagerState.animateScrollToPage(index)
                                    }
                                }
                        ) {
                            AsyncImage(
                                model = imgUrl,
                                contentDescription = "缩略图 ${index + 1}",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            if (isSelected) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = Color.Transparent,
                                    border = BorderStroke(2.5.dp, MaterialTheme.colorScheme.primary),
                                    modifier = Modifier.fillMaxSize()
                                ) {}
                            }
                        }
                    }
                }
            }
        }
    }

    // In-app Fullscreen Lightbox / Zoomable Image Viewer Dialog
    if (isFullscreenOpen) {
        FullscreenImageDialog(
            images = images,
            initialIndex = initialFullscreenIndex,
            onDismiss = { isFullscreenOpen = false },
            viewModel = viewModel
        )
    }
}

@Composable
fun FullscreenImageDialog(
    images: List<String>,
    initialIndex: Int,
    onDismiss: () -> Unit,
    viewModel: VideoParseViewModel? = null,
    remoteActionsEnabled: Boolean = true
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val repo = VideoParseRepository(context)
    val pagerState = rememberPagerState(
        initialPage = initialIndex.coerceIn(0, (images.size - 1).coerceAtLeast(0)),
        pageCount = { images.size }
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
        ) {
            // Horizontal Pager for Fullscreen Images with Smooth Left/Right Swipe
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize()
            ) { page ->
                var scale by remember(page) { mutableFloatStateOf(1f) }
                var offsetX by remember(page) { mutableFloatStateOf(0f) }
                var offsetY by remember(page) { mutableFloatStateOf(0f) }
                val isZoomed = scale > 1.05f

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(
                            if (isZoomed) {
                                Modifier.pointerInput(page) {
                                    detectTransformGestures { _, pan, zoom, _ ->
                                        scale = (scale * zoom).coerceIn(1f, 4f)
                                        if (scale > 1.05f) {
                                            offsetX += pan.x
                                            offsetY += pan.y
                                        } else {
                                            scale = 1f
                                            offsetX = 0f
                                            offsetY = 0f
                                        }
                                    }
                                }
                            } else {
                                Modifier
                            }
                        )
                        .pointerInput(page) {
                            detectTapGestures(
                                onDoubleTap = {
                                    if (scale > 1.2f) {
                                        scale = 1f
                                        offsetX = 0f
                                        offsetY = 0f
                                    } else {
                                        scale = 2.5f
                                    }
                                }
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    AsyncImage(
                        model = images.getOrNull(page) ?: "",
                        contentDescription = "高清大图第 ${page + 1} 张",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer(
                                scaleX = scale,
                                scaleY = scale,
                                translationX = offsetX,
                                translationY = offsetY
                            )
                    )
                }
            }

            // Left Navigation Arrow Button
            if (images.size > 1 && pagerState.currentPage > 0) {
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.55f),
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(start = 12.dp)
                        .size(44.dp)
                        .clickable {
                            coroutineScope.launch {
                                pagerState.animateScrollToPage(pagerState.currentPage - 1)
                            }
                        }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "上一张",
                            tint = Color.White,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }

            // Right Navigation Arrow Button
            if (images.size > 1 && pagerState.currentPage < images.size - 1) {
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.55f),
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = 12.dp)
                        .size(44.dp)
                        .clickable {
                            coroutineScope.launch {
                                pagerState.animateScrollToPage(pagerState.currentPage + 1)
                            }
                        }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = "下一张",
                            tint = Color.White,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }

            // Top Action Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .background(Color.Black.copy(alpha = 0.65f))
                    .padding(horizontal = 12.dp, vertical = 28.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "关闭",
                        tint = Color.White,
                        modifier = Modifier.size(24.dp)
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                Text(
                    text = "${pagerState.currentPage + 1} / ${images.size}",
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )

                IconButton(
                    onClick = {
                        val currentUrl = images.getOrNull(pagerState.currentPage) ?: ""
                        if (currentUrl.isNotBlank()) {
                            shareImage(context, currentUrl, coroutineScope)
                        }
                    }
                ) {
                    Icon(
                        imageVector = Icons.Default.Share,
                        contentDescription = "分享图片",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }

                if (remoteActionsEnabled) {
                // Copy single image link
                IconButton(
                    onClick = {
                        val currentUrl = images.getOrNull(pagerState.currentPage) ?: ""
                        if (currentUrl.isNotBlank()) {
                            copyToClipboard(context, "图片直链", currentUrl)
                        }
                    }
                ) {
                    Icon(
                        imageVector = Icons.Default.ContentCopy,
                        contentDescription = "复制图片直链",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }

                // Download this single image with real-time progress
                IconButton(
                    onClick = {
                        val currentUrl = images.getOrNull(pagerState.currentPage) ?: ""
                        if (currentUrl.isNotBlank()) {
                            if (viewModel != null) {
                                viewModel.downloadSingleImage(currentUrl, "image", pagerState.currentPage + 1)
                            } else {
                                val fileName = "image_${pagerState.currentPage + 1}_${System.currentTimeMillis()}.jpg"
                                val customDir = repo.getCustomSaveDirUri()
                                if (!customDir.isNullOrBlank()) {
                                    Toast.makeText(context, "正在下载当前图片至指定目录…", Toast.LENGTH_SHORT).show()
                                    coroutineScope.launch(Dispatchers.IO) {
                                        val res = repo.downloadToConfiguredDir(currentUrl, fileName, "image/jpeg")
                                        withContext(Dispatchers.Main) {
                                            res.onSuccess { msg ->
                                                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                            }.onFailure { err ->
                                                Toast.makeText(context, "自定义目录保存失败 (${err.message})，已转为系统默认下载", Toast.LENGTH_LONG).show()
                                                startDownload(context, currentUrl, fileName, "正在下载第 ${pagerState.currentPage + 1} 张图片")
                                            }
                                        }
                                    }
                                } else {
                                    startDownload(context, currentUrl, fileName, "正在下载第 ${pagerState.currentPage + 1} 张图片")
                                }
                            }
                        }
                    }
                ) {
                    Icon(
                        imageVector = Icons.Default.Download,
                        contentDescription = "保存当前图片",
                        tint = Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                }

                // Batch download all images in gallery with real-time progress
                if (images.size > 1) {
                    IconButton(
                        onClick = {
                            if (viewModel != null) {
                                viewModel.downloadBatchImages(images, "图集素材")
                            } else {
                                Toast.makeText(context, "正在批量保存 ${images.size} 张图片…", Toast.LENGTH_SHORT).show()
                                images.forEachIndexed { idx, url ->
                                    val fileName = "image_${idx + 1}_${System.currentTimeMillis()}.jpg"
                                    startDownload(context, url, fileName, "正在下载第 ${idx + 1}/${images.size} 张图片")
                                }
                            }
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Default.PhotoLibrary,
                            contentDescription = "批量保存全部图集",
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                }
            }

            // Bottom Thumbnail Preview Bar in Fullscreen
            if (images.size > 1) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .background(Color.Black.copy(alpha = 0.65f))
                        .padding(horizontal = 12.dp, vertical = 16.dp)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    images.forEachIndexed { index, imgUrl ->
                        val isSelected = pagerState.currentPage == index
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(Color.DarkGray)
                                .clickable {
                                    coroutineScope.launch {
                                        pagerState.animateScrollToPage(index)
                                    }
                                }
                        ) {
                            AsyncImage(
                                model = imgUrl,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            if (isSelected) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = Color.Transparent,
                                    border = BorderStroke(2.dp, Color.White),
                                    modifier = Modifier.fillMaxSize()
                                ) {}
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MusicPreviewBar(
    music: MusicInfo,
    onDownloadMusic: (() -> Unit)? = null
) {
    var isAudioPlaying by remember { mutableStateOf(false) }
    var mediaPlayer by remember { mutableStateOf<MediaPlayer?>(null) }
    var isAudioLoading by remember { mutableStateOf(false) }

    DisposableEffect(music.url) {
        onDispose {
            mediaPlayer?.release()
            mediaPlayer = null
        }
    }

    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .padding(12.dp)
                .fillMaxWidth()
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.MusicNote,
                        contentDescription = "背景音乐",
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(10.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = music.title ?: "背景原声音乐",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = music.author ?: "未知作者",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }

            if (onDownloadMusic != null && !music.url.isNullOrBlank()) {
                IconButton(
                    onClick = onDownloadMusic,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Download,
                        contentDescription = "下载音乐并保存至素材库",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            if (isAudioLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(24.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.primary
                )
            } else {
                IconButton(
                    onClick = {
                        val url = music.url ?: return@IconButton
                        if (isAudioPlaying) {
                            mediaPlayer?.pause()
                            isAudioPlaying = false
                        } else {
                            if (mediaPlayer == null) {
                                isAudioLoading = true
                                try {
                                    val player = MediaPlayer().apply {
                                        setDataSource(url)
                                        setOnPreparedListener {
                                            isAudioLoading = false
                                            start()
                                            isAudioPlaying = true
                                        }
                                        setOnCompletionListener {
                                            isAudioPlaying = false
                                        }
                                        setOnErrorListener { _, _, _ ->
                                            isAudioLoading = false
                                            isAudioPlaying = false
                                            true
                                        }
                                        prepareAsync()
                                    }
                                    mediaPlayer = player
                                } catch (_: Exception) {
                                    isAudioLoading = false
                                }
                            } else {
                                mediaPlayer?.start()
                                isAudioPlaying = true
                            }
                        }
                    }
                ) {
                    Icon(
                        imageVector = if (isAudioPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (isAudioPlaying) "暂停音乐" else "试听音乐",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
fun FullscreenVideoDialog(
    videoUrl: String,
    title: String,
    onDismiss: () -> Unit,
    viewModel: VideoParseViewModel? = null,
    localFile: Boolean = false
) {
    val context = LocalContext.current

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
        ) {
            // Video view player
            AndroidView(
                factory = { ctx ->
                    VideoView(ctx).apply {
                        setVideoURI(Uri.parse(videoUrl))
                        val controller = MediaController(ctx)
                        controller.setAnchorView(this)
                        setMediaController(controller)
                        setOnPreparedListener { mp ->
                            mp.isLooping = true
                            start()
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .align(Alignment.Center)
            )

            // Top Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .background(Color.Black.copy(alpha = 0.65f))
                    .padding(horizontal = 14.dp, vertical = 28.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "关闭",
                        tint = Color.White,
                        modifier = Modifier.size(24.dp)
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                Text(
                    text = title.ifBlank { "视频播放" },
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                if (!localFile) {
                // Download video button with real-time progress
                IconButton(
                    onClick = {
                        if (viewModel != null) {
                            viewModel.downloadVideo(videoUrl, title)
                        } else {
                            val fileName = "video_${System.currentTimeMillis()}.mp4"
                            startDownload(context, videoUrl, fileName, "正在下载视频")
                        }
                    }
                ) {
                    Icon(
                        imageVector = Icons.Default.Download,
                        contentDescription = "下载视频",
                        tint = Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                }
                }

                // Open externally
                IconButton(
                    onClick = {
                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(videoUrl)).apply {
                            setDataAndType(Uri.parse(videoUrl), "video/*")
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            if (localFile) addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        try {
                            context.startActivity(intent)
                        } catch (_: Exception) {
                            val browserIntent = Intent(Intent.ACTION_VIEW, Uri.parse(videoUrl))
                            context.startActivity(browserIntent)
                        }
                    }
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                        contentDescription = "外部播放器打开",
                        tint = Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                }

                if (!localFile) {
                // Copy link
                IconButton(
                    onClick = {
                        copyToClipboard(context, "视频直链", videoUrl)
                    }
                ) {
                    Icon(
                        imageVector = Icons.Default.ContentCopy,
                        contentDescription = "复制直链",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
                }

            }
        }
    }
}

private fun shareImage(context: Context, source: String, scope: CoroutineScope) {
    val appContext = context.applicationContext
    Toast.makeText(context, "正在准备分享…", Toast.LENGTH_SHORT).show()
    scope.launch {
        val prepared: Result<Pair<String, Uri>> = withContext(Dispatchers.IO) {
            runCatching {
                val bytes = readImageBytes(appContext, source)
                if (bytes.isEmpty()) throw IllegalStateException("图片内容为空")
                val mime = detectImageMime(bytes)
                val dir = File(appContext.cacheDir, "share")
                if (!dir.exists()) dir.mkdirs()
                dir.listFiles()?.forEach { it.delete() }
                val ext = when (mime) {
                    "image/png" -> ".png"
                    "image/webp" -> ".webp"
                    "image/gif" -> ".gif"
                    else -> ".jpg"
                }
                val file = File(dir, "share_${System.currentTimeMillis()}$ext")
                file.writeBytes(bytes)
                val uri = FileProvider.getUriForFile(appContext, "${appContext.packageName}.fileprovider", file)
                mime to uri
            }
        }
        prepared.onSuccess { (mime, uri) ->
            try {
                val send = Intent(Intent.ACTION_SEND).apply {
                    type = mime
                    putExtra(Intent.EXTRA_STREAM, uri)
                    clipData = ClipData.newUri(context.contentResolver, "image", uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                val chooser = Intent.createChooser(send, "分享图片").apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(chooser)
            } catch (_: Exception) {
                Toast.makeText(context, "没有可用的分享应用", Toast.LENGTH_SHORT).show()
            }
        }.onFailure { e ->
            Toast.makeText(context, "分享准备失败：${e.message ?: "未知错误"}", Toast.LENGTH_SHORT).show()
        }
    }
}

private fun readImageBytes(context: Context, source: String): ByteArray {
    return when {
        source.startsWith("content://") -> {
            context.contentResolver.openInputStream(Uri.parse(source))?.use { it.readBytes() }
                ?: throw IllegalStateException("无法读取图片")
        }
        source.startsWith("file://") -> File(Uri.parse(source).path ?: throw IllegalStateException("路径为空")).readBytes()
        source.startsWith("/") -> File(source).readBytes()
        else -> NetHeaders.openWithFallback(source, NetHeaders.downloadClient).use { response ->
            if (!response.isSuccessful) throw IllegalStateException(NetHeaders.describeHttpError(response.code))
            response.body?.bytes() ?: throw IllegalStateException("响应体为空")
        }
    }
}

private fun detectImageMime(bytes: ByteArray): String {
    if (bytes.size >= 3 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte()) return "image/jpeg"
    if (bytes.size >= 4 && bytes[0] == 0x89.toByte() && bytes[1] == 0x50.toByte() &&
        bytes[2] == 0x4E.toByte() && bytes[3] == 0x47.toByte()) return "image/png"
    if (bytes.size >= 3 && bytes[0].toInt().toChar() == 'G' && bytes[1].toInt().toChar() == 'I' &&
        bytes[2].toInt().toChar() == 'F') return "image/gif"
    if (bytes.size >= 12 && String(bytes, 0, 4, Charsets.US_ASCII) == "RIFF" &&
        String(bytes, 8, 4, Charsets.US_ASCII) == "WEBP") return "image/webp"
    return "image/jpeg"
}

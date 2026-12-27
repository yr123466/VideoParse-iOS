package com.example.ui.components

import android.app.DownloadManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DriveFileMove
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.ParseData
import com.example.data.repository.VideoParseRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ActionButtonsRow(
    data: ParseData,
    activeVideoUrl: String,
    viewModel: com.example.ui.viewmodel.VideoParseViewModel? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val repo = VideoParseRepository(context)

    val liveVideo = data.livePhoto?.firstOrNull()?.video
    val effectiveVideo = if (activeVideoUrl.isNotBlank()) activeVideoUrl else data.url ?: liveVideo ?: ""
    val allImages = data.extractAllImages()
    val hasVideo = effectiveVideo.isNotBlank()
    val hasImages = allImages.isNotEmpty()

    val rawTitle = (data.title ?: data.desc ?: "media").take(30).replace(Regex("[^a-zA-Z0-9\\u4e00-\\u9fa5_]"), "_")
    val defaultFileName = if (hasVideo) "${rawTitle}_${System.currentTimeMillis()}.mp4" else "${rawTitle}_${System.currentTimeMillis()}.jpg"

    // Helper for downloading video with real-time progress and retry support
    fun doDownloadVideo() {
        if (!hasVideo) {
            Toast.makeText(context, "未找到视频直链", Toast.LENGTH_SHORT).show()
            return
        }
        if (viewModel != null) {
            viewModel.downloadVideo(effectiveVideo, rawTitle)
            return
        }
        val customDir = repo.getCustomSaveDirUri()
        val videoFileName = "${rawTitle}_${System.currentTimeMillis()}.mp4"
        if (!customDir.isNullOrBlank()) {
            Toast.makeText(context, "正在下载至设置的指定目录…", Toast.LENGTH_SHORT).show()
            coroutineScope.launch(Dispatchers.IO) {
                val res = repo.downloadToConfiguredDir(effectiveVideo, videoFileName, "video/mp4")
                withContext(Dispatchers.Main) {
                    res.onSuccess { msg ->
                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                    }.onFailure { err ->
                        Toast.makeText(context, "自定义目录保存失败 (${err.message})，已转为系统默认下载", Toast.LENGTH_LONG).show()
                        startDownload(context, effectiveVideo, videoFileName, "正在下载无水印视频")
                    }
                }
            }
        } else {
            startDownload(context, effectiveVideo, videoFileName, "正在下载无水印视频")
        }
    }

    // Helper for batch downloading images with real-time progress and retry support
    fun doDownloadBatchImages() {
        if (allImages.isEmpty()) {
            Toast.makeText(context, "未找到可下载的图片", Toast.LENGTH_SHORT).show()
            return
        }
        if (viewModel != null) {
            viewModel.downloadBatchImages(allImages, rawTitle)
            return
        }
        val customDir = repo.getCustomSaveDirUri()
        if (!customDir.isNullOrBlank()) {
            Toast.makeText(context, "正在批量保存 ${allImages.size} 张图片至设置目录…", Toast.LENGTH_SHORT).show()
            coroutineScope.launch(Dispatchers.IO) {
                val res = repo.downloadBatchImages(allImages, rawTitle)
                withContext(Dispatchers.Main) {
                    res.onSuccess { count ->
                        Toast.makeText(context, "已成功保存全部 $count 张图片至自定义目录！", Toast.LENGTH_SHORT).show()
                    }.onFailure { err ->
                        Toast.makeText(context, "自定义目录保存失败 (${err.message})，已转入系统默认下载…", Toast.LENGTH_LONG).show()
                        allImages.forEachIndexed { index, imgUrl ->
                            startDownload(
                                context,
                                imgUrl,
                                "${rawTitle}_${index + 1}_${System.currentTimeMillis()}.jpg",
                                "正在下载第 ${index + 1}/${allImages.size} 张图片"
                            )
                        }
                    }
                }
            }
        } else {
            Toast.makeText(context, "已将 ${allImages.size} 张图片加入系统下载队列", Toast.LENGTH_SHORT).show()
            allImages.forEachIndexed { index, imgUrl ->
                startDownload(
                    context,
                    imgUrl,
                    "${rawTitle}_${index + 1}_${System.currentTimeMillis()}.jpg",
                    "正在下载第 ${index + 1}/${allImages.size} 张图片"
                )
            }
        }
    }

    // SAF Save As launcher (allows selecting arbitrary custom location and filename)
    val saveAsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(if (hasVideo) "video/mp4" else "image/jpeg")
    ) { targetUri ->
        if (targetUri != null) {
            val downloadUrl = if (hasVideo) effectiveVideo else allImages.firstOrNull() ?: ""
            if (downloadUrl.isNotBlank()) {
                Toast.makeText(context, "正在写入所选文件…", Toast.LENGTH_SHORT).show()
                coroutineScope.launch(Dispatchers.IO) {
                    val res = repo.writeStreamToUri(downloadUrl, targetUri)
                    withContext(Dispatchers.Main) {
                        res.onSuccess {
                            Toast.makeText(context, "文件已成功保存到指定目录！", Toast.LENGTH_SHORT).show()
                        }.onFailure { err ->
                            Toast.makeText(context, "保存失败: ${err.message}", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }
        }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        // Download Buttons Arrangement
        if (hasVideo && hasImages) {
            // Both video and images are present (e.g. Douyin LivePhoto or mixed media)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = { doDownloadBatchImages() },
                    contentPadding = PaddingValues(horizontal = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("download_all_images_button"),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                ) {
                    Icon(
                        imageVector = Icons.Default.PhotoLibrary,
                        contentDescription = "批量保存图集",
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("保存图集(${allImages.size})", maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 13.sp)
                }

                FilledTonalButton(
                    onClick = { doDownloadVideo() },
                    contentPadding = PaddingValues(horizontal = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("download_media_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Videocam,
                        contentDescription = "下载视频",
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("下载视频", maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 13.sp)
                }
            }
        } else if (hasImages) {
            // Pure Image album
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = { doDownloadBatchImages() },
                    contentPadding = PaddingValues(horizontal = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("download_all_images_button"),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                ) {
                    Icon(
                        imageVector = Icons.Default.Download,
                        contentDescription = "批量下载",
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("保存全部(${allImages.size}张)", maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 13.sp)
                }

                FilledTonalButton(
                    onClick = {
                        val firstUrl = allImages.firstOrNull() ?: ""
                        if (firstUrl.isNotBlank()) {
                            copyToClipboard(context, "图片直链", firstUrl)
                        }
                    },
                    contentPadding = PaddingValues(horizontal = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("copy_link_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.ContentCopy,
                        contentDescription = "复制直链",
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("复制直链", maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 13.sp)
                }
            }
        } else {
            // Pure Video
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = { doDownloadVideo() },
                    contentPadding = PaddingValues(horizontal = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("download_media_button"),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                ) {
                    Icon(
                        imageVector = Icons.Default.Download,
                        contentDescription = "下载",
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("下载视频", maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 13.sp)
                }

                FilledTonalButton(
                    onClick = {
                        if (effectiveVideo.isNotBlank()) {
                            copyToClipboard(context, "无水印直链", effectiveVideo)
                        } else {
                            Toast.makeText(context, "直链为空", Toast.LENGTH_SHORT).show()
                        }
                    },
                    contentPadding = PaddingValues(horizontal = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("copy_link_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.ContentCopy,
                        contentDescription = "复制直链",
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("复制直链", maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 13.sp)
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Secondary Utility Chips
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Save As (Select arbitrary folder)
            OutlinedButton(
                onClick = {
                    saveAsLauncher.launch(defaultFileName)
                },
                modifier = Modifier.height(38.dp).testTag("save_as_custom_button")
            ) {
                Icon(imageVector = Icons.Default.DriveFileMove, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("自选目录保存…")
            }

            // Live Photo (实况图：图 + 配套短视频成对保存)
            val livePhotos = data.livePhoto
            if (!livePhotos.isNullOrEmpty()) {
                Button(
                    onClick = {
                        if (viewModel != null) {
                            viewModel.downloadLivePhotos(livePhotos, rawTitle)
                        } else {
                            Toast.makeText(context, "实况图下载需从解析结果页触发", Toast.LENGTH_SHORT).show()
                        }
                    },
                    modifier = Modifier.height(38.dp).testTag("download_live_photo_button"),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary)
                ) {
                    Icon(imageVector = Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("下载实况图 (${livePhotos.size}组)")
                }
            }

            // Download & Save Audio to Material Library
            val effectiveMusic = data.getEffectiveMusic()
            if (effectiveMusic != null && !effectiveMusic.url.isNullOrBlank()) {
                val music = effectiveMusic
                val musicUrl = music.url.orEmpty()
                val musicTitle = (music.title ?: "原声音乐").ifBlank { "背景音乐" }.take(30).replace(Regex("[^a-zA-Z0-9\\u4e00-\\u9fa5_]"), "_")
                val musicAuthor = music.author ?: data.author?.name ?: "佚名"
                val audioFileName = "${musicTitle}_${System.currentTimeMillis()}.mp3"

                Button(
                    onClick = {
                        if (viewModel != null) {
                            viewModel.downloadAudio(
                                url = musicUrl,
                                title = music.title ?: "背景音乐",
                                author = musicAuthor,
                                coverUrl = music.cover ?: data.cover ?: ""
                            )
                            return@Button
                        }
                        val customDir = repo.getCustomSaveDirUri()
                        if (!customDir.isNullOrBlank()) {
                            Toast.makeText(context, "正在下载音乐至设置目录…", Toast.LENGTH_SHORT).show()
                            coroutineScope.launch(Dispatchers.IO) {
                                val res = repo.downloadToConfiguredDir(musicUrl, audioFileName, "audio/mpeg")
                                repo.saveAudioMaterial(
                                    title = music.title ?: "背景音乐",
                                    author = musicAuthor,
                                    audioUrl = musicUrl,
                                    coverUrl = music.cover ?: data.cover ?: "",
                                    platform = "music",
                                    originalInput = musicUrl
                                )
                                withContext(Dispatchers.Main) {
                                    res.onSuccess {
                                        Toast.makeText(context, "音乐已成功下载并收录至素材库！", Toast.LENGTH_SHORT).show()
                                    }.onFailure {
                                        startDownload(context, musicUrl, audioFileName, "正在下载背景音乐")
                                        Toast.makeText(context, "音乐已加入下载并收录至素材库！", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            }
                        } else {
                            startDownload(context, musicUrl, audioFileName, "正在下载背景音乐")
                            coroutineScope.launch(Dispatchers.IO) {
                                repo.saveAudioMaterial(
                                    title = music.title ?: "背景音乐",
                                    author = musicAuthor,
                                    audioUrl = musicUrl,
                                    coverUrl = music.cover ?: data.cover ?: "",
                                    platform = "music",
                                    originalInput = musicUrl
                                )
                            }
                            Toast.makeText(context, "已开始下载音乐，并已收录至素材库！", Toast.LENGTH_SHORT).show()
                        }
                    },
                    modifier = Modifier.height(38.dp).testTag("download_audio_button"),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary)
                ) {
                    Icon(imageVector = Icons.Default.MusicNote, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("下载音乐至素材库", fontSize = 12.sp)
                }

                OutlinedButton(
                    onClick = {
                        copyToClipboard(context, "背景音乐直链", musicUrl)
                    },
                    modifier = Modifier.height(38.dp).testTag("copy_audio_button")
                ) {
                    Icon(imageVector = Icons.Default.MusicNote, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("复制音乐链接", fontSize = 12.sp)
                }
            }

            // Copy Cover
            val coverUrl = data.cover
            if (!coverUrl.isNullOrBlank()) {
                OutlinedButton(
                    onClick = {
                        copyToClipboard(context, "封面链接", coverUrl)
                    },
                    modifier = Modifier.height(38.dp).testTag("copy_cover_button")
                ) {
                    Icon(imageVector = Icons.Default.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("复制高清封面")
                }
            }

            // Copy Text / Description
            val desc = data.desc ?: data.title
            if (!desc.isNullOrBlank()) {
                OutlinedButton(
                    onClick = {
                        copyToClipboard(context, "作品文案", desc)
                    },
                    modifier = Modifier.height(38.dp).testTag("copy_desc_button")
                ) {
                    Icon(imageVector = Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("复制作品文案")
                }
            }

            // Share via system sheet
            OutlinedButton(
                onClick = {
                    val shareUrl = if (hasVideo) effectiveVideo else allImages.firstOrNull() ?: ""
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, "${data.title.orEmpty()}\n无水印直链: $shareUrl")
                    }
                    context.startActivity(Intent.createChooser(intent, "分享媒体链接"))
                },
                modifier = Modifier.height(38.dp).testTag("share_media_button")
            ) {
                Icon(imageVector = Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("分享")
            }
        }
    }
}

fun copyToClipboard(context: Context, label: String, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    val clip = ClipData.newPlainText(label, text)
    clipboard.setPrimaryClip(clip)
    Toast.makeText(context, "$label 已复制到剪贴板", Toast.LENGTH_SHORT).show()
}

fun startDownload(context: Context, url: String, filename: String, desc: String) {
    try {
        val request = DownloadManager.Request(Uri.parse(url)).apply {
            setTitle(filename)
            setDescription(desc)
            setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, filename)
            setAllowedOverMetered(true)
            setAllowedOverRoaming(true)
            addRequestHeader("User-Agent", "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36")
        }
        val manager = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        manager.enqueue(request)
        Toast.makeText(context, "已加入系统下载队列，可在通知栏查看", Toast.LENGTH_SHORT).show()
    } catch (e: Exception) {
        val browserIntent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(browserIntent)
        Toast.makeText(context, "正在调用浏览器下载…", Toast.LENGTH_SHORT).show()
    }
}

package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.data.local.ParseHistoryEntity
import com.example.data.model.ParseData
import com.example.data.model.VideoBackupItem
import com.example.data.remote.OpenMedia
import com.example.data.remote.ShareLink
import com.example.ui.components.*
import com.example.ui.viewmodel.ParseUiState
import com.example.ui.viewmodel.VideoParseViewModel

internal fun twoPanes(width: Dp, scale: Float) =
    width >= 760.dp && width * .42f >= 292.dp * scale.coerceAtLeast(1f) && scale < 1.55f

@Composable
fun ParseScreen(
    viewModel: VideoParseViewModel,
    inputText: String,
    parseState: ParseUiState,
    detectedClipboardUrl: String?,
    onNavigateToMaterialLibrary: () -> Unit = {},
    modifier: Modifier = Modifier,
    onPlatforms: () -> Unit = {}
) {
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    var showLocal by rememberSaveable { mutableStateOf(false) }
    val history by viewModel.allHistory.collectAsStateWithLifecycle()
    if (showLocal) {
        LocalPanel(inputText, viewModel) { showLocal = false }
        return
    }

    fun submit(paste: Boolean = false) {
        if (parseState is ParseUiState.Loading) return
        focus.clearFocus()
        val value = if (paste || inputText.isBlank()) clipboardText(context) else inputText
        if (value.isBlank()) {
            Toast.makeText(context, "剪贴板里没有文字，请先复制作品链接", Toast.LENGTH_SHORT).show()
        } else {
            viewModel.pasteText(value)
            viewModel.parse()
        }
    }

    val input: @Composable () -> Unit = {
        ShareInput(
            inputText, detectedClipboardUrl, parseState is ParseUiState.Loading,
            viewModel::onInputChanged, { submit() },
            onQuick = { detectedClipboardUrl?.let { focus.clearFocus(); viewModel.parse(it) } },
            dismiss = viewModel::dismissClipboardBanner,
            local = { focus.clearFocus(); showLocal = true },
            platforms = { focus.clearFocus(); onPlatforms() },
            sample = { focus.clearFocus(); viewModel.fillSampleUrl(it) }
        )
    }
    val recents: @Composable () -> Unit = {
        RecentWorks(history, viewModel, onNavigateToMaterialLibrary)
    }
    val result: @Composable () -> Unit = {
        when (parseState) {
            ParseUiState.Idle -> recents()
            ParseUiState.Loading -> {
                Column(Modifier.fillMaxWidth().padding(vertical = 36.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 3.dp)
                    Text("正在获取作品", style = MaterialTheme.typography.titleMedium)
                    TextButton(onClick = { viewModel.closePreview() }) { Text("取消") }
                }
            }
            is ParseUiState.Error -> {
                val colors = MaterialTheme.colorScheme
                Surface(shape = RoundedCornerShape(22.dp), color = colors.errorContainer.copy(alpha = .55f)) {
                    Column(Modifier.fillMaxWidth().padding(18.dp)) {
                        Text(parseState.message, color = colors.onErrorContainer)
                        TextButton(onClick = {
                            when {
                                parseState.restricted -> viewModel.clearInput()
                                parseState.invalid -> submit(true)
                                else -> submit()
                            }
                        }) { Text(when {
                            parseState.restricted -> "更换链接"
                            parseState.invalid -> "重新粘贴"
                            else -> "重试"
                        }) }
                    }
                }
            }
            is ParseUiState.Success -> parseState.response.data?.let { data ->
                val record = history.firstOrNull { if (parseState.recordId != null) it.id == parseState.recordId
                    else it.targetUrl == parseState.source }
                key(parseState.response) {
                    ParseResultCard(data, parseState.response.platform ?: data.platform.orEmpty(), parseState.activeVideoUrl,
                        parseState.activeQualityLabel, viewModel::selectQuality, viewModel, record)
                }
            }
        }
    }
    BoxWithConstraints(modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        val wide = twoPanes(maxWidth, LocalDensity.current.fontScale)
        if (wide) {
            Row(Modifier.fillMaxSize().padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                Column(Modifier.weight(.43f).verticalScroll(rememberScrollState()).padding(top = 8.dp, bottom = 30.dp)) {
                    input()
                    if (parseState !is ParseUiState.Idle) recents()
                }
                Column(Modifier.weight(.57f).verticalScroll(rememberScrollState()).padding(top = 8.dp, bottom = 30.dp)) {
                    if (parseState is ParseUiState.Success) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text("作品预览", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                            TextButton(onClick = { viewModel.clearInput() }) { Text("新解析") }
                        }
                    }
                    result()
                }
            }
        } else {
            val detail = parseState is ParseUiState.Success
            // Reset scroll on a navigation change, not on quality or favorite updates.
            key(detail) {
                val scroll = rememberScrollState()
                LaunchedEffect(parseState is ParseUiState.Error) {
                    if (parseState is ParseUiState.Error) scroll.animateScrollTo(0)
                }
                Column(Modifier.widthIn(max = 660.dp).fillMaxSize().verticalScroll(scroll)
                    .padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 28.dp)) {
                    if (!detail) {
                        input()
                        Spacer(Modifier.height(12.dp))
                    }
                    result()
                    if (parseState is ParseUiState.Error) recents()
                }
            }
        }
    }
}

@Composable
private fun ShareInput(
    value: String, clipboard: String?, busy: Boolean, change: (String) -> Unit, submit: () -> Unit,
    onQuick: () -> Unit, dismiss: () -> Unit, local: () -> Unit, platforms: () -> Unit, sample: (String) -> Unit
) {
    val c = MaterialTheme.colorScheme
    var examples by remember { mutableStateOf(false) }
    Surface(Modifier.fillMaxWidth().testTag("input_container_card"), shape = RoundedCornerShape(26.dp),
        color = c.surface, border = BorderStroke(1.dp, c.outlineVariant)) {
        Column(Modifier.padding(16.dp)) {
            Row(Modifier.fillMaxWidth().heightIn(min = 88.dp)) {
                BasicTextField(value = value, onValueChange = change, enabled = !busy,
                    modifier = Modifier.weight(1f).heightIn(min = 76.dp).testTag("link-input").padding(3.dp),
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = c.onSurface),
                    cursorBrush = SolidColor(c.primary), maxLines = 4,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(onGo = { submit() }),
                    decorationBox = { editor ->
                        Box {
                            if (value.isEmpty()) Text("粘贴链接或分享文案", color = c.onSurfaceVariant)
                            editor()
                        }
                    })
                if (value.isNotEmpty()) {
                    IconButton(onClick = { change("") }, enabled = !busy) { Icon(Icons.Outlined.Cancel, "清空输入", tint = c.onSurfaceVariant) }
                } else {
                    IconButton(onClick = { examples = true }, enabled = !busy) { Icon(Icons.Outlined.HelpOutline, "查看示例", tint = c.onSurfaceVariant) }
                }
            }
            Button(onClick = submit, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp)
                .testTag("parse_button"), shape = RoundedCornerShape(18.dp)) {
                Icon(if (value.isBlank()) Icons.Outlined.ContentPaste else Icons.Outlined.Bolt, null, Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(if (busy) "正在解析" else if (value.isBlank()) "粘贴并解析" else "立即解析",
                    fontWeight = FontWeight.Bold, fontSize = 16.sp)
            }
        }
    }
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween) {
        TextButton(onClick = local, enabled = !busy, modifier = Modifier.testTag("local-panel")) {
            Icon(Icons.Outlined.Tune, null, Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("解析方式")
        }
        Spacer(Modifier.width(12.dp))
        TextButton(onClick = platforms, modifier = Modifier.testTag("nav_platforms_tab")) {
            Text("支持平台", color = c.onSurfaceVariant)
            Icon(Icons.Outlined.ChevronRight, null, Modifier.size(18.dp), tint = c.onSurfaceVariant)
        }
    }
    val hasBackup = remember(value) { ShareLink.first(value)?.let { OpenMedia.route(it) } != null }
    Text(if (hasBackup) "第三方服务处理作品链接，失败时可切换备用接口。" else "解析时会将作品链接发送至第三方服务。",
        style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant, modifier = Modifier.padding(horizontal = 8.dp))
    if (clipboard != null && clipboard != value && !busy) {
        Row(Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(16.dp)).background(c.primaryContainer),
            verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onQuick, modifier = Modifier.weight(1f).testTag("quick_parse_clipboard_button")) {
                Text("解析已复制的链接", color = c.onPrimaryContainer)
            }
            IconButton(onClick = dismiss) { Icon(Icons.Outlined.Close, "忽略", tint = c.onPrimaryContainer) }
        }
    }
    if (examples) {
        AlertDialog(onDismissRequest = { examples = false }, title = { Text("试试这些分享链接") },
            text = {
                Column {
                    Text("点选一条示例即可开始解析。")
                    listOf("抖音" to "https://v.douyin.com/UlLYRaUfLOY/", "豆包" to "https://www.doubao.com/thread/xb2J8bOUM4ePcAJph",
                        "哔哩哔哩" to "https://b23.tv/Hsrdls0").forEach { (name, link) ->
                        TextButton(onClick = { examples = false; sample(link) }) { Text(name) }
                    }
                }
            }, confirmButton = { TextButton(onClick = { examples = false }) { Text("关闭") } })
    }
}

@Composable
private fun RecentWorks(items: List<ParseHistoryEntity>, model: VideoParseViewModel, all: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("最近解析", fontSize = 19.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        TextButton(onClick = all) { Text("全部"); Icon(Icons.Outlined.ChevronRight, null, Modifier.size(18.dp)) }
    }
    if (items.isEmpty()) {
        Column(Modifier.fillMaxWidth().padding(vertical = 26.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(60.dp).background(c.primaryContainer, CircleShape), contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.History, null, tint = c.onPrimaryContainer, modifier = Modifier.size(28.dp))
            }
            Spacer(Modifier.height(14.dp))
            Text("解析过的作品会显示在这里", color = c.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        }
    }
    items.take(6).forEach { item ->
        key(item.id) {
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).clickable {
                focus.clearFocus()
                model.previewHistory(item)
            }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Artwork(item, Modifier.size(64.dp))
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(item.title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(4.dp))
                    Text(workInfo(item), color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodySmall)
                }
                WorkMenu(item, { model.toggleFavorite(item.id, item.isFavorite) },
                    { model.reparseFromHistory(item) }, { copyToClipboard(context, "作品链接", item.targetUrl) },
                    { model.deleteHistory(item.id) }, copyLabel = "复制作品链接")
            }
        }
    }
}

@Composable
fun ParseResultCard(
    data: ParseData,
    platform: String,
    activeVideoUrl: String,
    activeQuality: String,
    onQualitySelect: (url: String, label: String) -> Unit,
    viewModel: VideoParseViewModel? = null,
    record: ParseHistoryEntity? = null
) {
    val c = MaterialTheme.colorScheme
    var expanded by remember { mutableStateOf(false) }
    val images = data.extractAllImages()
    val music = data.getEffectiveMusic()
    val source = activeVideoUrl.ifBlank { data.url ?: data.livePhoto?.firstOrNull()?.video.orEmpty() }
    Column(Modifier.fillMaxWidth().testTag("parse_result_card")) {
        key(data) {
            MediaPreviewCard(source, data.cover ?: images.firstOrNull(), images, music,
                onDownloadMusic = if (music?.url.isNullOrBlank()) null else ({
                    viewModel?.downloadAudio(music?.url.orEmpty(), music?.title ?: "背景音乐",
                        music?.author ?: data.authorName(), music?.cover ?: data.cover.orEmpty())
                    Unit
                }), viewModel = viewModel)
        }
        Row(Modifier.padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(data.displayTitle().ifBlank { "作品预览" }, modifier = Modifier.weight(1f).clickable { expanded = !expanded },
                style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
                maxLines = if (expanded) Int.MAX_VALUE else 2, overflow = TextOverflow.Ellipsis)
            if (record != null && viewModel != null) {
                IconButton(onClick = { viewModel.toggleFavorite(record.id, record.isFavorite) }) {
                    Icon(if (record.isFavorite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                        if (record.isFavorite) "取消收藏" else "收藏", tint = if (record.isFavorite) c.error else c.onSurfaceVariant)
                }
            }
        }
        val authorId = data.authorSecUid
        val canOpen = !authorId.isNullOrBlank() && viewModel != null
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
            .clickable(enabled = canOpen, onClickLabel = "打开作者主页") { authorId?.let { viewModel?.openAuthorPosts(it) } }
            .testTag("open_author_posts_button").padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(38.dp).clip(CircleShape).background(c.primaryContainer), contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.Person, null, tint = c.onPrimaryContainer)
                if (data.authorAvatar().isNotBlank()) AsyncImage(data.authorAvatar(), "作者头像", Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            }
            Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                Text(data.authorName().ifBlank { platformName(platform) }, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
                val meta = listOf(if (data.authorName().isBlank()) "" else platformName(platform), data.publishTime.orEmpty().take(10),
                    if (images.isNotEmpty()) "${images.size} 张" else durationLabel(data.duration ?: 0.0)).filter { it.isNotBlank() }
                if (meta.isNotEmpty()) Text(meta.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
            }
            if (canOpen) Icon(Icons.AutoMirrored.Outlined.ArrowForward, null, tint = c.primary, modifier = Modifier.size(20.dp))
        }
        val options = buildList {
            val first = data.url
            if (!first.isNullOrBlank() && data.videoBackup.orEmpty().none { it.url == first })
                add(VideoBackupItem(label = data.quality ?: "默认", url = first))
            addAll(data.videoBackup.orEmpty().filter { !it.url.isNullOrBlank() })
        }.distinctBy { it.url }
        if (options.size > 1) {
            QualitySelector(data.quality ?: "默认", options, activeQuality, onQualitySelect, activeUrl = source,
                heading = if (data.isLivePhotoGallery()) "选择实况片段" else "清晰度与版本")
        }
        Spacer(Modifier.height(12.dp))
        ActionButtonsRow(data, source, viewModel)
        if (data.captionText().isNotBlank() && data.captionText() != data.displayTitle()) {
            Text(data.captionText(), color = c.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium,
                maxLines = if (expanded) Int.MAX_VALUE else 3, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 14.dp).clickable { expanded = !expanded })
        }
        Spacer(Modifier.height(12.dp))
        StatsRow(data.extra?.statistics, data.duration, data.sizeLabel)
        if (record != null && viewModel != null && record.mediaType != "audio" &&
            record.targetUrl != record.videoUrl && record.targetUrl !in record.getImageList()) {
            TextButton(onClick = { viewModel.reparseFromHistory(record) }) {
                Icon(Icons.Outlined.Refresh, null, Modifier.size(18.dp))
                Text("重新解析原作品")
            }
        }
    }
}

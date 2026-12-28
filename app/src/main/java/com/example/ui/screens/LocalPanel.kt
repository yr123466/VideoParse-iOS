package com.example.ui.screens

import android.annotation.SuppressLint
import android.content.Context
import android.webkit.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.activity.compose.BackHandler
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.example.data.model.*
import com.example.ui.viewmodel.VideoParseViewModel
import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.net.URI
import kotlin.coroutines.resume

internal enum class Route(val label: String, val home: String) {
    FIRST("线路一", "https://clickdown.net"),
    SECOND("线路二", "https://akvideo.cc");

    companion object {
        fun platform(link: String): String? {
            val host = safeUri(link)?.host?.lowercase() ?: return null
            fun matches(vararg domains: String) = domains.any { host == it || host.endsWith(".$it") }
            return when {
                matches("xiaohongshu.com","xhslink.com","xhslink.cn","rednote.com","xhscdn.com") -> "xiaohongshu"
                matches("douyin.com","iesdouyin.com") -> "douyin"
                matches("kuaishou.com","gifshow.com","kwai.com") -> "kuaishou"
                matches("x.com","twitter.com","t.co") -> "twitter"
                else -> null
            }
        }
        fun order(platform: String?): List<Route> = when (platform) {
            "xiaohongshu" -> listOf(SECOND, FIRST)
            null -> emptyList()
            else -> listOf(FIRST, SECOND)
        }
    }
}

internal fun safeUri(raw: String): URI? = runCatching { URI(raw) }.getOrNull()?.takeIf {
    val h = it.host.orEmpty().lowercase()
    it.scheme == "https" && it.userInfo == null && it.port in listOf(-1,443) &&
        h.contains('.') && h.lastOrNull()?.isLetter() == true && !h.endsWith(".local") && !h.endsWith(".localhost")
}

private fun String.publicText(): String = take(180).takeUnless {
    it.contains("://") || it.contains("www.", true) || Route.values().any { route ->
        it.contains(URI(route.home).host.substringBefore('.'),true)
    }
}.orEmpty()

internal fun extractMedia(rows: JSONArray, platform: String?): ParseResponse? {
    val seen = hashSetOf<String>()
    val images = mutableListOf<String>()
    val videos = mutableListOf<VideoBackupItem>()
    var info: JSONObject? = null
    for(i in 0 until minOf(rows.length(),80)) {
        val row = rows.optJSONObject(i) ?: continue
        val link = row.optString("url")
        val url = safeUri(link) ?: continue
        if (!seen.add(link)) continue
        val ext = url.path.orEmpty().substringAfterLast('/').substringAfterLast('.', "").lowercase()
        val type = row.optString("mediaType")
        when {
            ext in listOf("jpg","jpeg","webp","png","heic") || (ext.isEmpty() && type=="image") -> images.add(link)
            ext in listOf("mp4","mov","m4v") || (ext.isEmpty() && type=="video") -> videos.add(
                VideoBackupItem(label=row.optString("quality").publicText().ifBlank { "视频 ${videos.size+1}" },url=link)
            )
            else -> continue
        }
        if (info == null) info = row
    }
    val first = info ?: return null
    val data = ParseData(
        title=first.optString("title").publicText().ifBlank { "本地解析" },
        type=if (videos.isEmpty()) "image" else "video",
        author=AuthorInfo(name=first.optString("author").publicText()),
        url=videos.firstOrNull()?.url, quality=videos.firstOrNull()?.label,
        cover=first.optString("cover").takeIf { safeUri(it)!=null } ?: images.firstOrNull(),
        videoBackup=videos,images=images,platform=platform
    )
    return ParseResponse(code=200,platform=platform ?: "other",data=data)
}

private class NeedsVerification : Exception()
private suspend fun WebView.evaluate(script:String): String = suspendCancellableCoroutine { continuation ->
    evaluateJavascript(script) { value ->
        if (continuation.isActive) continuation.resume(value ?: "null")
    }
}

@SuppressLint("SetJavaScriptEnabled")
private suspend fun submit(context:Context, route:Route, link:String): ParseResponse? {
    val monitor = context.assets.open("observe.js").bufferedReader().use { it.readText() }
    val form = context.assets.open("form.js").bufferedReader().use { it.readText() }
    val web = WebView(context)
    var loaded = false
    var failed = false
    try {
        web.settings.apply {
            javaScriptEnabled = true
            javaScriptCanOpenWindowsAutomatically = false
            setSupportMultipleWindows(true)
            allowFileAccess = false
            allowContentAccess = false
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            cacheMode = WebSettings.LOAD_NO_CACHE
            mediaPlaybackRequiresUserGesture = true
        }
        CookieManager.getInstance().setAcceptThirdPartyCookies(web,false)
        fun allowed(url:String) = safeUri(url)?.host == URI(route.home).host
        val hook = WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)
        if(hook) WebViewCompat.addDocumentStartJavaScript(web, monitor,setOf(route.home))
        web.webViewClient = object: WebViewClient() {
            override fun shouldOverrideUrlLoading(v:WebView,r:WebResourceRequest):Boolean =
                !r.isForMainFrame || !allowed(r.url.toString())
            override fun onPageStarted(v:WebView,u:String,icon:android.graphics.Bitmap?) { loaded = false }
            override fun onPageFinished(v:WebView,u:String) {
                if (!allowed(u)) { failed=true; return }
                if (!hook) v.evaluateJavascript(monitor,null)
                loaded=true
            }
            override fun onReceivedError(v:WebView,r:WebResourceRequest,e:WebResourceError) {
                if(r.isForMainFrame) failed=true
            }
        }
        web.setDownloadListener { _,_,_,_,_ -> failed=true }
        web.layout(0,0,1024,1280)
        web.loadUrl(route.home+"/")
        var sent=false
        var last=""
        var stable=0
        return withTimeoutOrNull(40000L) {
            var response:ParseResponse? = null
            while(!failed && response==null) {
                delay(350)
                if(!loaded || !allowed(web.url.orEmpty())) continue
                val value = web.evaluate("(function(link,sent){\n$form\n})(${JSONObject.quote(link)},$sent)")
                when(val result=JSONTokener(value).nextValue()) {
                    "blocked" -> throw NeedsVerification()
                    "failed" -> break
                    "sent" -> sent=true
                    is JSONArray -> if (result.length()>0) {
                        stable = if(last==value) stable+1 else 0
                        last=value
                        if(stable>=2) response=extractMedia(result,Route.platform(link))
                    }
                }
            }
            response
        }
    } finally {
        web.stopLoading()
        web.destroy()
    }
}

@Composable
internal fun LocalPanel(input: String, viewModel: VideoParseViewModel, close:()->Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember { context.getSharedPreferences("route-counts", Context.MODE_PRIVATE) }
    val focus = LocalFocusManager.current
    var mode by rememberSaveable { mutableIntStateOf(0) }
    var source by rememberSaveable { mutableStateOf(input) }
    val link = remember(source) {
        com.example.data.remote.ShareLink.first(source).orEmpty().replaceFirst("http://", "https://")
    }
    val platform = Route.platform(link)
    val routes = Route.order(platform)
    var direct by rememberSaveable { mutableStateOf("") }
    var choice by remember(platform) { mutableStateOf(routes.firstOrNull()) }
    var ok by remember(source, mode) { mutableStateOf(false) }
    var preview by remember(source,direct,mode,choice) { mutableStateOf<ParseResponse?>(null) }
    var note by remember(source,direct,mode,choice) { mutableStateOf("") }
    var current by remember { mutableStateOf<Job?>(null) }
    var revision by remember { mutableIntStateOf(0) }
    fun finish(result: ParseResponse) {
        focus.clearFocus()
        viewModel.importLocal(link.takeIf { mode != 2 && platform!=null } ?: result.data?.url ?: result.data?.images?.firstOrNull().orEmpty(),result)
        close()
    }
    BackHandler { current?.cancel(); close() }
    Box(Modifier.fillMaxSize().imePadding().padding(12.dp),contentAlignment=Alignment.Center) {
        Surface(modifier=Modifier.widthIn(max=560.dp).fillMaxWidth(),shape=MaterialTheme.shapes.extraLarge,tonalElevation=3.dp) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Text("解析方式",style=MaterialTheme.typography.titleLarge,modifier=Modifier.weight(1f))
                    TextButton(onClick={current?.cancel();close()}) { Text("关闭") }
                }
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                    listOf("自动","辅助","手动").forEachIndexed { i,text ->
                        FilterChip(selected=mode==i,enabled=current==null,onClick={mode=i},label={Text(text)})
                    }
                }
                if(mode==2) {
                    OutlinedTextField(modifier=Modifier.fillMaxWidth(),value=direct,onValueChange={direct=it},label={Text("HTTPS 媒体直链，每行一条")},maxLines=3)
                    Button(modifier=Modifier.fillMaxWidth(),onClick={
                        focus.clearFocus()
                        val rows=JSONArray()
                        direct.split(Regex("\\s+")).take(80).forEach { rows.put(JSONObject().put("url",it)) }
                        preview=extractMedia(rows,null)
                        note=if(preview==null) "未识别到支持的媒体" else ""
                    }) { Text("识别链接") }
                } else {
                    OutlinedTextField(modifier=Modifier.fillMaxWidth(),value=source,onValueChange={source=it},enabled=current==null,label={Text("粘贴作品分享链接")},maxLines=4)
                    com.example.data.remote.OpenMedia.route(link)?.let { fallback ->
                        val id = "open.${fallback.channel}."
                        Text("公开接口 · 识别 ${prefs.getInt(id+"ok",0)}/${prefs.getInt(id+"total",0)}",style=MaterialTheme.typography.bodySmall)
                        OutlinedButton(enabled=current==null, onClick={viewModel.onInputChanged(link);viewModel.parse(link);close()}) { Text("使用综合解析") }
                    }
                    if(routes.isEmpty()) Text("支持抖音、小红书、快手和 X")
                    key(revision) {
                        routes.forEach { route ->
                            val id = "$platform.${route.name}"
                            Row(verticalAlignment=Alignment.CenterVertically) {
                                if(mode==1) RadioButton(selected=choice==route,onClick={choice=route},enabled=current==null)
                                Text(route.label,Modifier.weight(1f))
                                Text("识别 ${prefs.getInt(id+".ok",0)}/${prefs.getInt(id+".all",0)}")
                            }
                        }
                    }
                    Text(if(mode==0) "按顺序向第三方服务提交作品链接，成功或需要验证时停止。" else "仅向所选第三方服务提交链接，确认后再导入。",style=MaterialTheme.typography.bodySmall)
                    Row(verticalAlignment=Alignment.CenterVertically) {
                        Checkbox(checked=ok,onCheckedChange={ok=it},enabled=current==null)
                        Text("我有权处理此内容，并已获服务方自动解析许可",style=MaterialTheme.typography.bodySmall)
                    }
                    if(current==null) Button(modifier=Modifier.fillMaxWidth(),enabled=ok && routes.isNotEmpty(), onClick={
                        preview=null
                        current=scope.launch(start=CoroutineStart.LAZY) {
                            try {
                                for(route in routes.filter { mode==0 || it==choice }) {
                                    note="正在解析 · ${route.label}"
                                    val result=try { submit(context,route,link) }
                                    catch(e:CancellationException){throw e}
                                    catch(e:NeedsVerification){note="需要验证，已停止";return@launch}
                                    catch(_:Exception){null}
                                    ensureActive()
                                    val id="$platform.${route.name}"
                                    val edit=prefs.edit().putInt(id+".all",prefs.getInt(id+".all",0)+1)
                                    if(result!=null) edit.putInt(id+".ok",prefs.getInt(id+".ok",0)+1)
                                    edit.apply()
                                    revision++
                                    if(result!=null) {
                                        note=""
                                        if(mode==0) finish(result) else preview=result
                                        return@launch
                                    }
                                }
                                note="暂未获得可用媒体，请换一条作品链接"
                            } finally { current=null }
                        }
                        current?.start()
                    }) { Text(if(mode==0) "开始自动解析" else "预览解析结果") }
                    else TextButton(onClick={current?.cancel();note=""}) { Text("停止") }
                }
                if(note.isNotEmpty()) Text(note)
                preview?.let { result ->
                    Text(result.data?.title.orEmpty(),maxLines=2)
                    Text("视频 ${result.data?.videoBackup?.size ?: 0} 条 · 图片 ${result.data?.images?.size ?: 0} 张")
                    Button(modifier=Modifier.fillMaxWidth(),onClick={finish(result)}) { Text("导入快析") }
                }
            }
        }
    }
}

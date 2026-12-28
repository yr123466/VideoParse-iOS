package com.example.data.remote

import android.content.Context
import com.example.data.model.*
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException

internal class OpenMedia private constructor(val endpoint: HttpUrl, private val id: String?) {
    val channel = if (id==null) "xiaohongshu" else "twitter"
    private val prefix = "open.$channel."

    class Restricted : IOException("需要授权、验证或等待服务恢复，已停止切换")

    companion object {
        internal const val BACKUP_ID = "kx.open.backup"
        fun accessRestricted(message: String) = listOf("验证码", "需要验证", "登录", "无权", "权限不足", "私密",
            "付费", "请求过于频繁", "限流", "captcha", "login required", "private post", "paywall")
            .any { message.contains(it, ignoreCase = true) }

        private val client by lazy {
            OkHttpClient.Builder().callTimeout(18,TimeUnit.SECONDS).followRedirects(false)
                .followSslRedirects(false).retryOnConnectionFailure(false).build()
        }
        fun route(link:String): OpenMedia? {
            val uri=link.toHttpUrlOrNull() ?: return null
            if (uri.username.isNotEmpty() || uri.password.isNotEmpty() || uri.port != HttpUrl.defaultPort(uri.scheme)) return null
            fun matches(vararg roots:String) = roots.any { uri.host==it || uri.host.endsWith(".$it") }
            if(matches("twitter.com","x.com")) {
                val i=uri.pathSegments.indexOf("status")
                if(i<1) return null
                val id=uri.pathSegments.getOrNull(i+1)?.takeIf { it.matches(Regex("[0-9]{1,20}")) } ?: return null
                return OpenMedia(HttpUrl.Builder().scheme("https").host("api.fxtwitter.com")
                    .addPathSegments("2/status/$id").build(),id)
            }
            if(!matches("xhslink.com","xhslink.cn","xiaohongshu.com","rednote.com") || uri.encodedPath=="/")return null
            val clean=uri.newBuilder().scheme("https").port(443).fragment(null)
            uri.queryParameterNames.filterNot { it in setOf("xsec_token","xsec_source","source","note_id") }
                .forEach { clean.removeAllQueryParameters(it) }
            return OpenMedia(HttpUrl.Builder().scheme("https").host("api.odysphere.tech")
                .addPathSegments("jiexi/xhs").addQueryParameter("url",clean.build().toString()).build(),null)
        }

        fun safeMessage(raw:String?, fallback:String):String {
            if (raw.isNullOrBlank() || raw.length>180) return fallback
            val terms=listOf("://","ifphp.com","yokiasoft","bugpk","fxtwitter","odysphere","akvideo","clickdown","x-api-key","key=")
            return if (terms.any { raw.contains(it,true) }) fallback else raw
        }

        fun usable(r: ParseResponse):Boolean {
            if (r.code != 200) return false
            val d = r.data ?: return false
            val candidates = listOfNotNull(d.url) + d.videoBackup.orEmpty().mapNotNull { it.url } +
                d.images.orEmpty() + d.pics.orEmpty() + d.urls.orEmpty() + d.photos.orEmpty() +
                d.imageList.orEmpty() + d.imgList.orEmpty() + d.livePhoto.orEmpty().mapNotNull { it.image }
            return candidates.any {
                val address = it.toHttpUrlOrNull()
                address != null && address.isHttps && address.username.isEmpty() && address.password.isEmpty()
            }
        }

        fun resolve(primary:()->ParseResponse, fallback:()->ParseResponse):ParseResponse {
            val first = try {
                primary()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Restricted) {
                throw e
            } catch (e: Exception) {
                if (accessRestricted(e.message.orEmpty())) throw Restricted()
                null
            }
            if (first != null && (first.code in setOf(401, 402, 403, 429, 451) ||
                        first.code != 200 && accessRestricted(first.errorMessage()))) throw Restricted()
            if(first!=null && usable(first)) return first
            return fallback()
        }
    }
    private fun safe(value:String?):String? {
        val uri=value?.toHttpUrlOrNull() ?: return null
        if(uri.username.isNotEmpty() || uri.password.isNotEmpty() || uri.port!=HttpUrl.defaultPort(uri.scheme))return null
        val roots=if(id!=null) listOf("twimg.com") else listOf("xhscdn.com","xiaohongshu.com")
        if(roots.none { uri.host==it || uri.host.endsWith(".$it") })return null
        return uri.newBuilder().scheme("https").port(443).build().toString()
    }
    private fun JSONObject.clean(field:String) = optString(field).takeUnless { value ->
        value=="null" || listOf("fxtwitter.com","odysphere.tech","clickdown.net","akvideo.cc").any { value.contains(it,true) }
    }.orEmpty()
    private fun JSONArray?.objects():List<JSONObject> {
        if (this==null)return emptyList()
        return (0 until minOf(length(),100)).mapNotNull { optJSONObject(it) }
    }

    fun normalize(root:JSONObject):ParseResponse? {
        if(root.optInt("code")!=200)return null
        val body=root.optJSONObject(if(id==null) "data" else "status") ?: return null
        val author=body.optJSONObject("author") ?: JSONObject()
        if (author.optBoolean("protected"))return null
        val images=linkedSetOf<String>()
        val live=mutableListOf<LivePhotoItem>()
        val videos=mutableListOf<VideoBackupItem>()
        fun add(raw:String?,label:String) {
            val url=safe(raw) ?: return
            if(videos.none { it.url==url })videos.add(VideoBackupItem(url=url,label=label,quality=label))
        }
        val data=ParseData(platform=channel,author=AuthorInfo(author.clean("name"),author.clean("id"),
            safe(author.optString(if(id==null)"avatar" else "avatar_url"))))
        if(id!=null) {
            if(body.optString("id")!=id)return null
            data.desc=body.clean("text")
            data.title=data.desc
            val media=body.optJSONObject("media") ?: return null
            media.optJSONArray("photos").objects().mapNotNullTo(images) { safe(it.optString("url")) }
            val clips=media.optJSONArray("videos").objects()
            for((idx,v) in clips.take(8).withIndex()) {
                if(idx==0) {
                    data.cover=safe(v.optString("thumbnail_url"))
                    data.duration=v.optDouble("duration").takeIf { it.isFinite() }
                }
                val prefix=if(clips.size>1)"视频 ${idx+1} · " else ""
                v.optJSONArray("formats").objects().filter { it.optString("container")=="mp4" }
                    .sortedByDescending { it.optInt("bitrate") }.forEach {
                        val rate=it.optInt("bitrate")/1000
                        add(it.optString("url"), prefix+if(rate>0)"$rate kbps" else "MP4")
                    }
                if(v.optString("url").substringBefore('?').endsWith(".mp4",true)) add(v.optString("url"),prefix+"原画")
            }
        } else {
            data.desc=body.clean("desc")
            data.title=body.clean("title").ifBlank { data.desc.orEmpty().take(100) }
            data.cover=safe(body.optString("cover"))
            add(body.optString("url"),"原画")
            add(body.opt("video_backup") as? String,"备用")
            body.optJSONArray("video_backup").objects().forEach { add(it.optString("url"), it.clean("label")) }
            if(videos.isEmpty()){
                body.optJSONArray("images")?.let { a -> for(i in 0 until minOf(100,a.length())) safe(a.optString(i))?.let { images.add(it) } }
                for(pair in body.optJSONArray("live_photo").objects()) {
                    val image=safe(pair.optString("image")) ?: continue
                    val video=safe(pair.optString("video")) ?: continue
                    images.add(image)
                    live.add(LivePhotoItem(image,video))
                }
            }
        }
        if(images.isEmpty() && videos.isEmpty())return null
        data.type=when { videos.isNotEmpty()->"video"; live.isNotEmpty()->"live"; else->"image" }
        data.cover=data.cover ?: images.firstOrNull()
        data.images=images.toList()
        data.livePhoto=live
        // Present each live clip with its gallery position. Keep type and main URL unchanged.
        data.videoBackup=if (live.isEmpty()) videos else live.distinctBy { it.video }.map { item ->
            val label = "实况 · 第 " + (data.images.orEmpty().indexOf(item.image.orEmpty())+1) + " 张"
            VideoBackupItem(url=item.video,label=label,quality=label)
        }
        data.url=videos.firstOrNull()?.url
        data.quality=videos.firstOrNull()?.quality
        return ParseResponse(code=200,platform=channel,data=data,requestId=BACKUP_ID)
    }

    fun fetch(context:Context):ParseResponse {
        val stats=context.getSharedPreferences("route-counts",Context.MODE_PRIVATE)
        fun count(k:String)=stats.getInt(prefix+k,0)
        fun now()=System.currentTimeMillis()
        if (stats.getLong(prefix+"retry",0)>now()) throw IOException("备用接口暂时不可用，请稍后再试")
        stats.edit().putInt(prefix+"total",count("total")+1).apply()
        try {
            client.newCall(Request.Builder().url(endpoint).header("Accept","application/json").build()).execute().use { r ->
                if(r.code==429){
                    val seconds=r.header("Retry-After")?.toLongOrNull()?.coerceIn(60,86400) ?: 60L
                    stats.edit().putLong(prefix+"retry",now()+seconds*1000L).apply()
                }
                if(r.code in setOf(401, 402, 403, 429, 451)) throw Restricted()
                if(r.code!=200)throw IOException()
                val body=r.body ?: throw IOException()
                if(body.source().request(4_000_001L))throw IOException()
                val result=normalize(JSONObject(body.string())) ?: throw IOException()
                stats.edit().putInt(prefix+"ok",count("ok")+1).putInt(prefix+"failures",0).apply()
                return result
            }
        } catch(e:CancellationException) { throw e }
        catch(e:Restricted) { throw e }
        catch(_:Exception) {
            val n=count("failures")+1
            val edit=stats.edit().putInt(prefix+"failures",n%3)
            if(n>=3)edit.putLong(prefix+"retry",maxOf(stats.getLong(prefix+"retry",0),now()+60000))
            edit.apply()
            throw IOException("两条线路都未获取到媒体，请检查作品是否公开或稍后重试。")
        }
    }
}

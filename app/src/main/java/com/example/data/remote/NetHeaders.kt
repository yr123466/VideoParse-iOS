package com.example.data.remote

import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.net.URI
import java.util.concurrent.TimeUnit

/**
 * 抖音/火山 CDN 防盗链请求头统一入口。
 * 抖音 CDN 缺 UA / Referer 时会返回 403，或返回 200 但只给降级码流。
 */
object NetHeaders {

    const val USER_AGENT =
        "Mozilla/5.0 (iPhone; CPU iPhone OS 16_0 like Mac OS X) AppleWebKit/605.1.15 " +
            "(KHTML, like Gecko) Version/16.0 Mobile/15E148 Safari/604.1"

    const val USER_AGENT_DESKTOP =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"

    const val REFERER = "https://www.douyin.com/"

    private val CDN_HOST_SUFFIXES = listOf(
        "douyinvod.com", "douyinpic.com", "douyin.com", "amemv.com", "snssdk.com",
        "iesdouyin.com", "ixigua.com", "byteimg.com", "bytecdn.cn", "tiktokcdn.com", "tiktok.com"
    )

    fun needsReferer(url: String): Boolean {
        return try {
            val host = URI.create(url).host?.lowercase() ?: return false
            CDN_HOST_SUFFIXES.any { host == it || host.endsWith(".$it") }
        } catch (e: Exception) {
            false
        }
    }

    internal fun mediaRequest(request: Request): Request {
        val u=request.url
        if (request.header("Range")!=null || !u.isHttps || !u.host.endsWith(".xhscdn.com")
            || !u.encodedPath.endsWith(".mp4",ignoreCase=true)) return request
        return request.newBuilder().header("Range","bytes=0-").build()
    }

    internal fun completeRange(range: String?, length: Long): Boolean {
        if (length<=0 || range==null) return false
        return range == "bytes 0-${length-1}/$length"
    }

    val interceptor: Interceptor = Interceptor { chain ->
        val request = chain.request()
        val builder = request.newBuilder()
            .header("User-Agent", USER_AGENT)
            .header("Accept", "*/*")
            .header("Accept-Language", "zh-CN,zh;q=0.9")
        if (needsReferer(request.url.toString())) {
            builder.header("Referer", REFERER)
        }
        val media=mediaRequest(builder.build())
        val response=chain.proceed(media)
        if (response.code==206 && media.header("Range")=="bytes=0-" && media.url.host.endsWith(".xhscdn.com")
            && !completeRange(response.header("Content-Range"),response.body?.contentLength() ?: -1L)) {
            response.close()
            throw java.io.IOException("媒体未完整返回，请重新解析")
        }
        response
    }

    val downloadClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(90, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .retryOnConnectionFailure(true)
        .addInterceptor(interceptor)
        .build()

    fun buildRequest(url: String, desktopUa: Boolean): Request {
        val builder = Request.Builder()
            .url(url)
            .header("User-Agent", if (desktopUa) USER_AGENT_DESKTOP else USER_AGENT)
            .header("Accept", "*/*")
            .header("Accept-Language", "zh-CN,zh;q=0.9")
        if (needsReferer(url)) {
            builder.header("Referer", REFERER)
        }
        return builder.build()
    }

    fun openWithFallback(url: String, client: OkHttpClient): Response {
        var response = client.newCall(buildRequest(url, false)).execute()
        if (response.code == 403 || response.code == 401) {
            response.close()
            response = client.newCall(buildRequest(url, true)).execute()
        }
        return response
    }

    fun describeHttpError(code: Int): String = when (code) {
        403 -> "CDN 拒绝访问（403）：已带防盗链头仍被拒绝，该直链可能已过期，请重新解析后再下载"
        401 -> "CDN 需要鉴权（401），请重新解析后再试"
        404 -> "资源不存在（404），直链已失效，请重新解析"
        410 -> "资源已过期（410），请重新解析"
        429 -> "请求过于频繁（429），请稍后再试"
        in 500..599 -> "CDN 服务异常（$code），请稍后重试"
        else -> "下载失败：HTTP $code"
    }
}

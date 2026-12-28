package com.example.data.remote

import com.example.data.repository.AppPreferences
import com.squareup.moshi.Moshi
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.ResponseBody
import retrofit2.Call
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Query
import java.io.IOException
import java.util.concurrent.TimeUnit

/** BugPk-Api 公开网关接口 */
interface BugpkApi {
    @GET("api/svparse")
    fun parse(@Query("url") url: String): Call<BugpkResponse>

    @GET("api/dyjx")
    fun parseOriginal(@Query("url") url: String): Call<BugpkResponse>
}

object BugpkClient {
    const val BASE_URL = "https://api-new.ifphp.com/"
    const val PARSE_PATH = "api/svparse"
    const val API_SVPARSE = "svparse"
    const val API_DYJX = "dyjx"
    const val TEST_URL = "https://v.douyin.com/XBwlKFr1ya0/"

    val MOSHI: Moshi = Moshi.Builder()
        .add(BugpkMediaAdapter())
        .build()

    private val plainClient = OkHttpClient.Builder()
        .followRedirects(false).followSslRedirects(false)
        .callTimeout(25, TimeUnit.SECONDS)
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private val client: OkHttpClient = plainClient.newBuilder().followRedirects(false).followSslRedirects(false)
        .addInterceptor { chain ->
            val request = chain.request()
            val builder = request.newBuilder()
                .header("User-Agent", NetHeaders.USER_AGENT_DESKTOP)
                .header("Accept", "application/json")
                .header("Accept-Language", "zh-CN,zh;q=0.9")

            val key = AppPreferences.getBugpkApiKey()
            if (key.isNotEmpty()) {
                if (AppPreferences.getBugpkAuthMode() == AppPreferences.AUTH_QUERY) {
                    builder.url(request.url.newBuilder().addQueryParameter("key", key).build())
                } else {
                    builder.header("X-API-Key", key)
                }
            }
            chain.proceed(builder.build())
        }
        .build()

    private val api: BugpkApi = Retrofit.Builder()
        .baseUrl(BASE_URL)
        .client(client)
        .addConverterFactory(MoshiConverterFactory.create(MOSHI))
        .build()
        .create(BugpkApi::class.java)

    fun api(): BugpkApi = api

    @Throws(IOException::class)
    fun parse(url: String, apiCode: String = API_SVPARSE): BugpkResponse {
        val response = if (API_DYJX == apiCode) {
            api.parseOriginal(url).execute()
        } else {
            api.parse(url).execute()
        }
        if (response.code() in setOf(401, 402, 403, 429, 451)) throw OpenMedia.Restricted()
        if (!response.isSuccessful) {
            throw IOException(describeHttpError(response.code()))
        }
        val body = response.body() ?: throw IOException("接口返回内容为空")
        return body
    }

    @Throws(IOException::class)
    fun testConnection(key: String, apiCode: String = API_SVPARSE): BugpkResponse {
        val path = if (API_DYJX == apiCode) "api/$API_DYJX" else PARSE_PATH
        val httpUrl = (BASE_URL + path).toHttpUrlOrNull() ?: throw IOException("接口地址异常")
        val url = httpUrl.newBuilder().addQueryParameter("url", TEST_URL).build()
        val request = Request.Builder()
            .url(url)
            .get()
            .header("User-Agent", NetHeaders.USER_AGENT_DESKTOP)
            .header("Accept", "application/json")
            .header("X-API-Key", key)
            .build()
        plainClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException(describeHttpError(response.code))
            }
            val body: ResponseBody = response.body ?: throw IOException("接口返回内容为空")
            val parsed = MOSHI.adapter(BugpkResponse::class.java).fromJson(body.source())
                ?: throw IOException("接口返回内容无法解析")
            return parsed
        }
    }

    fun describeHttpError(code: Int): String = when (code) {
        400 -> "请求被拒绝（400）：Header 与 Query 的密钥不一致时网关会直接拒绝，请只保留一种"
        401 -> "接口密钥无效（401）：请到设置里填写新的密钥"
        403 -> "综合接口暂不可用（403），请核对额度与权限"
        404 -> "接口不存在（404）：网关地址可能已变更"
        429 -> "调用频率超限（429）：请稍后再试"
        in 500..599 -> "接口服务异常（$code）：请稍后重试"
        else -> "请求失败：HTTP $code"
    }
}

/** 自建解析节点接口（仅用于作者主页作品列表与短链重定向） */
interface DouyinApi {
    @POST("douyin/redirect/")
    fun redirect(@Body body: RedirectRequest): Call<RedirectResponse>

    @POST("douyin/video/")
    fun videoDetail(@Body body: VideoDetailRequest): Call<VideoDetailResponse>

    @POST("douyin/user/post/")
    fun userPosts(@Body body: UserPostsRequest): Call<UserPostsResponse>
}

object ApiClient {
    const val BASE_URL_OVERSEAS = "https://douyin-api-us.yokiasoft.com/"

    val MOSHI: Moshi = Moshi.Builder()
        .add(AuthorDataAdapter())
        .add(DouyinUrlListAdapter())
        .add(UserPostItemAdapter())
        .build()

    private val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .addInterceptor(NetHeaders.interceptor)
        .build()

    private val pingClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .writeTimeout(8, TimeUnit.SECONDS)
        .retryOnConnectionFailure(false)
        .build()

    private fun buildRetrofit(baseUrl: String): Retrofit {
        return Retrofit.Builder()
            .baseUrl(baseUrl)
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create(MOSHI))
            .build()
    }

    val redirectApi: DouyinApi = buildRetrofit(BASE_URL_OVERSEAS).create(DouyinApi::class.java)
    val videoApiOverseas: DouyinApi = buildRetrofit(BASE_URL_OVERSEAS).create(DouyinApi::class.java)

    class Node(
        val id: Int,
        val displayName: String,
        val hostLabel: String,
        val baseUrl: String,
        val api: DouyinApi
    )

    val nodes: List<Node> = listOf(
        Node(AppPreferences.API_OVERSEAS, "海外线路", "海外节点", BASE_URL_OVERSEAS, videoApiOverseas)
    )

    fun videoApiById(id: Int): DouyinApi {
        return nodes.firstOrNull { it.id == id }?.api ?: videoApiOverseas
    }

    fun pingNode(baseUrl: String): Int {
        val request = Request.Builder().url(baseUrl).head().build()
        val start = System.currentTimeMillis()
        return try {
            pingClient.newCall(request).execute().use { (System.currentTimeMillis() - start).toInt() }
        } catch (e: Exception) {
            -1
        }
    }

    fun pingAllNodes(): Map<Int, Int> {
        val result = java.util.concurrent.ConcurrentHashMap<Int, Int>()
        val threads = nodes.map { node ->
            Thread { result[node.id] = pingNode(node.baseUrl) }.also { it.start() }
        }
        threads.forEach { thread ->
            try {
                thread.join(12000)
            } catch (_: InterruptedException) {
            }
        }
        return result
    }
}

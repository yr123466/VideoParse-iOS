package com.example.data

import com.example.data.model.AppUpdateInfo
import okhttp3.OkHttpClient
import okhttp3.ResponseBody
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.GET
import retrofit2.http.Url
import java.util.concurrent.TimeUnit

interface MiscApiService {
    @GET("system-api/market/apis/5")
    suspend fun checkApiStatus(): ResponseBody

    @GET
    suspend fun checkUpdate(@Url url: String): AppUpdateInfo
}

object MiscApiClient {
    private val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(25, TimeUnit.SECONDS)
        .build()

    val service: MiscApiService = Retrofit.Builder()
        .baseUrl("https://api-new.ifphp.com/")
        .client(okHttpClient)
        .addConverterFactory(MoshiConverterFactory.create().asLenient())
        .build()
        .create(MiscApiService::class.java)
}

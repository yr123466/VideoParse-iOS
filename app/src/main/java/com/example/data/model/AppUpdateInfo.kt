package com.example.data.model

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class AppUpdateInfo(
    @Json(name = "version") val version: String? = "1.0.0",
    @Json(name = "versionCode") val versionCode: Int? = 1,
    @Json(name = "forceUpdate") val forceUpdate: Boolean? = false,
    @Json(name = "updateTitle") val updateTitle: String? = "发现新版本",
    @Json(name = "updateContent") val updateContent: String? = null,
    @Json(name = "downloadUrl") val downloadUrl: String? = null,
    @Json(name = "updateTime") val updateTime: String? = null,
    @Json(name = "updateSize") val updateSize: String? = null
)

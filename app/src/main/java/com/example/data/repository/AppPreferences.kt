package com.example.data.repository

import android.content.Context
import android.content.SharedPreferences

/**
 * 应用偏好设置：下载目录、解析引擎、节点、BugPk 密钥、主题等。
 */
object AppPreferences {

    private const val PREFS_NAME = "videoparse_prefs"
    private const val KEY_DOWNLOAD_DIR = "custom_save_dir_uri"
    private const val KEY_DOWNLOAD_DIR_NAME = "custom_save_dir_name"
    private const val KEY_API_SELECTION = "api_selection"
    private const val KEY_THEME_MODE = "theme_mode"
    private const val KEY_NODE_PINNED = "node_pinned"
    private const val KEY_NODE_LATENCY = "node_latency_"
    private const val KEY_AUTO_PICK_FASTEST = "auto_pick_fastest"
    private const val KEY_BUGPK_API_KEY = "bugpk_api_key"
    private const val KEY_BUGPK_AUTH_MODE = "bugpk_api_auth_mode"
    private const val KEY_PARSE_ENGINE = "parse_engine"
    private const val KEY_AUTO_PARSE_CLIPBOARD = "auto_parse_clipboard"
    private const val KEY_PREFER_HIGH_QUALITY = "prefer_high_quality"
    private const val KEY_DISCLAIMER_ACCEPTED = "disclaimer_accepted"

    const val API_PRIMARY = 0
    const val API_BACKUP = 1
    const val API_OVERSEAS = 2

    const val THEME_SYSTEM = 0
    const val THEME_LIGHT = 1
    const val THEME_DARK = 2

    const val AUTH_HEADER = 0
    const val AUTH_QUERY = 1

    const val ENGINE_SVPARSE = 0
    const val ENGINE_DYJX = 1
    const val ENGINE_SELF = 2

    private const val DEFAULT_NICKNAME = "葫芦侠亦然"
    private const val DEFAULT_QQ = ""

    private lateinit var prefs: SharedPreferences
    private var bundledKey = ""

    fun init(context: Context) {
        bundledKey = com.example.BuildConfig.BUGPK_API_KEY.ifBlank {
            runCatching { context.assets.open("provision.txt").bufferedReader().use { it.readLine().orEmpty().trim() } }.getOrDefault("")
        }
        prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    private fun sp(): SharedPreferences {
        if (!::prefs.isInitialized) {
            throw IllegalStateException("AppPreferences.init() 未调用")
        }
        return prefs
    }

    fun getNickname(): String = sp().getString("nickname", DEFAULT_NICKNAME) ?: DEFAULT_NICKNAME
    fun setNickname(value: String) { sp().edit().putString("nickname", value).apply() }

    fun getQqNumber(): String = sp().getString("qq_number", DEFAULT_QQ) ?: DEFAULT_QQ
    fun setQqNumber(value: String) { sp().edit().putString("qq_number", value).apply() }

    fun getQqAvatarUrl(): String? {
        val qq = getQqNumber()
        return if (qq.isNotEmpty()) "https://q1.qlogo.cn/g?b=qq&nk=$qq&s=640" else null
    }

    fun getCustomSaveDirUri(): String? = sp().getString(KEY_DOWNLOAD_DIR, null)
    fun getCustomSaveDirName(): String =
        sp().getString(KEY_DOWNLOAD_DIR_NAME, null)?.takeIf { it.isNotBlank() }
            ?: "系统默认下载目录 (Downloads)"

    fun setCustomSaveDir(uriStr: String, displayName: String) {
        sp().edit()
            .putString(KEY_DOWNLOAD_DIR, uriStr)
            .putString(KEY_DOWNLOAD_DIR_NAME, displayName)
            .apply()
    }

    fun resetCustomSaveDir() {
        sp().edit()
            .remove(KEY_DOWNLOAD_DIR)
            .remove(KEY_DOWNLOAD_DIR_NAME)
            .apply()
    }

    fun isUseCustomDownloadDir(): Boolean = !getCustomSaveDirUri().isNullOrEmpty()

    fun getCustomApiKey(): String? =
        sp().getString(KEY_BUGPK_API_KEY, "")?.trim()?.takeIf { it.isNotEmpty() }

    fun hasCustomApiKey(): Boolean = !getCustomApiKey().isNullOrBlank()

    fun setCustomApiKey(key: String) {
        val trimmed = key.trim()
        if (trimmed.isEmpty()) resetApiKey() else sp().edit().putString(KEY_BUGPK_API_KEY, trimmed).apply()
    }

    fun resetApiKey() { sp().edit().remove(KEY_BUGPK_API_KEY).apply() }

    fun getApiSelection(): Int = sp().getInt(KEY_API_SELECTION, API_PRIMARY)
    fun setApiSelection(value: Int) { sp().edit().putInt(KEY_API_SELECTION, value).apply() }

    fun getThemeMode(): Int = sp().getInt(KEY_THEME_MODE, THEME_SYSTEM)
    fun setThemeMode(value: Int) { sp().edit().putInt(KEY_THEME_MODE, value).apply() }

    fun getNodePinned(): Int = sp().getInt(KEY_NODE_PINNED, -1)
    fun setNodePinned(value: Int) { sp().edit().putInt(KEY_NODE_PINNED, value).apply() }

    fun getNodeLatency(nodeId: Int): Int = sp().getInt(KEY_NODE_LATENCY + nodeId, -1)
    fun setNodeLatency(nodeId: Int, latencyMs: Int) {
        sp().edit().putInt(KEY_NODE_LATENCY + nodeId, latencyMs).apply()
    }

    fun isAutoPickFastest(): Boolean = sp().getBoolean(KEY_AUTO_PICK_FASTEST, true)
    fun setAutoPickFastest(value: Boolean) { sp().edit().putBoolean(KEY_AUTO_PICK_FASTEST, value).apply() }

    fun getBugpkApiKey(): String {
        return getCustomApiKey()?.takeIf { it.isNotBlank() } ?: bundledKey
    }

    fun setBugpkApiKey(value: String?) {
        sp().edit().putString(KEY_BUGPK_API_KEY, value?.trim() ?: "").apply()
    }

    fun hasCustomBugpkApiKey(): Boolean = hasCustomApiKey()

    fun resetBugpkApiKey() { sp().edit().remove(KEY_BUGPK_API_KEY).apply() }

    fun getBugpkAuthMode(): Int = sp().getInt(KEY_BUGPK_AUTH_MODE, AUTH_HEADER)
    fun setBugpkAuthMode(value: Int) { sp().edit().putInt(KEY_BUGPK_AUTH_MODE, value).apply() }

    fun getParseEngine(): Int = sp().getInt(KEY_PARSE_ENGINE, ENGINE_SVPARSE)
    fun setParseEngine(value: Int) { sp().edit().putInt(KEY_PARSE_ENGINE, value).apply() }

    fun isAutoParseClipboard(): Boolean = sp().getBoolean(KEY_AUTO_PARSE_CLIPBOARD, true)
    fun setAutoParseClipboard(enabled: Boolean) { sp().edit().putBoolean(KEY_AUTO_PARSE_CLIPBOARD, enabled).apply() }

    fun isPreferHighQuality(): Boolean = sp().getBoolean(KEY_PREFER_HIGH_QUALITY, true)
    fun setPreferHighQuality(enabled: Boolean) { sp().edit().putBoolean(KEY_PREFER_HIGH_QUALITY, enabled).apply() }

    fun isDisclaimerAccepted(): Boolean = sp().getBoolean(KEY_DISCLAIMER_ACCEPTED, false)
    fun setDisclaimerAccepted(accepted: Boolean) { sp().edit().putBoolean(KEY_DISCLAIMER_ACCEPTED, accepted).apply() }

    fun maskKey(key: String): String {
        if (key.isEmpty()) return ""
        if (key.length <= 12) return key
        return key.substring(0, 10) + "…" + key.substring(key.length - 4)
    }
}

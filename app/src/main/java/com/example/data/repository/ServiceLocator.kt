package com.example.data.repository

import android.content.Context
import com.example.data.local.AppDatabase

/** 简单依赖容器。 */
object ServiceLocator {

    @Volatile private var initialized = false
    private lateinit var parseRepository: VideoParseRepository
    private lateinit var downloadRepository: DownloadRepository

    fun init(context: Context) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            AppPreferences.init(context)
            parseRepository = VideoParseRepository(context.applicationContext)
            downloadRepository = DownloadRepository(context.applicationContext)
            initialized = true
        }
    }

    fun parseRepository(): VideoParseRepository = parseRepository
    fun downloadRepository(): DownloadRepository = downloadRepository

    fun database(context: Context): AppDatabase = AppDatabase.getDatabase(context)
}

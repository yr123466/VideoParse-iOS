package com.example.data.download

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.data.local.DownloadEntity
import com.example.data.download.DownloadManager.SavedFile
import com.example.data.model.LivePhotoItem
import com.example.data.repository.ServiceLocator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.atomic.AtomicInteger

/**
 * 前台下载服务：串行队列，全程使用 Application 上下文写 MediaStore，
 * 进度通过 DownloadProgressBus 推快照，完成后由 Service 落库。
 */
class DownloadService : Service() {

    private val queue = LinkedBlockingQueue<DownloadTask>()
    private val queueLock = Any()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile private var active: DownloadTask? = null
    private var finishedCount = 0
    private var failedCount = 0
    private var expiredSource: String? = null
    private var lastFailure: String? = null
    private var restricted = false
    private var sessionTotal = 0
    private var started = false
    @Volatile private var normalShutdown = false
    private var workerRunning = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
        finishedCount = 0
        failedCount = 0
        sessionTotal = 0
        started = false
        normalShutdown = false
        queue.clear()
        active = null
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (ACTION_CANCEL == intent.action) {
            cancelAll()
            return START_NOT_STICKY
        }
        val task = fromIntent(intent)
        if (task == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (!started) {
            startForeground(NOTIFICATION_ID, buildNotification(null, 0, 0, 0))
            started = true
        }
        synchronized(queueLock) {
            normalShutdown = false
            queue.offer(task)
            sessionTotal++
        }
        ensureWorker()
        publishState()
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        if (!normalShutdown) {
            workerJob?.cancel()
        }
        active = null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
        publishState()
        scope.cancel()
        super.onDestroy()
    }

    private var workerJob: kotlinx.coroutines.Job? = null

    private fun ensureWorker() {
        if (workerRunning) return
        workerRunning = true
        workerJob = scope.launch {
            try {
                runLoop()
            } finally {
                workerRunning = false
            }
        }
    }

    private suspend fun runLoop() {
        while (true) {
            val task = queue.poll()
            if (task == null) {
                synchronized(queueLock) {
                    if (queue.isNotEmpty()) return@synchronized
                    normalShutdown = true
                }
                if (queue.isNotEmpty()) continue
                stopSelf()
                workerRunning = false
                return
            }
            active = task
            publishState()
            updateNotification(task)
            try {
                execute(task)
                task.success = true
                finishedCount++
                recordToDatabase(task)
            } catch (e: kotlinx.coroutines.CancellationException) {
                active = null
                throw e
            } catch (e: Throwable) {
                val http = e as? DownloadManager.MediaFailure
                if (http?.restricted == true) restricted = true
                expiredSource = task.sourceUrl.takeIf { http?.expired == true && it.isNotBlank() }
                lastFailure = if (http != null) http.message else "未能保存媒体，请检查网络和存储空间"
                task.error = lastFailure
                failedCount++
            } finally {
                active = null
            }
            publishState()
        }
    }

    private suspend fun execute(task: DownloadTask) {
        val app = applicationContext
        when (task.kind) {
            DownloadTask.Kind.VIDEO -> {
                val f = DownloadManager.downloadVideo(
                    app, task.url ?: "", task.author, task.title
                ) { done, total ->
                    task.subIndex = 1
                    task.subTotal = 1
                    task.bytesDone = done
                    task.bytesTotal = total
                    updateNotification(task)
                }
                task.saved = listOf(f)
            }
            DownloadTask.Kind.SINGLE_IMAGE -> {
                val f = DownloadManager.downloadImage(app, task.url ?: "", task.author, task.title, 0)
                task.saved = listOf(f)
            }
            DownloadTask.Kind.MUSIC -> {
                val f = DownloadManager.downloadMusic(app, task.url ?: "", task.author, task.title)
                task.saved = listOf(f)
            }
            DownloadTask.Kind.IMAGES -> {
                val all = mutableListOf<SavedFile>()
                val n = maxOf(1, task.imageUrls.size)
                for (i in 0 until n) {
                    task.subIndex = i + 1
                    task.bytesDone = 0
                    task.bytesTotal = 0
                    updateNotification(task)
                    all.add(
                        DownloadManager.downloadImage(
                            app, task.imageUrls[i], task.author, task.title, i + 1
                        ) { done, total ->
                            task.bytesDone = done
                            task.bytesTotal = total
                            updateNotification(task)
                        }
                    )
                }
                task.saved = all
            }
            DownloadTask.Kind.LIVE_PHOTO -> {
                val all = DownloadManager.downloadLivePhotos(app, task.livePhotos, task.author, task.title)
                task.subIndex = task.subTotal
                task.saved = all
            }
        }
    }

    private fun describe(e: Throwable): String {
        val msg = e.message
        return if (msg.isNullOrEmpty()) "下载失败（${e.javaClass.simpleName}）" else msg
    }

    private suspend fun recordToDatabase(task: DownloadTask) {
        val files = task.saved
        if (files.isEmpty()) return
        try {
            val repo = ServiceLocator.downloadRepository()
            val app = applicationContext
            for (f in files) {
                val e = DownloadEntity(
                    localUri = f.uri,
                    fileName = f.fileName,
                    mediaType = task.mediaType,
                    mimeType = f.mimeType,
                    title = task.title,
                    author = task.author,
                    cover = task.cover,
                    sourceUrl = task.sourceUrl,
                    sizeBytes = DownloadManager.sizeOf(app, f.uri)
                )
                repo.add(e)
            }
        } catch (_: Throwable) {
        }
    }

    private fun publishState() {
        val t = active
        val snap = t?.snapshot()
        val ratio = if (sessionTotal <= 0) 0f else {
            val activeRatio = if (snap == null) 0f else t!!.ratio()
            minOf(1f, (finishedCount + failedCount + activeRatio) / sessionTotal)
        }
        DownloadProgressBus.publish(
            DownloadProgressBus.State(queue.size, finishedCount, failedCount, sessionTotal, snap, ratio, lastFailure, expiredSource, restricted)
        )
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = getSystemService(NotificationManager::class.java) ?: return
        if (nm.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.download_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            setShowBadge(false)
            description = getString(R.string.download_channel_desc)
        }
        nm.createNotificationChannel(channel)
    }

    private fun updateNotification(task: DownloadTask) {
        if (!started) return
        val n = buildNotification(task, queue.size, finishedCount + failedCount, sessionTotal)
        val nm = getSystemService(NOTIFICATION_SERVICE) as? NotificationManager
        nm?.notify(NOTIFICATION_ID, n)
    }

    private fun buildNotification(
        task: DownloadTask?, queued: Int, done: Int, total: Int
    ): Notification {
        val open = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        var piFlags = PendingIntent.FLAG_UPDATE_CURRENT
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            piFlags = piFlags or PendingIntent.FLAG_IMMUTABLE
        }
        val contentIntent = PendingIntent.getActivity(this, 0, open, piFlags)
        val cancel = Intent(this, DownloadService::class.java).setAction(ACTION_CANCEL)
        val cancelIntent = PendingIntent.getService(this, 1, cancel, piFlags)

        val title: String
        val text: String
        var progress = 0
        var indeterminate = false
        if (task == null) {
            title = getString(R.string.download_notif_title)
            text = getString(R.string.download_notif_preparing)
            indeterminate = true
        } else {
            title = getString(R.string.download_notif_title)
            val sb = StringBuilder()
            if (total > 1) sb.append(done).append('/').append(total).append("  ")
            sb.append(task.title.ifEmpty { getString(R.string.download_unknown_file) })
            val sub = task.snapshot().subProgressText()
            if (sub.isNotEmpty()) sb.append("（").append(sub).append("）")
            text = sb.toString()
            val ratio = task.ratio()
            if (ratio < 0f) indeterminate = true else progress = (ratio * 100).toInt()
        }

        val b = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setProgress(100, progress, indeterminate)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setContentIntent(contentIntent)
            .setPriority(NotificationCompat.PRIORITY_LOW)
        if (task != null) {
            b.addAction(0, getString(R.string.dialog_cancel), cancelIntent)
        }
        return b.build()
    }

    private fun cancelAll() {
        queue.clear()
        workerJob?.cancel()
        workerRunning = false
        stopSelf()
    }

    private fun fromIntent(intent: Intent): DownloadTask? {
        return try {
            val id = intent.getIntExtra(EXTRA_TASK_ID, -1)
            val kindName = intent.getStringExtra(EXTRA_KIND)
            if (id < 0 || kindName == null) return null
            val kind = DownloadTask.Kind.valueOf(kindName)
            val title = intent.getStringExtra(EXTRA_TITLE) ?: ""
            val author = intent.getStringExtra(EXTRA_AUTHOR) ?: ""
            val url = intent.getStringExtra(EXTRA_URL)
            val cover = intent.getStringExtra(EXTRA_COVER) ?: ""
            val sourceUrl = intent.getStringExtra(EXTRA_SOURCE_URL) ?: ""
            val mediaType = intent.getStringExtra(EXTRA_MEDIA_TYPE) ?: ""

            val task = when (kind) {
                DownloadTask.Kind.VIDEO -> DownloadTask.video(id, url ?: "", author, title)
                DownloadTask.Kind.MUSIC -> DownloadTask.music(id, url ?: "", author, title)
                DownloadTask.Kind.SINGLE_IMAGE -> DownloadTask.singleImage(id, url ?: "", author, title)
                DownloadTask.Kind.IMAGES -> DownloadTask.images(
                    id, intent.getStringArrayListExtra(EXTRA_IMAGE_URLS) ?: emptyList(), author, title
                )
                DownloadTask.Kind.LIVE_PHOTO -> {
                    val imgs = intent.getStringArrayListExtra(EXTRA_IMAGE_URLS + "_i") ?: arrayListOf()
                    val vids = intent.getStringArrayListExtra(EXTRA_IMAGE_URLS + "_v") ?: arrayListOf()
                    val refs = mutableListOf<LivePhotoItem>()
                    val n = minOf(imgs.size, vids.size)
                    for (i in 0 until n) {
                        refs.add(LivePhotoItem().apply { image = imgs[i]; video = vids[i] })
                    }
                    DownloadTask.livePhoto(id, refs, author, title)
                }
            }
            task.withMeta(mediaType, cover, sourceUrl)
        } catch (e: Throwable) {
            null
        }
    }

    companion object {
        private const val EXTRA_TASK_ID = "task_id"
        private const val EXTRA_KIND = "kind"
        private const val EXTRA_TITLE = "title"
        private const val EXTRA_AUTHOR = "author"
        private const val EXTRA_URL = "url"
        private const val EXTRA_IMAGE_URLS = "image_urls"
        private const val EXTRA_COVER = "cover"
        private const val EXTRA_SOURCE_URL = "source_url"
        private const val EXTRA_MEDIA_TYPE = "media_type"
        private const val ACTION_START = "com.example.action.DOWNLOAD_START"
        private const val ACTION_CANCEL = "com.example.action.DOWNLOAD_CANCEL"
        private const val CHANNEL_ID = "download_progress"
        private const val NOTIFICATION_ID = 1001

        private val TASK_ID = AtomicInteger(1)

        private fun nextId(): Int = TASK_ID.getAndIncrement()

        fun cancel(context: Context) {
            try {
                val intent = Intent(context, DownloadService::class.java).setAction(ACTION_CANCEL)
                context.startService(intent)
            } catch (_: Exception) {
            }
        }

        fun enqueueVideo(
            c: Context, url: String, author: String, title: String,
            cover: String = "", sourceUrl: String = ""
        ): Int = enqueue(c, DownloadTask.video(nextId(), url, author, title).withMeta("video", cover, sourceUrl))

        fun enqueueImages(
            c: Context, urls: List<String>, author: String, title: String,
            cover: String = "", sourceUrl: String = ""
        ): Int = enqueue(c, DownloadTask.images(nextId(), urls, author, title).withMeta("image", cover, sourceUrl))

        fun enqueueSingleImage(
            c: Context, url: String, author: String, title: String,
            cover: String = "", sourceUrl: String = ""
        ): Int = enqueue(c, DownloadTask.singleImage(nextId(), url, author, title).withMeta("image", cover, sourceUrl))

        fun enqueueMusic(
            c: Context, url: String, author: String, title: String,
            cover: String = "", sourceUrl: String = ""
        ): Int = enqueue(c, DownloadTask.music(nextId(), url, author, title).withMeta("music", cover, sourceUrl))

        fun enqueueLivePhotos(
            c: Context, items: List<LivePhotoItem>, author: String, title: String,
            cover: String = "", sourceUrl: String = ""
        ): Int = enqueue(c, DownloadTask.livePhoto(nextId(), items, author, title).withMeta("live", cover, sourceUrl))

        private fun enqueue(context: Context, task: DownloadTask): Int {
            val intent = Intent(context, DownloadService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_TASK_ID, task.id)
                putExtra(EXTRA_KIND, task.kind.name)
                putExtra(EXTRA_TITLE, task.title)
                putExtra(EXTRA_AUTHOR, task.author)
                putExtra(EXTRA_URL, task.url)
                putExtra(EXTRA_COVER, task.cover)
                putExtra(EXTRA_SOURCE_URL, task.sourceUrl)
                putExtra(EXTRA_MEDIA_TYPE, task.mediaType)
                if (task.imageUrls.isNotEmpty()) {
                    putStringArrayListExtra(EXTRA_IMAGE_URLS, ArrayList(task.imageUrls))
                }
                if (task.livePhotos.isNotEmpty()) {
                    val imgs = ArrayList<String>()
                    val vids = ArrayList<String>()
                    for (ref in task.livePhotos) {
                        imgs.add(ref.image ?: "")
                        vids.add(ref.video ?: "")
                    }
                    putStringArrayListExtra(EXTRA_IMAGE_URLS + "_i", imgs)
                    putStringArrayListExtra(EXTRA_IMAGE_URLS + "_v", vids)
                }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
            return task.id
        }
    }
}

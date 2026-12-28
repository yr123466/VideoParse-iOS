package com.example.data.download

import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.documentfile.provider.DocumentFile
import com.example.data.model.LivePhotoItem
import com.example.data.remote.NetHeaders
import com.example.data.repository.AppPreferences
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.OutputStream

/**
 * 文件下载与本地文件操作。同步方法，需在后台线程调用。
 */
object DownloadManager {
    internal class MediaFailure(val code: Int) : java.io.IOException(NetHeaders.describeHttpError(code)) {
        val expired get() = code == 404 || code == 410
        val restricted get() = code in setOf(401, 402, 403, 429, 451)
    }

    private fun checkedBody(response: okhttp3.Response): okhttp3.ResponseBody {
        if (!response.isSuccessful) throw MediaFailure(response.code)
        val body = response.body ?: throw java.io.IOException("媒体响应为空")
        val mime = body.contentType()
        if (mime?.type == "text" || mime?.subtype in setOf("json", "xml", "xhtml+xml"))
            throw java.io.IOException("返回内容不是媒体文件，已停止保存")
        return body
    }


    private const val MAX_SEGMENT_LEN = 40
    private const val MAX_BASE_LEN = 100

    class SavedFile(val fileName: String, val uri: String, val mimeType: String) {
        override fun toString(): String = fileName
    }


    /* ---------- 对外下载接口 ---------- */

    @Throws(Exception::class)
    fun downloadVideo(
        context: Context,
        videoUrl: String,
        author: String,
        title: String,
        onProgress: ((Long, Long) -> Unit)? = null
    ): SavedFile {
        val base = buildBaseName(author, title)
        val fileName = "$base.mp4"
        if (AppPreferences.isUseCustomDownloadDir()) {
            val name = downloadToCustomDir(context, videoUrl, fileName, "video/mp4", onProgress)
            return SavedFile(name, customDirUri(context, name), "video/mp4")
        }
        return downloadVideoToMediaStore(context, videoUrl, fileName, author, onProgress)
    }

    @Throws(Exception::class)
    fun downloadImage(
        context: Context,
        imageUrl: String,
        author: String,
        title: String,
        index: Int,
        onProgress: ((Long, Long) -> Unit)? = null
    ): SavedFile {
        var base = buildBaseName(author, title)
        if (index > 0) base += "_$index"
        val fileName = "$base.jpg"
        if (AppPreferences.isUseCustomDownloadDir()) {
            val name = downloadToCustomDir(context, imageUrl, fileName, "image/jpeg", onProgress)
            return SavedFile(name, customDirUri(context, name), "image/jpeg")
        }
        return downloadImageToMediaStore(context, imageUrl, fileName, author, onProgress)
    }

    @Throws(Exception::class)
    fun downloadMusic(
        context: Context,
        musicUrl: String,
        author: String,
        title: String,
        onProgress: ((Long, Long) -> Unit)? = null
    ): SavedFile {
        var base = buildBaseName(author, title)
        if (base.isEmpty()) base = "背景音乐"
        val fileName = "$base.mp3"
        if (AppPreferences.isUseCustomDownloadDir()) {
            val name = downloadToCustomDir(context, musicUrl, fileName, "audio/mpeg", onProgress)
            return SavedFile(name, customDirUri(context, name), "audio/mpeg")
        }
        return downloadMusicToMediaStore(context, musicUrl, fileName, author, onProgress)
    }

    @Throws(Exception::class)
    fun downloadLivePhoto(
        context: Context,
        imageUrl: String,
        videoUrl: String,
        author: String,
        title: String,
        index: Int
    ): Array<SavedFile> {
        var base = buildBaseName(author, title)
        base = if (index > 0) "${base}_${index}_live" else "${base}_live"
        val imageName = "$base.jpg"
        val authorDir = authorDirName(author)

        val tmpVideo = File(context.cacheDir, "live_${System.currentTimeMillis()}_${index}.mp4")
        return try {
            FileOutputStream(tmpVideo).use { out -> downloadFileToStream(videoUrl, out, null) }
            val videoSize = tmpVideo.length()
            if (videoSize <= 0L) throw Exception("实况图视频为空")
            val imageBytes = downloadBytes(imageUrl)
            val header = MotionPhotoMuxer.buildHeader(imageBytes, videoSize)
            saveMuxedLivePhoto(context, header, tmpVideo, imageName, authorDir)
        } catch (e: Exception) {
            if (e is java.io.IOException) throw e
            // 合成失败时退回为分离的图片与视频，至少保证用户拿到内容
            saveSeparatedLivePhoto(context, imageUrl, videoUrl, authorDir, base)
        } finally {
            tmpVideo.delete()
        }
    }

    /** 把「Motion Photo 头部 + 视频字节」写入相册，得到单张相册可识别的实况图 */
    private fun saveMuxedLivePhoto(
        context: Context,
        header: ByteArray,
        videoFile: File,
        imageName: String,
        authorDir: String
    ): Array<SavedFile> {
        if (AppPreferences.isUseCustomDownloadDir()) {
            val name = writeMuxedToCustomDir(context, header, videoFile, imageName)
            return arrayOf(SavedFile(name, customDirUri(context, name), "image/jpeg"))
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val uri = insertPending(
                resolver, MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                MediaStore.Images.Media.DISPLAY_NAME, MediaStore.Images.Media.MIME_TYPE,
                MediaStore.Images.Media.RELATIVE_PATH, MediaStore.Images.Media.IS_PENDING,
                imageName, "image/jpeg",
                "${Environment.DIRECTORY_PICTURES}/Douyin/$authorDir/LivePhoto"
            ) ?: throw Exception("无法创建实况图文件")
            val out = resolver.openOutputStream(uri) ?: throw Exception("无法写实况图")
            out.use { writeMuxed(it, header, videoFile) }
            publish(resolver, uri, MediaStore.Images.Media.IS_PENDING)
            return arrayOf(SavedFile(imageName, uri.toString(), "image/jpeg"))
        }
        val dir = File(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
            "Douyin/$authorDir/LivePhoto"
        )
        if (!dir.exists()) dir.mkdirs()
        val file = File(dir, uniqueFileName(dir, imageName))
        FileOutputStream(file).use { writeMuxed(it, header, videoFile) }
        MediaScannerConnection.scanFile(context, arrayOf(file.absolutePath), null, null)
        return arrayOf(SavedFile(file.name, file.absolutePath, "image/jpeg"))
    }

    /** 合成失败时的兜底：仍按旧方式分别保存图片与视频 */
    private fun saveSeparatedLivePhoto(
        context: Context,
        imageUrl: String,
        videoUrl: String,
        authorDir: String,
        base: String
    ): Array<SavedFile> {
        val imageName = "$base.jpg"
        val videoName = "$base.mp4"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val imgUri = insertPending(
                resolver, MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                MediaStore.Images.Media.DISPLAY_NAME, MediaStore.Images.Media.MIME_TYPE,
                MediaStore.Images.Media.RELATIVE_PATH, MediaStore.Images.Media.IS_PENDING,
                imageName, "image/jpeg",
                "${Environment.DIRECTORY_PICTURES}/Douyin/$authorDir/LivePhoto"
            ) ?: throw Exception("无法创建实况图文件")
            val imgOut = resolver.openOutputStream(imgUri) ?: throw Exception("无法写实况图")
            imgOut.use { downloadFileToStream(imageUrl, it, null) }
            publish(resolver, imgUri, MediaStore.Images.Media.IS_PENDING)

            val vidUri = insertPending(
                resolver, MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                MediaStore.Video.Media.DISPLAY_NAME, MediaStore.Video.Media.MIME_TYPE,
                MediaStore.Video.Media.RELATIVE_PATH, MediaStore.Video.Media.IS_PENDING,
                videoName, "video/mp4",
                "${Environment.DIRECTORY_MOVIES}/Douyin/$authorDir/LivePhoto"
            ) ?: throw Exception("无法创建实况图视频文件")
            val vidOut = resolver.openOutputStream(vidUri) ?: throw Exception("无法写实况图视频")
            vidOut.use { downloadFileToStream(videoUrl, it, null) }
            publish(resolver, vidUri, MediaStore.Video.Media.IS_PENDING)

            return arrayOf(
                SavedFile(imageName, imgUri.toString(), "image/jpeg"),
                SavedFile(videoName, vidUri.toString(), "video/mp4")
            )
        }
        val imgDir = File(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
            "Douyin/$authorDir/LivePhoto"
        )
        if (!imgDir.exists()) imgDir.mkdirs()
        val imgFile = File(imgDir, imageName)
        FileOutputStream(imgFile).use { downloadFileToStream(imageUrl, it, null) }

        val vidDir = File(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES),
            "Douyin/$authorDir/LivePhoto"
        )
        if (!vidDir.exists()) vidDir.mkdirs()
        val vidFile = File(vidDir, videoName)
        FileOutputStream(vidFile).use { downloadFileToStream(videoUrl, it, null) }

        MediaScannerConnection.scanFile(
            context, arrayOf(imgFile.absolutePath, vidFile.absolutePath), null, null
        )
        return arrayOf(
            SavedFile(imageName, imgFile.absolutePath, "image/jpeg"),
            SavedFile(videoName, vidFile.absolutePath, "video/mp4")
        )
    }

    private fun writeMuxed(out: OutputStream, header: ByteArray, videoFile: File) {
        out.write(header)
        FileInputStream(videoFile).use { input ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n == -1) break
                out.write(buf, 0, n)
            }
        }
        out.flush()
    }

    private fun writeMuxedToCustomDir(
        context: Context,
        header: ByteArray,
        videoFile: File,
        fileName: String
    ): String {
        val treeUri = AppPreferences.getCustomSaveDirUri()?.let { Uri.parse(it) }
            ?: throw Exception("无法访问下载目录")
        val dir = DocumentFile.fromTreeUri(context, treeUri) ?: throw Exception("无法访问下载目录")
        val target = uniqueName(dir, fileName)
        val file = dir.createFile("image/jpeg", target) ?: throw Exception("无法创建文件")
        val out = context.contentResolver.openOutputStream(file.uri) ?: throw Exception("无法打开输出流")
        out.use { writeMuxed(it, header, videoFile) }
        return file.name ?: target
    }

    @Throws(Exception::class)
    private fun downloadBytes(url: String): ByteArray {
        NetHeaders.openWithFallback(url, NetHeaders.downloadClient).use { response ->
            val body = checkedBody(response)
            return body.bytes().also { if(it.isEmpty()) throw java.io.IOException("媒体文件为空") }
        }
    }

    @Throws(Exception::class)
    fun downloadLivePhotos(
        context: Context,
        items: List<LivePhotoItem>,
        author: String,
        title: String
    ): List<SavedFile> {
        val saved = mutableListOf<SavedFile>()
        var index = 0
        for (item in items) {
            if (!item.image.isNullOrEmpty() && !item.video.isNullOrEmpty()) {
                index++
                val pair = downloadLivePhoto(context, item.image!!, item.video!!, author, title, index)
                saved.addAll(pair)
            }
        }
        return saved
    }

    /* ---------- 命名 ---------- */

    fun authorDirName(author: String?): String {
        var a = sanitize(author)
        if (a.isEmpty()) return "未知作者"
        if (a.length > MAX_SEGMENT_LEN) a = a.substring(0, MAX_SEGMENT_LEN).trim()
        return a
    }

    fun buildBaseName(author: String?, title: String?): String {
        val a = sanitize(author)
        val t = sanitize(title)
        val joined = when {
            a.isEmpty() && t.isEmpty() -> "解印作品"
            a.isEmpty() -> t
            t.isEmpty() -> a
            a.equals(t, ignoreCase = true) -> a
            else -> "${a}_$t"
        }
        return if (joined.length > MAX_BASE_LEN) joined.substring(0, MAX_BASE_LEN).trim() else joined
    }

    private fun sanitize(raw: String?): String {
        if (raw == null) return ""
        var s = raw
            .replace(Regex("[\\\\/:*?\"<>|]"), "")
            .replace(Regex("[\\r\\n\\t]+"), " ")
            .replace(Regex("[\\x00-\\x1F]"), "")
            .replace("#", "")
            .replace("@", "")
            .replace(Regex("\\s+"), " ")
            .trim()
        while (s.startsWith(".")) s = s.substring(1).trim()
        if (s.length > MAX_SEGMENT_LEN) s = s.substring(0, MAX_SEGMENT_LEN).trim()
        return s
    }

    private fun uniqueName(dir: DocumentFile, fileName: String): String {
        if (dir.findFile(fileName) == null) return fileName
        val dot = fileName.lastIndexOf('.')
        val stem = if (dot > 0) fileName.substring(0, dot) else fileName
        val ext = if (dot > 0) fileName.substring(dot) else ""
        for (i in 2 until 500) {
            val candidate = "$stem($i)$ext"
            if (dir.findFile(candidate) == null) return candidate
        }
        return "${stem}_${System.currentTimeMillis()}$ext"
    }

    private fun uniqueFileName(dir: File, fileName: String): String {
        if (!File(dir, fileName).exists()) return fileName
        val dot = fileName.lastIndexOf('.')
        val stem = if (dot > 0) fileName.substring(0, dot) else fileName
        val ext = if (dot > 0) fileName.substring(dot) else ""
        for (i in 2 until 500) {
            val candidate = "$stem($i)$ext"
            if (!File(dir, candidate).exists()) return candidate
        }
        return "${stem}_${System.currentTimeMillis()}$ext"
    }

    /* ---------- 内部实现 ---------- */

    private fun mediaValues(
        nameKey: String, name: String, mimeKey: String, mime: String,
        pathKey: String, relativePath: String
    ): ContentValues {
        return ContentValues().apply {
            put(nameKey, name)
            put(mimeKey, mime)
            put(pathKey, relativePath)
        }
    }

    private fun insertPending(
        resolver: ContentResolver, collection: Uri,
        nameKey: String, mimeKey: String, pathKey: String,
        pendingKey: String, name: String, mime: String, relativePath: String
    ): Uri? {
        val values = mediaValues(nameKey, name, mimeKey, mime, pathKey, relativePath)
        values.put(pendingKey, 1)
        return resolver.insert(collection, values)
    }

    private fun publish(resolver: ContentResolver, uri: Uri, pendingKey: String) {
        val values = ContentValues().apply { put(pendingKey, 0) }
        resolver.update(uri, values, null, null)
    }

    private fun customDirUri(context: Context, fileName: String): String {
        return try {
            val treeUri = AppPreferences.getCustomSaveDirUri()?.let { Uri.parse(it) } ?: return ""
            val dir = DocumentFile.fromTreeUri(context, treeUri)
            dir?.findFile(fileName)?.uri?.toString() ?: ""
        } catch (e: Exception) {
            ""
        }
    }

    @Throws(Exception::class)
    private fun downloadToCustomDir(
        context: Context, url: String, fileName: String, mimeType: String,
        onProgress: ((Long, Long) -> Unit)?
    ): String {
        val treeUri = AppPreferences.getCustomSaveDirUri()?.let { Uri.parse(it) }
            ?: throw Exception("无法访问下载目录")
        val dir = DocumentFile.fromTreeUri(context, treeUri) ?: throw Exception("无法访问下载目录")
        val target = uniqueName(dir, fileName)
        val file = dir.createFile(mimeType, target) ?: throw Exception("无法创建文件")
        writeNewMedia(context.contentResolver, file.uri, url, onProgress)
        return file.name ?: target
    }

    // Only clean up files created by this download, never an existing user-selected file.
    private fun writeNewMedia(resolver: ContentResolver, uri: Uri, url: String, progress: ((Long, Long) -> Unit)?,
                              pending: Boolean = false) {
        try {
            val out = resolver.openOutputStream(uri) ?: throw java.io.IOException("无法打开输出流")
            out.use { downloadFileToStream(url, it, progress) }
            if (pending && Build.VERSION.SDK_INT >= 29) publish(resolver, uri, MediaStore.MediaColumns.IS_PENDING)
        } catch (e: Exception) {
            runCatching { resolver.delete(uri, null, null) }
            throw e
        }
    }

    @Throws(Exception::class)
    private fun downloadVideoToMediaStore(
        context: Context, videoUrl: String, fileName: String, author: String,
        onProgress: ((Long, Long) -> Unit)?
    ): SavedFile {
        val baseDir = "Douyin/${authorDirName(author)}"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val values = mediaValues(
                MediaStore.Video.Media.DISPLAY_NAME, fileName,
                MediaStore.Video.Media.MIME_TYPE, "video/mp4",
                MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/$baseDir"
            )
            values.put(MediaStore.MediaColumns.IS_PENDING, 1)
            val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                ?: throw Exception("无法创建媒体文件")
            writeNewMedia(resolver, uri, videoUrl, onProgress, pending = true)
            return SavedFile(fileName, uri.toString(), "video/mp4")
        } else {
            val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES), baseDir)
            if (!dir.exists()) dir.mkdirs()
            val file = File(dir, uniqueFileName(dir, fileName))
            FileOutputStream(file).use { downloadFileToStream(videoUrl, it, onProgress) }
            MediaScannerConnection.scanFile(context, arrayOf(file.absolutePath), null, null)
            return SavedFile(file.name, file.absolutePath, "video/mp4")
        }
    }

    @Throws(Exception::class)
    private fun downloadImageToMediaStore(
        context: Context, imageUrl: String, fileName: String, author: String,
        onProgress: ((Long, Long) -> Unit)?
    ): SavedFile {
        val baseDir = "Douyin/${authorDirName(author)}"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val values = mediaValues(
                MediaStore.Images.Media.DISPLAY_NAME, fileName,
                MediaStore.Images.Media.MIME_TYPE, "image/jpeg",
                MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/$baseDir"
            )
            values.put(MediaStore.MediaColumns.IS_PENDING, 1)
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: throw Exception("无法创建媒体文件")
            writeNewMedia(resolver, uri, imageUrl, onProgress, pending = true)
            return SavedFile(fileName, uri.toString(), "image/jpeg")
        } else {
            val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), baseDir)
            if (!dir.exists()) dir.mkdirs()
            val file = File(dir, uniqueFileName(dir, fileName))
            FileOutputStream(file).use { downloadFileToStream(imageUrl, it, onProgress) }
            MediaScannerConnection.scanFile(context, arrayOf(file.absolutePath), null, null)
            return SavedFile(file.name, file.absolutePath, "image/jpeg")
        }
    }

    @Throws(Exception::class)
    private fun downloadMusicToMediaStore(
        context: Context, musicUrl: String, fileName: String, author: String,
        onProgress: ((Long, Long) -> Unit)?
    ): SavedFile {
        val baseDir = "Douyin/${authorDirName(author)}"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val values = mediaValues(
                MediaStore.Audio.Media.DISPLAY_NAME, fileName,
                MediaStore.Audio.Media.MIME_TYPE, "audio/mpeg",
                MediaStore.Audio.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MUSIC}/$baseDir"
            )
            values.put(MediaStore.MediaColumns.IS_PENDING, 1)
            val uri = resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values)
                ?: throw Exception("无法创建媒体文件")
            writeNewMedia(resolver, uri, musicUrl, onProgress, pending = true)
            return SavedFile(fileName, uri.toString(), "audio/mpeg")
        } else {
            val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC), baseDir)
            if (!dir.exists()) dir.mkdirs()
            val file = File(dir, uniqueFileName(dir, fileName))
            FileOutputStream(file).use { downloadFileToStream(musicUrl, it, onProgress) }
            MediaScannerConnection.scanFile(context, arrayOf(file.absolutePath), null, null)
            return SavedFile(file.name, file.absolutePath, "audio/mpeg")
        }
    }

    @Throws(Exception::class)
    private fun downloadFileToStream(url: String, output: OutputStream, onProgress: ((Long, Long) -> Unit)?) {
        NetHeaders.openWithFallback(url, NetHeaders.downloadClient).use { response ->
            val body = checkedBody(response)
            val totalBytes = body.contentLength()
            var downloadedBytes = 0L
            var nextNotifyAt = 0L
            body.byteStream().use { input ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read == -1) break
                    output.write(buffer, 0, read)
                    downloadedBytes += read
                    if (onProgress != null && downloadedBytes >= nextNotifyAt) {
                        onProgress(downloadedBytes, totalBytes)
                        val step = if (totalBytes > 0) maxOf(1L, totalBytes / 100L) else 256L * 1024L
                        nextNotifyAt = downloadedBytes + step
                    }
                }
                output.flush()
            }
            onProgress?.invoke(downloadedBytes, totalBytes)
            if (downloadedBytes == 0L || (totalBytes > 0 && downloadedBytes < totalBytes)) {
                throw Exception("下载不完整（$downloadedBytes/$totalBytes 字节），请在设置中切换节点后重试")
            }
        }
    }

    /* ---------- 本地文件操作 ---------- */

    fun deleteLocalFile(context: Context, localUri: String?): Boolean {
        if (localUri.isNullOrEmpty()) return false
        return try {
            if (localUri.startsWith("content://")) {
                context.contentResolver.delete(Uri.parse(localUri), null, null) > 0
            } else {
                val f = File(localUri)
                if (f.exists()) {
                    val ok = f.delete()
                    if (ok) MediaScannerConnection.scanFile(context, arrayOf(f.absolutePath), null, null)
                    ok
                } else {
                    context.contentResolver.delete(Uri.parse(localUri), null, null) > 0
                }
            }
        } catch (e: Exception) {
            false
        }
    }

    fun exists(context: Context, localUri: String?): Boolean {
        if (localUri.isNullOrEmpty()) return false
        return try {
            if (localUri.startsWith("content://")) {
                context.contentResolver.query(Uri.parse(localUri), arrayOf("_id"), null, null, null)?.use { c ->
                    c.moveToFirst()
                } ?: false
            } else {
                File(localUri).exists()
            }
        } catch (e: Exception) {
            false
        }
    }

    fun sizeOf(context: Context, localUri: String?): Long {
        if (localUri.isNullOrEmpty()) return 0L
        return try {
            if (localUri.startsWith("content://")) {
                context.contentResolver.query(
                    Uri.parse(localUri), arrayOf(MediaStore.MediaColumns.SIZE), null, null, null
                )?.use { c ->
                    if (c.moveToFirst() && !c.isNull(0)) c.getLong(0) else 0L
                } ?: 0L
            } else {
                File(localUri).takeIf { it.exists() }?.length() ?: 0L
            }
        } catch (e: Exception) {
            0L
        }
    }

    fun videoThumbnail(context: Context, localUri: String?): String {
        if (localUri.isNullOrEmpty() || !localUri.startsWith("content://")) return ""
        return try {
            val resolver = context.contentResolver
            val uri = Uri.parse(localUri)
            val bmp = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                resolver.loadThumbnail(uri, android.util.Size(320, 320), null)
            } else {
                val retriever = MediaMetadataRetriever()
                retriever.setDataSource(context, uri)
                retriever.getFrameAtTime(0)
            }
            if (bmp == null) return ""
            val cache = File(context.cacheDir, "thumb_${kotlin.math.abs(localUri.hashCode())}.jpg")
            FileOutputStream(cache).use { bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 80, it) }
            bmp.recycle()
            cache.absolutePath
        } catch (e: Exception) {
            ""
        }
    }

    fun imageSize(context: Context, localUri: String?): IntArray {
        if (localUri.isNullOrEmpty()) return intArrayOf(0, 0)
        return try {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            if (localUri.startsWith("content://")) {
                context.contentResolver.openInputStream(Uri.parse(localUri))?.use {
                    BitmapFactory.decodeStream(it, null, opts)
                }
            } else {
                BitmapFactory.decodeFile(localUri, opts)
            }
            intArrayOf(opts.outWidth, opts.outHeight)
        } catch (e: Exception) {
            intArrayOf(0, 0)
        }
    }

    fun openWithSystem(context: Context, localUri: String, mimeType: String?) {
        try {
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(Uri.parse(localUri), mimeType?.takeIf { it.isNotEmpty() } ?: "*/*")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            android.widget.Toast.makeText(context, "没有可以打开该文件的应用", android.widget.Toast.LENGTH_SHORT).show()
        }
    }
}

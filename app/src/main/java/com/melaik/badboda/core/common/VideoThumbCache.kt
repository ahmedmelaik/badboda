package com.melaik.badboda.core.common

import android.content.Context
import android.graphics.Bitmap
import coil3.intercept.Interceptor
import coil3.request.ImageResult
import coil3.request.SuccessResult
import coil3.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest

/**
 * Keeps video thumbnails on disk. Pulling a frame out of a video is slow, so the first time it's
 * saved as a small JPEG and every later time the JPEG is shown instead.
 */
class VideoThumbCache(context: Context) : Interceptor {
    private val app = context.applicationContext
    private val dir = File(context.cacheDir, "video_thumbs").apply { mkdirs() }
    private var saved = 0
    private val videoExt = Regex(
        ".*\\.(mp4|mkv|avi|mov|webm|3gp|ts|m4v|wmv|flv|mpg|mpeg|m2ts|asf|rmvb|rm|divx|vob|f4v|ogv|mxf|amv)$",
        RegexOption.IGNORE_CASE,
    )

    private fun isVideo(s: String) = s.startsWith("content://media/") && s.contains("/video/") ||
        videoExt.matches(s) || videoExt.matches(android.net.Uri.decode(s))

    override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
        val request = chain.request
        val key = request.data.toString()
        if (!isVideo(key)) return chain.proceed()
        // a picture taken while VLC played it (formats Android can't read a frame from)
        VlcThumbs.file(app, key).takeIf { it.exists() && it.length() > 0 }?.let { f ->
            return chain.withRequest(request.newBuilder().data(f).build()).proceed()
        }
        val name = MessageDigest.getInstance("MD5")
            .digest((key + "|" + request.extras.toString() + "|" + chain.size.toString()).toByteArray())
            .joinToString("") { "%02x".format(it) }
        val file = File(dir, "$name.jpg")
        if (file.exists() && file.length() > 0) {
            return chain.withRequest(request.newBuilder().data(file).build()).proceed()
        }
        val result = chain.proceed()
        if (result is SuccessResult) {
            withContext(Dispatchers.IO) {
                runCatching {
                    val bitmap = result.image.toBitmap()
                    val tmp = File(dir, "$name.tmp")
                    tmp.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 85, it) }
                    tmp.renameTo(file)
                }
                if (++saved % 40 == 0) trim()
            }
        }
        return result
    }

    /** Keeps the folder under ~150 MB by removing the oldest pictures. */
    private fun trim() {
        val files = dir.listFiles()?.sortedBy { it.lastModified() } ?: return
        var total = files.sumOf { it.length() }
        for (f in files) {
            if (total < 150L * 1024 * 1024) break
            total -= f.length()
            f.delete()
        }
    }
}

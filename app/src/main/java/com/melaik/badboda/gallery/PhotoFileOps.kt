package com.melaik.badboda.gallery

import android.app.PendingIntent
import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Move, copy and delete photos (Android 11+ asks the user first, like for videos). */
object PhotoFileOps {
    private val root: String get() = Environment.getExternalStorageDirectory().absolutePath.trimEnd('/')

    private fun relative(folder: String): String? =
        folder.takeIf { it.startsWith("$root/") }?.removePrefix("$root/")?.trimEnd('/')?.plus("/")

    val needsPermission: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R

    fun writeRequest(context: Context, photos: List<Photo>): PendingIntent? =
        if (needsPermission) MediaStore.createWriteRequest(context.contentResolver, photos.map { it.uri }) else null

    fun deleteRequest(context: Context, photos: List<Photo>): PendingIntent? =
        if (needsPermission) MediaStore.createDeleteRequest(context.contentResolver, photos.map { it.uri }) else null

    /** Where photos can go: every album, plus Pictures and the camera folder. */
    fun destinations(albums: List<String>): List<String> =
        (albums + listOf("$root/${Environment.DIRECTORY_PICTURES}", "$root/${Environment.DIRECTORY_DCIM}/Camera"))
            .distinct().sortedBy { it.substringAfterLast('/').lowercase() }

    /** A new album folder inside Pictures. */
    fun newAlbum(name: String): String = "$root/${Environment.DIRECTORY_PICTURES}/" + name.trim().replace('/', '_')

    @Suppress("DEPRECATION")
    suspend fun move(context: Context, photos: List<Photo>, folder: String): Int = withContext(Dispatchers.IO) {
        photos.count { p ->
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    val rel = relative(folder) ?: error("not on main storage")
                    val v = ContentValues().apply { put(MediaStore.MediaColumns.RELATIVE_PATH, rel) }
                    check(context.contentResolver.update(p.uri, v, null, null) > 0)
                } else {
                    val src = File(p.path)
                    val dir = File(folder).apply { mkdirs() }
                    val dest = unique(dir, src.name)
                    if (!src.renameTo(dest)) {
                        src.copyTo(dest)
                        src.delete()
                    }
                    context.contentResolver.delete(p.uri, null, null)
                    MediaScannerConnection.scanFile(context, arrayOf(dest.absolutePath), null, null)
                }
                true
            }.getOrDefault(false)
        }
    }

    @Suppress("DEPRECATION")
    suspend fun copy(context: Context, photos: List<Photo>, folder: String): Int = withContext(Dispatchers.IO) {
        photos.count { p ->
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val rel = relative(folder) ?: error("not on main storage")
                    val values = ContentValues().apply {
                        put(MediaStore.MediaColumns.DISPLAY_NAME, p.name)
                        put(MediaStore.MediaColumns.MIME_TYPE, p.mime)
                        put(MediaStore.MediaColumns.RELATIVE_PATH, rel)
                        put(MediaStore.MediaColumns.IS_PENDING, 1)
                    }
                    val col = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                    val target = context.contentResolver.insert(col, values) ?: error("insert")
                    context.contentResolver.openInputStream(p.uri)!!.use { i ->
                        context.contentResolver.openOutputStream(target)!!.use { i.copyTo(it) }
                    }
                    context.contentResolver.update(
                        target,
                        ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) },
                        null,
                        null,
                    )
                } else {
                    val dest = unique(File(folder).apply { mkdirs() }, p.name)
                    File(p.path).copyTo(dest)
                    MediaScannerConnection.scanFile(context, arrayOf(dest.absolutePath), null, null)
                }
                true
            }.getOrDefault(false)
        }
    }

    suspend fun deleteDirect(context: Context, photos: List<Photo>) = withContext(Dispatchers.IO) {
        photos.forEach { p ->
            runCatching {
                File(p.path).delete()
                context.contentResolver.delete(p.uri, null, null)
            }
        }
    }

    private fun unique(dir: File, name: String): File {
        var f = File(dir, name)
        var i = 1
        while (f.exists()) f = File(dir, name.substringBeforeLast('.') + " (${i++})." + name.substringAfterLast('.'))
        return f
    }
}

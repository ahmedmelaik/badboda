package com.melaik.badboda.library

import android.app.PendingIntent
import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Copy, move, rename and delete videos.
 *
 * On Android 11+ changing another app's file needs the user's OK first: [writeRequest] and
 * [deleteRequest] give the system dialog to show, and the change is done after the user agrees.
 * On older Android the files are changed directly.
 */
object VideoFileOps {

    private val storageRoot: String get() = Environment.getExternalStorageDirectory().absolutePath

    /** Folder path relative to the main storage, e.g. "Movies/Series/" (null if on an SD card). */
    private fun relativePath(folder: String): String? {
        val root = storageRoot.trimEnd('/') + "/"
        if (!folder.startsWith(root)) return null
        return folder.removePrefix(root).trimEnd('/') + "/"
    }

    private fun scan(context: Context, vararg paths: String) {
        MediaScannerConnection.scanFile(context, paths, null, null)
    }

    /** True when the system has to ask the user before changing these files. */
    val needsPermission: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R

    /** Items from Android's media index; the system consent dialogs only accept these. */
    fun isMediaStore(v: Video): Boolean = v.uri.authority == MediaStore.AUTHORITY

    // hidden files (file://) and picked-folder files (documents) aren't in the media index:
    // passing them to createWriteRequest/createDeleteRequest throws, so they're left out here
    fun writeRequest(context: Context, videos: List<Video>): PendingIntent? {
        val uris = videos.filter(::isMediaStore).map { it.uri }
        return if (needsPermission && uris.isNotEmpty()) MediaStore.createWriteRequest(context.contentResolver, uris) else null
    }

    fun deleteRequest(context: Context, videos: List<Video>): PendingIntent? {
        val uris = videos.filter(::isMediaStore).map { it.uri }
        return if (needsPermission && uris.isNotEmpty()) MediaStore.createDeleteRequest(context.contentResolver, uris) else null
    }

    /** Copies the videos into [folder]. Returns how many were copied. */
    @Suppress("DEPRECATION")
    suspend fun copy(context: Context, videos: List<Video>, folder: String): Int = withContext(Dispatchers.IO) {
        var done = 0
        for (v in videos) {
            val ok = runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val rel = relativePath(folder) ?: error("not on main storage")
                    val values = ContentValues().apply {
                        put(MediaStore.MediaColumns.DISPLAY_NAME, v.fileName.ifBlank { v.title })
                        put(MediaStore.MediaColumns.RELATIVE_PATH, rel)
                        put(MediaStore.MediaColumns.IS_PENDING, 1)
                    }
                    val collection = MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                    val target = context.contentResolver.insert(collection, values) ?: error("insert failed")
                    try {
                        context.contentResolver.openInputStream(v.uri)!!.use { input ->
                            context.contentResolver.openOutputStream(target)!!.use { input.copyTo(it) }
                        }
                        values.clear()
                        values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                        context.contentResolver.update(target, values, null, null)
                    } catch (e: Exception) {
                        context.contentResolver.delete(target, null, null)
                        throw e
                    }
                } else {
                    val dest = uniqueFile(File(folder), v.fileName.ifBlank { File(v.path).name })
                    File(v.path).copyTo(dest)
                    scan(context, dest.absolutePath)
                }
            }.isSuccess
            if (ok) done++
        }
        done
    }

    /** Moves the videos into [folder] (call after the user agreed to [writeRequest] on Android 11+). */
    suspend fun move(context: Context, videos: List<Video>, folder: String): Int = withContext(Dispatchers.IO) {
        var done = 0
        for (v in videos) {
            val ok = runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    val rel = relativePath(folder) ?: error("not on main storage")
                    val values = ContentValues().apply { put(MediaStore.MediaColumns.RELATIVE_PATH, rel) }
                    check(context.contentResolver.update(v.uri, values, null, null) > 0)
                } else {
                    val src = File(v.path)
                    val dest = uniqueFile(File(folder), src.name)
                    if (!src.renameTo(dest)) {
                        src.copyTo(dest)
                        src.delete()
                    }
                    context.contentResolver.delete(v.uri, null, null)
                    scan(context, dest.absolutePath)
                }
            }.isSuccess
            if (ok) done++
        }
        done
    }

    /** Renames one video, keeping its extension. */
    suspend fun rename(context: Context, video: Video, newTitle: String): Boolean = withContext(Dispatchers.IO) {
        val ext = video.fileName.substringAfterLast('.', "")
        val name = newTitle.trim().replace('/', '_') + if (ext.isNotEmpty()) ".$ext" else ""
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val values = ContentValues().apply { put(MediaStore.MediaColumns.DISPLAY_NAME, name) }
                check(context.contentResolver.update(video.uri, values, null, null) > 0)
            } else {
                val src = File(video.path)
                val dest = File(src.parentFile, name)
                check(!dest.exists() && src.renameTo(dest))
                context.contentResolver.delete(video.uri, null, null)
                scan(context, dest.absolutePath)
            }
        }.isSuccess
    }

    /** Deletes on Android 10 and older (Android 11+ deletes through [deleteRequest]). */
    suspend fun deleteDirect(context: Context, videos: List<Video>): Int = withContext(Dispatchers.IO) {
        videos.count { v ->
            runCatching {
                when {
                    v.uri.scheme == "content" && android.provider.DocumentsContract.isDocumentUri(context, v.uri) ->
                        android.provider.DocumentsContract.deleteDocument(context.contentResolver, v.uri)
                    v.uri.scheme == "file" -> File(v.path).delete()
                    else -> {
                        File(v.path).delete()
                        context.contentResolver.delete(v.uri, null, null)
                        true
                    }
                }
            }.getOrDefault(false)
        }
    }

    private fun uniqueFile(dir: File, name: String): File {
        dir.mkdirs()
        var f = File(dir, name)
        var i = 1
        val base = name.substringBeforeLast('.')
        val ext = name.substringAfterLast('.', "").let { if (it.isNotEmpty()) ".$it" else "" }
        while (f.exists()) f = File(dir, "$base (${i++})$ext")
        return f
    }

    /** Where videos can be copied or moved: the video folders plus Movies and Download. */
    fun destinations(folders: List<String>): List<String> {
        val extra = listOf(
            "$storageRoot/${Environment.DIRECTORY_MOVIES}",
            "$storageRoot/${Environment.DIRECTORY_DOWNLOADS}",
            "$storageRoot/${Environment.DIRECTORY_MOVIES}/Badboda",
        )
        return (folders + extra).distinct().sortedBy { it.substringAfterLast('/').lowercase() }
    }

    fun shortPath(folder: String): String =
        folder.removePrefix(storageRoot).trimStart('/').ifBlank { com.melaik.badboda.core.common.StorageNames.label(folder) }
}

/** Video playlists, kept as lists of video addresses. */
object VideoPlaylists {
    private const val PREFS = "video_playlists"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private val _changes = kotlinx.coroutines.flow.MutableStateFlow(0)
    val changes: kotlinx.coroutines.flow.StateFlow<Int> = _changes

    fun names(context: Context): List<String> =
        prefs(context).all.keys.sortedBy { it.lowercase() }

    fun items(context: Context, name: String): List<String> =
        prefs(context).getString(name, null)?.let { raw ->
            runCatching {
                val arr = org.json.JSONArray(raw)
                List(arr.length()) { arr.getString(it) }
            }.getOrNull()
        }.orEmpty()

    fun add(context: Context, name: String, uris: List<Uri>) {
        val list = (items(context, name) + uris.map { it.toString() }).distinct()
        prefs(context).edit().putString(name, org.json.JSONArray(list).toString()).apply()
        _changes.value++
    }

    fun remove(context: Context, name: String, uri: String) {
        val list = items(context, name) - uri
        prefs(context).edit().putString(name, org.json.JSONArray(list).toString()).apply()
        _changes.value++
    }

    fun delete(context: Context, name: String) {
        prefs(context).edit().remove(name).apply()
        _changes.value++
    }
}

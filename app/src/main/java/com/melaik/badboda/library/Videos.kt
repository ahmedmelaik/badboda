package com.melaik.badboda.library

import android.content.ContentUris
import android.content.Context
import com.melaik.badboda.settings.isExcluded
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.withContext

data class Video(
    val id: Long,
    val uri: Uri,
    val title: String,
    val path: String,
    val folderPath: String,
    val durationMs: Long,
    val sizeBytes: Long,
    val height: Int,
    val dateAdded: Long,
    val width: Int = 0,
    val fileName: String = "",
) {
    val extension: String get() = fileName.substringAfterLast('.', "").uppercase()
}

/** A frame from somewhere inside the video (different for each video, always the same for one video). */
fun thumbFramePercent(key: String): Double {
    val h = (key.hashCode().toLong() * 2654435761L) and 0x7FFFFFFF
    return 0.15 + (h % 1000) / 1000.0 * 0.6
}

fun formatSize(bytes: Long): String = when {
    bytes >= 1L shl 30 -> "%.2f GB".format(bytes / (1L shl 30).toDouble())
    bytes >= 1L shl 20 -> "%.1f MB".format(bytes / (1L shl 20).toDouble())
    else -> "%d KB".format((bytes / 1024).coerceAtLeast(1))
}

fun resolutionLabel(width: Int, height: Int): String {
    val short = minOf(width, height).takeIf { it > 0 } ?: height
    return when {
        short <= 0 -> ""
        short >= 2160 -> "4K"
        short >= 1440 -> "1440p"
        short >= 1080 -> "1080p"
        short >= 720 -> "720p"
        short >= 480 -> "480p"
        else -> "${short}p"
    }
}

data class Folder(
    val path: String,
    val name: String,
    val videos: List<Video>,
)

/** Reads the phone's videos from the media library. */
object VideoLibrary {

    @Suppress("DEPRECATION")
    /** Every video, without the excluded folders. */
    @Volatile private var cachedAll: List<Video>? = null
    @Volatile private var cachedHidden: List<Video> = emptyList()
    @Volatile private var cachedExtra: List<Video> = emptyList()

    /** What was loaded last time (shown at once while a fresh list loads). */
    fun cached(): List<Video>? {
        val all = cachedAll ?: return null
        val settings = com.melaik.badboda.settings.AppSettings.current
        // same inputs → the very same list object, so the screen sees "nothing changed" and
        // doesn't regroup and redraw every folder when you come back to the tab
        val key = listOf(all, cachedExtra, cachedHidden, settings.showHidden, settings.excludedFolders)
        lastMerged?.let { (k, v) -> if (k.size == key.size && k.indices.all { k[it] === key[it] || k[it] == key[it] && k[it] is Boolean }) return v }
        val list = all + cachedExtra + if (settings.showHidden) cachedHidden else emptyList()
        val merged = list.distinctBy { it.path }.filterNot { settings.isExcluded(it.folderPath) }
        lastMerged = key to merged
        return merged
    }

    @Volatile private var lastMerged: Pair<List<Any?>, List<Video>>? = null

    suspend fun load(context: Context): List<Video> = kotlinx.coroutines.coroutineScope {
        val settings = com.melaik.badboda.settings.AppSettings.current
        // files changed (or pull to refresh): look through hidden and picked folders again too
        if (com.melaik.badboda.core.common.MediaChanges.videos.get()) {
            HiddenVideos.forget()
            ExtraFolders.dropCache()
        }
        // the three sources don't depend on each other: read them at the same time
        val main = if (com.melaik.badboda.core.common.MediaChanges.videos.getAndSet(false) || cachedAll == null) {
            async { loadAll(context) }
        } else {
            null
        }
        val hidden = async { if (settings.showHidden) HiddenVideos.scan(context) else emptyList() }
        val extra = async { ExtraFolders.scan(context) }
        main?.let { cachedAll = it.await() }
        cachedHidden = hidden.await()
        cachedExtra = extra.await()
        cached().orEmpty()
    }

    /** Forget the list so the next load reads it again (after copying, moving, deleting…). */
    fun invalidate() {
        com.melaik.badboda.core.common.MediaChanges.videos.set(true)
    }

    suspend fun loadAll(context: Context): List<Video> = withContext(Dispatchers.IO) {
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        }
        val columns = arrayOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.DISPLAY_NAME,
            MediaStore.Video.Media.DATA,
            MediaStore.Video.Media.DURATION,
            MediaStore.Video.Media.SIZE,
            MediaStore.Video.Media.HEIGHT,
            MediaStore.Video.Media.DATE_ADDED,
            MediaStore.Video.Media.WIDTH,
        )
        val list = mutableListOf<Video>()
        runCatching {
            context.contentResolver.query(collection, columns, null, null, "${MediaStore.Video.Media.DATE_ADDED} DESC")
                ?.use { c ->
                    val idC = c.getColumnIndexOrThrow(columns[0])
                    val nameC = c.getColumnIndexOrThrow(columns[1])
                    val dataC = c.getColumnIndexOrThrow(columns[2])
                    val durC = c.getColumnIndexOrThrow(columns[3])
                    val sizeC = c.getColumnIndexOrThrow(columns[4])
                    val hC = c.getColumnIndexOrThrow(columns[5])
                    val dateC = c.getColumnIndexOrThrow(columns[6])
                    val wC = c.getColumnIndexOrThrow(columns[7])
                    while (c.moveToNext()) {
                        val id = c.getLong(idC)
                        val path = c.getString(dataC).orEmpty()
                        val name = c.getString(nameC).orEmpty()
                        list += Video(
                            id = id,
                            uri = ContentUris.withAppendedId(collection, id),
                            title = name.substringBeforeLast('.'),
                            path = path,
                            folderPath = path.substringBeforeLast('/', ""),
                            durationMs = c.getLong(durC),
                            sizeBytes = c.getLong(sizeC),
                            height = c.getInt(hC),
                            dateAdded = c.getLong(dateC),
                            width = c.getInt(wC),
                            fileName = name,
                        )
                    }
                }
        }
        list
    }

    fun folders(videos: List<Video>): List<Folder> = videos
        .groupBy { it.folderPath }
        .map { (path, items) ->
            Folder(path = path, name = path.substringAfterLast('/').ifBlank { "/" }, videos = items.sortedBy { it.title.lowercase() })
        }
        .sortedBy { it.name.lowercase() }
}

fun formatDuration(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
}

/**
 * Videos Android's media list leaves out: in folders whose name starts with a dot, folders that
 * have a .nomedia file, or files whose name starts with a dot. Found by walking the storage.
 */
/**
 * Walking the storage is slow (and reads every hidden file's length), so its result is kept
 * until files change or the user pulls to refresh, not redone on every visit to the tab.
 */
internal const val RESCAN_MS = 30 * 60_000L

object HiddenVideos {
    private val extensions = setOf("mp4", "mkv", "avi", "mov", "webm", "3gp", "ts", "m4v", "wmv", "flv", "mpg", "mpeg", "m2ts", "asf", "rmvb", "rm", "divx", "vob", "f4v", "ogv")
    @Volatile private var cache: Pair<Long, List<Video>>? = null

    suspend fun scan(context: Context): List<Video> = withContext(Dispatchers.IO) {
        cache?.let { (time, list) -> if (System.currentTimeMillis() - time < RESCAN_MS) return@withContext list }
        val root = android.os.Environment.getExternalStorageDirectory()
        val found = mutableListOf<java.io.File>()
        fun walk(dir: java.io.File, hidden: Boolean, depth: Int) {
            if (depth > 12 || found.size > 2000) return
            val children = dir.listFiles() ?: return
            val here = hidden || children.any { it.name == ".nomedia" }
            for (f in children) {
                if (f.isDirectory) {
                    if (depth == 0 && f.name == "Android") continue
                    walk(f, here || f.name.startsWith("."), depth + 1)
                } else if (f.extension.lowercase() in extensions && (here || f.name.startsWith("."))) {
                    found += f
                }
            }
        }
        runCatching { walk(root, false, 0) }
        val list = found.map { f ->
            var duration = 0L
            var w = 0
            var h = 0
            runCatching {
                val r = android.media.MediaMetadataRetriever()
                try {
                    r.setDataSource(f.absolutePath)
                    duration = r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                    w = r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
                    h = r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
                } finally {
                    r.release()
                }
            }
            Video(
                id = -(f.absolutePath.hashCode().toLong().let { if (it < 0) -it else it } + 1),
                uri = android.net.Uri.fromFile(f),
                title = f.nameWithoutExtension.trimStart('.'),
                path = f.absolutePath,
                folderPath = f.parent.orEmpty(),
                durationMs = duration,
                sizeBytes = f.length(),
                height = h,
                dateAdded = f.lastModified() / 1000,
                width = w,
                fileName = f.name,
            )
        }
        cache = System.currentTimeMillis() to list
        list
    }

    fun forget() {
        cache = null
    }
}

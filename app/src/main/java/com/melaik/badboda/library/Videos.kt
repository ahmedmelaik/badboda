package com.melaik.badboda.library

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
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
)

data class Folder(
    val path: String,
    val name: String,
    val videos: List<Video>,
)

/** Reads the phone's videos from the media library. */
object VideoLibrary {

    @Suppress("DEPRECATION")
    suspend fun load(context: Context): List<Video> = withContext(Dispatchers.IO) {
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

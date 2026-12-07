package com.melaik.badboda.gallery

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class Photo(
    val id: Long,
    val uri: Uri,
    val name: String,
    val path: String,
    val folderPath: String,
    val dateTaken: Long,
    val sizeBytes: Long,
    val width: Int,
    val height: Int,
    val mime: String,
)

data class Album(val path: String, val name: String, val photos: List<Photo>)

/** Every picture on the phone, newest first. */
object PhotoLibrary {
    @Volatile private var cache: List<Photo>? = null

    /** The last loaded list (for the full-screen viewer). */
    val cached: List<Photo> get() = cache.orEmpty()

    /** null until the first load. */
    fun cachedOrNull(): List<Photo>? = cache

    suspend fun load(context: Context): List<Photo> {
        val c = cache
        if (c != null && !com.melaik.badboda.core.common.MediaChanges.images.getAndSet(false)) return c
        return query(context)
    }

    private suspend fun query(context: Context): List<Photo> = withContext(Dispatchers.IO) {
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        }
        val cols = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.DATA,
            MediaStore.Images.Media.DATE_TAKEN,
            MediaStore.Images.Media.DATE_ADDED,
            MediaStore.Images.Media.SIZE,
            MediaStore.Images.Media.WIDTH,
            MediaStore.Images.Media.HEIGHT,
            MediaStore.Images.Media.MIME_TYPE,
        )
        val list = mutableListOf<Photo>()
        runCatching {
            context.contentResolver.query(collection, cols, null, null, "${MediaStore.Images.Media.DATE_ADDED} DESC")?.use { c ->
                while (c.moveToNext()) {
                    val id = c.getLong(0)
                    val path = c.getString(2).orEmpty()
                    val taken = c.getLong(3).takeIf { it > 0 } ?: (c.getLong(4) * 1000)
                    list += Photo(
                        id = id,
                        uri = ContentUris.withAppendedId(collection, id),
                        name = c.getString(1).orEmpty(),
                        path = path,
                        folderPath = path.substringBeforeLast('/', ""),
                        dateTaken = taken,
                        sizeBytes = c.getLong(5),
                        width = c.getInt(6),
                        height = c.getInt(7),
                        mime = c.getString(8).orEmpty(),
                    )
                }
            }
        }
        val sorted = list.sortedByDescending { it.dateTaken }
        cache = sorted
        sorted
    }

    fun albums(photos: List<Photo>): List<Album> =
        photos.groupBy { it.folderPath }
            .map { (path, items) -> Album(path, com.melaik.badboda.core.common.StorageNames.label(path), items) }
            .sortedWith(compareByDescending<Album> { it.name.equals("Camera", true) }.thenByDescending { it.photos.first().dateTaken })

    private val _version = kotlinx.coroutines.flow.MutableStateFlow(0)

    /** Goes up when photos were added (for example an edited copy was saved). */
    val version: kotlinx.coroutines.flow.StateFlow<Int> = _version

    fun changed() {
        com.melaik.badboda.core.common.MediaChanges.images.set(true)
        _version.value++
    }

    fun forget(ids: Set<Long>) {
        cache = cache?.filterNot { it.id in ids }
    }
}

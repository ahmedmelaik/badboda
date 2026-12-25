package com.melaik.badboda.feature.music

import android.content.ContentUris
import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.LruCache
import android.util.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.net.toUri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** A song found on the device. */
data class Song(
    val id: Long,
    val uri: Uri,
    val title: String,
    val artist: String,
    val album: String,
    val albumId: Long,
    val durationMs: Long,
    val dateAdded: Long,
    val folderPath: String = "",
    val filePath: String = "",
) {
    val folderName: String get() = folderPath.substringAfterLast('/').ifBlank { folderPath }
}

/** Songs grouped by album or artist. */
data class SongGroup(
    val key: String,
    val title: String,
    val subtitle: String,
    val songs: List<Song>,
) {
    val cover: Song get() = songs.first()
}

private const val UNKNOWN = "<unknown>"

object MusicLibrary {

    @Volatile
    private var cached: List<Song>? = null

    /** Songs shown in the Music tab (excluded folders removed). */
    fun cachedSongs(): List<Song> = visible(cached.orEmpty())

    /** Every song on the device, including excluded folders (for settings). */
    fun allCachedSongs(): List<Song> = cached.orEmpty()

    /** Regular music: excluded folders and audiobook folders are removed. */
    // Results below are kept for the exact list they were made from: opening the Music tab
    // again (same songs) reuses them instead of filtering, grouping and sorting everything anew.
    private val memo = HashMap<String, Pair<List<Any?>, Any>>()

    @Suppress("UNCHECKED_CAST")
    private fun <T : Any> remembered(kind: String, inputs: List<Any?>, make: () -> T): T {
        synchronized(memo) {
            memo[kind]?.let { (keys, value) ->
                if (keys.size == inputs.size && keys.indices.all { keys[it] === inputs[it] }) return value as T
            }
        }
        val value = make()
        synchronized(memo) { memo[kind] = inputs to value }
        return value
    }

    fun visible(songs: List<Song>): List<Song> =
        remembered("visible", listOf(songs, MusicStore.excludedFolders.value, MusicStore.audiobookFolders.value)) {
            songs.filterNot {
                it.folderPath.isNotEmpty() &&
                    (MusicStore.isExcluded(it.folderPath) || MusicStore.isAudiobookFolder(it.folderPath))
            }
        }

    /** Audiobooks: one book per folder marked as an audiobook, chapters in natural order. */
    fun audiobooks(songs: List<Song>): List<SongGroup> = songs
        .filter { it.folderPath.isNotEmpty() && MusicStore.isAudiobookFolder(it.folderPath) }
        .filterNot { MusicStore.isExcluded(it.folderPath) }
        .groupBy { it.folderPath }
        .map { (path, list) ->
            SongGroup(
                key = path,
                title = com.melaik.badboda.core.common.StorageNames.label(path, list.first().folderName),
                subtitle = path,
                songs = list.sortedWith(naturalTitleOrder),
            )
        }
        .sortedBy { it.title.lowercase() }

    fun bookChapters(songs: List<Song>, folderPath: String): List<Song> =
        songs.filter { it.folderPath == folderPath }.sortedWith(naturalTitleOrder)

    private val chunkRegex = Regex("(\\d+)|(\\D+)")

    /** "Chapter 2" before "Chapter 10". */
    val naturalTitleOrder: Comparator<Song> = Comparator { a, b -> naturalCompare(a.title, b.title) }

    private fun naturalCompare(a: String, b: String): Int {
        val pa = chunkRegex.findAll(a.lowercase()).map { it.value }.toList()
        val pb = chunkRegex.findAll(b.lowercase()).map { it.value }.toList()
        for (i in 0 until minOf(pa.size, pb.size)) {
            val x = pa[i]
            val y = pb[i]
            val cmp = if (x[0].isDigit() && y[0].isDigit()) {
                (x.toBigIntegerOrNull() ?: java.math.BigInteger.ZERO)
                    .compareTo(y.toBigIntegerOrNull() ?: java.math.BigInteger.ZERO)
            } else {
                x.compareTo(y)
            }
            if (cmp != 0) return cmp
        }
        return pa.size - pb.size
    }

    /** Reads all music files from MediaStore (no network, on-device only). Not filtered. */
    suspend fun loadSongs(context: Context, forceRefresh: Boolean = false): List<Song> {
        if (!forceRefresh) cached?.let { return it }
        val songs = withContext(Dispatchers.IO) { querySongs(context.applicationContext) }
        cached = songs
        return songs
    }

    @Suppress("DEPRECATION")
    private fun querySongs(context: Context): List<Song> = runCatching {
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        }
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.DATE_ADDED,
            MediaStore.Audio.Media.DATA,
        )
        context.contentResolver.query(
            collection,
            projection,
            "${MediaStore.Audio.Media.IS_MUSIC} != 0",
            null,
            "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC",
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
            val albumIdCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
            val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
            val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)
            val dataCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATA)
            buildList {
                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val artist = cursor.getString(artistCol).orEmpty()
                    add(
                        Song(
                            id = id,
                            uri = ContentUris.withAppendedId(collection, id),
                            title = cursor.getString(titleCol).orEmpty().ifBlank { "Unknown" },
                            artist = if (artist.isBlank() || artist == UNKNOWN) "Unknown artist" else artist,
                            album = cursor.getString(albumCol).orEmpty().ifBlank { "Unknown album" },
                            albumId = cursor.getLong(albumIdCol),
                            durationMs = cursor.getLong(durationCol),
                            dateAdded = cursor.getLong(dateCol),
                            folderPath = if (dataCol >= 0) {
                                cursor.getString(dataCol).orEmpty().substringBeforeLast('/', "")
                            } else {
                                ""
                            },
                            filePath = if (dataCol >= 0) cursor.getString(dataCol).orEmpty() else "",
                        ),
                    )
                }
            }
        }.orEmpty()
    }.getOrDefault(emptyList())

    fun albums(songs: List<Song>): List<SongGroup> = remembered("albums", listOf(songs)) { songs
        .groupBy { it.albumId }
        .map { (albumId, list) ->
            SongGroup(
                key = albumId.toString(),
                title = list.first().album,
                subtitle = list.map { it.artist }.distinct().joinToString(limit = 2),
                songs = list,
            )
        }
        .sortedBy { it.title.lowercase() } }

    fun artists(songs: List<Song>): List<SongGroup> = remembered("artists", listOf(songs)) { songs
        .groupBy { it.artist }
        .map { (artist, list) ->
            SongGroup(
                key = artist,
                title = artist,
                subtitle = "${list.size}",
                songs = list,
            )
        }
        .sortedBy { it.title.lowercase() } }

    fun folders(songs: List<Song>): List<SongGroup> = remembered("folders", listOf(songs)) { songs
        .filter { it.folderPath.isNotBlank() }
        .groupBy { it.folderPath }
        .map { (path, list) ->
            SongGroup(
                key = path,
                title = list.first().folderName,
                subtitle = path,
                songs = list,
            )
        }
        .sortedBy { it.title.lowercase() } }

    fun search(songs: List<Song>, query: String): List<Song> {
        val q = query.trim()
        if (q.isEmpty()) return emptyList()
        return songs.filter {
            it.title.contains(q, ignoreCase = true) ||
                it.artist.contains(q, ignoreCase = true) ||
                it.album.contains(q, ignoreCase = true) ||
                it.folderName.contains(q, ignoreCase = true)
        }
    }

    fun albumArtUri(albumId: Long): Uri =
        ContentUris.withAppendedId("content://media/external/audio/albumart".toUri(), albumId)
}

/** Loads embedded/album cover art, cached in memory. */
object AlbumArtLoader {
    // sized in kilobytes, not by count: 120 covers at 512×512 could hold ~125 MB on a phone
    // with a small heap; a twelfth of the heap keeps the recent ones and lets the rest go
    private val cache = object : LruCache<Long, ImageBitmap>((Runtime.getRuntime().maxMemory() / 1024 / 12).toInt()) {
        override fun sizeOf(key: Long, value: ImageBitmap): Int = (value.width * value.height * 4 / 1024).coerceAtLeast(1)
    }
    private val misses = HashSet<Long>()

    fun cached(albumId: Long): ImageBitmap? = cache.get(albumId)

    /** Forget all covers (after tags/cover were edited). */
    fun clear() {
        cache.evictAll()
        synchronized(misses) { misses.clear() }
    }

    fun isMiss(albumId: Long): Boolean = synchronized(misses) { albumId in misses }

    suspend fun load(context: Context, song: Song): ImageBitmap? {
        cache.get(song.albumId)?.let { return it }
        if (isMiss(song.albumId)) return null
        val bitmap = withContext(Dispatchers.IO) {
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    context.contentResolver.loadThumbnail(song.uri, Size(512, 512), null)
                } else {
                    context.contentResolver
                        .openInputStream(MusicLibrary.albumArtUri(song.albumId))
                        ?.use { BitmapFactory.decodeStream(it) }
                }
            }.getOrNull()
        }?.asImageBitmap()
        if (bitmap != null) {
            cache.put(song.albumId, bitmap)
        } else {
            synchronized(misses) { misses += song.albumId }
        }
        return bitmap
    }
}

fun formatMusicTime(ms: Long): String {
    if (ms <= 0) return "0:00"
    val totalSeconds = ms / 1000
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
        "%d:%02d:%02d".format(hours, minutes, seconds)
    } else {
        "%d:%02d".format(minutes, seconds)
    }
}

/**
 * A pleasant main color of a cover: averages the pixels, giving more weight to
 * colorful ones so the result isn't a muddy grey.
 */
fun ImageBitmap.dominantColor(): androidx.compose.ui.graphics.Color? = runCatching {
    val source = asAndroidBitmap().let {
        if (it.config == android.graphics.Bitmap.Config.HARDWARE) {
            it.copy(android.graphics.Bitmap.Config.ARGB_8888, false)
        } else {
            it
        }
    }
    val small = android.graphics.Bitmap.createScaledBitmap(source, 24, 24, true)
    val hsv = FloatArray(3)
    var r = 0.0
    var g = 0.0
    var b = 0.0
    var total = 0.0
    for (x in 0 until small.width) {
        for (y in 0 until small.height) {
            val c = small.getPixel(x, y)
            android.graphics.Color.colorToHSV(c, hsv)
            val weight = 0.05 + hsv[1] * hsv[2] * hsv[2]
            r += android.graphics.Color.red(c) * weight
            g += android.graphics.Color.green(c) * weight
            b += android.graphics.Color.blue(c) * weight
            total += weight
        }
    }
    if (total <= 0.0) return@runCatching null
    androidx.compose.ui.graphics.Color(
        red = (r / total / 255.0).toFloat().coerceIn(0f, 1f),
        green = (g / total / 255.0).toFloat().coerceIn(0f, 1f),
        blue = (b / total / 255.0).toFloat().coerceIn(0f, 1f),
    )
}.getOrNull()

package com.melaik.badboda.feature.music

import android.app.RecoverableSecurityException
import android.content.ContentUris
import android.content.Context
import android.content.IntentSender
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.jaudiotagger.audio.AudioFileIO
import org.jaudiotagger.tag.FieldKey
import org.jaudiotagger.tag.TagOptionSingleton
import org.jaudiotagger.tag.images.ArtworkFactory

/** Editable song details (ID3 / audio tags). */
data class SongTags(
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val albumArtist: String = "",
    val year: String = "",
    val genre: String = "",
    val track: String = "",
)

/** One result from the online search. */
data class OnlineTagResult(
    val tags: SongTags,
    val artworkUrl: String?,
    val thumbnailUrl: String?,
)

sealed interface TagSaveResult {
    data object Saved : TagSaveResult
    data class NeedsPermission(val intentSender: IntentSender) : TagSaveResult
    data class Failed(val message: String) : TagSaveResult
}

/**
 * Reads and writes song tags with jaudiotagger, finds tags/cover art online
 * (iTunes Search API — free, no account) and writes the result back to the file.
 */
object TagEditor {
    private val json = Json { ignoreUnknownKeys = true }

    init {
        TagOptionSingleton.getInstance().isAndroid = true
    }

    private fun displayName(context: Context, uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(MediaStore.MediaColumns.DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null }
    }.getOrNull()

    @Suppress("DEPRECATION")
    private fun filePath(context: Context, uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(MediaStore.MediaColumns.DATA), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null }
    }.getOrNull()

    /** Copies the song into the app cache so jaudiotagger can open it as a file. */
    private fun copyToCache(context: Context, song: Song): File {
        val name = displayName(context, song.uri) ?: "${song.id}.mp3"
        val ext = name.substringAfterLast('.', "mp3").lowercase()
        val dir = File(context.cacheDir, "tagedit").apply { mkdirs() }
        val file = File(dir, "${song.id}.$ext")
        context.contentResolver.openInputStream(song.uri)!!.use { input ->
            file.outputStream().use { input.copyTo(it) }
        }
        return file
    }

    suspend fun read(context: Context, song: Song): Pair<SongTags, ByteArray?> = withContext(Dispatchers.IO) {
        runCatching {
            val file = copyToCache(context, song)
            val audio = AudioFileIO.read(file)
            val tag = audio.tag
            val tags = SongTags(
                title = tag?.getFirst(FieldKey.TITLE).orEmpty().ifBlank { song.title },
                artist = tag?.getFirst(FieldKey.ARTIST).orEmpty().ifBlank { song.artist.takeUnless { it.startsWith("Unknown") }.orEmpty() },
                album = tag?.getFirst(FieldKey.ALBUM).orEmpty(),
                albumArtist = tag?.getFirst(FieldKey.ALBUM_ARTIST).orEmpty(),
                year = tag?.getFirst(FieldKey.YEAR).orEmpty(),
                genre = tag?.getFirst(FieldKey.GENRE).orEmpty(),
                track = tag?.getFirst(FieldKey.TRACK).orEmpty(),
            )
            val art = tag?.firstArtwork?.binaryData
            file.delete()
            tags to art
        }.getOrElse { SongTags(title = song.title, artist = song.artist) to null }
    }

    /** Searches iTunes for the song and returns up to 15 matches with cover art. */
    suspend fun searchOnline(query: String): List<OnlineTagResult> = withContext(Dispatchers.IO) {
        val url = "https://itunes.apple.com/search?media=music&entity=song&limit=15&term=" +
            URLEncoder.encode(query.trim(), "UTF-8")
        val body = httpGet(url) ?: return@withContext emptyList()
        val root = json.parseToJsonElement(body).jsonObject
        root["results"]?.jsonArray.orEmpty().mapNotNull { el ->
            val o = el as? JsonObject ?: return@mapNotNull null
            fun str(k: String) = o[k]?.jsonPrimitive?.contentOrNull.orEmpty()
            val art100 = o["artworkUrl100"]?.jsonPrimitive?.contentOrNull
            OnlineTagResult(
                tags = SongTags(
                    title = str("trackName"),
                    artist = str("artistName"),
                    album = str("collectionName"),
                    albumArtist = str("collectionArtistName").ifBlank { str("artistName") },
                    year = str("releaseDate").take(4),
                    genre = str("primaryGenreName"),
                    track = o["trackNumber"]?.jsonPrimitive?.intOrNull?.toString().orEmpty(),
                ),
                artworkUrl = art100?.replace("100x100bb", "1000x1000bb"),
                thumbnailUrl = art100,
            )
        }
    }

    suspend fun download(url: String): ByteArray? = withContext(Dispatchers.IO) {
        runCatching {
            val c = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 10_000
                readTimeout = 20_000
            }
            try {
                if (c.responseCode == 200) c.inputStream.use { it.readBytes() } else null
            } finally {
                c.disconnect()
            }
        }.getOrNull()
    }

    /** Loads a picked image and shrinks it to a reasonable JPEG for the cover. */
    suspend fun imageFromUri(context: Context, uri: Uri): ByteArray? = withContext(Dispatchers.IO) {
        runCatching {
            val bitmap = context.contentResolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it) }
            compressCover(bitmap)
        }.getOrNull()
    }

    private fun compressCover(bitmap: Bitmap): ByteArray {
        val max = 1000
        val scale = minOf(1f, max.toFloat() / maxOf(bitmap.width, bitmap.height))
        val scaled = if (scale < 1f) {
            Bitmap.createScaledBitmap(bitmap, (bitmap.width * scale).toInt(), (bitmap.height * scale).toInt(), true)
        } else {
            bitmap
        }
        return ByteArrayOutputStream().use {
            scaled.compress(Bitmap.CompressFormat.JPEG, 90, it)
            it.toByteArray()
        }
    }

    /**
     * Asks Android for permission to change this song file (Android 11+ shows a
     * system dialog). Returns null when we can already write.
     */
    fun writeRequest(context: Context, song: Song): IntentSender? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            return MediaStore.createWriteRequest(context.contentResolver, listOf(song.uri)).intentSender
        }
        return null
    }

    /**
     * Writes the tags (and cover if [artwork] is not null; [removeArtwork] clears it)
     * into the song file, then asks Android to re-read it.
     */
    suspend fun save(
        context: Context,
        song: Song,
        tags: SongTags,
        artwork: ByteArray?,
        removeArtwork: Boolean,
    ): TagSaveResult = withContext(Dispatchers.IO) {
        val file = runCatching { copyToCache(context, song) }.getOrElse {
            return@withContext TagSaveResult.Failed(it.message ?: "read error")
        }
        try {
            val audio = AudioFileIO.read(file)
            val tag = audio.tagOrCreateAndSetDefault
            fun set(key: FieldKey, value: String) {
                if (value.isBlank()) runCatching { tag.deleteField(key) } else tag.setField(key, value.trim())
            }
            set(FieldKey.TITLE, tags.title)
            set(FieldKey.ARTIST, tags.artist)
            set(FieldKey.ALBUM, tags.album)
            set(FieldKey.ALBUM_ARTIST, tags.albumArtist)
            set(FieldKey.YEAR, tags.year)
            set(FieldKey.GENRE, tags.genre)
            set(FieldKey.TRACK, tags.track.filter { it.isDigit() })
            if (removeArtwork || artwork != null) runCatching { tag.deleteArtworkField() }
            if (artwork != null) {
                val art = ArtworkFactory.getNew().apply {
                    binaryData = artwork
                    mimeType = if (artwork.size > 3 && artwork[1] == 'P'.code.toByte()) "image/png" else "image/jpeg"
                    pictureType = 3 // front cover
                }
                tag.setField(art)
            }
            audio.commit()

            // write the edited file back over the original
            val out = try {
                context.contentResolver.openOutputStream(song.uri, "wt")
            } catch (e: SecurityException) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && e is RecoverableSecurityException) {
                    return@withContext TagSaveResult.NeedsPermission(e.userAction.actionIntent.intentSender)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    return@withContext TagSaveResult.NeedsPermission(writeRequest(context, song)!!)
                }
                return@withContext TagSaveResult.Failed(e.message ?: "no permission")
            } ?: return@withContext TagSaveResult.Failed("can't open file")
            out.use { stream -> file.inputStream().use { it.copyTo(stream) } }

            rescan(context, song)
            AlbumArtLoader.clear()
            TagSaveResult.Saved
        } catch (e: Exception) {
            TagSaveResult.Failed(e.message ?: e.javaClass.simpleName)
        } finally {
            file.delete()
        }
    }

    private suspend fun rescan(context: Context, song: Song) {
        val path = filePath(context, song.uri) ?: return
        suspendCancellableCoroutine { cont ->
            MediaScannerConnection.scanFile(context, arrayOf(path), null) { _, _ ->
                if (cont.isActive) cont.resume(Unit)
            }
        }
    }

    private fun httpGet(url: String): String? = runCatching {
        val c = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000
            readTimeout = 15_000
            setRequestProperty("Accept", "application/json")
        }
        try {
            if (c.responseCode == 200) c.inputStream.bufferedReader().use { it.readText() } else null
        } finally {
            c.disconnect()
        }
    }.getOrNull()

    /** Song lookup by MediaStore id (used by the editor route). */
    fun songById(id: Long): Song? = MusicLibrary.allCachedSongs().firstOrNull { it.id == id }
        ?: run {
            val uri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)
            Song(id, uri, "", "", "", -1L, 0L, 0L)
        }
}

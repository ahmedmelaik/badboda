package com.melaik.badboda.feature.player.clip

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import java.io.File
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

/** Cuts part of a video to a new MP4, or turns it into a GIF, and saves it to the gallery. */
object ClipMaker {

    const val MAX_GIF_MS = 15_000L

    @OptIn(UnstableApi::class)
    suspend fun exportVideo(
        context: Context,
        source: Uri,
        startMs: Long,
        endMs: Long,
        onProgress: (Float) -> Unit,
        audioOnly: Boolean = false,
        name: String? = null,
    ): Result<Uri> = runCatching {
        val dir = File(context.cacheDir, "clips").apply { mkdirs() }
        val base = (name ?: "badboda-clip").replace(Regex("[\\/:*?\"<>|]"), "_") + "-${System.currentTimeMillis() % 100000}"
        val output = File(dir, base + if (audioOnly) ".m4a" else ".mp4")
        withContext(Dispatchers.Main) {
            coroutineScope {
                val item = MediaItem.Builder()
                    .setUri(source)
                    .setClippingConfiguration(
                        MediaItem.ClippingConfiguration.Builder()
                            .setStartPositionMs(startMs)
                            .setEndPositionMs(endMs)
                            .build(),
                    )
                    .build()
                var transformer: Transformer? = null
                val poll = launch {
                    val holder = ProgressHolder()
                    while (isActive) {
                        if (transformer?.getProgress(holder) == Transformer.PROGRESS_STATE_AVAILABLE) {
                            onProgress(holder.progress / 100f)
                        }
                        delay(250)
                    }
                }
                try {
                    suspendCancellableCoroutine { cont ->
                        val t = Transformer.Builder(context)
                            .apply { if (audioOnly) setAudioMimeType(androidx.media3.common.MimeTypes.AUDIO_AAC) }
                            .addListener(object : Transformer.Listener {
                                override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                                    if (cont.isActive) cont.resume(Unit)
                                }

                                override fun onError(
                                    composition: Composition,
                                    exportResult: ExportResult,
                                    exportException: ExportException,
                                ) {
                                    if (cont.isActive) cont.resumeWith(Result.failure(exportException))
                                }
                            })
                            .build()
                        transformer = t
                        cont.invokeOnCancellation { runCatching { t.cancel() } }
                        t.start(EditedMediaItem.Builder(item).setRemoveVideo(audioOnly).build(), output.absolutePath)
                    }
                } finally {
                    poll.cancel()
                }
            }
        }
        onProgress(1f)
        withContext(Dispatchers.IO) {
            saveToGallery(context, output, if (audioOnly) "audio/mp4" else "video/mp4").also { output.delete() }
        }
    }

    suspend fun exportGif(
        context: Context,
        source: Uri,
        startMs: Long,
        endMs: Long,
        onProgress: (Float) -> Unit,
    ): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            val end = minOf(endMs, startMs + MAX_GIF_MS)
            val fps = 8
            val stepMs = 1000L / fps
            val frames = (((end - startMs) / stepMs).toInt()).coerceAtLeast(1)
            val dir = File(context.cacheDir, "clips").apply { mkdirs() }
            val output = File(dir, "badboda-${System.currentTimeMillis()}.gif")
            val retriever = MediaMetadataRetriever()
            try {
                if (source.scheme == "http" || source.scheme == "https") {
                    retriever.setDataSource(source.toString(), HashMap())
                } else {
                    retriever.setDataSource(context, source)
                }
                var writer: GifWriter? = null
                output.outputStream().buffered().use { stream ->
                    for (i in 0 until frames) {
                        val t = (startMs + i * stepMs) * 1000
                        val frame = retriever.getFrameAtTime(t, MediaMetadataRetriever.OPTION_CLOSEST)
                            ?: retriever.getFrameAtTime(t, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                            ?: continue
                        val w = 320
                        val h = (frame.height * w / frame.width.coerceAtLeast(1)).coerceAtLeast(2) and 0x7FFFFFFE
                        val scaled = Bitmap.createScaledBitmap(frame, w, h, true)
                        if (scaled !== frame) frame.recycle()
                        val gif = writer ?: GifWriter(stream, w, h, delayCs = 100 / fps).also { writer = it }
                        gif.addFrame(scaled)
                        scaled.recycle()
                        onProgress((i + 1f) / frames)
                    }
                    (writer ?: error("no frames")).finish()
                }
            } finally {
                runCatching { retriever.release() }
            }
            saveToGallery(context, output, "image/gif").also { output.delete() }
        }
    }

    /** Copies the file into Movies/Badboda (video) or Pictures/Badboda (GIF). */
    @Suppress("DEPRECATION")
    private fun saveToGallery(context: Context, file: File, mime: String): Uri {
        val isGif = mime == "image/gif"
        val isAudio = mime.startsWith("audio/")
        val resolver = context.contentResolver
        if (isAudio) return saveAudio(context, file, mime)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val collection = if (isGif) {
                MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            } else {
                MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            }
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, file.name)
                put(MediaStore.MediaColumns.MIME_TYPE, mime)
                put(
                    MediaStore.MediaColumns.RELATIVE_PATH,
                    (if (isGif) Environment.DIRECTORY_PICTURES else Environment.DIRECTORY_MOVIES) + "/Badboda",
                )
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val uri = resolver.insert(collection, values) ?: error("insert failed")
            resolver.openOutputStream(uri)!!.use { out -> file.inputStream().use { it.copyTo(out) } }
            values.clear()
            values.put(MediaStore.MediaColumns.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            return uri
        }
        val dir = File(
            Environment.getExternalStoragePublicDirectory(
                if (isGif) Environment.DIRECTORY_PICTURES else Environment.DIRECTORY_MOVIES,
            ),
            "Badboda",
        ).apply { mkdirs() }
        val target = File(dir, file.name)
        file.copyTo(target, overwrite = true)
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DATA, target.absolutePath)
            put(MediaStore.MediaColumns.DISPLAY_NAME, target.name)
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
        }
        val collection = if (isGif) MediaStore.Images.Media.EXTERNAL_CONTENT_URI else MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        return resolver.insert(collection, values) ?: error("insert failed")
    }

    /** Copies a sound file into Music/Badboda. */
    @Suppress("DEPRECATION")
    private fun saveAudio(context: Context, file: File, mime: String): Uri {
        val resolver = context.contentResolver
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, file.name)
                put(MediaStore.MediaColumns.MIME_TYPE, mime)
                put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_MUSIC + "/Badboda")
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val collection = MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            val uri = resolver.insert(collection, values) ?: error("insert failed")
            resolver.openOutputStream(uri)!!.use { out -> file.inputStream().use { it.copyTo(out) } }
            values.clear()
            values.put(MediaStore.MediaColumns.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            return uri
        }
        val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC), "Badboda").apply { mkdirs() }
        val target = File(dir, file.name)
        file.copyTo(target, overwrite = true)
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DATA, target.absolutePath)
            put(MediaStore.MediaColumns.DISPLAY_NAME, target.name)
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
        }
        return resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values) ?: error("insert failed")
    }

    fun share(context: Context, uri: Uri, mime: String) {
        val send = Intent(Intent.ACTION_SEND)
            .setType(mime)
            .putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

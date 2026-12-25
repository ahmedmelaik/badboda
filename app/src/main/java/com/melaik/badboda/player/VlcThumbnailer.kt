package com.melaik.badboda.player

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.videolan.libvlc.LibVLC
import org.videolan.libvlc.Media
import org.videolan.libvlc.MediaPlayer
import org.videolan.libvlc.interfaces.IMedia

/**
 * Pictures for the videos Android can't make a thumbnail of (WMV, RMVB, ProRes MOV…): the VLC
 * engine plays the file silently into an off-screen picture for a moment and one frame is kept.
 * One video at a time, so scrolling a folder full of them doesn't start dozens of engines.
 */
object VlcThumbnailer {
    private val lock = Mutex()
    private val sceneHandler by lazy {
        android.os.Handler(android.os.HandlerThread("vlc-thumbs").apply { start() }.looper)
    }
    @Volatile private var libVlc: LibVLC? = null

    private fun engine(context: Context): LibVLC =
        libVlc ?: synchronized(this) {
            libVlc ?: LibVLC(context.applicationContext, arrayListOf("--no-audio", "--no-spu", "--no-osd")).also { libVlc = it }
        }

    suspend fun frame(context: Context, uri: Uri, maxWidth: Int = 480): Bitmap? = lock.withLock {
        withContext(Dispatchers.IO) {
            val r = runCatching { grab(context, uri, maxWidth) }
            android.util.Log.i("VlcThumb", "$uri -> " + (r.getOrNull()?.let { "${it.width}x${it.height}" } ?: "none ${r.exceptionOrNull() ?: ""}"))
            r.getOrNull()
        }
    }

    private suspend fun grab(context: Context, uri: Uri, maxWidth: Int): Bitmap? {
        val vlc = engine(context)
        var pfd: android.os.ParcelFileDescriptor? = null
        val media = when (uri.scheme) {
            "file" -> Media(vlc, uri.path!!)
            "content" -> mediaPath(context, uri)?.let { Media(vlc, it) }
                ?: context.contentResolver.openFileDescriptor(uri, "r")?.also { pfd = it }?.let { Media(vlc, it.fileDescriptor) }
                ?: return null
            else -> return null
        }
        try {
            // read the size and length first, so the picture has the video's shape
            media.parse(IMedia.Parse.ParseLocal)
            var w = 0
            var h = 0
            for (i in 0 until media.trackCount) {
                val t = media.getTrack(i)
                if (t is IMedia.VideoTrack && t.width > 0 && t.height > 0) {
                    w = t.width
                    h = t.height
                    if (t.sarNum > 0 && t.sarDen > 0) w = w * t.sarNum / t.sarDen
                    break
                }
            }
            if (w <= 0 || h <= 0) {
                android.util.Log.i("VlcThumb", "no video size, tracks=${media.trackCount}")
                return null
            }
            val outW = minOf(maxWidth, w) and 1.inv()
            val outH = (outW.toLong() * h / w).toInt().coerceAtLeast(2) and 1.inv()
            val duration = media.duration
            if (duration > 0) media.addOption(":start-time=${duration / 1000.0 * 0.1}")
            // VLC's "scene" filter writes a decoded frame to a file, with no screen involved
            val dir = java.io.File(context.cacheDir, "vlc_scene").apply { mkdirs() }
            val prefix = "f" + System.nanoTime()
            val out = java.io.File(dir, "$prefix.png")
            listOf(
                ":no-audio", ":video-filter=scene", ":scene-format=png",
                ":scene-path=${dir.absolutePath}", ":scene-prefix=$prefix", ":scene-replace",
                ":scene-ratio=1", ":scene-width=$outW", ":scene-height=$outH",
            ).forEach { media.addOption(it) }
            media.setHWDecoderEnabled(false, false)

            // the engine still wants somewhere to draw: an off-screen picture nobody looks at
            val reader = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                android.media.ImageReader.newInstance(
                    outW, outH, android.graphics.PixelFormat.RGBA_8888, 4,
                    android.hardware.HardwareBuffer.USAGE_GPU_COLOR_OUTPUT or android.hardware.HardwareBuffer.USAGE_CPU_READ_OFTEN,
                )
            } else {
                android.media.ImageReader.newInstance(outW, outH, android.graphics.PixelFormat.RGBA_8888, 4)
            }
            // keep the queue moving so the engine never waits for a free picture
            reader.setOnImageAvailableListener({ r -> runCatching { r.acquireLatestImage()?.close() } }, sceneHandler)
            val mp = MediaPlayer(vlc)
            try {
                mp.media = media
                mp.vlcVout.setVideoSurface(reader.surface, null)
                mp.vlcVout.setWindowSize(outW, outH)
                mp.vlcVout.attachViews()
                mp.play()
                // a few frames in, so it isn't a black first frame
                var bmp: Bitmap? = null
                val start = System.currentTimeMillis()
                var seenAt = 0L
                while (System.currentTimeMillis() - start < 6_000) {
                    kotlinx.coroutines.delay(150)
                    if (out.exists() && out.length() > 0) {
                        if (seenAt == 0L) seenAt = System.currentTimeMillis()
                        if (System.currentTimeMillis() - seenAt > 400) {
                            bmp = android.graphics.BitmapFactory.decodeFile(out.absolutePath)
                            if (bmp != null) break
                        }
                    }
                }
                if (bmp == null) android.util.Log.i("VlcThumb", "no frame file: state=${mp.playerState} exists=${out.exists()}")
                return bmp
            } finally {
                runCatching { mp.stop() }
                runCatching { mp.vlcVout.detachViews() }
                runCatching { mp.release() }
                runCatching { reader.close() }
                runCatching { out.delete() }
            }
        } finally {
            runCatching { media.release() }
            runCatching { pfd?.close() }
        }
    }

    private fun mediaPath(context: Context, uri: Uri): String? = runCatching {
        if (uri.authority != android.provider.MediaStore.AUTHORITY) return null
        @Suppress("DEPRECATION")
        context.contentResolver.query(uri, arrayOf(android.provider.MediaStore.MediaColumns.DATA), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }?.takeIf { java.io.File(it).canRead() }
    }.getOrNull()
}

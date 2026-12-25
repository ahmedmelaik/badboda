package com.melaik.badboda.player

import android.content.Context
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.HardwareBuffer
import android.media.ImageReader
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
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
    @Volatile private var libVlc: LibVLC? = null
    private val thread by lazy { HandlerThread("vlc-thumbs").apply { start() } }

    private fun engine(context: Context): LibVLC =
        libVlc ?: synchronized(this) {
            libVlc ?: LibVLC(context.applicationContext, arrayListOf("--no-audio", "--no-spu", "--no-osd", "-vv")).also { libVlc = it }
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
            media.addOption(":no-audio")
            media.setHWDecoderEnabled(false, false)

            val reader = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ImageReader.newInstance(
                    outW, outH, PixelFormat.RGBA_8888, 3,
                    HardwareBuffer.USAGE_CPU_READ_OFTEN or HardwareBuffer.USAGE_GPU_COLOR_OUTPUT,
                )
            } else {
                ImageReader.newInstance(outW, outH, PixelFormat.RGBA_8888, 3)
            }
            val result = CompletableDeferred<Bitmap?>()
            var frames = 0
            reader.setOnImageAvailableListener({ r ->
                val image = runCatching { r.acquireLatestImage() }.getOrNull() ?: return@setOnImageAvailableListener
                try {
                    frames++
                    // the first frame can still be black while the decoder settles
                    if (frames >= 3 && !result.isCompleted) {
                        val plane = image.planes[0]
                        val stride = plane.rowStride / plane.pixelStride
                        val full = Bitmap.createBitmap(stride, outH, Bitmap.Config.ARGB_8888)
                        full.copyPixelsFromBuffer(plane.buffer)
                        val bmp = if (stride == outW) full else Bitmap.createBitmap(full, 0, 0, outW, outH).also { full.recycle() }
                        result.complete(bmp)
                    }
                } finally {
                    image.close()
                }
            }, Handler(thread.looper))

            val mp = MediaPlayer(vlc)
            try {
                mp.media = media
                val vout = mp.vlcVout
                vout.setVideoSurface(reader.surface, null)
                vout.setWindowSize(outW, outH)
                vout.attachViews()
                mp.play()
                val got = withTimeoutOrNull(6_000) { result.await() }
                if (got == null) android.util.Log.i("VlcThumb", "timeout: frames=$frames state=${mp.playerState} size=${outW}x$outH")
                return got
            } finally {
                runCatching { mp.stop() }
                runCatching { mp.vlcVout.detachViews() }
                runCatching { mp.release() }
                runCatching { reader.close() }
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

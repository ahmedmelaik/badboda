package com.melaik.badboda.feature.music.stage

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLExt
import android.opengl.GLES20
import android.opengl.GLUtils
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.provider.MediaStore
import android.view.PixelCopy
import android.view.Window
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import com.melaik.badboda.feature.music.Song
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.android.asCoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

/**
 * Films the page while the song plays, then puts the song's own sound on it. Each picture is
 * stamped with the song's time, so words and sound stay together even if the phone is busy.
 */
object VideoExport {

    suspend fun export(
        context: Context,
        window: Window,
        player: Player,
        song: Song,
        from: Long,
        to: Long,
        wide: Int,
        onProgress: (Float) -> Unit,
    ): Uri {
        val dir = File(context.cacheDir, "export").apply {
            deleteRecursively()
            mkdirs()
        }
        val silent = File(dir, "silent.mp4")
        val finished = File(dir, "finished.mp4")
        val thread = HandlerThread("video-export").apply { start() }
        val handler = Handler(thread.looper)
        val worker = handler.asCoroutineDispatcher()
        var film: Film? = null
        try {
            val view = window.decorView
            film = withContext(worker) { Film.open(silent, wide, view.width, view.height) }
            val bitmap = Bitmap.createBitmap(film.width, film.height, Bitmap.Config.ARGB_8888)
            player.pause()
            player.seekTo(from)
            // the buttons fade away first
            delay(900)
            player.play()
            val started = SystemClock.elapsedRealtime()
            while (!player.isPlaying) {
                check(SystemClock.elapsedRealtime() - started < 8_000) { "the song did not start" }
                delay(10)
            }
            var misses = 0
            var last = -1L
            var stuckSince = SystemClock.elapsedRealtime()
            while (true) {
                val tick = SystemClock.elapsedRealtime()
                val position = player.currentPosition
                if (position >= to || player.playbackState == Player.STATE_ENDED) break
                // another song, or back to the start: the part is over
                if (player.currentMediaItem?.mediaId != song.id.toString() || position < last - 1_000) break
                if (position != last) stuckSince = tick
                check(tick - stuckSince < 6_000) { "playback stopped" }
                if (position > last && position >= from) {
                    val copied = copy(window, bitmap, handler)
                    if (copied) {
                        misses = 0
                        // the picture on the screen is about one frame older than the sound
                        withContext(worker) { film.add(bitmap, (position - from - 16).coerceAtLeast(0) * 1_000) }
                        last = position
                    } else {
                        check(++misses < 40) { "the page is not on the screen" }
                    }
                    onProgress(((position - from) / (to - from).toFloat()).coerceIn(0f, 1f) * 0.94f)
                }
                delay((33 - (SystemClock.elapsedRealtime() - tick)).coerceAtLeast(1))
            }
            player.pause()
            withContext(worker) { film.finish((to - from) * 1_000) }
            film = null
            withContext(Dispatchers.Main) { addSound(context, silent, song, from, to, finished) }
            onProgress(0.98f)
            return withContext(Dispatchers.IO) { save(context, finished, song.title) }
        } finally {
            film?.let { unfinished -> handler.post { unfinished.abandon() } }
            thread.quitSafely()
            dir.listFiles()?.forEach { it.delete() }
        }
    }

    private suspend fun copy(window: Window, bitmap: Bitmap, handler: Handler): Boolean = suspendCancellableCoroutine { wait ->
        runCatching {
            if (Build.VERSION.SDK_INT >= 26) {
                PixelCopy.request(window, bitmap, { result -> if (wait.isActive) wait.resume(result == PixelCopy.SUCCESS) }, handler)
            } else {
                wait.resume(false)
            }
        }.onFailure { if (wait.isActive) wait.resume(false) }
    }

    private suspend fun addSound(context: Context, silent: File, song: Song, from: Long, to: Long, out: File) =
        suspendCancellableCoroutine { wait ->
            val picture = EditedMediaItem.Builder(MediaItem.fromUri(Uri.fromFile(silent))).setRemoveAudio(true).build()
            val sound = EditedMediaItem.Builder(
                MediaItem.Builder().setUri(song.uri).setClippingConfiguration(
                    MediaItem.ClippingConfiguration.Builder().setStartPositionMs(from).setEndPositionMs(to).build(),
                ).build(),
            ).setRemoveVideo(true).build()
            val composition = Composition.Builder(
                EditedMediaItemSequence.Builder(setOf(C.TRACK_TYPE_VIDEO)).addItem(picture).build(),
                EditedMediaItemSequence.Builder(setOf(C.TRACK_TYPE_AUDIO)).addItem(sound).build(),
            ).setTransmuxVideo(true).build()
            val transformer = Transformer.Builder(context)
                .setAudioMimeType(MimeTypes.AUDIO_AAC)
                .addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                        if (wait.isActive) wait.resume(Unit)
                    }

                    override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                        if (wait.isActive) wait.resumeWith(Result.failure(exportException))
                    }
                })
                .build()
            wait.invokeOnCancellation { Handler(context.mainLooper).post { runCatching { transformer.cancel() } } }
            transformer.start(composition, out.absolutePath)
        }

    private fun save(context: Context, file: File, title: String): Uri {
        val name = title.replace(Regex("[\\\\/:*?\"<>|]"), "_").take(60) + " " + System.currentTimeMillis() / 1000 % 1_000_000
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, "$name.mp4")
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            if (Build.VERSION.SDK_INT >= 29) {
                put(MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/Boda Lyrics")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
        }
        val resolver = context.contentResolver
        val uri = checkNotNull(resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values))
        try {
            resolver.openOutputStream(uri)!!.use { out -> file.inputStream().use { it.copyTo(out) } }
            if (Build.VERSION.SDK_INT >= 29) {
                resolver.update(uri, ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }, null, null)
            }
        } catch (e: Exception) {
            resolver.delete(uri, null, null)
            throw e
        }
        return uri
    }

    /** An MP4 made of bitmaps, each shown from its own time. Used from one thread only. */
    private class Film private constructor(private val codec: MediaCodec, file: File, val width: Int, val height: Int) {
        private val muxer = MediaMuxer(file.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        private var track = -1
        private val info = MediaCodec.BufferInfo()
        private val display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        private val glContext: android.opengl.EGLContext
        private val surface: android.opengl.EGLSurface
        private var lastUs = -1L
        private var textureReady = false

        init {
            val input = codec.createInputSurface()
            check(EGL14.eglInitialize(display, IntArray(1), 0, IntArray(1), 0))
            val configs = arrayOfNulls<EGLConfig>(1)
            EGL14.eglChooseConfig(
                display,
                intArrayOf(
                    EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_ALPHA_SIZE, 8,
                    EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT, EGLExt.EGL_RECORDABLE_ANDROID, 1, EGL14.EGL_NONE,
                ),
                0, configs, 0, 1, IntArray(1), 0,
            )
            glContext = EGL14.eglCreateContext(
                display, configs[0], EGL14.EGL_NO_CONTEXT, intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE), 0,
            )
            surface = EGL14.eglCreateWindowSurface(display, configs[0], input, intArrayOf(EGL14.EGL_NONE), 0)
            check(EGL14.eglMakeCurrent(display, surface, surface, glContext))
            val program = GLES20.glCreateProgram()
            listOf(
                GLES20.GL_VERTEX_SHADER to "attribute vec2 p;varying vec2 v;void main(){v=vec2(p.x,1.0-p.y);gl_Position=vec4(p*2.0-1.0,0.0,1.0);}",
                GLES20.GL_FRAGMENT_SHADER to "precision mediump float;varying vec2 v;uniform sampler2D t;void main(){gl_FragColor=vec4(texture2D(t,v).rgb,1.0);}",
            ).forEach { (type, code) ->
                val shader = GLES20.glCreateShader(type)
                GLES20.glShaderSource(shader, code)
                GLES20.glCompileShader(shader)
                GLES20.glAttachShader(program, shader)
            }
            GLES20.glLinkProgram(program)
            GLES20.glUseProgram(program)
            val corners = ByteBuffer.allocateDirect(32).order(ByteOrder.nativeOrder()).asFloatBuffer()
            corners.put(floatArrayOf(0f, 0f, 1f, 0f, 0f, 1f, 1f, 1f)).position(0)
            val at = GLES20.glGetAttribLocation(program, "p")
            GLES20.glEnableVertexAttribArray(at)
            GLES20.glVertexAttribPointer(at, 2, GLES20.GL_FLOAT, false, 0, corners)
            val ids = IntArray(1)
            GLES20.glGenTextures(1, ids, 0)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, ids[0])
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
            GLES20.glViewport(0, 0, width, height)
            codec.start()
        }

        fun add(bitmap: Bitmap, timeUs: Long) {
            if (textureReady) {
                GLUtils.texSubImage2D(GLES20.GL_TEXTURE_2D, 0, 0, 0, bitmap)
            } else {
                GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bitmap, 0)
                textureReady = true
            }
            show(timeUs)
        }

        private fun show(timeUs: Long) {
            lastUs = maxOf(timeUs, lastUs + 1_000)
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
            EGLExt.eglPresentationTimeANDROID(display, surface, lastUs * 1_000)
            EGL14.eglSwapBuffers(display, surface)
            drain(false)
        }

        private fun drain(end: Boolean) {
            if (end) codec.signalEndOfInputStream()
            val limit = SystemClock.elapsedRealtime() + 10_000
            while (true) {
                val i = codec.dequeueOutputBuffer(info, if (end) 10_000 else 0)
                when {
                    i == MediaCodec.INFO_TRY_AGAIN_LATER -> if (!end || SystemClock.elapsedRealtime() > limit) return
                    i == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        track = muxer.addTrack(codec.outputFormat)
                        muxer.start()
                    }
                    i >= 0 -> {
                        val data = codec.getOutputBuffer(i)
                        if (data != null && info.size > 0 && track >= 0 && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) {
                            muxer.writeSampleData(track, data, info)
                        }
                        codec.releaseOutputBuffer(i, false)
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return
                    }
                }
            }
        }

        fun finish(lengthUs: Long) {
            check(textureReady) { "nothing was filmed" }
            // the last picture stays until the sound ends
            if (lengthUs - 33_000 > lastUs) show(lengthUs - 33_000)
            drain(true)
            muxer.stop()
            abandon()
        }

        fun abandon() {
            runCatching { codec.stop() }
            runCatching { codec.release() }
            runCatching { muxer.release() }
            runCatching {
                EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
                EGL14.eglDestroySurface(display, surface)
                EGL14.eglDestroyContext(display, glContext)
            }
        }

        companion object {
            fun open(file: File, wide: Int, pageWidth: Int, pageHeight: Int): Film {
                var problem: Throwable? = null
                // some phones can't encode so tall a picture at full width
                for (w in listOf(1080, 720, 540).filter { it <= wide }) {
                    val h = (w.toLong() * pageHeight / pageWidth).toInt() / 8 * 8
                    val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
                    try {
                        val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, w, h).apply {
                            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                            setInteger(MediaFormat.KEY_BIT_RATE, (w * h * 5.2f).toInt())
                            setInteger(MediaFormat.KEY_FRAME_RATE, 30)
                            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
                        }
                        codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                        return Film(codec, file, w, h)
                    } catch (e: Exception) {
                        problem = e
                        runCatching { codec.release() }
                    }
                }
                throw problem ?: IllegalStateException("no video encoder")
            }
        }
    }
}

package com.melaik.badboda.gallery.ai

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.coroutines.coroutineContext

/**
 * The on-device AI photo tools. Both models ship inside the app (see About for their licenses):
 * - Denoise: 1xDeNoise_realplksr_otf by Philip Hofmann, CC BY 4.0
 * - Upscale ×4: Real-ESRGAN x4plus by Xintao Wang et al., BSD-3-Clause
 */
enum class AiTool(val asset: String, val scale: Int, val maxInput: Int, val suffix: String) {
    DENOISE("models/denoise_realplksr_1x.onnx", 1, 1280, "denoise"),
    UPSCALE("models/realesrgan_x4plus.onnx", 4, 512, "x4"),
}

object AiEnhancer {
    private const val TILE = 160
    private const val PAD = 12

    /** Loads [uri], runs [tool] over it tile by tile, and returns the result. */
    suspend fun enhance(context: Context, tool: AiTool, uri: Uri, onProgress: (Float) -> Unit): Bitmap {
        val src = withContext(Dispatchers.IO) {
            val r = context.imageLoader.execute(
                ImageRequest.Builder(context).data(uri).size(tool.maxInput).allowHardware(false).build(),
            )
            r.image?.toBitmap()?.copy(Bitmap.Config.ARGB_8888, false) ?: error("can't read photo")
        }
        return withContext(Dispatchers.Default) {
            val env = OrtEnvironment.getEnvironment()
            val opts = OrtSession.SessionOptions().apply {
                setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
                setIntraOpNumThreads(Runtime.getRuntime().availableProcessors().coerceIn(1, 4))
            }
            val model = context.assets.open(tool.asset).use { it.readBytes() }
            // the session is closed right after, so the model doesn't sit in memory
            env.createSession(model, opts).use { session -> run(env, session, tool.scale, src, onProgress) }
        }
    }

    private suspend fun run(env: OrtEnvironment, session: OrtSession, s: Int, src: Bitmap, onProgress: (Float) -> Unit): Bitmap {
        val w = src.width
        val h = src.height
        val pixels = IntArray(w * h).also { src.getPixels(it, 0, w, 0, 0, w, h) }
        val out = Bitmap.createBitmap(w * s, h * s, Bitmap.Config.ARGB_8888)
        val input = session.inputNames.first()
        val cols = (w + TILE - 1) / TILE
        val rows = (h + TILE - 1) / TILE
        val total = cols * rows
        var done = 0
        onProgress(0f)
        for (ty in 0 until rows) for (tx in 0 until cols) {
            coroutineContext.ensureActive()
            val x0 = tx * TILE
            val y0 = ty * TILE
            val x1 = minOf(x0 + TILE, w)
            val y1 = minOf(y0 + TILE, h)
            // a margin around each tile hides the seams
            val px0 = maxOf(x0 - PAD, 0)
            val py0 = maxOf(y0 - PAD, 0)
            val tw = minOf(x1 + PAD, w) - px0
            val th = minOf(y1 + PAD, h) - py0
            val n = tw * th
            val buf = ByteBuffer.allocateDirect(4 * 3 * n).order(ByteOrder.nativeOrder()).asFloatBuffer()
            for (y in 0 until th) {
                val rowStart = (py0 + y) * w + px0
                for (x in 0 until tw) {
                    val p = pixels[rowStart + x]
                    val i = y * tw + x
                    buf.put(i, ((p shr 16) and 0xFF) / 255f)
                    buf.put(n + i, ((p shr 8) and 0xFF) / 255f)
                    buf.put(2 * n + i, (p and 0xFF) / 255f)
                }
            }
            OnnxTensor.createTensor(env, buf, longArrayOf(1, 3, th.toLong(), tw.toLong())).use { tensor ->
                session.run(mapOf(input to tensor)).use { result ->
                    val o = (result.get(0) as OnnxTensor).floatBuffer
                    val ow = tw * s
                    val on = ow * th * s
                    val ix0 = (x0 - px0) * s
                    val iy0 = (y0 - py0) * s
                    val iw = (x1 - x0) * s
                    val ih = (y1 - y0) * s
                    val line = IntArray(iw)
                    for (y in 0 until ih) {
                        val base = (iy0 + y) * ow + ix0
                        for (x in 0 until iw) {
                            val i = base + x
                            val r = (o.get(i).coerceIn(0f, 1f) * 255f + 0.5f).toInt()
                            val g = (o.get(on + i).coerceIn(0f, 1f) * 255f + 0.5f).toInt()
                            val b = (o.get(2 * on + i).coerceIn(0f, 1f) * 255f + 0.5f).toInt()
                            line[x] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
                        }
                        out.setPixels(line, 0, iw, x0 * s, y0 * s + y, iw, 1)
                    }
                }
            }
            done++
            onProgress(done.toFloat() / total)
        }
        return out
    }

    /** Saves [bmp] as a new photo in Pictures/Badboda. */
    suspend fun save(context: Context, bmp: Bitmap, original: String, tool: AiTool) = withContext(Dispatchers.IO) {
        val base = original.substringBeforeLast('.').ifBlank { "photo" }
        val name = "${base}_${tool.suffix}_${System.currentTimeMillis() % 1_000_000}.jpg"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
                put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Badboda")
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val col = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            val target = context.contentResolver.insert(col, values) ?: error("insert")
            context.contentResolver.openOutputStream(target)!!.use { bmp.compress(Bitmap.CompressFormat.JPEG, 95, it) }
            values.clear()
            values.put(MediaStore.MediaColumns.IS_PENDING, 0)
            context.contentResolver.update(target, values, null, null)
        } else {
            @Suppress("DEPRECATION")
            val dir = java.io.File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "Badboda").apply { mkdirs() }
            val f = java.io.File(dir, name)
            f.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 95, it) }
            android.media.MediaScannerConnection.scanFile(context, arrayOf(f.absolutePath), arrayOf("image/jpeg"), null)
        }
        name
    }
}

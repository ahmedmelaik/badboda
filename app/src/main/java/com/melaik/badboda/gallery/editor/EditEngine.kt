package com.melaik.badboda.gallery.editor

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** Light and color sliders, each from -1 to 1 (vignette 0 to 1). */
data class Adjust(
    val brightness: Float = 0f,
    val contrast: Float = 0f,
    val saturation: Float = 0f,
    val exposure: Float = 0f,
    val shadows: Float = 0f,
    val highlights: Float = 0f,
    val warmth: Float = 0f,
    val vignette: Float = 0f,
)

enum class TextBackground { NONE, BOX, SEMI }

data class TextItem(
    val id: Long,
    val text: String,
    /** Center, as a fraction of the picture's width and height. */
    val x: Float = 0.5f,
    val y: Float = 0.5f,
    /** Letter size as a fraction of the picture's width. */
    val size: Float = 0.08f,
    val color: Int = android.graphics.Color.WHITE,
    val font: String = "",
    val bold: Boolean = false,
    val italic: Boolean = false,
    val background: TextBackground = TextBackground.NONE,
    val backgroundColor: Int = android.graphics.Color.BLACK,
    val outline: Boolean = false,
    val shadow: Boolean = true,
    val rotation: Float = 0f,
    val align: Layout.Alignment = Layout.Alignment.ALIGN_CENTER,
)

/** A line drawn by hand; points are fractions of the picture's size. */
data class InkStroke(val points: List<Pair<Float, Float>>, val color: Int, val width: Float)

data class EditState(
    val quarterTurns: Int = 0,
    val flipH: Boolean = false,
    val flipV: Boolean = false,
    /** Small tilt in degrees, -45..45. */
    val straighten: Float = 0f,
    /** Crop as fractions of the turned picture (left, top, right, bottom). */
    val crop: RectF = RectF(0f, 0f, 1f, 1f),
    val filter: Int = 0,
    val adjust: Adjust = Adjust(),
    val texts: List<TextItem> = emptyList(),
    val strokes: List<InkStroke> = emptyList(),
)

data class Filter(val name: String, val matrix: FloatArray)

object EditEngine {

    private fun m(vararg v: Float) = v

    /** The filters, as 4×5 color matrices. */
    val filters: List<Filter> = listOf(
        Filter("Original", identity()),
        Filter("Vivid", saturationMatrix(1.45f)),
        Filter("Warm", m(1.1f, 0f, 0f, 0f, 12f, 0f, 1.02f, 0f, 0f, 4f, 0f, 0f, 0.88f, 0f, -8f, 0f, 0f, 0f, 1f, 0f)),
        Filter("Cool", m(0.9f, 0f, 0f, 0f, -6f, 0f, 1.0f, 0f, 0f, 2f, 0f, 0f, 1.15f, 0f, 14f, 0f, 0f, 0f, 1f, 0f)),
        Filter("B&W", saturationMatrix(0f)),
        Filter("Noir", concat(saturationMatrix(0f), contrastMatrix(1.5f))),
        Filter("Sepia", m(0.393f, 0.769f, 0.189f, 0f, 0f, 0.349f, 0.686f, 0.168f, 0f, 0f, 0.272f, 0.534f, 0.131f, 0f, 0f, 0f, 0f, 0f, 1f, 0f)),
        Filter("Vintage", m(0.9f, 0.05f, 0.05f, 0f, 20f, 0.07f, 0.85f, 0.05f, 0f, 12f, 0.05f, 0.1f, 0.7f, 0f, 10f, 0f, 0f, 0f, 1f, 0f)),
        Filter("Fade", m(0.85f, 0f, 0f, 0f, 30f, 0f, 0.85f, 0f, 0f, 30f, 0f, 0f, 0.85f, 0f, 34f, 0f, 0f, 0f, 1f, 0f)),
        Filter("Dramatic", concat(contrastMatrix(1.35f), saturationMatrix(0.8f))),
        Filter("Cinema", m(1.05f, 0.05f, -0.05f, 0f, 6f, -0.02f, 1.0f, 0.05f, 0f, 0f, -0.08f, 0.1f, 1.12f, 0f, 10f, 0f, 0f, 0f, 1f, 0f)),
        Filter("Sunset", m(1.2f, 0.05f, 0f, 0f, 10f, 0.02f, 0.95f, 0f, 0f, -2f, 0f, 0f, 0.8f, 0f, -12f, 0f, 0f, 0f, 1f, 0f)),
        Filter("Emerald", m(0.85f, 0.05f, 0f, 0f, 0f, 0.05f, 1.15f, 0.05f, 0f, 6f, 0f, 0.05f, 0.95f, 0f, 0f, 0f, 0f, 0f, 1f, 0f)),
        Filter("Rose", m(1.1f, 0.05f, 0.05f, 0f, 14f, 0f, 0.9f, 0.05f, 0f, 0f, 0.05f, 0.05f, 1.0f, 0f, 10f, 0f, 0f, 0f, 1f, 0f)),
        Filter("Pastel", concat(saturationMatrix(0.65f), m(0.9f, 0f, 0f, 0f, 24f, 0f, 0.9f, 0f, 0f, 24f, 0f, 0f, 0.9f, 0f, 28f, 0f, 0f, 0f, 1f, 0f))),
        Filter("Golden", m(1.15f, 0.05f, 0f, 0f, 16f, 0.04f, 1.05f, 0f, 0f, 8f, 0f, 0f, 0.75f, 0f, -16f, 0f, 0f, 0f, 1f, 0f)),
        Filter("Arctic", concat(saturationMatrix(0.7f), m(0.92f, 0f, 0f, 0f, 0f, 0f, 1.0f, 0f, 0f, 10f, 0f, 0f, 1.2f, 0f, 24f, 0f, 0f, 0f, 1f, 0f))),
        Filter("Retro", m(1.0f, 0.15f, 0f, 0f, 0f, 0f, 0.9f, 0.1f, 0f, 0f, 0.1f, 0f, 0.7f, 0f, 20f, 0f, 0f, 0f, 1f, 0f)),
        Filter("Lomo", concat(contrastMatrix(1.25f), saturationMatrix(1.3f))),
        Filter("Invert", m(-1f, 0f, 0f, 0f, 255f, 0f, -1f, 0f, 0f, 255f, 0f, 0f, -1f, 0f, 255f, 0f, 0f, 0f, 1f, 0f)),
    )

    fun identity() = m(1f, 0f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 0f, 1f, 0f)

    fun saturationMatrix(s: Float): FloatArray = ColorMatrix().apply { setSaturation(s) }.array.copyOf()

    fun contrastMatrix(c: Float): FloatArray {
        val t = (1f - c) * 128f
        return m(c, 0f, 0f, 0f, t, 0f, c, 0f, 0f, t, 0f, 0f, c, 0f, t, 0f, 0f, 0f, 1f, 0f)
    }

    fun concat(a: FloatArray, b: FloatArray): FloatArray =
        ColorMatrix(b).apply { postConcat(ColorMatrix(a)) }.array.copyOf()

    /** Filter plus the color sliders, as one matrix. */
    fun colorMatrix(s: EditState): FloatArray {
        val a = s.adjust
        var out = filters.getOrElse(s.filter) { filters[0] }.matrix
        if (a.saturation != 0f) out = concat(out, saturationMatrix(1f + a.saturation))
        if (a.contrast != 0f) out = concat(out, contrastMatrix(1f + a.contrast * 0.8f))
        val exposure = 1f + a.exposure * 0.6f
        if (a.exposure != 0f) out = concat(out, m(exposure, 0f, 0f, 0f, 0f, 0f, exposure, 0f, 0f, 0f, 0f, 0f, exposure, 0f, 0f, 0f, 0f, 0f, 1f, 0f))
        val b = a.brightness * 80f
        if (a.brightness != 0f) out = concat(out, m(1f, 0f, 0f, 0f, b, 0f, 1f, 0f, 0f, b, 0f, 0f, 1f, 0f, b, 0f, 0f, 0f, 1f, 0f))
        val w = a.warmth * 25f
        if (a.warmth != 0f) out = concat(out, m(1f, 0f, 0f, 0f, w, 0f, 1f, 0f, 0f, w * 0.3f, 0f, 0f, 1f, 0f, -w, 0f, 0f, 0f, 1f, 0f))
        return out
    }

    /** Size of the picture after turning it. */
    fun turnedSize(w: Int, h: Int, s: EditState): Pair<Int, Int> = if (s.quarterTurns % 2 == 1) h to w else w to h

    /** Turn, flip and tilt (filling the frame), then crop if asked. */
    fun geometry(src: Bitmap, s: EditState, crop: Boolean): Bitmap {
        val (tw, th) = turnedSize(src.width, src.height, s)
        val matrix = Matrix()
        matrix.postTranslate(-src.width / 2f, -src.height / 2f)
        matrix.postScale(if (s.flipH) -1f else 1f, if (s.flipV) -1f else 1f)
        matrix.postRotate(s.quarterTurns * 90f + s.straighten)
        if (s.straighten != 0f) {
            val r = Math.toRadians(abs(s.straighten).toDouble())
            val c = cos(r).toFloat()
            val si = sin(r).toFloat()
            val k = max((tw * c + th * si) / tw, (tw * si + th * c) / th)
            matrix.postScale(k, k)
        }
        matrix.postTranslate(tw / 2f, th / 2f)
        val turned = Bitmap.createBitmap(tw, th, Bitmap.Config.ARGB_8888)
        Canvas(turned).drawBitmap(src, matrix, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
        if (!crop) return turned
        val l = (s.crop.left * tw).toInt().coerceIn(0, tw - 1)
        val t = (s.crop.top * th).toInt().coerceIn(0, th - 1)
        val r = (s.crop.right * tw).toInt().coerceIn(l + 1, tw)
        val b = (s.crop.bottom * th).toInt().coerceIn(t + 1, th)
        if (l == 0 && t == 0 && r == tw && b == th) return turned
        return Bitmap.createBitmap(turned, l, t, r - l, b - t)
    }

    /** Colors, light and vignette. */
    fun color(src: Bitmap, s: EditState): Bitmap {
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawBitmap(src, 0f, 0f, Paint(Paint.FILTER_BITMAP_FLAG).apply { colorFilter = ColorMatrixColorFilter(colorMatrix(s)) })
        val a = s.adjust
        if (a.shadows != 0f || a.highlights != 0f) toneCurve(out, a.shadows, a.highlights)
        if (a.vignette != 0f) {
            val cx = out.width / 2f
            val cy = out.height / 2f
            val radius = max(out.width, out.height) * 0.75f
            val edge = if (a.vignette > 0) android.graphics.Color.argb((abs(a.vignette) * 220).toInt(), 0, 0, 0)
            else android.graphics.Color.argb((abs(a.vignette) * 200).toInt(), 255, 255, 255)
            val p = Paint().apply {
                shader = RadialGradient(cx, cy, radius, intArrayOf(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT, edge), floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP)
            }
            canvas.drawRect(0f, 0f, out.width.toFloat(), out.height.toFloat(), p)
        }
        return out
    }

    /** Lifts or darkens the dark parts (shadows) and the bright parts (highlights). */
    private fun toneCurve(bmp: Bitmap, shadows: Float, highlights: Float) {
        val lut = IntArray(256) { i ->
            val x = i / 255f
            var y = x + shadows * 1.6f * x * (1 - x) * (1 - x)
            y += highlights * 1.6f * x * x * (1 - x)
            (y.coerceIn(0f, 1f) * 255f + 0.5f).toInt()
        }
        val w = bmp.width
        val row = IntArray(w)
        for (yy in 0 until bmp.height) {
            bmp.getPixels(row, 0, w, 0, yy, w, 1)
            for (i in 0 until w) {
                val c = row[i]
                row[i] = (c and -0x1000000) or (lut[(c shr 16) and 0xFF] shl 16) or (lut[(c shr 8) and 0xFF] shl 8) or lut[c and 0xFF]
            }
            bmp.setPixels(row, 0, w, 0, yy, w, 1)
        }
    }

    /** Draws hand lines and texts on a canvas the size of the picture. Returns each text's box. */
    fun overlays(canvas: Canvas, w: Int, h: Int, s: EditState, fonts: Map<String, Typeface>, live: InkStroke? = null): Map<Long, RectF> {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        (s.strokes + listOfNotNull(live)).forEach { st ->
            if (st.points.isEmpty()) return@forEach
            paint.color = st.color
            paint.strokeWidth = st.width * w
            val path = Path()
            st.points.forEachIndexed { i, (px, py) ->
                if (i == 0) path.moveTo(px * w, py * h) else path.lineTo(px * w, py * h)
            }
            if (st.points.size == 1) path.lineTo(st.points[0].first * w + 0.1f, st.points[0].second * h)
            canvas.drawPath(path, paint)
        }
        val boxes = mutableMapOf<Long, RectF>()
        s.texts.forEach { t ->
            if (t.text.isBlank()) return@forEach
            val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = max(4f, t.size * w)
                color = t.color
                val base = fonts[t.font] ?: Typeface.DEFAULT
                typeface = Typeface.create(base, (if (t.bold) Typeface.BOLD else 0) or (if (t.italic) Typeface.ITALIC else 0))
                if (t.shadow && !t.outline) setShadowLayer(textSize * 0.12f, 0f, textSize * 0.04f, android.graphics.Color.argb(170, 0, 0, 0))
            }
            val maxWidth = (w * 0.9f).toInt()
            val natural = t.text.lines().maxOf { tp.measureText(it) }.toInt() + 2
            val layoutW = min(maxWidth, max(1, natural))
            val layout = StaticLayout.Builder.obtain(t.text, 0, t.text.length, tp, layoutW).setAlignment(t.align).build()
            val cx = t.x * w
            val cy = t.y * h
            val pad = tp.textSize * 0.3f
            canvas.save()
            canvas.translate(cx, cy)
            canvas.rotate(t.rotation)
            canvas.translate(-layoutW / 2f, -layout.height / 2f)
            if (t.background != TextBackground.NONE) {
                val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = t.backgroundColor
                    alpha = if (t.background == TextBackground.SEMI) 140 else 255
                }
                canvas.drawRoundRect(RectF(-pad, -pad * 0.6f, layoutW + pad, layout.height + pad * 0.6f), pad, pad, bg)
            }
            if (t.outline) {
                val stroke = TextPaint(tp).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = tp.textSize * 0.12f
                    strokeJoin = Paint.Join.ROUND
                    color = if (android.graphics.Color.luminance(t.color) > 0.5f) android.graphics.Color.BLACK else android.graphics.Color.WHITE
                    clearShadowLayer()
                }
                StaticLayout.Builder.obtain(t.text, 0, t.text.length, stroke, layoutW).setAlignment(t.align).build().draw(canvas)
            }
            layout.draw(canvas)
            canvas.restore()
            val half = max(layoutW, layout.height) / 2f + pad
            boxes[t.id] = RectF(cx - layoutW / 2f - pad, cy - layout.height / 2f - pad, cx + layoutW / 2f + pad, cy + layout.height / 2f + pad)
                .also { if (t.rotation != 0f) it.set(cx - half, cy - half, cx + half, cy + half) }
        }
        return boxes
    }

    /** The finished picture at full size. */
    fun export(src: Bitmap, s: EditState, fonts: Map<String, Typeface>): Bitmap {
        val geo = geometry(src, s, crop = true)
        val colored = color(geo, s)
        if (geo !== src) geo.recycle()
        overlays(Canvas(colored), colored.width, colored.height, s, fonts)
        return colored
    }
}

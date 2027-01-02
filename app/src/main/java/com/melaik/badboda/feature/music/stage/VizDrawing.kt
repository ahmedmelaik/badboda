package com.melaik.badboda.feature.music.stage

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/** The shape of the space a drawing needs. */
enum class VizFrame { WIDE, ROUND, CARD, PILL, TALL }

enum class Viz(val arabic: String, val english: String, val frame: VizFrame) {
    GLASS("بطاقة زجاجية", "Glass card", VizFrame.CARD),
    GLASS_PILL("شريط زجاجي", "Glass bar", VizFrame.PILL),
    GLASS_TALL("زجاج كبير", "Glass poster", VizFrame.TALL),
    BARS("أعمدة", "Bars", VizFrame.WIDE),
    MIRROR("أعمدة مرآة", "Mirror bars", VizFrame.WIDE),
    PEAKS("أعمدة بقمم", "Peaks", VizFrame.WIDE),
    BLOCKS("مكعبات", "Blocks", VizFrame.WIDE),
    DOTS("نقاط", "Dots", VizFrame.WIDE),
    WAVE("موجة", "Wave", VizFrame.WIDE),
    NEON("خط نيون", "Neon line", VizFrame.WIDE),
    HILLS("جبال", "Hills", VizFrame.WIDE),
    SILK("حرير", "Silk", VizFrame.WIDE),
    STRINGS("أوتار", "Strings", VizFrame.WIDE),
    PULSE_LINE("نبض القلب", "Heart line", VizFrame.WIDE),
    BUBBLES("كرات", "Balls", VizFrame.WIDE),
    COVER("غلاف نابض", "Cover ring", VizFrame.ROUND),
    VINYL("أسطوانة", "Vinyl", VizFrame.ROUND),
    RING("دائرة أعمدة", "Ring", VizFrame.ROUND),
    RING_DOTS("دائرة نقاط", "Dot ring", VizFrame.ROUND),
    BLOB("دائرة سائلة", "Liquid", VizFrame.ROUND),
    SUN("شمس", "Sun", VizFrame.ROUND),
    RIPPLES("حلقات", "Ripples", VizFrame.ROUND),
    ORB("كرة مضيئة", "Orb", VizFrame.ROUND),
    FLOWER("وردة", "Flower", VizFrame.ROUND),
    SPIRAL("حلزون", "Spiral", VizFrame.ROUND),
    HEART("قلب", "Heart", VizFrame.ROUND),
    SPEAKER("سماعة", "Speaker", VizFrame.ROUND),
    STAR("نجمة", "Star", VizFrame.ROUND),
}

/** Two colours to blend between; the last one runs through the rainbow. */
enum class VizColors(val from: Color, val to: Color) {
    CREAM(Color(0xFFFFF4E4), Color(0xFFFFFFFF)),
    GOLD(Color(0xFFFFE08A), Color(0xFFFF9A3D)),
    ROSE(Color(0xFFFF9EC4), Color(0xFFFF4F7B)),
    VIOLET(Color(0xFFFF7BD5), Color(0xFF7C6BFF)),
    SEA(Color(0xFF7CF5D0), Color(0xFF3FA4FF)),
    LIME(Color(0xFFE6FF6B), Color(0xFF36D67A)),
    FIRE(Color(0xFFFFD84D), Color(0xFFFF3B2F)),
    RAINBOW(Color(0xFFFF5B5B), Color(0xFF6B8BFF));

    fun at(t: Float): Color =
        if (this == RAINBOW) Color.hsv(((t % 1f + 1f) % 1f) * 360f, 0.62f, 1f) else lerp(from, to, t.coerceIn(0f, 1f))
}

private const val TURN = 2f * PI.toFloat()

private fun dir(t: Float): Offset = Offset(sin(t * TURN), -cos(t * TURN))

/** Band at [t] from 0 (low) to 1 (high), smoothly between neighbours. */
private fun Spectrum.band(t: Float): Float {
    val x = t.coerceIn(0f, 1f) * (Spectrum.BANDS - 1)
    val i = x.toInt().coerceAtMost(Spectrum.BANDS - 2)
    return bands[i] + (bands[i + 1] - bands[i]) * (x - i)
}

/** Around a circle the low notes sit at the top and both sides match. */
private fun Spectrum.around(t: Float): Float = band(1f - abs(1f - 2f * ((t % 1f + 1f) % 1f)))

private fun smooth(points: List<Offset>, closed: Boolean): Path = Path().apply {
    val n = points.size
    if (closed) {
        moveTo((points[0].x + points[1].x) / 2, (points[0].y + points[1].y) / 2)
        for (i in 1..n) {
            val p = points[i % n]
            val q = points[(i + 1) % n]
            quadraticTo(p.x, p.y, (p.x + q.x) / 2, (p.y + q.y) / 2)
        }
        close()
    } else {
        moveTo(points[0].x, points[0].y)
        for (i in 1 until n - 1) quadraticTo(points[i].x, points[i].y, (points[i].x + points[i + 1].x) / 2, (points[i].y + points[i + 1].y) / 2)
        lineTo(points[n - 1].x, points[n - 1].y)
    }
}

/** A line with a soft light around it. */
private fun DrawScope.glow(path: Path, brush: Brush, width: Float) {
    drawPath(path, brush, alpha = 0.14f, style = Stroke(width * 5f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawPath(path, brush, alpha = 0.28f, style = Stroke(width * 2.6f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawPath(path, brush, style = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

private fun VizColors.across(w: Float): Brush = Brush.horizontalGradient(List(3) { at(it / 2f * 0.9f) }, 0f, w)

private fun DrawScope.roundCover(cover: ImageBitmap?, center: Offset, radius: Float, angle: Float) {
    val circle = Path().apply { addOval(Rect(center, radius)) }
    if (cover == null) {
        drawPath(circle, Brush.linearGradient(listOf(Color(0xFF4C7A68), Color(0xFF10201B)), center - Offset(radius, radius), center + Offset(radius, radius)))
        return
    }
    rotate(angle, center) {
        clipPath(circle) {
            val side = min(cover.width, cover.height)
            drawImage(
                cover,
                srcOffset = IntOffset((cover.width - side) / 2, (cover.height - side) / 2),
                srcSize = IntSize(side, side),
                dstOffset = IntOffset((center.x - radius).toInt(), (center.y - radius).toInt()),
                dstSize = IntSize((radius * 2).toInt() + 1, (radius * 2).toInt() + 1),
            )
        }
    }
}

/** Plain bars standing on the floor; also used inside the glass cards. */
fun DrawScope.vizBars(s: Spectrum, colors: VizColors, count: Int) {
    val slot = size.width / count
    val w = slot * 0.58f
    for (i in 0 until count) {
        val t = i / (count - 1f)
        val h = (s.band(t) * size.height).coerceAtLeast(w)
        drawRoundRect(colors.at(t), Offset(i * slot + (slot - w) / 2, size.height - h), Size(w, h), CornerRadius(w / 2))
    }
}

fun DrawScope.drawViz(kind: Viz, s: Spectrum, time: Float, colors: VizColors, cover: ImageBitmap?) {
    val w = size.width
    val h = size.height
    val mid = h / 2
    val c = center
    val r = min(w, h) / 2
    when (kind) {
        Viz.GLASS, Viz.GLASS_PILL, Viz.GLASS_TALL -> Unit

        Viz.BARS -> vizBars(s, colors, 40)

        Viz.MIRROR -> {
            val n = 45
            val slot = w / n
            val bw = slot * 0.56f
            for (i in 0 until n) {
                // low notes in the middle
                val t = abs(i - n / 2) / (n / 2f)
                val bh = (s.band(t) * h * (1f - 0.35f * t)).coerceAtLeast(bw)
                drawRoundRect(colors.at(i / (n - 1f)), Offset(i * slot + (slot - bw) / 2, mid - bh / 2), Size(bw, bh), CornerRadius(bw / 2))
            }
        }

        Viz.PEAKS -> {
            val n = 32
            val slot = w / n
            val bw = slot * 0.72f
            for (i in 0 until n) {
                val t = i / (n - 1f)
                val x = i * slot + (slot - bw) / 2
                val bh = s.band(t) * h * 0.92f
                drawRect(
                    Brush.verticalGradient(listOf(colors.at(t), colors.at(t).copy(alpha = 0.25f)), h - bh - 1, h),
                    Offset(x, h - bh), Size(bw, bh),
                )
                val p = s.peaks[(t * (Spectrum.BANDS - 1)).toInt()] * h * 0.92f
                drawRect(Color.White, Offset(x, h - p - slot * 0.34f), Size(bw, slot * 0.2f))
            }
        }

        Viz.BLOCKS -> {
            val n = 22
            val rows = 11
            val slot = w / n
            val step = h / rows
            for (i in 0 until n) {
                val on = (s.band(i / (n - 1f)) * rows + 0.4f).toInt()
                for (k in 0 until rows) {
                    val lit = k < on
                    drawRoundRect(
                        colors.at(k / (rows - 1f)).copy(alpha = if (lit) 1f else 0.12f),
                        Offset(i * slot + slot * 0.1f, h - (k + 1) * step + step * 0.14f),
                        Size(slot * 0.8f, step * 0.72f),
                        CornerRadius(step * 0.18f),
                    )
                }
            }
        }

        Viz.DOTS -> {
            val n = 30
            val slot = w / n
            for (i in 0 until n) {
                val t = i / (n - 1f)
                val v = s.band(t)
                val count = 1 + (v * h / 2 / slot).toInt()
                for (k in 0 until count) {
                    val dot = slot * 0.34f * (1f - 0.55f * k / (h / 2 / slot))
                    val color = colors.at(t).copy(alpha = 1f - 0.6f * k / count)
                    drawCircle(color, dot, Offset((i + 0.5f) * slot, mid - k * slot))
                    if (k > 0) drawCircle(color, dot, Offset((i + 0.5f) * slot, mid + k * slot))
                }
            }
        }

        Viz.WAVE, Viz.NEON -> {
            val n = 64
            val points = List(n) { i ->
                val t = i / (n - 1f)
                // the ends stay still, like a held string
                val hold = sin(t * PI.toFloat()).coerceAtLeast(0f).pow(0.7f)
                Offset(t * w, mid + s.wave[i * (Spectrum.WAVE - 1) / (n - 1)] * mid * 0.92f * hold)
            }
            val path = smooth(points, closed = false)
            if (kind == Viz.WAVE) {
                drawPath(path, colors.across(w), style = Stroke(h * 0.028f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            } else {
                glow(path, colors.across(w), h * 0.03f)
                drawPath(path, Color.White.copy(alpha = 0.85f), style = Stroke(h * 0.010f, cap = StrokeCap.Round))
            }
        }

        Viz.HILLS -> for (layer in 0 until 3) {
            val n = 26
            val points = List(n) { i ->
                val t = i / (n - 1f)
                val v = s.band((t * (0.55f + 0.2f * layer) + 0.1f * layer) % 1f)
                Offset(t * w, h - h * (0.05f + v * (0.95f - 0.24f * layer)) * (0.35f + 0.65f * sin(t * PI.toFloat())))
            }
            val path = smooth(points, closed = false).apply {
                lineTo(w, h)
                lineTo(0f, h)
                close()
            }
            val color = colors.at(layer / 2f)
            drawPath(path, Brush.verticalGradient(listOf(color.copy(alpha = 0.75f), color.copy(alpha = 0.05f)), 0f, h))
        }

        Viz.SILK -> for (layer in 0 until 4) {
            val n = 40
            val points = List(n) { i ->
                val t = i / (n - 1f)
                val swell = h * 0.44f * (0.12f + s.band(0.06f + layer * 0.2f)) * sin(t * PI.toFloat())
                Offset(t * w, mid + swell * sin(t * (5f + layer) + time * (1.3f + layer * 0.45f) + layer * 1.4f))
            }
            glow(smooth(points, closed = false), Brush.horizontalGradient(listOf(Color.Transparent, colors.at(layer / 3f), Color.Transparent), 0f, w), h * 0.014f)
        }

        Viz.STRINGS -> for (k in 0 until 9) {
            val v = s.band(k / 8f)
            val y = h * (k + 0.5f) / 9f
            val n = 40
            val points = List(n) { i ->
                val t = i / (n - 1f)
                Offset(t * w, y + v * h * 0.10f * sin(t * PI.toFloat() * (k + 2)) * sin(time * (17f + k * 3f)))
            }
            drawPath(smooth(points, closed = false), colors.at(k / 8f).copy(alpha = 0.45f + 0.55f * v), style = Stroke(h * (0.008f + 0.012f * v), cap = StrokeCap.Round))
        }

        Viz.PULSE_LINE -> {
            val path = Path().apply {
                moveTo(0f, mid)
                for (b in 0 until 3) {
                    val x = w * (b + 0.5f) / 3f
                    val u = w / 30f
                    val k = mid * (0.12f + 0.86f * (if (b == 1) s.bass else s.band(0.15f + b * 0.2f)))
                    lineTo(x - u * 2.4f, mid)
                    lineTo(x - u * 1.7f, mid - k * 0.22f)
                    lineTo(x - u, mid)
                    lineTo(x - u * 0.55f, mid + k * 0.28f)
                    lineTo(x, mid - k)
                    lineTo(x + u * 0.6f, mid + k * 0.6f)
                    lineTo(x + u * 1.1f, mid)
                    lineTo(x + u * 1.9f, mid - k * 0.3f)
                    lineTo(x + u * 2.7f, mid)
                }
                lineTo(w, mid)
            }
            glow(path, colors.across(w), h * 0.022f)
            // a light running along, as on a monitor
            val x = (time * 0.35f % 1f) * w
            drawRect(Brush.horizontalGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.35f), Color.Transparent), x - w * 0.06f, x), Offset(x - w * 0.06f, 0f), Size(w * 0.06f, h))
        }

        Viz.BUBBLES -> {
            val n = 13
            val slot = w / n
            for (i in 0 until n) {
                val t = i / (n - 1f)
                val v = s.band(t)
                val ball = slot * (0.20f + 0.26f * v)
                val y = h - ball - v * (h - ball * 2)
                drawLine(colors.at(t).copy(alpha = 0.3f), Offset((i + 0.5f) * slot, h), Offset((i + 0.5f) * slot, y), slot * 0.06f)
                drawCircle(Brush.radialGradient(listOf(Color.White, colors.at(t), colors.at(t).copy(alpha = 0.85f)), Offset((i + 0.35f) * slot, y - ball * 0.4f), ball * 1.7f), ball, Offset((i + 0.5f) * slot, y))
            }
        }

        Viz.COVER, Viz.RING -> {
            val inner = r * (if (kind == Viz.COVER) 0.60f + 0.03f * s.bass else 0.50f)
            val n = 84
            for (i in 0 until n) {
                val t = i / n.toFloat()
                val d = dir(t)
                val v = s.around(t)
                drawLine(colors.at(if (colors == VizColors.RAINBOW) t else v), c + d * (inner + r * 0.03f), c + d * (inner + r * 0.05f + (r * 0.95f - inner) * v), TURN * inner / n * 0.5f, StrokeCap.Round)
            }
            if (kind == Viz.COVER) {
                roundCover(cover, c, inner, 0f)
                drawCircle(Color.White.copy(alpha = 0.85f), inner, c, style = Stroke(r * 0.015f))
            }
        }

        Viz.VINYL -> {
            val disc = r * 0.86f
            drawCircle(colors.at(0.5f).copy(alpha = 0.22f + 0.3f * s.bass), disc + r * 0.13f * s.bass, c)
            drawCircle(Color(0xFF111111), disc, c)
            for (k in 0 until 9) drawCircle(Color.White.copy(alpha = 0.05f + 0.16f * s.band(k / 8f)), disc * (0.50f + 0.055f * k), c, style = Stroke(r * 0.008f))
            rotate(time * 20f, c) {
                // the light on the grooves
                for (k in 0 until 2) drawArc(Color.White.copy(alpha = 0.10f), 20f + k * 180f, 32f, true, c - Offset(disc, disc), Size(disc * 2, disc * 2))
            }
            roundCover(cover, c, disc * 0.44f, time * 20f)
            drawCircle(Color(0xFF111111), r * 0.03f, c)
        }

        Viz.RING_DOTS -> {
            val n = 56
            for (i in 0 until n) {
                val t = i / n.toFloat()
                val v = s.around(t)
                for (k in 0 until 1 + (v * 6).toInt()) {
                    drawCircle(colors.at(if (colors == VizColors.RAINBOW) t else k / 6f), r * 0.020f * (1f - k * 0.09f), c + dir(t) * (r * (0.48f + k * 0.078f)))
                }
            }
        }

        Viz.BLOB -> for (layer in 2 downTo 0) {
            val n = 30
            val points = List(n) { i ->
                val t = i / n.toFloat()
                val v = s.around(t + layer * 0.17f)
                c + dir(t + time * 0.02f * (layer + 1)) * (r * (0.40f + 0.06f * layer + 0.42f * v * (1f - layer * 0.15f) + 0.02f * sin(time * 2f + i)))
            }
            val path = smooth(points, closed = true)
            drawPath(path, colors.at(layer / 2f).copy(alpha = if (layer == 0) 0.85f else 0.32f))
        }

        Viz.SUN -> {
            val n = 48
            val inner = r * (0.36f + 0.05f * s.bass)
            for (i in 0 until n) {
                val t = i / n.toFloat()
                val tip = c + dir(t) * (inner + r * 0.08f + (r * 0.9f - inner) * s.around(t))
                val half = 0.36f / n
                val a = c + dir(t - half) * (inner + r * 0.05f)
                val b = c + dir(t + half) * (inner + r * 0.05f)
                drawPath(Path().apply { moveTo(a.x, a.y); lineTo(tip.x, tip.y); lineTo(b.x, b.y); close() }, colors.at(if (colors == VizColors.RAINBOW) t else 1f))
            }
            drawCircle(Brush.radialGradient(listOf(Color.White, colors.at(0f), colors.at(0.8f)), c, inner), inner, c)
        }

        Viz.RIPPLES -> {
            for (k in 0 until 5) {
                val u = (time * 0.30f + k / 5f) % 1f
                drawCircle(colors.at(u).copy(alpha = (1f - u) * (0.25f + 0.75f * s.bass)), r * (0.2f + 0.78f * u), c, style = Stroke(r * (0.012f + 0.05f * s.bass * (1f - u))))
            }
            drawCircle(colors.at(0f), r * (0.12f + 0.12f * s.bass), c)
        }

        Viz.ORB -> {
            val ball = r * (0.34f + 0.20f * s.bass)
            drawCircle(Brush.radialGradient(listOf(colors.at(0.6f).copy(alpha = 0.75f), Color.Transparent), c, r * (0.66f + 0.33f * s.bass)), r, c)
            drawCircle(Brush.radialGradient(listOf(Color.White, colors.at(0.1f), colors.at(0.9f)), c - Offset(ball * 0.3f, ball * 0.35f), ball * 1.5f), ball, c)
            for (k in 0 until 3) rotate(time * (24f + k * 17f) + k * 60f, c) {
                val a = r * (0.62f + 0.10f * k + 0.08f * s.band(k * 0.3f))
                drawOval(colors.at(k / 2f).copy(alpha = 0.7f), c - Offset(a, a * 0.32f), Size(a * 2, a * 0.64f), style = Stroke(r * 0.012f))
            }
        }

        Viz.FLOWER -> for (layer in 0 until 3) rotate(time * (8f - layer * 9f) + layer * 15f, c) {
            val petals = 8
            for (i in 0 until petals) rotate(360f * i / petals, c) {
                val len = r * (0.34f + 0.60f * s.band((i % 4) / 4f + layer * 0.08f)) * (1f - layer * 0.2f)
                val wide = len * 0.24f
                drawPath(
                    Path().apply {
                        moveTo(c.x, c.y)
                        quadraticTo(c.x - wide * 1.7f, c.y - len * 0.62f, c.x, c.y - len)
                        quadraticTo(c.x + wide * 1.7f, c.y - len * 0.62f, c.x, c.y)
                    },
                    colors.at(layer / 2f).copy(alpha = 0.5f),
                )
            }
        }

        Viz.SPIRAL -> {
            val n = 150
            for (i in 0 until n) {
                val t = i / n.toFloat()
                val v = s.band(t)
                drawCircle(colors.at(t).copy(alpha = 0.35f + 0.65f * v), r * (0.010f + 0.036f * v), c + dir(t * 4.2f + time * 0.05f) * (r * (0.08f + 0.86f * t)))
            }
        }

        Viz.HEART, Viz.STAR -> {
            val n = 100
            val grow = 0.60f + 0.07f * s.bass
            fun edge(t: Float): Offset = if (kind == Viz.HEART) {
                val a = t * TURN
                Offset(16f * sin(a).pow(3), -(13f * cos(a) - 5f * cos(2 * a) - 2f * cos(3 * a) - cos(4 * a)) - 2.5f) / 17f
            } else {
                val p = t * 10f
                val i = p.toInt()
                val a = dir(i / 10f) * (if (i % 2 == 0) 1f else 0.46f)
                val b = dir((i + 1) / 10f) * (if (i % 2 == 0) 0.46f else 1f)
                a + (b - a) * (p - i)
            }
            val path = Path().apply {
                for (i in 0..n) edge(i / n.toFloat()).let { p -> (c + p * (r * grow)).let { if (i == 0) moveTo(it.x, it.y) else lineTo(it.x, it.y) } }
                close()
            }
            for (i in 0 until n) {
                val t = i / n.toFloat()
                val p = edge(t) * (r * grow)
                val out = p / p.getDistance().coerceAtLeast(1f)
                drawLine(colors.at(if (colors == VizColors.RAINBOW) t else 0.9f), c + p, c + p + out * (r * 0.34f * s.around(t) + r * 0.02f), r * 0.016f, StrokeCap.Round)
            }
            drawPath(path, Brush.verticalGradient(listOf(colors.at(0.1f).copy(alpha = 0.85f), colors.at(1f).copy(alpha = 0.55f)), 0f, h), alpha = 0.35f + 0.6f * s.bass)
            drawPath(path, colors.at(0f), style = Stroke(r * 0.022f, join = StrokeJoin.Round))
        }

        Viz.SPEAKER -> {
            drawCircle(Color(0xFF17191B), r * 0.92f, c)
            drawCircle(colors.at(0.5f), r * 0.92f, c, style = Stroke(r * 0.03f))
            for (k in 0 until 8) drawCircle(Color(0xFF6A6F73), r * 0.022f, c + dir(k / 8f) * (r * 0.84f))
            val push = 1f + 0.10f * s.bass
            for (k in 0 until 4) drawCircle(lerp(Color(0xFF2B2F32), Color(0xFF0E0F10), k / 3f), r * (0.74f - 0.09f * k) * push.pow(k * 0.5f), c)
            drawCircle(colors.at(0.8f).copy(alpha = 0.25f + 0.7f * s.bass), r * 0.56f * push, c, style = Stroke(r * 0.02f))
            val cap = r * 0.26f * push
            drawCircle(Brush.radialGradient(listOf(Color(0xFF9AA0A5), Color(0xFF34383B)), c - Offset(cap * 0.35f, cap * 0.4f), cap * 1.5f), cap, c)
        }
    }
}

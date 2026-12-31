package com.melaik.badboda.feature.music

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

private const val BANDS = 36

/** Visualizer looks the user can pick. */
enum class VisualizerStyle {
    /** Lines shooting out from the cover. */
    BARS,

    /** Stacked dots on each ray. */
    DOTS,

    /** A smooth blob that wobbles around the cover. */
    WAVE,

    /** Sharp triangles like a sun. */
    SPIKES,

    /** Soft rings that pulse with the beat. */
    PULSE,

    /** An old record player: the cover turns as the label of a black record. */
    VINYL,
}

/**
 * Circular visualizer around the cover: a random, music-like animation that
 * moves while the song plays (it doesn't listen to the audio, so no microphone access).
 */
@Composable
fun AudioVisualizerRing(
    isPlaying: Boolean,
    color: Color,
    secondaryColor: Color,
    modifier: Modifier = Modifier,
    bars: Int = 72,
    innerRadiusFraction: Float = 0.39f,
    permissionGranted: Boolean = false,
    style: VisualizerStyle = VisualizerStyle.BARS,
) {
    // a lively random animation (no microphone permission needed)
    val spectrum: FloatArray? = null

    var time by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(isPlaying, spectrum == null) {
        if (!isPlaying || spectrum != null) return@LaunchedEffect
        var last = 0L
        while (true) {
            withFrameNanos { now ->
                if (last != 0L) time += (now - last) / 1_000_000_000f
                last = now
            }
        }
    }
    val energy by animateFloatAsState(
        targetValue = if (isPlaying) 1f else 0.12f,
        animationSpec = tween(durationMillis = 700),
        label = "visualizer_energy",
    )

    Canvas(modifier = modifier) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val half = min(size.width, size.height) / 2f
        val inner = half * (innerRadiusFraction / 0.5f)
        val maxLen = (half - inner) * 0.92f
        val stroke = (2f * PI.toFloat() * inner / bars) * 0.5f
        val beat = 0.55f + 0.45f * abs(sin(time * 3.1f))
        val amps = FloatArray(bars) { i ->
            if (spectrum != null) {
                // mirror the bands so the ring is symmetric (bass at the top)
                val half2 = bars / 2
                val idx = if (i < half2) i else bars - 1 - i
                spectrum[(idx * BANDS / half2).coerceIn(0, BANDS - 1)]
            } else {
                val wave = abs(sin(i * 0.55f + time * 4.2f) * cos(i * 0.21f - time * 2.3f))
                val sparkle = abs(sin(i * 1.7f + time * 7.9f)) * 0.35f
                ((0.18f + 0.82f * (wave * 0.75f + sparkle) * beat) * energy).coerceIn(0f, 1f)
            }
        }
        fun dir(i: Int): Offset {
            val angle = (i.toFloat() / bars) * 2f * PI.toFloat() - PI.toFloat() / 2f
            return Offset(cos(angle), sin(angle))
        }
        val brush = Brush.radialGradient(
            colors = listOf(color, color, secondaryColor),
            center = center,
            radius = half,
        )
        when (style) {
            VisualizerStyle.BARS -> for (i in 0 until bars) {
                val amp = amps[i]
                val len = maxLen * (0.10f + amp * 0.90f)
                val d = dir(i)
                val start = center + d * (inner + 4f)
                val end = center + d * (inner + 4f + len)
                drawLine(
                    brush = Brush.linearGradient(colors = listOf(color, secondaryColor), start = start, end = end),
                    start = start,
                    end = end,
                    strokeWidth = stroke,
                    cap = StrokeCap.Round,
                    alpha = 0.55f + 0.45f * amp,
                )
            }

            VisualizerStyle.DOTS -> for (i in 0 until bars step 2) {
                val amp = amps[i]
                val count = 1 + (amp * 5f).toInt()
                val d = dir(i)
                for (k in 0 until count) {
                    val r = inner + 8f + k * (maxLen / 5.5f)
                    drawCircle(
                        color = if (k == count - 1) secondaryColor else color,
                        radius = stroke * 0.75f,
                        center = center + d * r,
                        alpha = 0.5f + 0.5f * amp,
                    )
                }
            }

            VisualizerStyle.WAVE -> {
                val path = androidx.compose.ui.graphics.Path()
                val points = List(bars) { i -> center + dir(i) * (inner + 4f + maxLen * (0.08f + amps[i] * 0.8f)) }
                path.moveTo((points[0].x + points[1].x) / 2f, (points[0].y + points[1].y) / 2f)
                for (i in points.indices) {
                    val p1 = points[(i + 1) % bars]
                    val p2 = points[(i + 2) % bars]
                    path.quadraticTo(p1.x, p1.y, (p1.x + p2.x) / 2f, (p1.y + p2.y) / 2f)
                }
                path.close()
                drawPath(path, brush = brush, alpha = 0.35f)
                drawPath(
                    path,
                    brush = brush,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = stroke * 0.7f),
                )
            }

            VisualizerStyle.SPIKES -> for (i in 0 until bars) {
                val amp = amps[i]
                val len = maxLen * (0.12f + amp * 0.88f)
                val d = dir(i)
                val side = Offset(-d.y, d.x) * (stroke * 0.9f)
                val base = center + d * (inner + 2f)
                val tip = center + d * (inner + 2f + len)
                val spike = androidx.compose.ui.graphics.Path().apply {
                    moveTo(base.x + side.x, base.y + side.y)
                    lineTo(tip.x, tip.y)
                    lineTo(base.x - side.x, base.y - side.y)
                    close()
                }
                drawPath(spike, brush = Brush.linearGradient(listOf(color, secondaryColor), start = base, end = tip), alpha = 0.6f + 0.4f * amp)
            }

            // drawn by VinylPlayer instead of this ring
            VisualizerStyle.VINYL -> Unit

            VisualizerStyle.PULSE -> {
                val bass = (amps.take(bars / 6).average().toFloat() + amps[0]) / 2f
                val mid = amps.average().toFloat()
                for (ring in 0 until 3) {
                    val level = if (ring == 0) bass else mid * (1f - ring * 0.2f)
                    val r = inner + 6f + maxLen * (0.15f + level * 0.85f) * (1f - ring * 0.25f)
                    drawCircle(
                        color = if (ring == 0) color else secondaryColor,
                        radius = r,
                        center = center,
                        alpha = (0.45f - ring * 0.12f) * (0.4f + level),
                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = stroke * (2.2f - ring * 0.6f)),
                    )
                }
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(color.copy(alpha = 0.35f * (0.3f + bass)), color.copy(alpha = 0f)),
                        center = center,
                        radius = inner + maxLen,
                    ),
                    radius = inner + maxLen,
                    center = center,
                )
            }
        }
    }
}

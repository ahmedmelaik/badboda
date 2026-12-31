package com.melaik.badboda.feature.music

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp

/** 33⅓ turns a minute, like a real LP. */
private const val DEGREES_PER_SECOND = 200f

/**
 * An old record player: the song's cover is the label in the middle of a black record that
 * turns while the song plays and slows to a stop on pause; the tonearm swings onto the record
 * when playing and lifts away when paused.
 */
@Composable
fun VinylPlayer(
    song: Song?,
    isPlaying: Boolean,
    accent: Color,
    modifier: Modifier = Modifier,
    radioArtwork: String? = null,
) {
    // the record speeds up and slows down smoothly, like a real turntable
    val speed by animateFloatAsState(
        targetValue = if (isPlaying) 1f else 0f,
        animationSpec = tween(if (isPlaying) 900 else 1400),
        label = "vinyl_speed",
    )
    var angle by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(isPlaying, speed > 0f) {
        if (!isPlaying && speed == 0f) return@LaunchedEffect
        var last = 0L
        while (true) {
            withFrameNanos { now ->
                if (last != 0L) angle = (angle + DEGREES_PER_SECOND * speed * (now - last) / 1_000_000_000f) % 360f
                last = now
            }
            if (!isPlaying && speed == 0f) break
        }
    }
    val arm by animateFloatAsState(
        targetValue = if (isPlaying) 9f else -14f,
        animationSpec = tween(700),
        label = "tonearm",
    )

    Box(modifier, contentAlignment = Alignment.Center) {
        // the deck under the record and the record itself
        Canvas(Modifier.fillMaxSize()) {
            val c = Offset(size.width / 2, size.height / 2)
            val w = size.minDimension
            // sunken plate
            drawCircle(Color.Black.copy(alpha = 0.22f), radius = w * 0.47f, center = c + Offset(0f, w * 0.012f))
            drawCircle(
                Brush.radialGradient(
                    listOf(accent.copy(alpha = 0.30f), accent.copy(alpha = 0.12f)),
                    center = c, radius = w * 0.47f,
                ),
                radius = w * 0.465f, center = c,
            )
            drawCircle(Color.White.copy(alpha = 0.10f), radius = w * 0.465f, center = c, style = Stroke(w * 0.006f))
            // record
            val r = w * 0.41f
            drawCircle(Color.Black.copy(alpha = 0.45f), radius = r, center = c + Offset(0f, w * 0.015f))
            drawCircle(
                Brush.radialGradient(listOf(Color(0xFF222225), Color(0xFF0C0C0E)), center = c, radius = r),
                radius = r, center = c,
            )
            // grooves
            var g = r * 0.62f
            var i = 0
            while (g < r * 0.97f) {
                drawCircle(
                    Color.White.copy(alpha = if (i % 5 == 0) 0.07f else 0.03f),
                    radius = g, center = c, style = Stroke(w * 0.0025f),
                )
                g += r * 0.018f
                i++
            }
            drawCircle(Color.White.copy(alpha = 0.08f), radius = r * 0.985f, center = c, style = Stroke(w * 0.004f))
            // light catching the grooves; it stays still while the record turns, which is what
            // makes it look like it spins
            for (deg in listOf(-50f, 130f)) {
                rotate(deg, c) {
                    drawArc(
                        brush = Brush.radialGradient(
                            listOf(Color.White.copy(alpha = 0.10f), Color.Transparent),
                            center = c, radius = r,
                        ),
                        startAngle = -18f, sweepAngle = 36f, useCenter = true,
                        topLeft = Offset(c.x - r, c.y - r), size = Size(r * 2, r * 2),
                    )
                }
            }
        }
        // the label: the song's cover, turning with the record
        val labelMod = Modifier
            .fillMaxSize(0.44f)
            .graphicsLayer { rotationZ = angle }
            .clip(CircleShape)
        if (radioArtwork != null) {
            coil3.compose.AsyncImage(
                model = radioArtwork,
                contentDescription = null,
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                modifier = labelMod,
            )
        } else {
            AlbumArt(song = song, modifier = labelMod, shape = CircleShape, iconSize = 56.dp)
        }
        // spindle and the tonearm on top
        Canvas(Modifier.fillMaxSize()) {
            val c = Offset(size.width / 2, size.height / 2)
            val w = size.minDimension
            drawCircle(Color.Black.copy(alpha = 0.35f), radius = w * 0.03f, center = c)
            drawCircle(Color(0xFFDADADA), radius = w * 0.017f, center = c)
            drawCircle(Color.White, radius = w * 0.008f, center = c - Offset(w * 0.004f, w * 0.004f))
            val pivot = Offset(c.x + w * 0.36f, c.y - w * 0.38f)
            // shadow first, a little lower, then the arm
            translate(w * 0.012f, w * 0.022f) { tonearm(pivot, w, arm, Color.Black.copy(alpha = 0.28f)) }
            tonearm(pivot, w, arm, Color.White)
        }
    }
}

private fun DrawScope.tonearm(pivot: Offset, w: Float, degrees: Float, color: Color) {
    val length = w * 0.55f
    val armWidth = w * 0.022f
    rotate(degrees, pivot) {
        // base
        drawCircle(color, radius = w * 0.045f, center = pivot)
        if (color == Color.White) drawCircle(Color(0xFFBDBDBD), radius = w * 0.018f, center = pivot)
        // the straight arm, then a short bend to the head
        val bend = pivot + Offset(0f, length * 0.78f)
        val head = bend + Offset(-length * 0.12f, length * 0.2f)
        drawLine(color, pivot, bend, strokeWidth = armWidth, cap = StrokeCap.Round)
        drawLine(color, bend, head, strokeWidth = armWidth, cap = StrokeCap.Round)
        // head shell
        rotate(30f, head) {
            drawRoundRect(
                color,
                topLeft = head - Offset(w * 0.03f, w * 0.02f),
                size = Size(w * 0.06f, w * 0.085f),
                cornerRadius = CornerRadius(w * 0.012f),
            )
        }
    }
}

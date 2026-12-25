package com.melaik.badboda.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.max
import kotlin.math.min

private val SplashBg = Color(0xFF1A1820)
private val SplashGlow = Color(0xFF3A3442)
private val Accent = Color(0xFFF9B98A)

// the same geometry as the launcher icon (108 x 108 units)
private const val STEM = "M40,24 a5,5 0 0 1 5,5 v34 h-10 v-34 a5,5 0 0 1 5,-5 z"
private const val BOWL = "M54,44 a19,19 0 1,1 0,38 a19,19 0 1,1 0,-38 z"
private const val PLAY = "M50.5,55.4 c0,-1.6 1.7,-2.6 3.1,-1.8 l10.2,6.9 c1.3,0.8 1.3,2.7 0,3.5 " +
    "l-10.2,6.9 c-1.4,0.8 -3.1,-0.2 -3.1,-1.8 z"

private val EaseOut = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

private fun overshoot(x: Float): Float {
    val c1 = 1.70158f
    val c3 = c1 + 1f
    val t = x - 1f
    return 1f + c3 * t * t * t + c1 * t * t
}

private fun bounce(x: Float): Float {
    val n1 = 7.5625f
    val d1 = 2.75f
    var t = x
    return when {
        t < 1f / d1 -> n1 * t * t
        t < 2f / d1 -> { t -= 1.5f / d1; n1 * t * t + 0.75f }
        t < 2.5f / d1 -> { t -= 2.25f / d1; n1 * t * t + 0.9375f }
        else -> { t -= 2.625f / d1; n1 * t * t + 0.984375f }
    }
}

private fun seg(t: Float, from: Float, to: Float) = ((t - from) / (to - from)).coerceIn(0f, 1f)

/**
 * Short animated intro on cold start: the "b" builds itself (stem grows, the
 * play-button bowl pops, the dot bounces in), then the name slides in, then
 * everything fades away. About two seconds.
 */
@Composable
fun SplashMotion(onFinished: () -> Unit) {
    val time = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        time.animateTo(2.35f, tween(durationMillis = 2350, easing = LinearEasing))
        onFinished()
    }
    val t = time.value
    val stemPath = remember { PathParser().parsePathString(STEM).toPath() }
    val bowlPath = remember { PathParser().parsePathString(BOWL).toPath() }
    val playPath = remember { PathParser().parsePathString(PLAY).toPath() }
    val name = "Bod Media Player"

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = 1f - seg(t, 2.0f, 2.35f) }
            .background(SplashBg),
        contentAlignment = Alignment.Center,
    ) {
        // slow warm glow behind the logo
        Canvas(modifier = Modifier.fillMaxSize()) {
            val glow = 0.6f + 0.4f * seg(t, 0f, 0.6f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(SplashGlow.copy(alpha = glow), Color.Transparent),
                    center = Offset(size.width / 2f, size.height * 0.44f),
                    radius = size.minDimension * (0.55f + 0.08f * seg(t, 0.3f, 2f)),
                ),
                radius = size.minDimension,
                center = Offset(size.width / 2f, size.height * 0.44f),
            )
            drawCircle(
                color = Accent.copy(alpha = 0.10f * seg(t, 0.8f, 1.3f)),
                radius = size.minDimension * 0.22f * (0.6f + 0.4f * EaseOut.transform(seg(t, 0.8f, 1.6f))),
                center = Offset(size.width / 2f, size.height * 0.44f),
            )
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Canvas(
                modifier = Modifier
                    .size(170.dp)
                    .graphicsLayer {
                        compositingStrategy = CompositingStrategy.Offscreen
                        // the whole mark lifts a little when the name arrives
                        translationY = -24f * EaseOut.transform(seg(t, 1.0f, 1.5f))
                    },
            ) {
                val unit = size.minDimension / 108f
                scale(unit, unit, pivot = Offset.Zero) {
                    // 1) stem grows up from the bottom
                    val grow = EaseOut.transform(seg(t, 0.05f, 0.5f))
                    if (grow > 0f) {
                        scale(1f, grow, pivot = Offset(40f, 63f)) {
                            drawPath(stemPath, Color.White)
                        }
                    }
                    // 2) bowl pops out with a little overshoot
                    val pop = seg(t, 0.35f, 0.8f)
                    if (pop > 0f) {
                        val k = max(0f, overshoot(pop))
                        scale(k, k, pivot = Offset(54f, 63f)) {
                            drawPath(bowlPath, Color.White)
                        }
                    }
                    // 3) the play cut-out spins into place
                    val play = seg(t, 0.6f, 1.0f)
                    if (play > 0f) {
                        val k = overshoot(play)
                        rotate(degrees = (1f - EaseOut.transform(play)) * -90f, pivot = Offset(57f, 63f)) {
                            scale(k, k, pivot = Offset(57f, 63f)) {
                                drawPath(playPath, Color.Black, blendMode = BlendMode.Clear)
                            }
                        }
                    }
                    // 4) the accent dot drops in and bounces
                    val drop = seg(t, 0.8f, 1.3f)
                    if (drop > 0f) {
                        val y = -14f + (29f + 14f) * bounce(drop)
                        drawCircle(Accent, radius = 5f, center = Offset(57f, y))
                    }
                }
            }

            // 5) name, letter by letter
            Row(
                modifier = Modifier.padding(top = 6.dp),
                horizontalArrangement = Arrangement.Center,
            ) {
                name.forEachIndexed { i, ch ->
                    val p = EaseOut.transform(seg(t, 1.05f + i * 0.05f, 1.45f + i * 0.05f))
                    Text(
                        text = ch.toString(),
                        color = Color.White,
                        fontSize = 40.sp,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.displaySmall,
                        modifier = Modifier.graphicsLayer {
                            alpha = p
                            translationY = (1f - p) * 40f
                        },
                    )
                }
            }
            val sub = EaseOut.transform(seg(t, 1.45f, 1.8f))
            Text(
                text = stringOrDefault(),
                color = Color.White.copy(alpha = 0.7f),
                fontSize = 16.sp,
                modifier = Modifier
                    .padding(top = 6.dp)
                    .graphicsLayer {
                        alpha = sub
                        translationY = (1f - sub) * 20f
                    },
            )
            // small accent line that draws itself under the name
            Canvas(modifier = Modifier.padding(top = 14.dp).size(width = 90.dp, height = 4.dp)) {
                val w = size.width * EaseOut.transform(seg(t, 1.3f, 1.9f))
                val left = (size.width - w) / 2f
                drawRoundRect(
                    color = Accent,
                    topLeft = Offset(left, 0f),
                    size = androidx.compose.ui.geometry.Size(min(w, size.width), size.height),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height / 2f),
                )
            }
        }
    }
}

@Composable
private fun stringOrDefault(): String =
    androidx.compose.ui.res.stringResource(com.melaik.badboda.R.string.tagline)

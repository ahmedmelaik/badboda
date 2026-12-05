package com.melaik.badboda.core.ui.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Light and dark shadow colors for the raised (neumorphic) look of the current theme. */
data class RaisedColors(val light: Color, val dark: Color)

@Composable
@ReadOnlyComposable
fun raisedColors(): RaisedColors {
    val isDark = MaterialTheme.colorScheme.surfaceContainer.luminance() < 0.4f
    return if (isDark) {
        RaisedColors(light = Color.White.copy(alpha = 0.07f), dark = Color.Black.copy(alpha = 0.6f))
    } else {
        RaisedColors(light = Color.White.copy(alpha = 0.95f), dark = Color.Black.copy(alpha = 0.18f))
    }
}

/**
 * Raised, "embossed" surface: the shape is filled with [color] and gets a soft dark
 * shadow to the bottom-right and a soft highlight to the top-left, so it looks like
 * it pops out of the screen (like neumorphic music players).
 */
fun Modifier.raised(
    color: Color,
    colors: RaisedColors,
    cornerRadius: Dp = 0.dp,
    circle: Boolean = false,
    distance: Dp = 5.dp,
    blur: Dp = 10.dp,
): Modifier = drawBehind {
    val o = distance.toPx()
    val b = blur.toPx()
    val r = if (circle) size.minDimension / 2f else cornerRadius.toPx()
    drawIntoCanvas { canvas ->
        val paint = Paint()
        val fp = paint.asFrameworkPaint()
        fp.isAntiAlias = true
        fp.color = color.toArgb()
        fun drawShape() {
            if (circle) {
                canvas.nativeCanvas.drawCircle(size.width / 2f, size.height / 2f, r, fp)
            } else {
                canvas.nativeCanvas.drawRoundRect(0f, 0f, size.width, size.height, r, r, fp)
            }
        }
        fp.setShadowLayer(b, -o, -o, colors.light.toArgb())
        drawShape()
        fp.setShadowLayer(b, o, o, colors.dark.toArgb())
        drawShape()
        fp.clearShadowLayer()
        drawShape()
    }
}

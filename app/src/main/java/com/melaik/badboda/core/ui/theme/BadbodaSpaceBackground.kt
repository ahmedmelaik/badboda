package com.melaik.badboda.core.ui.theme

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.melaik.badboda.core.model.BadbodaThemeStyle
import kotlin.random.Random

internal data class Star(val x: Float, val y: Float, val radius: Float, val alpha: Float)

private data class Planet(val x: Float, val y: Float, val radius: Float, val color: Color)

private val planets = listOf(
    Planet(x = 0.90f, y = 0.10f, radius = 7f, color = Color(0xFFFFC21A)),
    Planet(x = 0.06f, y = 0.18f, radius = 6f, color = Color(0xFF2ECC71)),
    Planet(x = 0.95f, y = 0.33f, radius = 5f, color = Color(0xFFFF5C8A)),
    Planet(x = 0.10f, y = 0.80f, radius = 8f, color = Color(0xFF3FD0FF)),
    Planet(x = 0.86f, y = 0.90f, radius = 6f, color = Color(0xFFFF8A3D)),
    Planet(x = 0.50f, y = 0.04f, radius = 4f, color = Color(0xFF3FD0FF)),
)

/**
 * Badboda "Space Explorer" backdrop: a blue-to-purple sky with an orbit ring,
 * twinkling stars and small colored planets, drawn behind [content].
 * In light mode it becomes a soft pastel sky so dark text stays readable.
 */
@Composable
fun BadbodaSpaceBackground(
    darkTheme: Boolean,
    modifier: Modifier = Modifier,
    style: BadbodaThemeStyle = BadbodaThemeStyle.SPACE,
    content: @Composable () -> Unit,
) {
    val stars = remember {
        val random = Random(seed = 7)
        List(130) {
            Star(
                x = random.nextFloat(),
                y = random.nextFloat(),
                radius = 0.9f + random.nextFloat() * 1.9f,
                alpha = 0.45f + random.nextFloat() * 0.55f,
            )
        }
    }
    Box(
        modifier = modifier
            .fillMaxSize()
            .drawBehind {
                when (style) {
                    BadbodaThemeStyle.SPACE -> drawSpace(darkTheme = darkTheme, stars = stars)
                    BadbodaThemeStyle.CANDY -> drawCandy(dots = stars)
                    BadbodaThemeStyle.SUNNY -> drawSunny(dots = stars)
                    BadbodaThemeStyle.ARCADE -> drawArcade(stars = stars)
                    BadbodaThemeStyle.CINEMA -> drawCinema(dots = stars)
                    BadbodaThemeStyle.PASTEL -> drawPastel(dots = stars)
                    BadbodaThemeStyle.MINIMAL_LIGHT -> drawMinimal(dark = false)
                    BadbodaThemeStyle.MINIMAL_DARK -> drawMinimal(dark = true)
                    BadbodaThemeStyle.MIDNIGHT -> drawMidnight(stars = stars)
                    BadbodaThemeStyle.NEON -> drawNeon(stars = stars)
                    BadbodaThemeStyle.LIME -> drawLime()
                    BadbodaThemeStyle.EMBER -> drawEmber()
                    BadbodaThemeStyle.CALM -> drawCalm()
                    BadbodaThemeStyle.TEAL -> drawTeal()
                    BadbodaThemeStyle.GLASS -> drawGlass()
                    BadbodaThemeStyle.TWILIGHT -> drawTwilight()
                    BadbodaThemeStyle.SUNSET -> drawSunset()
                    BadbodaThemeStyle.DUNES -> drawDunes()
                    BadbodaThemeStyle.SOFT -> drawSoft()
                    BadbodaThemeStyle.BREEZE -> drawBreeze(dots = stars)
                    BadbodaThemeStyle.PURPLE -> drawPurple()
                }
            },
    ) {
        content()
    }
}

private fun DrawScope.drawSpace(darkTheme: Boolean, stars: List<Star>) {
    val sky = if (darkTheme) {
        listOf(Color(0xFF2F6BEA), Color(0xFF3447C9), Color(0xFF3B2A9E), Color(0xFF231C7A))
    } else {
        listOf(Color(0xFFC9D9FF), Color(0xFFDCE0FF), Color(0xFFE6D9FF))
    }
    drawRect(brush = Brush.verticalGradient(colors = sky))

    val center = Offset(size.width / 2f, size.height * 0.42f)
    val ringRadius = size.minDimension * 0.62f
    val glowColor = if (darkTheme) Color.White.copy(alpha = 0.12f) else Color.White.copy(alpha = 0.7f)
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(glowColor, Color.Transparent),
            center = center,
            radius = ringRadius,
        ),
        radius = ringRadius,
        center = center,
    )

    // dashed orbit rings
    val ringColor = if (darkTheme) Color.White.copy(alpha = 0.14f) else Color(0xFF3D5AFE).copy(alpha = 0.10f)
    val dash = PathEffect.dashPathEffect(floatArrayOf(10f, 14f))
    listOf(0.45f, 0.75f).forEach { factor ->
        val w = size.width * (factor + 0.55f)
        val h = w * 0.42f
        drawOval(
            color = ringColor,
            topLeft = Offset(center.x - w / 2f, center.y - h / 2f),
            size = Size(w, h),
            style = Stroke(width = 2f, pathEffect = dash),
        )
    }

    // stars: round dots, the bigger ones become 4-point sparkles
    stars.forEachIndexed { index, star ->
        val center = Offset(star.x * size.width, star.y * size.height)
        val color = if (darkTheme) {
            Color.White.copy(alpha = star.alpha)
        } else if (index % 5 == 0) {
            Color(0xFFFFB300).copy(alpha = 0.9f)
        } else {
            Color(0xFF5B5FE0).copy(alpha = 0.35f + star.alpha * 0.45f)
        }
        val r = star.radius * density
        if (star.radius > 2.3f) {
            drawSparkle(center = center, radius = r * 3.2f, color = color)
        } else {
            drawCircle(color = color, radius = r, center = center)
        }
    }

    // little planets
    planets.forEach { planet ->
        val c = Offset(planet.x * size.width, planet.y * size.height)
        val r = planet.radius * density
        drawCircle(color = planet.color.copy(alpha = if (darkTheme) 1f else 0.75f), radius = r, center = c)
        drawCircle(
            color = Color.White.copy(alpha = 0.45f),
            radius = r * 0.35f,
            center = Offset(c.x - r * 0.3f, c.y - r * 0.3f),
        )
    }
}

/** Four-point twinkle star with a soft glow. */
internal fun DrawScope.drawSparkle(center: Offset, radius: Float, color: Color) {
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(color.copy(alpha = color.alpha * 0.45f), Color.Transparent),
            center = center,
            radius = radius * 1.3f,
        ),
        radius = radius * 1.3f,
        center = center,
    )
    val path = androidx.compose.ui.graphics.Path().apply {
        moveTo(center.x, center.y - radius)
        quadraticTo(center.x, center.y, center.x + radius, center.y)
        quadraticTo(center.x, center.y, center.x, center.y + radius)
        quadraticTo(center.x, center.y, center.x - radius, center.y)
        quadraticTo(center.x, center.y, center.x, center.y - radius)
        close()
    }
    drawPath(path = path, color = color)
}

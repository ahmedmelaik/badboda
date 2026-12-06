package com.melaik.badboda.core.ui.theme

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke

/** Soft, blurry color blob (radial gradient that fades out). */
private fun DrawScope.blob(color: Color, x: Float, y: Float, radiusFactor: Float, alpha: Float) {
    val center = Offset(x * size.width, y * size.height)
    val radius = size.minDimension * radiusFactor
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(color.copy(alpha = alpha), color.copy(alpha = 0f)),
            center = center,
            radius = radius,
        ),
        radius = radius,
        center = center,
    )
}

/** CANDY: clean white store with candy-colored glows in the corners. */
internal fun DrawScope.drawCandy(dots: List<Star>) {
    drawRect(brush = Brush.verticalGradient(listOf(Color(0xFFFAFBFD), Color(0xFFEDEFF5))))
    blob(Color(0xFF3DDC84), x = 0.0f, y = 0.18f, radiusFactor = 0.75f, alpha = 0.30f)
    blob(Color(0xFFFF4B3E), x = 1.0f, y = 0.05f, radiusFactor = 0.65f, alpha = 0.22f)
    blob(Color(0xFF2D9CFF), x = 1.0f, y = 0.65f, radiusFactor = 0.8f, alpha = 0.25f)
    blob(Color(0xFFFFC400), x = 0.05f, y = 0.95f, radiusFactor = 0.7f, alpha = 0.28f)
    blob(Color(0xFF9B5CFF), x = 0.6f, y = 1.05f, radiusFactor = 0.6f, alpha = 0.18f)

    // rainbow swoosh in the bottom corner (like the reference's glass shape)
    val swoosh = Path().apply {
        moveTo(size.width * 0.55f, size.height)
        cubicTo(
            size.width * 0.75f, size.height * 0.86f,
            size.width * 0.9f, size.height * 0.84f,
            size.width, size.height * 0.80f,
        )
        lineTo(size.width, size.height)
        close()
    }
    drawPath(
        path = swoosh,
        brush = Brush.linearGradient(
            colors = listOf(
                Color(0x332D9CFF), Color(0x33FF4B3E), Color(0x33FFC400), Color(0x333DDC84),
            ),
            start = Offset(size.width * 0.55f, size.height),
            end = Offset(size.width, size.height * 0.8f),
        ),
    )

    val palette = listOf(
        Color(0xFF3DDC84), Color(0xFFFF4B3E), Color(0xFF2D9CFF), Color(0xFFFFC400),
    )
    dots.forEachIndexed { index, dot ->
        if (index % 4 != 0) return@forEachIndexed
        drawCircle(
            color = palette[index % palette.size].copy(alpha = 0.35f + dot.alpha * 0.3f),
            radius = dot.radius * density * 1.4f,
            center = Offset(dot.x * size.width, dot.y * size.height),
        )
    }
}

/** SUNNY: warm yellow with big soft light bubbles and little black dots. */
internal fun DrawScope.drawSunny(dots: List<Star>) {
    drawRect(
        brush = Brush.verticalGradient(
            listOf(Color(0xFFFFD54A), Color(0xFFFFC629), Color(0xFFFFB800)),
        ),
    )
    blob(Color.White, x = 0.15f, y = 0.12f, radiusFactor = 0.7f, alpha = 0.40f)
    blob(Color.White, x = 0.95f, y = 0.55f, radiusFactor = 0.6f, alpha = 0.28f)
    blob(Color(0xFFFF9800), x = 0.2f, y = 1.0f, radiusFactor = 0.8f, alpha = 0.30f)

    // big rounded "card" shapes floating in the back
    val card = Color.White.copy(alpha = 0.16f)
    drawRoundRect(
        color = card,
        topLeft = Offset(size.width * 0.55f, size.height * 0.08f),
        size = Size(size.width * 0.6f, size.height * 0.22f),
        cornerRadius = CornerRadius(48f * density, 48f * density),
    )
    drawRoundRect(
        color = card,
        topLeft = Offset(-size.width * 0.1f, size.height * 0.62f),
        size = Size(size.width * 0.55f, size.height * 0.2f),
        cornerRadius = CornerRadius(48f * density, 48f * density),
    )

    dots.forEachIndexed { index, dot ->
        if (index % 3 != 0) return@forEachIndexed
        drawCircle(
            color = Color(0xFF1A1A1A).copy(alpha = 0.10f + dot.alpha * 0.12f),
            radius = dot.radius * density,
            center = Offset(dot.x * size.width, dot.y * size.height),
        )
    }
}

/** ARCADE: deep navy with neon glows, a faint grid and tiny stars. */
internal fun DrawScope.drawArcade(stars: List<Star>) {
    drawRect(
        brush = Brush.verticalGradient(
            listOf(Color(0xFF2B3A6E), Color(0xFF223061), Color(0xFF18214A)),
        ),
    )
    blob(Color(0xFF2EE6A8), x = 0.95f, y = 0.1f, radiusFactor = 0.6f, alpha = 0.22f)
    blob(Color(0xFFFF6FA5), x = 0.0f, y = 0.55f, radiusFactor = 0.7f, alpha = 0.20f)
    blob(Color(0xFF7B5CFF), x = 0.85f, y = 0.95f, radiusFactor = 0.75f, alpha = 0.25f)

    // faint perspective grid at the bottom
    val gridColor = Color(0xFF6C8CFF).copy(alpha = 0.10f)
    val top = size.height * 0.72f
    val step = 28f * density
    var y = top
    while (y < size.height) {
        drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = density)
        y += step
    }
    val cx = size.width / 2f
    for (i in -8..8) {
        drawLine(
            gridColor,
            Offset(cx + i * step * 0.6f, top),
            Offset(cx + i * step * 2.4f, size.height),
            strokeWidth = density,
        )
    }

    stars.forEach { star ->
        val c = Offset(star.x * size.width, star.y * size.height * 0.75f)
        val color = Color.White.copy(alpha = star.alpha * 0.6f)
        if (star.radius > 2.5f) {
            drawSparkle(center = c, radius = star.radius * density * 2.6f, color = color)
        } else {
            drawCircle(color = color, radius = star.radius * density * 0.8f, center = c)
        }
    }
}

/** CINEMA: charcoal with diagonal light bands and a warm peach glow. */
internal fun DrawScope.drawCinema(dots: List<Star>) {
    drawRect(
        brush = Brush.verticalGradient(listOf(Color(0xFF353535), Color(0xFF2A2A2A), Color(0xFF1F1F1F))),
    )
    // diagonal bands like the reference background
    val band = Color.White.copy(alpha = 0.035f)
    listOf(0.15f, 0.55f, 0.95f).forEach { start ->
        val path = Path().apply {
            moveTo(size.width * start, 0f)
            lineTo(size.width * (start + 0.25f), 0f)
            lineTo(size.width * (start + 0.25f) - size.height * 0.6f, size.height)
            lineTo(size.width * start - size.height * 0.6f, size.height)
            close()
        }
        drawPath(path = path, color = band)
    }
    blob(Color(0xFFF9B98A), x = 0.9f, y = 0.05f, radiusFactor = 0.6f, alpha = 0.16f)
    blob(Color(0xFFFF6B6B), x = 0.05f, y = 0.9f, radiusFactor = 0.6f, alpha = 0.10f)

    // film-strip holes along the left edge
    val hole = Color.White.copy(alpha = 0.05f)
    var y = 12f * density
    while (y < size.height) {
        drawRoundRect(
            color = hole,
            topLeft = Offset(4f * density, y),
            size = Size(6f * density, 9f * density),
            cornerRadius = CornerRadius(2f * density, 2f * density),
        )
        y += 22f * density
    }

    dots.forEachIndexed { index, dot ->
        if (index % 6 != 0) return@forEachIndexed
        drawCircle(
            color = Color(0xFFF9B98A).copy(alpha = dot.alpha * 0.25f),
            radius = dot.radius * density,
            center = Offset(dot.x * size.width, dot.y * size.height),
        )
    }
}

/** PASTEL: cozy cream with pastel bubbles and little yellow stars. */
internal fun DrawScope.drawPastel(dots: List<Star>) {
    drawRect(brush = Brush.verticalGradient(listOf(Color(0xFFFBF5EC), Color(0xFFF4E8DA))))
    blob(Color(0xFF9CC5B8), x = 0.0f, y = 0.1f, radiusFactor = 0.7f, alpha = 0.35f)
    blob(Color(0xFFF7B49E), x = 1.0f, y = 0.3f, radiusFactor = 0.65f, alpha = 0.35f)
    blob(Color(0xFFF5D27A), x = 0.1f, y = 0.85f, radiusFactor = 0.6f, alpha = 0.30f)
    blob(Color(0xFFB8C8E8), x = 0.95f, y = 0.95f, radiusFactor = 0.6f, alpha = 0.30f)

    // soft rounded panel outlines (clay dashboard look)
    drawRoundRect(
        color = Color.White.copy(alpha = 0.35f),
        topLeft = Offset(size.width * 0.06f, size.height * 0.04f),
        size = Size(size.width * 0.88f, size.height * 0.92f),
        cornerRadius = CornerRadius(36f * density, 36f * density),
        style = Stroke(width = 2f * density),
    )

    dots.forEachIndexed { index, dot ->
        val c = Offset(dot.x * size.width, dot.y * size.height)
        when {
            index % 9 == 0 -> drawSparkle(
                center = c,
                radius = 6f * density,
                color = Color(0xFFF2C14E).copy(alpha = 0.85f),
            )

            index % 4 == 0 -> drawCircle(
                color = listOf(Color(0xFF9CC5B8), Color(0xFFF7B49E), Color(0xFFB8A4D9))[index % 3]
                    .copy(alpha = 0.45f),
                radius = dot.radius * density * 1.3f,
                center = c,
            )
        }
    }
}

/** MINIMAL: plain flat color with one very faint hairline circle — calm, no decoration. */
internal fun DrawScope.drawMinimal(dark: Boolean) {
    drawRect(color = if (dark) Color(0xFF0A0A0B) else Color(0xFFFFFFFF))
    drawCircle(
        color = if (dark) Color.White.copy(alpha = 0.04f) else Color.Black.copy(alpha = 0.035f),
        radius = size.minDimension * 0.75f,
        center = Offset(size.width * 1.05f, -size.height * 0.05f),
        style = Stroke(width = density),
    )
}

/** MIDNIGHT: car-dashboard night — deep navy with a soft blue horizon light. */
internal fun DrawScope.drawMidnight(stars: List<Star>) {
    drawRect(
        brush = Brush.verticalGradient(
            listOf(Color(0xFF0A0F22), Color(0xFF0E1630), Color(0xFF141F44), Color(0xFF0A0F22)),
        ),
    )
    // horizon glow band
    val bandY = size.height * 0.30f
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(Color.Transparent, Color(0x553D6BFF), Color.Transparent),
            startY = bandY - size.height * 0.12f,
            endY = bandY + size.height * 0.12f,
        ),
    )
    blob(Color(0xFF4F7CFF), x = 0.5f, y = 0.30f, radiusFactor = 0.9f, alpha = 0.18f)
    blob(Color(0xFF8A6CFF), x = 1.0f, y = 0.9f, radiusFactor = 0.6f, alpha = 0.12f)
    stars.forEachIndexed { index, star ->
        if (index % 3 != 0) return@forEachIndexed
        drawCircle(
            color = Color(0xFFBFD0FF).copy(alpha = star.alpha * 0.35f),
            radius = star.radius * density * 0.7f,
            center = Offset(star.x * size.width, star.y * size.height * 0.28f),
        )
    }
}

/** NEON: purple party glow with colorful light spots and sparkles. */
internal fun DrawScope.drawNeon(stars: List<Star>) {
    drawRect(
        brush = Brush.verticalGradient(
            listOf(Color(0xFF2A1B78), Color(0xFF1C145A), Color(0xFF130E3D), Color(0xFF3A1E86)),
        ),
    )
    blob(Color(0xFF8E5CFF), x = 0.75f, y = 0.12f, radiusFactor = 0.8f, alpha = 0.45f)
    blob(Color(0xFF3B8CFF), x = 0.5f, y = 0.45f, radiusFactor = 0.45f, alpha = 0.30f)
    blob(Color(0xFFFF4FA3), x = 0.0f, y = 0.7f, radiusFactor = 0.6f, alpha = 0.22f)
    blob(Color(0xFF9CFF3C), x = 1.0f, y = 0.95f, radiusFactor = 0.5f, alpha = 0.14f)
    stars.forEachIndexed { index, star ->
        val c = Offset(star.x * size.width, star.y * size.height)
        when {
            index % 7 == 0 -> drawSparkle(
                center = c,
                radius = star.radius * density * 3f,
                color = Color.White.copy(alpha = 0.85f),
            )
            index % 3 == 0 -> drawCircle(
                color = Color.White.copy(alpha = star.alpha * 0.5f),
                radius = star.radius * density * 0.8f,
                center = c,
            )
        }
    }
}

/** LIME: near-black with a soft purple/pink/peach glow at the bottom, like the reference. */
internal fun DrawScope.drawLime() {
    drawRect(color = Color(0xFF0D0D0F))
    blob(Color(0xFF8B5A3C), x = 0.5f, y = 0.0f, radiusFactor = 0.9f, alpha = 0.22f)
    blob(Color(0xFF7B3FE4), x = 0.0f, y = 1.0f, radiusFactor = 0.9f, alpha = 0.35f)
    blob(Color(0xFFE0479E), x = 0.55f, y = 1.05f, radiusFactor = 0.8f, alpha = 0.28f)
    blob(Color(0xFFFFC98A), x = 1.0f, y = 0.98f, radiusFactor = 0.7f, alpha = 0.25f)
}

/** EMBER: soft matte dark grey, lighter at the top like a lit surface, warm glow low down. */
internal fun DrawScope.drawEmber() {
    drawRect(
        brush = Brush.verticalGradient(listOf(Color(0xFF34373B), Color(0xFF2B2D31), Color(0xFF26282B))),
    )
    blob(Color(0xFFFF5A1F), x = 0.5f, y = 1.05f, radiusFactor = 0.7f, alpha = 0.10f)
}

/** CALM: warm cream with a soft sun and gentle green hills at the bottom. */
internal fun DrawScope.drawCalm() {
    drawRect(brush = Brush.verticalGradient(listOf(Color(0xFFF7F2EA), Color(0xFFF1EADF), Color(0xFFEBE2D4))))
    blob(Color(0xFFF2B48A), x = 0.82f, y = 0.08f, radiusFactor = 0.35f, alpha = 0.35f)
    drawCircle(
        color = Color(0xFFF2B48A).copy(alpha = 0.45f),
        radius = size.minDimension * 0.07f,
        center = Offset(size.width * 0.82f, size.height * 0.08f),
    )
    val far = Path().apply {
        moveTo(0f, size.height * 0.86f)
        cubicTo(size.width * 0.25f, size.height * 0.78f, size.width * 0.45f, size.height * 0.84f, size.width * 0.6f, size.height * 0.8f)
        cubicTo(size.width * 0.78f, size.height * 0.75f, size.width * 0.9f, size.height * 0.8f, size.width, size.height * 0.78f)
        lineTo(size.width, size.height)
        lineTo(0f, size.height)
        close()
    }
    drawPath(far, color = Color(0xFF6B8F71).copy(alpha = 0.10f))
    val near = Path().apply {
        moveTo(0f, size.height * 0.92f)
        cubicTo(size.width * 0.3f, size.height * 0.86f, size.width * 0.6f, size.height * 0.95f, size.width, size.height * 0.88f)
        lineTo(size.width, size.height)
        lineTo(0f, size.height)
        close()
    }
    drawPath(near, color = Color(0xFF2F4A3A).copy(alpha = 0.10f))
}

/** TEAL: deep teal with a warm orange glow in the corner. */
internal fun DrawScope.drawTeal() {
    drawRect(brush = Brush.verticalGradient(listOf(Color(0xFF123238), Color(0xFF0F2A30), Color(0xFF0A1F24))))
    blob(Color(0xFFE8834A), x = 1.0f, y = 0.0f, radiusFactor = 0.85f, alpha = 0.35f)
    blob(Color(0xFF2FB3A3), x = 0.0f, y = 0.55f, radiusFactor = 0.7f, alpha = 0.16f)
    blob(Color(0xFF8E6BE0), x = 0.9f, y = 1.0f, radiusFactor = 0.6f, alpha = 0.12f)
}

/** GLASS: deep blue sky with soft light spots so the frosted cards shine. */
internal fun DrawScope.drawGlass() {
    drawRect(brush = Brush.verticalGradient(listOf(Color(0xFF2C5684), Color(0xFF23436A), Color(0xFF1A3352))))
    blob(Color(0xFFBFD8F5), x = 0.1f, y = 0.05f, radiusFactor = 0.7f, alpha = 0.22f)
    blob(Color(0xFF6FA3D8), x = 1.0f, y = 0.5f, radiusFactor = 0.7f, alpha = 0.25f)
    blob(Color(0xFFBFD8F5), x = 0.3f, y = 1.0f, radiusFactor = 0.6f, alpha = 0.12f)
}

/** TWILIGHT: slate night, a glowing moon, lavender valley with little trees. */
internal fun DrawScope.drawTwilight() {
    drawRect(brush = Brush.verticalGradient(listOf(Color(0xFF33363E), Color(0xFF3A3D45), Color(0xFF41444D))))
    val moon = Offset(size.width * 0.86f, size.height * 0.1f)
    blob(Color(0xFFFFE08A), x = 0.86f, y = 0.1f, radiusFactor = 0.3f, alpha = 0.35f)
    drawCircle(color = Color(0xFFFFE08A), radius = size.minDimension * 0.07f, center = moon)
    // lavender valley
    val top = size.height * 0.72f
    drawRect(
        brush = Brush.verticalGradient(
            listOf(Color(0x008E8FC8), Color(0x558E8FC8), Color(0x88C9A7C9)),
            startY = top - size.height * 0.1f,
            endY = size.height,
        ),
        topLeft = Offset(0f, top - size.height * 0.1f),
    )
    val hills = Path().apply {
        moveTo(0f, size.height * 0.9f)
        cubicTo(size.width * 0.3f, size.height * 0.84f, size.width * 0.6f, size.height * 0.93f, size.width, size.height * 0.86f)
        lineTo(size.width, size.height)
        lineTo(0f, size.height)
        close()
    }
    drawPath(hills, color = Color(0xFF55586A).copy(alpha = 0.8f))
    // tiny trees
    listOf(0.12f, 0.2f, 0.7f, 0.78f, 0.86f).forEachIndexed { i, x ->
        val baseY = size.height * (0.89f - (i % 2) * 0.01f)
        val h = size.height * (0.035f + (i % 3) * 0.01f)
        val w = h * 0.55f
        val tree = Path().apply {
            moveTo(size.width * x, baseY - h)
            lineTo(size.width * x + w / 2, baseY)
            lineTo(size.width * x - w / 2, baseY)
            close()
        }
        drawPath(tree, color = Color(0xFF4A4D5C))
    }
}

/** SUNSET: orange meditation glow with a big soft arch of light. */
internal fun DrawScope.drawSunset() {
    drawRect(brush = Brush.verticalGradient(listOf(Color(0xFFD3561F), Color(0xFFA63A14), Color(0xFF6A1F0A))))
    // glowing arch window
    val w = size.width * 0.7f
    val left = size.width * 0.35f
    val top = size.height * 0.08f
    val arch = Path().apply {
        moveTo(left, size.height * 0.75f)
        lineTo(left, top + w / 2f)
        arcTo(androidx.compose.ui.geometry.Rect(left, top, left + w, top + w), 180f, 180f, false)
        lineTo(left + w, size.height * 0.75f)
        close()
    }
    drawPath(
        arch,
        brush = Brush.verticalGradient(
            listOf(Color(0x66FFD2A8), Color(0x22FFB37A), Color(0x00FF7A45)),
            startY = top,
            endY = size.height * 0.75f,
        ),
    )
    blob(Color(0xFFFFC08A), x = 0.75f, y = 0.25f, radiusFactor = 0.6f, alpha = 0.25f)
    blob(Color(0xFF3A0E04), x = 0.5f, y = 1.05f, radiusFactor = 0.7f, alpha = 0.45f)
}

/** DUNES: layered desert dunes at dusk under a dark sky. */
internal fun DrawScope.drawDunes() {
    drawRect(color = Color(0xFF1C1C1E))
    fun band(top: Float, bottom: Float, colors: List<Color>, wave: Float) {
        val p = Path().apply {
            moveTo(0f, size.height * top)
            cubicTo(
                size.width * 0.35f, size.height * (top - wave),
                size.width * 0.65f, size.height * (top + wave),
                size.width, size.height * (top - wave * 0.5f),
            )
            lineTo(size.width, size.height * bottom)
            lineTo(0f, size.height * bottom)
            close()
        }
        drawPath(p, brush = Brush.verticalGradient(colors, startY = size.height * (top - wave), endY = size.height * bottom))
    }
    band(0f, 0.38f, listOf(Color(0xFF7A5E4C), Color(0xFF4A3A30)), 0f)
    band(0.3f, 0.66f, listOf(Color(0xFF4E6478), Color(0xFF2E3C4A)), 0.06f)
    band(0.6f, 1f, listOf(Color(0xFF2C2C30), Color(0xFF1C1C1E)), 0.06f)
}


/** SOFT: one calm lavender-grey surface with a faint light glow (neumorphism). */
internal fun DrawScope.drawSoft() {
    drawRect(brush = Brush.verticalGradient(listOf(Color(0xFFEEF1F7), Color(0xFFE9EDF5), Color(0xFFE3E8F1))))
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color.White.copy(alpha = 0.7f), Color.Transparent),
            center = Offset(size.width * 0.15f, size.height * 0.08f),
            radius = size.minDimension * 0.8f,
        ),
        radius = size.minDimension * 0.8f,
        center = Offset(size.width * 0.15f, size.height * 0.08f),
    )
}

/** BREEZE: white page, a sky-teal band at the top with a soft curved edge, a few dots. */
internal fun DrawScope.drawBreeze(dots: List<Star>) {
    drawRect(color = Color(0xFFFBFCFD))
    val band = Path().apply {
        moveTo(0f, 0f)
        lineTo(size.width, 0f)
        lineTo(size.width, size.height * 0.15f)
        cubicTo(size.width * 0.7f, size.height * 0.2f, size.width * 0.3f, size.height * 0.12f, 0f, size.height * 0.18f)
        close()
    }
    drawPath(band, brush = Brush.verticalGradient(listOf(Color(0xFF9FD6E2), Color(0xFFC6E8EF))))
    dots.take(8).forEachIndexed { i, d ->
        drawCircle(
            color = if (i % 2 == 0) Color(0xFFF2B391) else Color(0xFF8CCBDA),
            radius = size.minDimension * (0.008f + d.radius * 0.004f),
            center = Offset(size.width * d.x, size.height * (0.22f + d.y * 0.74f)),
            alpha = 0.8f,
        )
    }
}

/** PURPLE: deep violet at the top fading to a near-black night, with a soft lavender glow. */
internal fun DrawScope.drawPurple() {
    drawRect(
        brush = Brush.verticalGradient(
            listOf(Color(0xFF3F2577), Color(0xFF30205E), Color(0xFF241B42), Color(0xFF1C1928)),
        ),
    )
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0xFF7B5CD6).copy(alpha = 0.35f), Color.Transparent),
            center = Offset(size.width * 0.5f, 0f),
            radius = size.maxDimension * 0.55f,
        ),
        radius = size.maxDimension * 0.55f,
        center = Offset(size.width * 0.5f, 0f),
    )
}

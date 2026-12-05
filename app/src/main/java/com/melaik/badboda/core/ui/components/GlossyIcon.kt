package com.melaik.badboda.core.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.melaik.badboda.core.ui.theme.BadbodaIconStyle
import com.melaik.badboda.core.ui.theme.LocalBadbodaStyle
import kotlin.math.abs

/** Bright candy colors used for Badboda's glossy icon bubbles. */
val BadbodaGlossyColors = listOf(
    Color(0xFF3D5AFE), // blue
    Color(0xFFFFB300), // yellow
    Color(0xFF2ECC71), // green
    Color(0xFFFF5C8A), // pink
    Color(0xFF00B8F0), // cyan
    Color(0xFFFF8A3D), // orange
    Color(0xFF8E5CFF), // purple
)

/** Picks a stable glossy color (from the current theme) for a key such as the item's title. */
@Composable
@ReadOnlyComposable
fun badbodaGlossyColorFor(key: String): Color {
    val colors = LocalBadbodaStyle.current.glossyColors.ifEmpty { BadbodaGlossyColors }
    return colors[abs(key.hashCode()) % colors.size]
}

/** True only for the Ember theme, the one with the raised (embossed) look. */
@Composable
@ReadOnlyComposable
fun isRaisedTheme(): Boolean = LocalBadbodaStyle.current.iconStyle.let {
    it == BadbodaIconStyle.RAISED || it == BadbodaIconStyle.NEUMORPH
}

/** The icon drawing style of the current theme. */
@Composable
@ReadOnlyComposable
fun badbodaIconStyle(): BadbodaIconStyle = LocalBadbodaStyle.current.iconStyle

/**
 * Icon badge, drawn the way the current theme likes it:
 * tinted circle, raised circle (Ember), outlined squircle (Calm),
 * gradient tile (Teal) or frosted glass circle (Glass).
 */
@Composable
fun GlossyIcon(
    imageVector: ImageVector,
    color: Color,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    iconSize: Dp = 22.dp,
    contentDescription: String? = null,
) {
    val base = modifier.size(size)
    val iconStyle = badbodaIconStyle()
    val squircle = RoundedCornerShape(size * 0.32f)
    var tint = color
    val boxModifier = when (iconStyle) {
        BadbodaIconStyle.RAISED -> base.raised(
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            colors = raisedColors(),
            circle = true,
            distance = size * 0.09f,
            blur = size * 0.2f,
        )

        BadbodaIconStyle.SQUIRCLE -> base
            .clip(squircle)
            .background(MaterialTheme.colorScheme.surfaceContainerLowest)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, squircle)

        BadbodaIconStyle.GRADIENT -> {
            tint = Color.White
            base
                .clip(squircle)
                .background(
                    Brush.linearGradient(
                        listOf(lerp(color, Color.White, 0.18f), lerp(color, Color.Black, 0.18f)),
                    ),
                )
        }

        BadbodaIconStyle.GLASS -> {
            tint = Color.White
            base
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.14f))
                .border(1.dp, Color.White.copy(alpha = 0.35f), CircleShape)
        }

        BadbodaIconStyle.SOFT_TILE -> {
            tint = lerp(color, Color.White, 0.35f)
            base
                .clip(squircle)
                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
        }

        BadbodaIconStyle.OUTLINE_CIRCLE -> {
            tint = Color.White
            base
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.06f))
                .border(1.5.dp, Color.White.copy(alpha = 0.55f), CircleShape)
        }

        BadbodaIconStyle.CUTOUT -> {
            tint = Color(0xFF1C1C1E)
            base.clip(CircleShape).background(Color.White)
        }

        BadbodaIconStyle.NEUMORPH -> base.raised(
            color = MaterialTheme.colorScheme.surfaceContainer,
            colors = raisedColors(),
            cornerRadius = size * 0.32f,
            distance = size * 0.08f,
            blur = size * 0.18f,
        )

        BadbodaIconStyle.PASTEL_SQUARE -> {
            tint = lerp(color, Color.Black, 0.12f)
            base.clip(squircle).background(color.copy(alpha = 0.16f))
        }

        BadbodaIconStyle.TINTED -> base.clip(CircleShape).background(color.copy(alpha = 0.18f))
    }
    Box(modifier = boxModifier, contentAlignment = Alignment.Center) {
        Icon(
            imageVector = imageVector,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(iconSize),
        )
    }
}

/** Solid circle behind control buttons, styled per theme. */
@Composable
fun GlossyBubble(color: Color, modifier: Modifier = Modifier) {
    when (badbodaIconStyle()) {
        BadbodaIconStyle.RAISED -> androidx.compose.foundation.layout.BoxWithConstraints(modifier = modifier) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .raised(
                        color = color,
                        colors = raisedColors(),
                        circle = true,
                        distance = maxWidth * 0.08f,
                        blur = maxWidth * 0.18f,
                    ),
            )
        }

        BadbodaIconStyle.GRADIENT -> Box(
            modifier = modifier
                .clip(CircleShape)
                .background(
                    Brush.linearGradient(
                        listOf(lerp(color, Color.White, 0.2f), lerp(color, Color.Black, 0.2f)),
                    ),
                ),
        )

        BadbodaIconStyle.GLASS -> Box(
            modifier = modifier
                .clip(CircleShape)
                .background(color.copy(alpha = if (color.alpha < 1f) color.alpha else 0.9f))
                .border(1.dp, Color.White.copy(alpha = 0.4f), CircleShape),
        )

        BadbodaIconStyle.OUTLINE_CIRCLE -> Box(
            modifier = modifier
                .clip(CircleShape)
                .background(color)
                .border(1.5.dp, Color.White.copy(alpha = 0.55f), CircleShape),
        )

        BadbodaIconStyle.NEUMORPH -> androidx.compose.foundation.layout.BoxWithConstraints(modifier = modifier) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .raised(
                        color = color,
                        colors = raisedColors(),
                        circle = true,
                        distance = maxWidth * 0.08f,
                        blur = maxWidth * 0.18f,
                    ),
            )
        }

        BadbodaIconStyle.PASTEL_SQUARE,
        BadbodaIconStyle.TINTED,
        BadbodaIconStyle.SQUIRCLE,
        BadbodaIconStyle.SOFT_TILE,
        BadbodaIconStyle.CUTOUT,
        -> Box(modifier = modifier.clip(CircleShape).background(color))
    }
}

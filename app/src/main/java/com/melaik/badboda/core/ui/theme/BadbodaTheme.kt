package com.melaik.badboda.core.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.melaik.badboda.core.model.BadbodaThemeStyle
import com.melaik.badboda.ui.badbodaTypography

/** Space: deep night blue with sunny yellow, the kids' default look. */
private val SpaceScheme = androidx.compose.material3.darkColorScheme(
    primary = Color(0xFFFFC928), onPrimary = Color(0xFF1D1F5E),
    primaryContainer = Color(0xFF3A3FB8), onPrimaryContainer = Color.White,
    secondary = Color(0xFF7FD8FF), onSecondary = Color(0xFF0B2A44),
    tertiary = Color(0xFFFF7FD0), onTertiary = Color(0xFF3B1A3A),
    background = Color(0xFF151955), onBackground = Color.White,
    surface = Color(0xFF1C2068), onSurface = Color.White,
    surfaceVariant = Color(0xFF2A2F86), onSurfaceVariant = Color(0xFFC9CEFF),
    surfaceContainer = Color(0xFF20256F), surfaceContainerHigh = Color(0xFF2A2F86),
    surfaceContainerHighest = Color(0xFF343A99), surfaceContainerLow = Color(0xFF1A1E62),
    outline = Color(0xFF4B51B5), outlineVariant = Color(0xFF363C9C),
)

private val BadbodaShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(36.dp),
)

/**
 * The app theme: colors, icon style and artwork shape come from the chosen
 * [style]. With [spaceBackground] the theme's animated backdrop is drawn behind
 * the screens (their own backgrounds become transparent).
 */
@Composable
fun BadbodaPlayerTheme(
    style: BadbodaThemeStyle,
    spaceBackground: Boolean = false,
    content: @Composable () -> Unit,
) {
    val scheme = style.colorScheme() ?: SpaceScheme
    CompositionLocalProvider(LocalBadbodaStyle provides style.spec()) {
        if (spaceBackground) {
            MaterialTheme(
                colorScheme = scheme.copy(background = Color.Transparent, surface = Color.Transparent),
                typography = badbodaTypography(),
                shapes = BadbodaShapes,
            ) {
                com.melaik.badboda.core.ui.FocusLocals {
                    BadbodaSpaceBackground(darkTheme = style.isDark(true), style = style, content = content)
                }
            }
        } else {
            MaterialTheme(colorScheme = scheme, typography = badbodaTypography(), shapes = BadbodaShapes) {
                com.melaik.badboda.core.ui.FocusLocals(content)
            }
        }
    }
}

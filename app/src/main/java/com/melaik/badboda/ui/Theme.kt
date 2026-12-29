package com.melaik.badboda.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.melaik.badboda.R

/** Ubuntu + Noto Kufi Arabic, merged into one family. */
val BadbodaFont = FontFamily(
    Font(R.font.badboda_regular, FontWeight.Normal),
    Font(R.font.badboda_medium, FontWeight.Medium),
    Font(R.font.badboda_bold, FontWeight.Bold),
    Font(R.font.badboda_extrabold, FontWeight.ExtraBold),
)

object Palette {
    val Background = Color(0xFF1A1820)
    val Surface = Color(0xFF24212C)
    val SurfaceHigh = Color(0xFF2E2A38)
    val Accent = Color(0xFFF9B98A)
    val OnAccent = Color(0xFF2A1A10)
    val Text = Color(0xFFF4F1F8)
    val SubText = Color(0xFFA9A3B5)
}

private val Scheme = darkColorScheme(
    primary = Palette.Accent,
    onPrimary = Palette.OnAccent,
    secondary = Color(0xFFB9A7F5),
    background = Palette.Background,
    onBackground = Palette.Text,
    surface = Palette.Surface,
    onSurface = Palette.Text,
    surfaceVariant = Palette.SurfaceHigh,
    onSurfaceVariant = Palette.SubText,
    surfaceContainer = Palette.Surface,
    surfaceContainerHigh = Palette.SurfaceHigh,
    outline = Color(0xFF4A4556),
)

fun badbodaTypography(): Typography = Typography().withFont()

private fun Typography.withFont(): Typography {
    fun TextStyle.f() = copy(fontFamily = BadbodaFont)
    return Typography(
        displayLarge = displayLarge.f(), displayMedium = displayMedium.f(), displaySmall = displaySmall.f(),
        headlineLarge = headlineLarge.f(), headlineMedium = headlineMedium.f(), headlineSmall = headlineSmall.f(),
        titleLarge = titleLarge.f(), titleMedium = titleMedium.f(), titleSmall = titleSmall.f(),
        bodyLarge = bodyLarge.f(), bodyMedium = bodyMedium.f(), bodySmall = bodySmall.f(),
        labelLarge = labelLarge.f(), labelMedium = labelMedium.f(), labelSmall = labelSmall.f(),
    )
}

@Composable
fun BadbodaTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Scheme, typography = Typography().withFont()) {
        com.melaik.badboda.core.ui.FocusLocals(content)
    }
}

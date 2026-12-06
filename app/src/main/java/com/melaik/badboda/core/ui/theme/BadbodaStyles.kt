package com.melaik.badboda.core.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import com.melaik.badboda.core.model.BadbodaThemeStyle

/**
 * Everything a Badboda theme changes besides the Material color scheme:
 * glossy icon colors and the folder colors.
 */
/** How icons and shortcut tiles are drawn in a theme. */
enum class BadbodaIconStyle {
    /** Soft tinted circle, colored icon (most themes). */
    TINTED,

    /** Embossed / neumorphic (Ember). */
    RAISED,

    /** Rounded-square card with a thin outline and a colored line icon (Calm). */
    SQUIRCLE,

    /** Rounded square filled with a bright gradient and a white icon (Teal). */
    GRADIENT,

    /** Frosted glass: see-through white with a bright edge (Glass). */
    GLASS,

    /** Soft dark rounded tiles with pastel icons (Twilight). */
    SOFT_TILE,

    /** Thin white ring with a white icon (Sunset). */
    OUTLINE_CIRCLE,

    /** Solid white circle with a dark icon (Dunes). */
    CUTOUT,

    /** Light neumorphic squircle: raised, same color as the page, colorful icon (Soft). */
    NEUMORPH,

    /** Pastel tinted rounded square with a deeper icon, on white (Breeze). */
    PASTEL_SQUARE,
}

/** Shape used for album artwork in a theme. */
enum class BadbodaArtShape {
    /** Keep each screen's own shape. */
    DEFAULT,

    /** Rounded card whose top middle rises like a tab (Twilight). */
    TAB,

    /** Tall arch window: round top, square bottom (Sunset). */
    ARCH,

    /** Card with a wavy dune-like bottom edge (Dunes). */
    WAVE,

    /** Soft rounded square, like a pillow (Soft). */
    SOFT_SQUARE,

    /** Tall capsule: rounded top corners, fully round bottom (Breeze). */
    CAPSULE,
}

@Immutable
data class BadbodaStyleSpec(
    val style: BadbodaThemeStyle,
    val glossyColors: List<Color>,
    val folderBackTop: Color,
    val folderBackBottom: Color,
    val folderFrontTop: Color,
    val folderFrontBottom: Color,
    val iconStyle: BadbodaIconStyle = BadbodaIconStyle.TINTED,
    val artShape: BadbodaArtShape = BadbodaArtShape.DEFAULT,
)

private val SpaceSpec = BadbodaStyleSpec(
    style = BadbodaThemeStyle.SPACE,
    glossyColors = listOf(
        Color(0xFF3D5AFE), Color(0xFFFFB300), Color(0xFF2ECC71), Color(0xFFFF5C8A),
        Color(0xFF00B8F0), Color(0xFFFF8A3D), Color(0xFF8E5CFF),
    ),
    folderBackTop = Color(0xFFFFD54F),
    folderBackBottom = Color(0xFFFFA000),
    folderFrontTop = Color(0xFFFFE27A),
    folderFrontBottom = Color(0xFFFFB300),
)

private val CandySpec = BadbodaStyleSpec(
    style = BadbodaThemeStyle.CANDY,
    glossyColors = listOf(
        Color(0xFF3DDC84), Color(0xFFFF4B3E), Color(0xFF2D9CFF), Color(0xFFFFC400),
        Color(0xFF2B2F4A), Color(0xFF9B5CFF),
    ),
    folderBackTop = Color(0xFF6FB8FF),
    folderBackBottom = Color(0xFF2D7BFF),
    folderFrontTop = Color(0xFF9BD0FF),
    folderFrontBottom = Color(0xFF3D8BFF),
)

private val SunnySpec = BadbodaStyleSpec(
    style = BadbodaThemeStyle.SUNNY,
    glossyColors = listOf(
        Color(0xFF262626), Color(0xFF43A047), Color(0xFF8D5A2B), Color(0xFFFF7A00),
        Color(0xFFE53935),
    ),
    folderBackTop = Color(0xFF4A4A4A),
    folderBackBottom = Color(0xFF151515),
    folderFrontTop = Color(0xFF5A5A5A),
    folderFrontBottom = Color(0xFF1E1E1E),
)

private val ArcadeSpec = BadbodaStyleSpec(
    style = BadbodaThemeStyle.ARCADE,
    glossyColors = listOf(
        Color(0xFF4A7DFF), Color(0xFFFF5A6E), Color(0xFF9C7BFF), Color(0xFFFF7EB6),
        Color(0xFFFFC53D), Color(0xFF22C997),
    ),
    folderBackTop = Color(0xFF6C8CFF),
    folderBackBottom = Color(0xFF3550C8),
    folderFrontTop = Color(0xFF8FA8FF),
    folderFrontBottom = Color(0xFF4A66E0),
)

private val CinemaSpec = BadbodaStyleSpec(
    style = BadbodaThemeStyle.CINEMA,
    glossyColors = listOf(
        Color(0xFFF7A26B), Color(0xFFFF6B6B), Color(0xFF6E6E6E), Color(0xFFE8B04B),
        Color(0xFF4FC3B5),
    ),
    folderBackTop = Color(0xFFFFC9A0),
    folderBackBottom = Color(0xFFE88848),
    folderFrontTop = Color(0xFFFFD9BC),
    folderFrontBottom = Color(0xFFF29A5E),
)

private val PastelSpec = BadbodaStyleSpec(
    style = BadbodaThemeStyle.PASTEL,
    glossyColors = listOf(
        Color(0xFF7FAE9F), Color(0xFFF08A6C), Color(0xFFF2C14E), Color(0xFF8AA9D6),
        Color(0xFFEFA2B7), Color(0xFFB8A4D9),
    ),
    folderBackTop = Color(0xFFFFD7B8),
    folderBackBottom = Color(0xFFF4A988),
    folderFrontTop = Color(0xFFFFE6D1),
    folderFrontBottom = Color(0xFFF6B597),
)

private val MinimalLightSpec = BadbodaStyleSpec(
    style = BadbodaThemeStyle.MINIMAL_LIGHT,
    glossyColors = listOf(Color(0xFF111111), Color(0xFF3A3A3A), Color(0xFF2F6BFF), Color(0xFF6B6B6B)),
    folderBackTop = Color(0xFFE4E4E7),
    folderBackBottom = Color(0xFFC9C9CF),
    folderFrontTop = Color(0xFFF4F4F5),
    folderFrontBottom = Color(0xFFDADADF),
)

private val MinimalDarkSpec = BadbodaStyleSpec(
    style = BadbodaThemeStyle.MINIMAL_DARK,
    glossyColors = listOf(Color(0xFF2A2A2D), Color(0xFF3F3F46), Color(0xFF2F6BFF), Color(0xFF52525B)),
    folderBackTop = Color(0xFF3F3F46),
    folderBackBottom = Color(0xFF27272A),
    folderFrontTop = Color(0xFF52525B),
    folderFrontBottom = Color(0xFF323238),
)

private val MidnightSpec = BadbodaStyleSpec(
    style = BadbodaThemeStyle.MIDNIGHT,
    glossyColors = listOf(
        Color(0xFF4F7CFF), Color(0xFF6E8BFF), Color(0xFF8A6CFF), Color(0xFF3FB6FF), Color(0xFF5468A8),
    ),
    folderBackTop = Color(0xFF6E8BFF),
    folderBackBottom = Color(0xFF3550C8),
    folderFrontTop = Color(0xFF8FA6FF),
    folderFrontBottom = Color(0xFF4A66E0),
)

private val NeonSpec = BadbodaStyleSpec(
    style = BadbodaThemeStyle.NEON,
    glossyColors = listOf(
        Color(0xFF8E5CFF), Color(0xFF3B8CFF), Color(0xFFFF4FA3), Color(0xFFFF8A3D),
        Color(0xFF7ED957), Color(0xFFB44CFF),
    ),
    folderBackTop = Color(0xFFB08CFF),
    folderBackBottom = Color(0xFF7246FF),
    folderFrontTop = Color(0xFFC6A8FF),
    folderFrontBottom = Color(0xFF8457FF),
)

private val LimeSpec = BadbodaStyleSpec(
    style = BadbodaThemeStyle.LIME,
    glossyColors = listOf(
        Color(0xFFC8F04A), Color(0xFFB98CFF), Color(0xFFFF8FB1), Color(0xFFFFB27A), Color(0xFF7FD4FF),
    ),
    folderBackTop = Color(0xFF3A3A40),
    folderBackBottom = Color(0xFF2A2A2F),
    folderFrontTop = Color(0xFFC8F04A),
    folderFrontBottom = Color(0xFFB2DA34),
)

private val EmberSpec = BadbodaStyleSpec(
    style = BadbodaThemeStyle.EMBER,
    glossyColors = listOf(
        Color(0xFFFF5A1F), Color(0xFFFFA62B), Color(0xFF9AA0A6), Color(0xFFFF7A59), Color(0xFFE0B25B),
        Color(0xFF7D838B),
    ),
    folderBackTop = Color(0xFF3B3E43),
    folderBackBottom = Color(0xFF33363B),
    folderFrontTop = Color(0xFF45484E),
    folderFrontBottom = Color(0xFF3E4146),
    iconStyle = BadbodaIconStyle.RAISED,
)

private val CalmSpec = BadbodaStyleSpec(
    style = BadbodaThemeStyle.CALM,
    glossyColors = listOf(
        Color(0xFF2F4A3A), Color(0xFF6B8F71), Color(0xFFB98B5E), Color(0xFFD98B5F), Color(0xFF7E8F4E),
        Color(0xFF4F6D7A),
    ),
    folderBackTop = Color(0xFFB9C7B0),
    folderBackBottom = Color(0xFF9FB196),
    folderFrontTop = Color(0xFFDCE4D3),
    folderFrontBottom = Color(0xFFC9D5BE),
    iconStyle = BadbodaIconStyle.SQUIRCLE,
)

private val TealSpec = BadbodaStyleSpec(
    style = BadbodaThemeStyle.TEAL,
    glossyColors = listOf(
        Color(0xFFE5677F), Color(0xFF2FB3A3), Color(0xFF8E6BE0), Color(0xFFE8834A), Color(0xFF4BA3E3),
        Color(0xFFD9A23A),
    ),
    folderBackTop = Color(0xFF2A5C62),
    folderBackBottom = Color(0xFF1E4A50),
    folderFrontTop = Color(0xFFE8834A),
    folderFrontBottom = Color(0xFFD5703A),
    iconStyle = BadbodaIconStyle.GRADIENT,
)

private val GlassSpec = BadbodaStyleSpec(
    style = BadbodaThemeStyle.GLASS,
    glossyColors = listOf(
        Color(0xFFF2C14E), Color(0xFF8DB8E8), Color(0xFF5FD3A0), Color(0xFFE98AA8), Color(0xFFB9A4F0),
        Color(0xFF7FD6E8),
    ),
    folderBackTop = Color(0xFF5B7FAA),
    folderBackBottom = Color(0xFF4A6E99),
    folderFrontTop = Color(0xFF9CC2EC),
    folderFrontBottom = Color(0xFF86B0DE),
    iconStyle = BadbodaIconStyle.GLASS,
)

private val TwilightSpec = BadbodaStyleSpec(
    style = BadbodaThemeStyle.TWILIGHT,
    glossyColors = listOf(
        Color(0xFFFFE08A), Color(0xFF8E8FC8), Color(0xFF5FE3C0), Color(0xFFC9A7C9), Color(0xFFF4A6A0),
        Color(0xFF9FC6F0),
    ),
    folderBackTop = Color(0xFF6E6FA8),
    folderBackBottom = Color(0xFF5E5F96),
    folderFrontTop = Color(0xFFB6A3D6),
    folderFrontBottom = Color(0xFFA391C9),
    iconStyle = BadbodaIconStyle.SOFT_TILE,
    artShape = BadbodaArtShape.TAB,
)

private val SunsetSpec = BadbodaStyleSpec(
    style = BadbodaThemeStyle.SUNSET,
    glossyColors = listOf(
        Color(0xFFFFB37A), Color(0xFFFF7A45), Color(0xFFFFD9B8), Color(0xFFE0642C), Color(0xFFF5A962),
    ),
    folderBackTop = Color(0xFFB0441C),
    folderBackBottom = Color(0xFF9A3A17),
    folderFrontTop = Color(0xFFFFB37A),
    folderFrontBottom = Color(0xFFF59A5E),
    iconStyle = BadbodaIconStyle.OUTLINE_CIRCLE,
    artShape = BadbodaArtShape.ARCH,
)

private val DunesSpec = BadbodaStyleSpec(
    style = BadbodaThemeStyle.DUNES,
    glossyColors = listOf(
        Color(0xFFC9A27E), Color(0xFF7FA7C9), Color(0xFFA3B18A), Color(0xFFD4B483), Color(0xFF8F8FA3),
    ),
    folderBackTop = Color(0xFF6E5444),
    folderBackBottom = Color(0xFF5C4537),
    folderFrontTop = Color(0xFFC9A27E),
    folderFrontBottom = Color(0xFFB58D69),
    iconStyle = BadbodaIconStyle.CUTOUT,
    artShape = BadbodaArtShape.WAVE,
)

private val SoftSpec = BadbodaStyleSpec(
    style = BadbodaThemeStyle.SOFT,
    glossyColors = listOf(
        Color(0xFF3D6BF0), Color(0xFF8E7CF7), Color(0xFFF2836B), Color(0xFF34C3A0), Color(0xFFF2B33D),
        Color(0xFFE86FB0),
    ),
    folderBackTop = Color(0xFFC9D3EA),
    folderBackBottom = Color(0xFFB8C4E2),
    folderFrontTop = Color(0xFFEFF3FB),
    folderFrontBottom = Color(0xFFDDE4F3),
    iconStyle = BadbodaIconStyle.NEUMORPH,
    artShape = BadbodaArtShape.SOFT_SQUARE,
)

private val BreezeSpec = BadbodaStyleSpec(
    style = BadbodaThemeStyle.BREEZE,
    glossyColors = listOf(
        Color(0xFF5FB3C8), Color(0xFFE9A27C), Color(0xFF7FB7A4), Color(0xFFA99BDB), Color(0xFFF0BE5E),
        Color(0xFF6FA8DC),
    ),
    folderBackTop = Color(0xFF9ED3DF),
    folderBackBottom = Color(0xFF86C6D4),
    folderFrontTop = Color(0xFFD5EEF3),
    folderFrontBottom = Color(0xFFBFE3EB),
    iconStyle = BadbodaIconStyle.PASTEL_SQUARE,
    artShape = BadbodaArtShape.CAPSULE,
)

private val PurpleSpec = BadbodaStyleSpec(
    style = BadbodaThemeStyle.PURPLE,
    glossyColors = listOf(
        Color(0xFFC9B8FF), Color(0xFF8F7CFF), Color(0xFFFF9FD2), Color(0xFF7FD3FF), Color(0xFFFFD27F),
        Color(0xFF9FF0C8),
    ),
    folderBackTop = Color(0xFF5A4596),
    folderBackBottom = Color(0xFF4A3884),
    folderFrontTop = Color(0xFFC9B8FF),
    folderFrontBottom = Color(0xFFB3A0F5),
    iconStyle = BadbodaIconStyle.SOFT_TILE,
)

fun BadbodaThemeStyle.spec(): BadbodaStyleSpec = when (this) {
    BadbodaThemeStyle.PURPLE -> PurpleSpec
    BadbodaThemeStyle.SOFT -> SoftSpec
    BadbodaThemeStyle.BREEZE -> BreezeSpec
    BadbodaThemeStyle.TWILIGHT -> TwilightSpec
    BadbodaThemeStyle.SUNSET -> SunsetSpec
    BadbodaThemeStyle.DUNES -> DunesSpec
    BadbodaThemeStyle.CALM -> CalmSpec
    BadbodaThemeStyle.TEAL -> TealSpec
    BadbodaThemeStyle.GLASS -> GlassSpec
    BadbodaThemeStyle.EMBER -> EmberSpec
    BadbodaThemeStyle.LIME -> LimeSpec
    BadbodaThemeStyle.MIDNIGHT -> MidnightSpec
    BadbodaThemeStyle.NEON -> NeonSpec
    BadbodaThemeStyle.MINIMAL_LIGHT -> MinimalLightSpec
    BadbodaThemeStyle.MINIMAL_DARK -> MinimalDarkSpec
    BadbodaThemeStyle.SPACE -> SpaceSpec
    BadbodaThemeStyle.CANDY -> CandySpec
    BadbodaThemeStyle.SUNNY -> SunnySpec
    BadbodaThemeStyle.ARCADE -> ArcadeSpec
    BadbodaThemeStyle.CINEMA -> CinemaSpec
    BadbodaThemeStyle.PASTEL -> PastelSpec
}

/** The style in use, for components (glossy icons, folders) that adapt to it. */
val LocalBadbodaStyle = staticCompositionLocalOf { SpaceSpec }

/**
 * Whether this style is dark. Space follows the user's dark mode setting,
 * every other style has a fixed look.
 */
fun BadbodaThemeStyle.isDark(darkModeSetting: Boolean): Boolean = when (this) {
    BadbodaThemeStyle.SPACE -> darkModeSetting
    BadbodaThemeStyle.CANDY -> false
    BadbodaThemeStyle.SUNNY -> false
    BadbodaThemeStyle.ARCADE -> true
    BadbodaThemeStyle.CINEMA -> true
    BadbodaThemeStyle.PASTEL -> false
    BadbodaThemeStyle.MINIMAL_LIGHT -> false
    BadbodaThemeStyle.MINIMAL_DARK -> true
    BadbodaThemeStyle.MIDNIGHT -> true
    BadbodaThemeStyle.NEON -> true
    BadbodaThemeStyle.LIME -> true
    BadbodaThemeStyle.EMBER -> true
    BadbodaThemeStyle.CALM -> false
    BadbodaThemeStyle.TEAL -> true
    BadbodaThemeStyle.GLASS -> true
    BadbodaThemeStyle.TWILIGHT -> true
    BadbodaThemeStyle.SUNSET -> true
    BadbodaThemeStyle.DUNES -> true
    BadbodaThemeStyle.SOFT -> false
    BadbodaThemeStyle.BREEZE -> false
    BadbodaThemeStyle.PURPLE -> true
}

/** Builds a full Material scheme from a small set of colors. */
private fun badbodaScheme(
    dark: Boolean,
    primary: Color,
    onPrimary: Color,
    primaryContainer: Color,
    onPrimaryContainer: Color,
    secondary: Color,
    onSecondary: Color,
    tertiary: Color,
    onTertiary: Color,
    background: Color,
    card: Color,
    cardHigh: Color,
    text: Color,
    subText: Color,
    outline: Color,
): ColorScheme {
    val secondaryContainer = lerp(secondary, card, 0.55f)
    val tertiaryContainer = lerp(tertiary, card, 0.55f)
    return if (dark) {
        darkColorScheme(
            primary = primary, onPrimary = onPrimary,
            primaryContainer = primaryContainer, onPrimaryContainer = onPrimaryContainer,
            inversePrimary = primary,
            secondary = secondary, onSecondary = onSecondary,
            secondaryContainer = secondaryContainer, onSecondaryContainer = text,
            tertiary = tertiary, onTertiary = onTertiary,
            tertiaryContainer = tertiaryContainer, onTertiaryContainer = text,
            background = background, onBackground = text,
            surface = background, onSurface = text,
            surfaceVariant = cardHigh, onSurfaceVariant = subText,
            surfaceTint = primary,
            inverseSurface = text, inverseOnSurface = background,
            outline = outline, outlineVariant = lerp(outline, background, 0.5f),
            surfaceDim = background, surfaceBright = card,
            surfaceContainerLowest = lerp(card, background, 0.5f),
            surfaceContainerLow = card,
            surfaceContainer = card,
            surfaceContainerHigh = cardHigh,
            surfaceContainerHighest = lerp(cardHigh, text, 0.08f),
        )
    } else {
        lightColorScheme(
            primary = primary, onPrimary = onPrimary,
            primaryContainer = primaryContainer, onPrimaryContainer = onPrimaryContainer,
            inversePrimary = primary,
            secondary = secondary, onSecondary = onSecondary,
            secondaryContainer = secondaryContainer, onSecondaryContainer = text,
            tertiary = tertiary, onTertiary = onTertiary,
            tertiaryContainer = tertiaryContainer, onTertiaryContainer = text,
            background = background, onBackground = text,
            surface = background, onSurface = text,
            surfaceVariant = cardHigh, onSurfaceVariant = subText,
            surfaceTint = primary,
            inverseSurface = text, inverseOnSurface = background,
            outline = outline, outlineVariant = lerp(outline, background, 0.5f),
            surfaceDim = lerp(background, text, 0.06f), surfaceBright = card,
            surfaceContainerLowest = card,
            surfaceContainerLow = card,
            surfaceContainer = card,
            surfaceContainerHigh = cardHigh,
            surfaceContainerHighest = lerp(cardHigh, text, 0.05f),
        )
    }
}

/** Color scheme for every style except SPACE (which uses Color.kt). */
fun BadbodaThemeStyle.colorScheme(): ColorScheme? = when (this) {
    BadbodaThemeStyle.SPACE -> null

    // Oculus-like store: white, navy, candy cards
    BadbodaThemeStyle.CANDY -> badbodaScheme(
        dark = false,
        primary = Color(0xFF1F2235), onPrimary = Color.White,
        primaryContainer = Color(0xFFFFD23F), onPrimaryContainer = Color(0xFF1F2235),
        secondary = Color(0xFFFF3B3B), onSecondary = Color.White,
        tertiary = Color(0xFF2ECC71), onTertiary = Color.White,
        background = Color(0xFFF2F3F7), card = Color(0xFFFFFFFF), cardHigh = Color(0xFFE9EBF2),
        text = Color(0xFF1F2235), subText = Color(0xFF6B6F85), outline = Color(0xFFB9BDCC),
    )

    // Hoppers-like: sunny yellow with black chips
    BadbodaThemeStyle.SUNNY -> badbodaScheme(
        dark = false,
        primary = Color(0xFF1A1A1A), onPrimary = Color(0xFFFFC629),
        primaryContainer = Color(0xFF1A1A1A), onPrimaryContainer = Color.White,
        secondary = Color(0xFF2E7D32), onSecondary = Color.White,
        tertiary = Color(0xFF8D5A2B), onTertiary = Color.White,
        background = Color(0xFFFFC629), card = Color(0xFFFFE27D), cardHigh = Color(0xFFFFD54F),
        text = Color(0xFF1A1A1A), subText = Color(0xFF574300), outline = Color(0xFF8A6A00),
    )

    // Gaming dashboard: navy + neon
    BadbodaThemeStyle.ARCADE -> badbodaScheme(
        dark = true,
        primary = Color(0xFF2EE6A8), onPrimary = Color(0xFF0E2A22),
        primaryContainer = Color(0xFF3A5BD9), onPrimaryContainer = Color.White,
        secondary = Color(0xFFFF6FA5), onSecondary = Color(0xFF3A0A1E),
        tertiary = Color(0xFFFFC53D), onTertiary = Color(0xFF3A2A00),
        background = Color(0xFF223061), card = Color(0xFF2C3C72), cardHigh = Color(0xFF384A85),
        text = Color(0xFFEAF0FF), subText = Color(0xFF9FB0D9), outline = Color(0xFF5A6BA0),
    )

    // Video status app: charcoal + peach
    BadbodaThemeStyle.CINEMA -> badbodaScheme(
        dark = true,
        primary = Color(0xFFF9B98A), onPrimary = Color(0xFF3A2210),
        primaryContainer = Color(0xFFF9B98A), onPrimaryContainer = Color(0xFF3A2210),
        secondary = Color(0xFFFF6B6B), onSecondary = Color.White,
        tertiary = Color(0xFFFFD3B0), onTertiary = Color(0xFF3A2210),
        background = Color(0xFF2A2A2A), card = Color(0xFF383838), cardHigh = Color(0xFF444444),
        text = Color(0xFFF2F2F2), subText = Color(0xFFA8A8A8), outline = Color(0xFF5C5C5C),
    )

    // Car-dashboard music player: deep navy with a soft blue accent
    BadbodaThemeStyle.MIDNIGHT -> badbodaScheme(
        dark = true,
        primary = Color(0xFF4F7CFF), onPrimary = Color.White,
        primaryContainer = Color(0xFF22305E), onPrimaryContainer = Color(0xFFE4EAFF),
        secondary = Color(0xFF8FA6FF), onSecondary = Color(0xFF0E1530),
        tertiary = Color(0xFF6E8BFF), onTertiary = Color.White,
        background = Color(0xFF0E1428), card = Color(0xFF18213D), cardHigh = Color(0xFF212C4D),
        text = Color(0xFFEEF1FF), subText = Color(0xFF8E98BD), outline = Color(0xFF33406A),
    )

    // Neon party: deep indigo, purple cards, lime action buttons
    BadbodaThemeStyle.NEON -> badbodaScheme(
        dark = true,
        primary = Color(0xFF9CFF3C), onPrimary = Color(0xFF142400),
        primaryContainer = Color(0xFF6B4DFF), onPrimaryContainer = Color.White,
        secondary = Color(0xFF8E5CFF), onSecondary = Color.White,
        tertiary = Color(0xFFFF4FA3), onTertiary = Color.White,
        background = Color(0xFF17123F), card = Color(0xFF231C5A), cardHigh = Color(0xFF2E2570),
        text = Color(0xFFF3F0FF), subText = Color(0xFFA9A2D6), outline = Color(0xFF4A3F96),
    )

    // Sleek music app: black, flat dark circles, lime accent
    BadbodaThemeStyle.LIME -> badbodaScheme(
        dark = true,
        primary = Color(0xFFC8F04A), onPrimary = Color(0xFF141A00),
        primaryContainer = Color(0xFF2A2A2F), onPrimaryContainer = Color(0xFFF5F5F7),
        secondary = Color(0xFFB98CFF), onSecondary = Color(0xFF1C0F33),
        tertiary = Color(0xFFFF8FB1), onTertiary = Color(0xFF33101C),
        background = Color(0xFF0D0D0F), card = Color(0xFF19191C), cardHigh = Color(0xFF242428),
        text = Color(0xFFF5F5F7), subText = Color(0xFF8E8E96), outline = Color(0xFF34343A),
    )

    // Twilight trail: slate, lavender cards, moon-yellow accent
    BadbodaThemeStyle.TWILIGHT -> badbodaScheme(
        dark = true,
        primary = Color(0xFFFFE08A), onPrimary = Color(0xFF2B2A1E),
        primaryContainer = Color(0xFF8E8FC8), onPrimaryContainer = Color(0xFF1F1E33),
        secondary = Color(0xFF5FE3C0), onSecondary = Color(0xFF0D2E26),
        tertiary = Color(0xFFC9A7C9), onTertiary = Color(0xFF2A1A2A),
        background = Color(0xFF3A3D45), card = Color(0xFF464A53), cardHigh = Color(0xFF50545E),
        text = Color(0xFFF1F1F4), subText = Color(0xFFA7AAB5), outline = Color(0xFF5B5F69),
    )

    // Sunset glow: deep orange with warm white buttons
    BadbodaThemeStyle.SUNSET -> badbodaScheme(
        dark = true,
        primary = Color(0xFFFFF3E8), onPrimary = Color(0xFF7A2A10),
        primaryContainer = Color(0xFFE0642C), onPrimaryContainer = Color.White,
        secondary = Color(0xFFFFB37A), onSecondary = Color(0xFF4A1A06),
        tertiary = Color(0xFFFF7A45), onTertiary = Color.White,
        background = Color(0xFF8E2F12), card = Color(0xFF9C3A17), cardHigh = Color(0xFFB04620),
        text = Color(0xFFFFF5EE), subText = Color(0xFFF8C7AE), outline = Color(0xFFC86A44),
    )

    // Desert dunes: near-black with sand and dusk blue
    BadbodaThemeStyle.DUNES -> badbodaScheme(
        dark = true,
        primary = Color(0xFFFFFFFF), onPrimary = Color(0xFF1C1C1E),
        primaryContainer = Color(0xFF3A3A3C), onPrimaryContainer = Color(0xFFF5F5F7),
        secondary = Color(0xFFC9A27E), onSecondary = Color(0xFF2A1C10),
        tertiary = Color(0xFF7FA7C9), onTertiary = Color(0xFF0E1E2C),
        background = Color(0xFF1C1C1E), card = Color(0xFF2A2A2C), cardHigh = Color(0xFF343436),
        text = Color(0xFFF5F5F7), subText = Color(0xFF9A9AA0), outline = Color(0xFF48484A),
    )

    // neumorphic: everything the same soft color, shapes float with light/dark shadows
    BadbodaThemeStyle.SOFT -> badbodaScheme(
        dark = false,
        primary = Color(0xFF3D6BF0), onPrimary = Color.White,
        primaryContainer = Color(0xFFDCE4FB), onPrimaryContainer = Color(0xFF1C2E66),
        secondary = Color(0xFFF2A65A), onSecondary = Color.White,
        tertiary = Color(0xFF8E7CF7), onTertiary = Color.White,
        background = Color(0xFFE9EDF5), card = Color(0xFFEEF1F7), cardHigh = Color(0xFFE3E8F1),
        text = Color(0xFF3A4256), subText = Color(0xFF8A93A8), outline = Color(0xFFD3DAE7),
    )

    // white with sky-teal and a warm peach accent
    // Badboda IPTV look: deep purple night, see-through lavender cards, lavender accent
    BadbodaThemeStyle.PURPLE -> badbodaScheme(
        dark = true,
        primary = Color(0xFFC9B8FF), onPrimary = Color(0xFF241550),
        primaryContainer = Color(0xFFE8DFFF), onPrimaryContainer = Color(0xFF241550),
        secondary = Color(0xFF9C8CFF), onSecondary = Color(0xFF16102E),
        tertiary = Color(0xFFFF9FD2), onTertiary = Color(0xFF3A0F2A),
        background = Color(0xFF261C42), card = Color(0xFF34295C), cardHigh = Color(0xFF41346C),
        text = Color(0xFFF5F1FF), subText = Color(0xFFB4A9D8), outline = Color(0xFF5D5091),
    )

    BadbodaThemeStyle.BREEZE -> badbodaScheme(
        dark = false,
        primary = Color(0xFFE9A27C), onPrimary = Color.White,
        primaryContainer = Color(0xFFDDF1F5), onPrimaryContainer = Color(0xFF1F4D58),
        secondary = Color(0xFF5FB3C8), onSecondary = Color.White,
        tertiary = Color(0xFF7FB7A4), onTertiary = Color.White,
        background = Color(0xFFFBFCFD), card = Color(0xFFFFFFFF), cardHigh = Color(0xFFF1F6F8),
        text = Color(0xFF2B2F3A), subText = Color(0xFF9AA3AE), outline = Color(0xFFE3EAEE),
    )

    // Calm wellness: cream + forest green
    BadbodaThemeStyle.CALM -> badbodaScheme(
        dark = false,
        primary = Color(0xFF2F4A3A), onPrimary = Color(0xFFF6F1E8),
        primaryContainer = Color(0xFFDDE5D8), onPrimaryContainer = Color(0xFF1E2F25),
        secondary = Color(0xFFB98B5E), onSecondary = Color.White,
        tertiary = Color(0xFFD98B5F), onTertiary = Color.White,
        background = Color(0xFFF4EFE6), card = Color(0xFFFBF8F2), cardHigh = Color(0xFFEEE7DB),
        text = Color(0xFF22302A), subText = Color(0xFF6E746C), outline = Color(0xFFCFC6B8),
    )

    // Dark teal music: mint accent, orange glow
    BadbodaThemeStyle.TEAL -> badbodaScheme(
        dark = true,
        primary = Color(0xFF8FD6CB), onPrimary = Color(0xFF0B2A2E),
        primaryContainer = Color(0xFF1E4A50), onPrimaryContainer = Color(0xFFE6F4F2),
        secondary = Color(0xFFE8834A), onSecondary = Color.White,
        tertiary = Color(0xFFE5677F), onTertiary = Color.White,
        background = Color(0xFF0F2A30), card = Color(0xFF16363C), cardHigh = Color(0xFF1D4248),
        text = Color(0xFFEAF4F3), subText = Color(0xFF8FB0AD), outline = Color(0xFF2F575C),
    )

    // Blue glass: frosted cards on a deep blue sky, yellow action color
    BadbodaThemeStyle.GLASS -> badbodaScheme(
        dark = true,
        primary = Color(0xFFF2C14E), onPrimary = Color(0xFF2A1E00),
        primaryContainer = Color(0xFF3A5D86), onPrimaryContainer = Color.White,
        secondary = Color(0xFF8DB8E8), onSecondary = Color(0xFF0E2238),
        tertiary = Color(0xFF5FD3A0), onTertiary = Color(0xFF00301C),
        background = Color(0xFF23436A), card = Color(0xFF2E5079), cardHigh = Color(0xFF375B85),
        text = Color(0xFFF2F6FB), subText = Color(0xFFA9BCD3), outline = Color(0xFF4F6F96),
    )

    // Neumorphic dark grey with orange accent
    BadbodaThemeStyle.EMBER -> badbodaScheme(
        dark = true,
        primary = Color(0xFFFF5A1F), onPrimary = Color.White,
        primaryContainer = Color(0xFF3A3D42), onPrimaryContainer = Color(0xFFE6E7E9),
        secondary = Color(0xFFFFA62B), onSecondary = Color(0xFF2A1800),
        tertiary = Color(0xFFFF7A59), onTertiary = Color.White,
        background = Color(0xFF2B2D31), card = Color(0xFF2E3034), cardHigh = Color(0xFF33363A),
        text = Color(0xFFE6E7E9), subText = Color(0xFF8C9097), outline = Color(0xFF41444A),
    )

    // Minimal light: white, black, a single blue accent
    BadbodaThemeStyle.MINIMAL_LIGHT -> badbodaScheme(
        dark = false,
        primary = Color(0xFF111111), onPrimary = Color.White,
        primaryContainer = Color(0xFFF1F1F3), onPrimaryContainer = Color(0xFF111111),
        secondary = Color(0xFF2F6BFF), onSecondary = Color.White,
        tertiary = Color(0xFF6B6B6B), onTertiary = Color.White,
        background = Color(0xFFFFFFFF), card = Color(0xFFF6F6F7), cardHigh = Color(0xFFEDEDEF),
        text = Color(0xFF111111), subText = Color(0xFF71717A), outline = Color(0xFFD4D4D8),
    )

    // Minimal dark: near-black, white, a single blue accent
    BadbodaThemeStyle.MINIMAL_DARK -> badbodaScheme(
        dark = true,
        primary = Color(0xFFF4F4F5), onPrimary = Color(0xFF0A0A0B),
        primaryContainer = Color(0xFF1F1F22), onPrimaryContainer = Color(0xFFF4F4F5),
        secondary = Color(0xFF5B8CFF), onSecondary = Color.White,
        tertiary = Color(0xFFA1A1AA), onTertiary = Color(0xFF0A0A0B),
        background = Color(0xFF0A0A0B), card = Color(0xFF161618), cardHigh = Color(0xFF202023),
        text = Color(0xFFF4F4F5), subText = Color(0xFFA1A1AA), outline = Color(0xFF3F3F46),
    )

    // Cozy music dashboard: cream, sage, peach
    BadbodaThemeStyle.PASTEL -> badbodaScheme(
        dark = false,
        primary = Color(0xFFEE8466), onPrimary = Color.White,
        primaryContainer = Color(0xFFFAD6C8), onPrimaryContainer = Color(0xFF5A2A1C),
        secondary = Color(0xFF7FAE9F), onSecondary = Color.White,
        tertiary = Color(0xFFE9B23C), onTertiary = Color(0xFF3D2C00),
        background = Color(0xFFF7EEE3), card = Color(0xFFFFF9F2), cardHigh = Color(0xFFF1E4D6),
        text = Color(0xFF3D3A36), subText = Color(0xFF7D756C), outline = Color(0xFFCDBFAE),
    )
}

package com.melaik.badboda.core.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.melaik.badboda.core.model.BadbodaThemeStyle
import com.melaik.badboda.R

/** Localized display name of a Badboda theme style. */
@Composable
fun BadbodaThemeStyle.displayName(): String = stringResource(
    id = when (this) {
        BadbodaThemeStyle.SPACE -> R.string.badboda_theme_space
        BadbodaThemeStyle.CANDY -> R.string.badboda_theme_candy
        BadbodaThemeStyle.SUNNY -> R.string.badboda_theme_sunny
        BadbodaThemeStyle.ARCADE -> R.string.badboda_theme_arcade
        BadbodaThemeStyle.CINEMA -> R.string.badboda_theme_cinema
        BadbodaThemeStyle.PASTEL -> R.string.badboda_theme_pastel
        BadbodaThemeStyle.MINIMAL_LIGHT -> R.string.badboda_theme_minimal_light
        BadbodaThemeStyle.MINIMAL_DARK -> R.string.badboda_theme_minimal_dark
        BadbodaThemeStyle.MIDNIGHT -> R.string.badboda_theme_midnight
        BadbodaThemeStyle.NEON -> R.string.badboda_theme_neon
        BadbodaThemeStyle.LIME -> R.string.badboda_theme_lime
        BadbodaThemeStyle.EMBER -> R.string.badboda_theme_ember
        BadbodaThemeStyle.CALM -> R.string.badboda_theme_calm
        BadbodaThemeStyle.TEAL -> R.string.badboda_theme_teal
        BadbodaThemeStyle.GLASS -> R.string.badboda_theme_glass
        BadbodaThemeStyle.TWILIGHT -> R.string.badboda_theme_twilight
        BadbodaThemeStyle.SUNSET -> R.string.badboda_theme_sunset
        BadbodaThemeStyle.DUNES -> R.string.badboda_theme_dunes
        BadbodaThemeStyle.SOFT -> R.string.badboda_theme_soft
        BadbodaThemeStyle.BREEZE -> R.string.badboda_theme_breeze
        BadbodaThemeStyle.PURPLE -> R.string.badboda_theme_purple
    },
)

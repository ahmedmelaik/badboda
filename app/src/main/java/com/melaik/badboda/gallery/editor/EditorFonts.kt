package com.melaik.badboda.gallery.editor

import android.graphics.Typeface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.resolveAsTypeface
import androidx.compose.ui.text.googlefonts.Font
import androidx.compose.ui.text.googlefonts.GoogleFont
import com.melaik.badboda.R

/** Free Google Fonts for text on photos (downloaded by the phone the first time they're used). */
object EditorFonts {
    private val provider = GoogleFont.Provider(
        providerAuthority = "com.google.android.gms.fonts",
        providerPackage = "com.google.android.gms",
        certificates = R.array.com_google_android_gms_fonts_certs,
    )

    /** "" is the phone's own font. Arabic-friendly fonts first. */
    val names = listOf(
        "", "Cairo", "Tajawal", "Amiri", "Lalezar", "Reem Kufi", "Changa", "El Messiri", "Aref Ruqaa", "Lemonada",
        "Rakkas", "Marhey", "Mada", "Roboto", "Montserrat", "Poppins", "Playfair Display", "Lobster", "Pacifico",
        "Dancing Script", "Bebas Neue", "Oswald", "Caveat", "Permanent Marker", "Anton", "Righteous", "Great Vibes",
        "Shadows Into Light", "Abril Fatface", "Bangers", "Press Start 2P",
    )

    fun family(name: String): FontFamily =
        if (name.isBlank()) FontFamily.Default else FontFamily(Font(googleFont = GoogleFont(name), fontProvider = provider))
}

/** The fonts used in the picture, ready to draw with (each updates once it's downloaded). */
@Composable
fun rememberTypefaces(names: Collection<String>): Map<String, Typeface> {
    val resolver = LocalFontFamilyResolver.current
    val states: List<Pair<String, State<Typeface>>> = names.distinct().map { n ->
        androidx.compose.runtime.key(n) {
            n to androidx.compose.runtime.remember(n) { resolver.resolveAsTypeface(EditorFonts.family(n)) }
        }
    }
    return states.associate { (n, s) -> n to s.value }
}

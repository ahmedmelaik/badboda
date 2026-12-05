package com.melaik.badboda.core.ui.theme

import androidx.compose.foundation.shape.GenericShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Shape
import kotlin.math.min

/** Rounded card whose middle of the top edge rises like a tab (Twilight trail cards). */
val TabArtShape: Shape = GenericShape { size, _ ->
    val w = size.width
    val h = size.height
    val r = min(w, h) * 0.16f
    val dip = h * 0.07f
    moveTo(0f, dip + r)
    quadraticTo(0f, dip, r, dip)
    lineTo(w * 0.28f, dip)
    cubicTo(w * 0.36f, dip, w * 0.36f, 0f, w * 0.44f, 0f)
    lineTo(w * 0.56f, 0f)
    cubicTo(w * 0.64f, 0f, w * 0.64f, dip, w * 0.72f, dip)
    lineTo(w - r, dip)
    quadraticTo(w, dip, w, dip + r)
    lineTo(w, h - r)
    quadraticTo(w, h, w - r, h)
    lineTo(r, h)
    quadraticTo(0f, h, 0f, h - r)
    close()
}

/** Arch window: half-circle top, softly rounded bottom (Sunset meditation). */
val ArchArtShape: Shape = GenericShape { size, _ ->
    val w = size.width
    val h = size.height
    val r = w / 2f
    val bottomR = min(w, h) * 0.08f
    val archTop = 0f
    moveTo(0f, min(r, h))
    arcTo(Rect(0f, archTop, w, archTop + w), 180f, 180f, false)
    lineTo(w, h - bottomR)
    quadraticTo(w, h, w - bottomR, h)
    lineTo(bottomR, h)
    quadraticTo(0f, h, 0f, h - bottomR)
    close()
}

/** Card with a soft dune-wave bottom edge (Desert dunes). */
val WaveArtShape: Shape = GenericShape { size, _ ->
    val w = size.width
    val h = size.height
    val r = min(w, h) * 0.14f
    val wave = h * 0.08f
    moveTo(0f, r)
    quadraticTo(0f, 0f, r, 0f)
    lineTo(w - r, 0f)
    quadraticTo(w, 0f, w, r)
    lineTo(w, h - wave * 2f)
    cubicTo(w * 0.75f, h - wave * 3.2f, w * 0.55f, h, w * 0.3f, h - wave * 0.6f)
    cubicTo(w * 0.15f, h - wave * 1.2f, w * 0.05f, h - wave * 0.4f, 0f, h - wave)
    close()
}

/** Pillow-like rounded square (Soft). */
val SoftSquareArtShape: Shape = androidx.compose.foundation.shape.RoundedCornerShape(percent = 24)

/** Tall capsule: rounded top corners, fully round bottom (Breeze). */
val CapsuleArtShape: Shape = GenericShape { size, _ ->
    val w = size.width
    val h = size.height
    val top = min(w, h) * 0.3f
    val bottomR = w / 2f
    moveTo(0f, top)
    quadraticTo(0f, 0f, top, 0f)
    lineTo(w - top, 0f)
    quadraticTo(w, 0f, w, top)
    lineTo(w, h - bottomR)
    arcTo(Rect(0f, h - w, w, h), 0f, 180f, false)
    close()
}

fun BadbodaArtShape.toShape(): Shape? = when (this) {
    BadbodaArtShape.SOFT_SQUARE -> SoftSquareArtShape
    BadbodaArtShape.CAPSULE -> CapsuleArtShape
    BadbodaArtShape.DEFAULT -> null
    BadbodaArtShape.TAB -> TabArtShape
    BadbodaArtShape.ARCH -> ArchArtShape
    BadbodaArtShape.WAVE -> WaveArtShape
}

/** The current theme's artwork shape, or null to keep the screen's own shape. */
@Composable
@ReadOnlyComposable
fun themedArtShape(): Shape? = LocalBadbodaStyle.current.artShape.toShape()

package com.melaik.badboda.feature.music.stage

import android.os.Build
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

internal fun ease(u: Float): Float {
    val x = u.coerceIn(0f, 1f)
    return x * x * (3 - 2 * x)
}

/** Goes a little past the end and settles back. */
private fun spring(u: Float): Float {
    val x = u.coerceIn(0f, 1f)
    return 1f + 2.70158f * (x - 1f).pow(3) + 1.70158f * (x - 1f).pow(2)
}

private fun bounce(u: Float): Float {
    val x = u.coerceIn(0f, 1f)
    return 1f - (1f - x).pow(2) * kotlin.math.abs(cos(x * 2.5f * PI.toFloat()))
}

/** How words come in. */
enum class LyricIn(val arabic: String, val english: String, val ms: Float) {
    RISE("هادئ", "Calm", 550f),
    FADE("تلاشي", "Fade", 450f),
    LINE("السطر كله", "Whole line", 600f),
    KARAOKE("كاريوكي", "Karaoke", 260f),
    TYPE("آلة كاتبة", "Typewriter", 380f),
    WIPE("كتابة باليد", "Handwriting", 620f),
    POP("قفزة", "Pop", 480f),
    BOUNCE("ارتداد", "Bounce", 800f),
    DROP("سقوط", "Drop", 520f),
    SLIDE("انزلاق", "Slide", 520f),
    ZOOM("من قريب", "Zoom", 560f),
    BLUR("من الضباب", "From blur", 700f),
    FLIP("قلب", "Flip", 620f),
    DOOR("باب", "Door", 620f),
    SPIN("دوران", "Spin", 640f),
    SWING("أرجوحة", "Swing", 900f),
    SCATTER("تجمّع", "Gather", 760f),
    WAVE("موج", "Wave", 500f),
    NEON("نيون", "Neon", 620f),
}

/** How the line leaves. */
enum class LyricOut(val arabic: String, val english: String, val ms: Float) {
    FADE("تلاشي", "Fade", 350f),
    RISE("صعود", "Rise", 420f),
    FALL("سقوط", "Fall", 480f),
    SLIDE("انزلاق", "Slide", 420f),
    ZOOM("تكبير", "Zoom", 420f),
    SHRINK("تصغير", "Shrink", 380f),
    BLUR("إلى الضباب", "Into blur", 520f),
    FLIP("قلب", "Flip", 460f),
    SPIN("دوران", "Spin", 480f),
    SCATTER("تبعثر", "Scatter", 560f),
    WIPE("مسح", "Wipe", 460f),
    CUT("فجأة", "Cut", 1f),
}

/** Words hidden by their edge rather than by fading. */
internal val LyricIn.reveals get() = this == LyricIn.TYPE || this == LyricIn.WIPE

/** The same "random" direction for the same word every time. */
private fun chance(word: Int, salt: Int): Float {
    val x = sin(word * 12.9898f + salt * 78.233f) * 43758.547f
    return (x - kotlin.math.floor(x)) * 2f - 1f
}

/**
 * Poses one word. [since] is the time from its first moment, [left] the time until the line is gone
 * (both in ms), [sinceLine] the time from the start of the whole line.
 */
internal fun GraphicsLayerScope.poseWord(
    enter: LyricIn,
    leave: LyricOut,
    word: Int,
    since: Float,
    sinceLine: Float,
    left: Float,
    rtl: Boolean,
) {
    val side = if (rtl) 1f else -1f
    val u = (if (enter == LyricIn.LINE) sinceLine else since) / enter.ms
    val e = ease(u)
    var a = ease(u * 1.5f)
    var x = 0f
    var y = 0f
    var s = 1f
    var blur = 0f
    cameraDistance = 14f
    when (enter) {
        LyricIn.RISE -> y = 6.dp.toPx() * (1 - e)
        LyricIn.FADE, LyricIn.LINE -> a = e
        LyricIn.KARAOKE -> {
            a = ease(sinceLine / 350f) * (0.34f + 0.66f * e)
            s = 1f + 0.10f * sin((since / 420f).coerceIn(0f, 1f) * PI.toFloat())
        }
        LyricIn.TYPE, LyricIn.WIPE -> a = if (since > 0f) 1f else 0f
        LyricIn.POP -> s = spring(u).coerceAtLeast(0f)
        LyricIn.BOUNCE -> y = -46.dp.toPx() * (1 - bounce(u))
        LyricIn.DROP -> y = -60.dp.toPx() * (1 - e)
        LyricIn.SLIDE -> x = side * 90.dp.toPx() * (1 - ease(u)).pow(1.6f)
        LyricIn.ZOOM -> s = 1f + 1.9f * (1 - e)
        LyricIn.BLUR -> {
            blur = 16.dp.toPx() * (1 - e)
            s = 1f + 0.18f * (1 - e)
        }
        LyricIn.FLIP -> rotationX = 95f * (1 - e)
        LyricIn.DOOR -> rotationY = side * 95f * (1 - e)
        LyricIn.SPIN -> {
            rotationZ = side * -200f * (1 - e)
            s = 0.2f + 0.8f * e
        }
        LyricIn.SWING -> {
            val d = (1 - u.coerceIn(0f, 1f))
            rotationZ = side * 34f * d * d * cos(u * 9f)
            y = -10.dp.toPx() * d
        }
        LyricIn.SCATTER -> {
            x = chance(word, 1) * 190.dp.toPx() * (1 - e)
            y = chance(word, 2) * 150.dp.toPx() * (1 - e)
            rotationZ = chance(word, 3) * 80f * (1 - e)
        }
        LyricIn.WAVE -> y = 5.dp.toPx() * sin(since / 260f - word * 0.5f) + 14.dp.toPx() * (1 - e)
        LyricIn.NEON -> {
            // a tube that flickers before it holds
            val step = (since / 62f).toInt()
            a = if (since <= 0f) 0f else if (u >= 1f) 1f else if (step % 3 == 1 || chance(step, word) > 0.35f) 0.95f else 0.12f
        }
    }
    val v = 1f - (left / leave.ms).coerceIn(0f, 1f)
    if (v > 0f) {
        val g = v * v
        when (leave) {
            LyricOut.CUT -> a *= if (left > 0f) 1f else 0f
            LyricOut.WIPE -> Unit
            else -> a *= 1 - ease(v)
        }
        when (leave) {
            LyricOut.RISE -> y -= 50.dp.toPx() * g
            LyricOut.FALL -> {
                y += 120.dp.toPx() * g
                rotationZ += chance(word, 4) * 30f * g
            }
            LyricOut.SLIDE -> x -= side * 130.dp.toPx() * g
            LyricOut.ZOOM -> s *= 1f + 1.2f * g
            LyricOut.SHRINK -> s *= 1f - 0.95f * g
            LyricOut.BLUR -> blur = maxOf(blur, 18.dp.toPx() * ease(v))
            LyricOut.FLIP -> rotationX -= 95f * ease(v)
            LyricOut.SPIN -> {
                rotationZ += side * 180f * g
                s *= 1f - 0.8f * g
            }
            LyricOut.SCATTER -> {
                x += chance(word, 5) * 220.dp.toPx() * g
                y += chance(word, 6) * 180.dp.toPx() * g
                rotationZ += chance(word, 7) * 90f * g
            }
            else -> Unit
        }
    }
    alpha = a.coerceIn(0f, 1f)
    translationX = x
    translationY = y
    scaleX = s
    scaleY = s
    if (Build.VERSION.SDK_INT >= 31) {
        renderEffect = if (blur > 0.5f && alpha > 0f) BlurEffect(blur, blur, TileMode.Decal) else null
    }
}

/** The part of a word that shows, from its first letter: 0 = nothing, 1 = all of it. */
internal fun shownPart(enter: LyricIn, since: Float): Float =
    if (enter.reveals) (since / enter.ms).coerceIn(0f, 1f) else 1f

/** The part already rubbed out, from the first letter. */
internal fun wipedPart(leave: LyricOut, left: Float): Float =
    if (leave == LyricOut.WIPE) ease(1f - (left / leave.ms).coerceIn(0f, 1f)) else 0f

package com.melaik.badboda.feature.music.stage

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.melaik.badboda.feature.music.LyricLine
import com.melaik.badboda.feature.music.LyricWord
import com.melaik.badboda.feature.music.wordTimings
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.min

/** A word starts to appear slightly before it is sung, so it is readable on time. */
private const val LEAD_MS = 140L
private const val FADE_IN_MS = 400f
private const val RISE_MS = 550f
private const val FADE_OUT_MS = 350f

/** In a long musical break the last line leaves instead of staying on the screen. */
private const val HOLD_MS = 6_000L

private fun ease(u: Float): Float {
    val x = u.coerceIn(0f, 1f)
    return x * x * (3 - 2 * x)
}

/** The line being sung, each word fading in and rising gently as it is sung. */
@Composable
fun StageLyrics(
    lines: List<LyricLine>,
    position: () -> Long,
    style: StageStyle,
    family: FontFamily,
    modifier: Modifier = Modifier,
    /** Shows the whole line at once, to judge the font and colour. */
    preview: Boolean = false,
) {
    val playing by remember(lines) {
        derivedStateOf {
            val p = position() + LEAD_MS
            lines.indexOfLast { it.timeMs <= p }
        }
    }
    val index = if (preview && lines.getOrNull(playing)?.text.isNullOrBlank()) {
        lines.indexOfFirst { it.text.isNotBlank() }
    } else {
        playing
    }
    val line = lines.getOrNull(index) ?: return
    if (line.text.isBlank()) return
    val next = lines.getOrNull(index + 1)?.timeMs
    val words = remember(line, next) { line.wordTimings(next) }
    if (words.isEmpty()) return
    val end = min((next ?: Long.MAX_VALUE) - LEAD_MS, words.last().timeMs + HOLD_MS)
    key(index, line) { StageLine(words, end, position, style, family, preview, modifier) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StageLine(
    words: List<LyricWord>,
    endMs: Long,
    position: () -> Long,
    style: StageStyle,
    family: FontFamily,
    preview: Boolean,
    modifier: Modifier,
) {
    BoxWithConstraints(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val density = LocalDensity.current
        val wide = maxWidth > 560.dp
        // some hands are drawn much larger than others at the same size
        val scale = style.size * (StageFont.entries.firstOrNull { it.id == style.font }?.scale ?: 1f)
        val fontSize = with(density) { ((if (wide) 48.dp else maxWidth * 0.108f) * scale).toSp() }
        val textStyle = remember(fontSize, family, style.color) {
            TextStyle(
                color = Color(style.color),
                fontSize = fontSize,
                fontFamily = family,
                shadow = Shadow(Color.Black.copy(alpha = 0.7f), Offset(0f, 2f), 18f),
            )
        }
        val measurer = rememberTextMeasurer()
        val space = with(density) { fontSize.toPx() } * 0.27f
        val available = with(density) { maxWidth.toPx() }
        val widths = remember(words, textStyle) {
            words.map { measurer.measure(it.text, textStyle, softWrap = false, maxLines = 1).size.width + space }
        }
        // moved to one side: shorter rows, so they really sit there
        val rows = remember(widths, available, style.x) {
            balancedRows(widths, available * (1f - 1.5f * abs(style.x)).coerceAtLeast(0.5f), atLeastTwo = !wide && words.size >= 6)
        }
        val rtl = remember(words) { words.joinToString(" ") { it.text }.isRtl() }
        CompositionLocalProvider(LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                rows.forEach { row ->
                    // never past the edge of the page
                    val room = ((available - row.sumOf { widths[it].toDouble() }.toFloat()) / 2).coerceAtLeast(0f)
                    val shift = (style.x * available).coerceIn(-room, room)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(with(density) { space.toDp() }, Alignment.CenterHorizontally),
                        modifier = Modifier.fillMaxWidth().graphicsLayer { translationX = shift },
                    ) {
                        row.forEach { i ->
                            val start = words[i].timeMs - LEAD_MS
                            Text(
                                text = words[i].text,
                                style = textStyle,
                                softWrap = false,
                                maxLines = 1,
                                overflow = TextOverflow.Visible,
                                modifier = Modifier.graphicsLayer {
                                    // handwriting reaches outside its box: an offscreen layer would cut it
                                    compositingStrategy = CompositingStrategy.ModulateAlpha
                                    if (preview) return@graphicsLayer
                                    val p = position()
                                    alpha = ease((p - start) / FADE_IN_MS) * ease((endMs - p) / FADE_OUT_MS)
                                    translationY = 6.dp.toPx() * (1 - ease((p - start) / RISE_MS))
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Splits words into rows of about the same width, as a title designer would. */
internal fun balancedRows(widths: List<Float>, available: Float, atLeastTwo: Boolean): List<List<Int>> {
    if (widths.isEmpty()) return emptyList()
    val total = widths.sum()
    var count = ceil(total / available.coerceAtLeast(1f)).toInt().coerceAtLeast(if (atLeastTwo) 2 else 1)
    while (true) {
        val target = total / count
        val rows = mutableListOf(mutableListOf<Int>())
        var width = 0f
        widths.forEachIndexed { i, w ->
            if (width > 0f && rows.size < count && width + w / 2 > target) {
                rows += mutableListOf<Int>()
                width = 0f
            }
            rows.last() += i
            width += w
        }
        if (count >= widths.size || rows.all { r -> r.sumOf { widths[it].toDouble() } <= available }) return rows
        count++
    }
}

internal fun String.isRtl(): Boolean {
    for (c in this) {
        when (Character.getDirectionality(c)) {
            Character.DIRECTIONALITY_RIGHT_TO_LEFT, Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC -> return true
            Character.DIRECTIONALITY_LEFT_TO_RIGHT -> return false
            else -> Unit
        }
    }
    return false
}

package com.melaik.badboda.feature.music

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.animation.core.animateFloat
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melaik.badboda.R
import kotlin.math.max
import kotlinx.coroutines.delay

/**
 * Lyrics for the current song: synced lines follow the music (tap a line to jump there),
 * plain lyrics just scroll.
 */
@Composable
fun LyricsPanel(state: MusicPlayerState, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val song = state.currentSong
    var retry by remember { mutableIntStateOf(0) }

    val result by produceState<LyricsResult>(LyricsResult.Loading, song?.id, retry) {
        value = LyricsResult.Loading
        value = if (song == null) {
            LyricsResult.NotFound
        } else {
            LyricsRepository.lyricsFor(context, song, forceRefresh = retry > 0)
        }
    }

    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
    Box(
        modifier = Modifier
            .weight(1f)
            .fillMaxWidth()
            .clip(RoundedCornerShape(40.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.92f))
            .shimmerBorder(MaterialTheme.colorScheme.primary, 40.dp),
        contentAlignment = Alignment.Center,
    ) {
        when (val r = result) {
            LyricsResult.Loading -> Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                Text(
                    text = stringResource(R.string.music_lyrics_loading),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            LyricsResult.NotFound, LyricsResult.Offline -> Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(24.dp),
            ) {
                Text(
                    text = stringResource(
                        if (r == LyricsResult.Offline) {
                            R.string.music_lyrics_offline
                        } else {
                            R.string.music_lyrics_not_found
                        },
                    ),
                    style = MaterialTheme.typography.titleSmall,
                    textAlign = TextAlign.Center,
                )
                TextButton(onClick = { retry++ }) { Text(stringResource(R.string.music_retry)) }
            }

            is LyricsResult.Found -> {
                val lines = remember(r.lyrics) { r.lyrics.lines() }
                if (lines.isNotEmpty()) {
                    SyncedLyrics(lines = lines, state = state)
                } else {
                    Text(
                        text = r.lyrics.plain.orEmpty(),
                        style = MaterialTheme.typography.titleMedium,
                        textAlign = TextAlign.Center,
                        lineHeight = 30.sp,
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(24.dp),
                    )
                }
            }
        }
    }
    // the source, small, under the box
    if (result is LyricsResult.Found) {
        Text(
            text = stringResource(R.string.music_lyrics_source),
            fontSize = 9.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
            modifier = Modifier.padding(top = 6.dp),
        )
    }
    }
}

/**
 * A thin edge with a soft light that slowly travels around it.
 */
@Composable
private fun Modifier.shimmerBorder(color: androidx.compose.ui.graphics.Color, corner: androidx.compose.ui.unit.Dp): Modifier {
    val spin by androidx.compose.animation.core.rememberInfiniteTransition(label = "lyrics_edge").animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
            androidx.compose.animation.core.tween(7000, easing = androidx.compose.animation.core.LinearEasing),
        ),
        label = "lyrics_edge_spin",
    )
    return this.drawWithCache {
        val w = 1.5.dp.toPx()
        val r = corner.toPx()
        val path = androidx.compose.ui.graphics.Path().apply {
            addRoundRect(
                androidx.compose.ui.geometry.RoundRect(
                    w / 2, w / 2, size.width - w / 2, size.height - w / 2,
                    androidx.compose.ui.geometry.CornerRadius(r - w / 2),
                ),
            )
        }
        val clear = android.graphics.Color.TRANSPARENT
        val tint = color.copy(alpha = 0.85f).toArgb()
        val white = android.graphics.Color.argb(230, 255, 255, 255)
        val shader = android.graphics.SweepGradient(
            size.width / 2, size.height / 2,
            intArrayOf(clear, tint, white, tint, clear, clear),
            floatArrayOf(0f, 0.08f, 0.12f, 0.16f, 0.24f, 1f),
        )
        val matrix = android.graphics.Matrix()
        onDrawWithContent {
            drawContent()
            // the quiet edge all around
            drawPath(path, color.copy(alpha = 0.22f), style = androidx.compose.ui.graphics.drawscope.Stroke(w))
            // and the light moving over it
            matrix.setRotate(spin, size.width / 2, size.height / 2)
            shader.setLocalMatrix(matrix)
            drawPath(path, androidx.compose.ui.graphics.ShaderBrush(shader), style = androidx.compose.ui.graphics.drawscope.Stroke(w * 1.4f))
        }
    }
}

@Composable
private fun SyncedLyrics(lines: List<LyricLine>, state: MusicPlayerState) {
    val listState = rememberLazyListState()
    // smooth position for karaoke (the player state only ticks a few times a second)
    var position by remember { mutableLongStateOf(state.positionMs) }
    LaunchedEffect(state.isPlaying, state.mediaId) {
        while (true) {
            position = state.controller?.currentPosition ?: state.positionMs
            if (!state.isPlaying) break
            delay(40)
        }
    }
    val currentIndex by remember(lines) {
        derivedStateOf { lines.indexOfLast { it.timeMs <= position + 150 } }
    }
    LaunchedEffect(currentIndex) {
        if (currentIndex >= 0) listState.animateScrollToItem(max(0, currentIndex - 2))
    }
    val sung = MaterialTheme.colorScheme.primary
    val waiting = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 40.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        itemsIndexed(lines) { index, line ->
            val active = index == currentIndex
            val modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable { state.seekTo(line.timeMs) }
                .padding(vertical = 4.dp)
            if (active) {
                // karaoke: each word fills with color as it is sung
                val words = remember(line, index) { line.wordTimings(lines.getOrNull(index + 1)?.timeMs) }
                val nextStart = lines.getOrNull(index + 1)?.timeMs
                val text = buildAnnotatedString {
                    words.forEachIndexed { i, w ->
                        val end = words.getOrNull(i + 1)?.timeMs ?: nextStart ?: (w.timeMs + 800)
                        val progress = ((position - w.timeMs).toFloat() / (end - w.timeMs).coerceAtLeast(1)).coerceIn(0f, 1f)
                        withStyle(SpanStyle(color = lerp(waiting, sung, progress))) { append(w.text) }
                        if (i < words.lastIndex) append(" ")
                    }
                }
                Text(
                    text = if (words.isEmpty()) AnnotatedString("♪") else text,
                    fontSize = 25.sp,
                    fontWeight = FontWeight.ExtraBold,
                    lineHeight = 32.sp,
                    textAlign = TextAlign.Center,
                    modifier = modifier,
                )
            } else {
                Text(
                    text = line.text.ifBlank { "♪" },
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (index < currentIndex) 0.35f else 0.6f),
                    fontSize = 19.sp,
                    fontWeight = FontWeight.SemiBold,
                    lineHeight = 30.sp,
                    textAlign = TextAlign.Center,
                    modifier = modifier,
                )
            }
        }
    }
}

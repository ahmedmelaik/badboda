package com.melaik.badboda.feature.music.stage

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melaik.badboda.R
import com.melaik.badboda.core.ui.designsystem.AppIcons
import com.melaik.badboda.feature.music.MusicPlayerState

/** Minutes, seconds and tenths, e.g. 1:04.5 */
internal fun partTime(ms: Long): String = "%d:%02d.%d".format(ms / 60_000, ms / 1000 % 60, ms / 100 % 10)

private const val SHORTEST = 1_000L

/** Chooses the time the song starts from and the time it stops at. */
@Composable
fun StagePartPanel(state: MusicPlayerState, position: () -> Long, onClose: () -> Unit) {
    val mediaId = state.mediaId ?: return
    val duration = state.durationMs
    if (duration <= SHORTEST) return
    val songs by StageStore.songs.collectAsState()
    val song = songs[mediaId] ?: SongStage()
    val from = song.partFrom.coerceIn(0, duration - SHORTEST)
    val to = (if (song.partTo > 0) song.partTo else duration).coerceIn(from + SHORTEST, duration)

    fun save(newFrom: Long, newTo: Long) {
        val start = newFrom.coerceIn(0, duration - SHORTEST)
        StageStore.updateSong(mediaId) {
            it.copy(partOn = true, partFrom = start, partTo = newTo.coerceIn(start + SHORTEST, duration))
        }
    }
    fun setFrom(ms: Long) {
        val start = ms.coerceIn(0, to - SHORTEST)
        save(start, to)
        state.seekTo(start)
    }
    fun setTo(ms: Long) {
        val end = ms.coerceIn(from + SHORTEST, duration)
        save(from, end)
        // the last moments before the end, to hear where it stops
        state.seekTo((end - 2_500).coerceAtLeast(from))
    }

    Column(
        Modifier
            .widthIn(max = 640.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
            .background(PanelColor)
            .clickable(remember { MutableInteractionSource() }, indication = null) { }
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.stage_part_title),
                color = Color.White,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            StageButton(AppIcons.Close, R.string.stage_close, onClick = onClose)
        }
        Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Choice(stringResource(R.string.stage_part_all), selected = !song.hasPart) {
                    StageStore.updateSong(mediaId) { it.copy(partOn = false) }
                }
                Choice(stringResource(R.string.stage_part_only), selected = song.hasPart) { save(from, to) }
            }
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                // what is under the finger; saved when it lifts
                var moving by remember { mutableStateOf<ClosedFloatingPointRange<Float>?>(null) }
                RangeSlider(
                    value = moving ?: from.toFloat()..to.toFloat(),
                    onValueChange = { moving = it },
                    onValueChangeFinished = {
                        moving?.let { range ->
                            val start = range.start.toLong()
                            val end = range.endInclusive.toLong()
                            if (start != from) setFrom(start) else setTo(end)
                        }
                        moving = null
                    },
                    valueRange = 0f..duration.toFloat(),
                    // a pull from the edge of the screen moves the slider, not "back"
                    modifier = Modifier.systemGestureExclusion(),
                    colors = SliderDefaults.colors(
                        thumbColor = Color.White,
                        activeTrackColor = Color.White,
                        inactiveTrackColor = Color.White.copy(alpha = 0.25f),
                    ),
                )
                TimeRow(R.string.stage_part_from, moving?.start?.toLong() ?: from, { setFrom(from + it) }) { setFrom(position()) }
                TimeRow(R.string.stage_part_to, moving?.endInclusive?.toLong() ?: to, { setTo(to + it) }) { setTo(position()) }
            }
            Text(stringResource(R.string.stage_part_here_help), color = Color.White.copy(alpha = 0.75f), fontSize = 14.sp)
            Heading(R.string.stage_part_end)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Choice(stringResource(R.string.stage_part_loop), selected = song.partLoop) {
                    StageStore.updateSong(mediaId) { it.copy(partLoop = true) }
                }
                Choice(stringResource(R.string.stage_part_next), selected = !song.partLoop) {
                    StageStore.updateSong(mediaId) { it.copy(partLoop = false) }
                }
            }
        }
    }
}

@Composable
private fun TimeRow(label: Int, ms: Long, onStep: (Long) -> Unit, onHere: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(label), color = Color.White, fontSize = 16.sp, modifier = Modifier.width(44.dp))
        Choice("−", selected = false) { onStep(-500) }
        Text(
            partTime(ms),
            color = Color.White,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            maxLines = 1,
            modifier = Modifier.weight(1f),
        )
        Choice("+", selected = false) { onStep(500) }
        Choice(stringResource(R.string.stage_part_here), selected = false, onClick = onHere)
    }
}

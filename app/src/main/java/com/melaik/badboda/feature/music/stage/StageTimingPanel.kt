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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melaik.badboda.R
import com.melaik.badboda.core.ui.designsystem.AppIcons
import kotlin.math.abs

/** Moves all the lyrics of a song earlier or later together, while it plays. */
@Composable
fun StageTimingPanel(mediaId: String?, onClose: () -> Unit) {
    if (mediaId == null) return
    val songs by StageStore.songs.collectAsState()
    val offset = songs[mediaId]?.offsetMs ?: 0L
    fun move(ms: Long) = StageStore.updateSong(mediaId) { it.copy(offsetMs = (it.offsetMs + ms).coerceIn(-60_000L, 60_000L)) }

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
                stringResource(R.string.stage_shift_title),
                color = Color.White,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            StageButton(AppIcons.Close, R.string.stage_close, onClick = onClose)
        }
        Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val seconds = "%.1f".format(abs(offset) / 1000f)
            Text(
                when {
                    offset < 0 -> stringResource(R.string.stage_shift_is_earlier, seconds)
                    offset > 0 -> stringResource(R.string.stage_shift_is_later, seconds)
                    else -> stringResource(R.string.stage_shift_none)
                },
                color = Color(0xFFFFD166),
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            Heading(R.string.stage_shift_earlier)
            Steps("−") { move(-it) }
            Heading(R.string.stage_shift_later)
            Steps("+") { move(it) }
            if (offset != 0L) {
                Choice(stringResource(R.string.stage_shift_reset), selected = true) { move(-offset) }
            }
        }
    }
}

@Composable
private fun Steps(sign: String, onStep: (Long) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(100L, 500L, 1_000L, 5_000L).forEach { ms ->
            val amount = if (ms < 1_000L) "%.1f".format(ms / 1000f) else "%d".format(ms / 1000)
            // the sign stays in front of the number in Arabic too
            Choice("\u2066$sign$amount\u2069", selected = false) { onStep(ms) }
        }
    }
}

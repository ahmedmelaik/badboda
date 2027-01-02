package com.melaik.badboda.feature.music.stage

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.Popup
import com.melaik.badboda.R
import com.melaik.badboda.core.ui.designsystem.AppIcons
import com.melaik.badboda.feature.music.MusicPlayerState

/** Asks for the quality, then films the chosen part of the song (or all of it). */
@Composable
fun StageExportPanel(
    state: MusicPlayerState,
    part: SongStage?,
    onPart: () -> Unit,
    onClose: () -> Unit,
    onStart: (from: Long, to: Long, wide: Int) -> Unit,
) {
    var wide by rememberSaveable { mutableIntStateOf(1080) }
    val from = part?.partFrom ?: 0L
    val to = (part?.partTo ?: state.durationMs).coerceAtMost(state.durationMs)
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
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.stage_video_title),
                color = Color.White,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            StageButton(AppIcons.Close, R.string.stage_close, onClick = onClose)
        }
        Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    stringResource(R.string.stage_video_span, partTime(from), partTime(to)),
                    color = Color(0xFFFFD166),
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                Choice(stringResource(R.string.stage_video_change), selected = false, onClick = onPart)
            }
            Heading(R.string.stage_video_quality)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Choice("1080p", selected = wide == 1080) { wide = 1080 }
                Choice("720p", selected = wide == 720) { wide = 720 }
            }
            Text(stringResource(R.string.stage_video_help), color = Color.White.copy(alpha = 0.8f), fontSize = 15.sp, lineHeight = 22.sp)
            Choice(stringResource(R.string.stage_video_start), selected = true) { if (to - from >= 500) onStart(from, to, wide) }
        }
    }
}

/** The small note at the top while the page is being filmed. */
@Composable
fun FilmingNote(progress: Float, onCancel: () -> Unit) {
    val down = with(LocalDensity.current) { 44.dp.roundToPx() }
    Popup(alignment = Alignment.TopCenter, offset = IntOffset(0, down)) {
        Row(
            Modifier.clip(CircleShape).background(Color(0xE6101413)).padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            CircularProgressIndicator(
                progress = { progress },
                color = Color(0xFFFF5B5B),
                trackColor = Color.White.copy(alpha = 0.2f),
                strokeWidth = 3.dp,
                modifier = Modifier.size(24.dp),
            )
            Text(stringResource(R.string.stage_video_working, (progress * 100).toInt()), color = Color.White, fontSize = 15.sp)
            Choice(stringResource(R.string.stage_video_cancel), selected = false, onClick = onCancel)
        }
    }
}

@Composable
fun FilmedNote(uri: Uri, onClose: () -> Unit) {
    val context = LocalContext.current
    Dialog(onDismissRequest = onClose) {
        Column(
            Modifier.clip(RoundedCornerShape(28.dp)).background(PanelColor).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(stringResource(R.string.stage_video_done), color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Text(stringResource(R.string.stage_video_where), color = Color.White.copy(alpha = 0.8f), fontSize = 15.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Choice(stringResource(R.string.stage_video_share), selected = true) {
                    val send = Intent(Intent.ACTION_SEND).setType("video/mp4").putExtra(Intent.EXTRA_STREAM, uri)
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    runCatching { context.startActivity(Intent.createChooser(send, null)) }
                }
                Choice(stringResource(R.string.stage_video_open), selected = false) {
                    val view = Intent(Intent.ACTION_VIEW).setDataAndType(uri, "video/mp4").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    runCatching { context.startActivity(view) }
                }
            }
        }
    }
}

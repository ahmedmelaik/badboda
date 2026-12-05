package com.melaik.badboda.feature.player.clip

import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import com.melaik.badboda.core.common.Utils
import com.melaik.badboda.R
import com.melaik.badboda.feature.player.ui.OverlayView
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Pick a part of the video and save it as a short video or a GIF. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BoxScope.ClipMakerView(
    show: Boolean,
    player: Player,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var range by remember { mutableStateOf(0f..0f) }
    var duration by remember { mutableStateOf(0L) }
    var progress by remember { mutableFloatStateOf(0f) }
    var job by remember { mutableStateOf<Job?>(null) }
    val working = job != null

    LaunchedEffect(show) {
        if (!show) return@LaunchedEffect
        duration = player.duration.coerceAtLeast(0L)
        val start = player.currentPosition.coerceIn(0L, duration)
        val end = minOf(duration, start + 10_000L)
        range = start.toFloat()..end.toFloat()
        player.pause()
    }

    val source: Uri? = player.currentMediaItem?.let { item ->
        item.localConfiguration?.uri ?: item.mediaId.takeIf { it.contains("://") }?.let(Uri::parse)
    }

    fun run(gif: Boolean) {
        val uri = source ?: return
        val startMs = range.start.toLong()
        val endMs = range.endInclusive.toLong()
        progress = 0f
        job = scope.launch {
            val result = if (gif) {
                ClipMaker.exportGif(context, uri, startMs, endMs) { progress = it }
            } else {
                ClipMaker.exportVideo(context, uri, startMs, endMs) { progress = it }
            }
            job = null
            result.onSuccess { saved ->
                Toast.makeText(context, R.string.badboda_clip_saved, Toast.LENGTH_SHORT).show()
                runCatching { ClipMaker.share(context, saved, if (gif) "image/gif" else "video/mp4") }
                onDismiss()
            }.onFailure {
                Toast.makeText(context, R.string.badboda_clip_failed, Toast.LENGTH_LONG).show()
            }
        }
    }

    OverlayView(
        show = show,
        title = stringResource(R.string.badboda_clip_title),
    ) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val lengthMs = (range.endInclusive - range.start).toLong()
            Text(
                text = "${Utils.formatDurationMillis(range.start.toLong())}  →  " +
                    "${Utils.formatDurationMillis(range.endInclusive.toLong())}   " +
                    "(${Utils.formatDurationMillis(lengthMs)})",
                style = MaterialTheme.typography.titleMedium,
            )
            if (duration > 0) {
                RangeSlider(
                    value = range,
                    onValueChange = { new ->
                        // show the frame at the edge being moved
                        val edge = if (new.start != range.start) new.start else new.endInclusive
                        range = new
                        player.seekTo(edge.toLong())
                    },
                    valueRange = 0f..duration.toFloat(),
                    enabled = !working,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (working) {
                LinearProgressIndicator(
                    progress = { progress.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth(),
                )
                FilledTonalButton(
                    onClick = {
                        job?.cancel()
                        job = null
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(stringResource(R.string.badboda_clip_cancel)) }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(
                        onClick = { run(gif = false) },
                        enabled = source != null && lengthMs >= 500,
                        modifier = Modifier.weight(1f),
                    ) { Text(stringResource(R.string.badboda_clip_video)) }
                    FilledTonalButton(
                        onClick = { run(gif = true) },
                        enabled = source != null && lengthMs >= 500,
                        modifier = Modifier.weight(1f),
                    ) { Text(stringResource(R.string.badboda_clip_gif)) }
                }
                if (lengthMs > ClipMaker.MAX_GIF_MS) {
                    Text(
                        text = stringResource(R.string.badboda_clip_gif_limit),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

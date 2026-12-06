package com.melaik.badboda.library

import android.net.Uri
import android.widget.Toast
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Gif
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.video.videoFrameMillis
import com.melaik.badboda.R
import com.melaik.badboda.feature.player.clip.ClipMaker
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Edit page: see the video while choosing the part, then save its sound, the part, or a GIF. */
@OptIn(UnstableApi::class)
@Composable
fun VideoEditScreen(uri: Uri, title: String, durationMs: Long, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val player = remember {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(uri))
            repeatMode = Player.REPEAT_MODE_OFF
            prepare()
        }
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(player, lifecycle) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_PAUSE) player.pause() }
        lifecycle.addObserver(obs)
        onDispose {
            lifecycle.removeObserver(obs)
            player.release()
        }
    }

    var duration by remember { mutableLongStateOf(durationMs.coerceAtLeast(1L)) }
    var range by remember { mutableStateOf(0f..1f) }
    var position by remember { mutableLongStateOf(0L) }
    var playing by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf<Float?>(null) }
    val startMs = (range.start * duration).toLong()
    val endMs = (range.endInclusive * duration).toLong().coerceAtLeast(startMs + 500)

    // follow the player; stop at the end of the chosen part
    LaunchedEffect(player) {
        while (true) {
            if (player.duration > 0) duration = player.duration
            position = player.currentPosition
            playing = player.isPlaying
            val end = (range.endInclusive * duration).toLong()
            if (player.isPlaying && position >= end) {
                player.pause()
                player.seekTo((range.start * duration).toLong())
            }
            delay(80)
        }
    }

    val savedAudio = stringResource(R.string.edit_saved_audio)
    val savedVideo = stringResource(R.string.edit_saved_video)
    val savedGif = stringResource(R.string.edit_saved_gif)
    val failed = stringResource(R.string.edit_failed)
    fun run(saved: String, block: suspend ((Float) -> Unit) -> Result<*>) {
        player.pause()
        progress = 0f
        scope.launch {
            val result = block { p -> progress = p }
            progress = null
            Toast.makeText(context, if (result.isSuccess) saved else failed, Toast.LENGTH_LONG).show()
        }
    }

    Column(Modifier.fillMaxSize().navigationBarsPadding()) {
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack, enabled = progress == null) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, null) }
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.edit_title), style = MaterialTheme.typography.titleLarge)
                Text(
                    title,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        // the video
        Box(
            Modifier.fillMaxWidth().weight(1f).padding(horizontal = 12.dp)
                .clip(RoundedCornerShape(18.dp)).background(Color.Black)
                .clickable { if (player.isPlaying) player.pause() else player.play() },
            contentAlignment = Alignment.Center,
        ) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        useController = false
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                        this.player = player
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )
            if (!playing) {
                Box(
                    Modifier.size(60.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.5f)),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Rounded.PlayArrow, null, tint = Color.White, modifier = Modifier.size(36.dp)) }
            }
            Text(
                formatDuration(position),
                style = MaterialTheme.typography.labelMedium,
                color = Color.White,
                modifier = Modifier.align(Alignment.BottomEnd).padding(10.dp)
                    .clip(RoundedCornerShape(50)).background(Color.Black.copy(alpha = 0.6f))
                    .padding(horizontal = 8.dp, vertical = 3.dp),
            )
        }

        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // pictures along the video, with the part chooser on top
            Box(Modifier.fillMaxWidth().height(56.dp)) {
                Row(
                    Modifier.fillMaxWidth().height(40.dp).align(Alignment.Center).padding(horizontal = 10.dp)
                        .clip(RoundedCornerShape(10.dp)),
                ) {
                    val frames = 8
                    repeat(frames) { i ->
                        AsyncImage(
                            model = ImageRequest.Builder(context).data(uri)
                                .videoFrameMillis(duration * (2 * i + 1) / (2 * frames)).build(),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.weight(1f).height(40.dp).background(Color.DarkGray),
                        )
                    }
                }
                RangeSlider(
                    value = range,
                    enabled = progress == null,
                    onValueChange = { r ->
                        val movedStart = r.start != range.start
                        range = r
                        player.pause()
                        player.seekTo(((if (movedStart) r.start else r.endInclusive) * duration).toLong())
                    },
                    colors = SliderDefaults.colors(
                        activeTrackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
                        inactiveTrackColor = Color.Black.copy(alpha = 0.45f),
                    ),
                    modifier = Modifier.fillMaxWidth().align(Alignment.Center),
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.edit_from_to, formatDuration(startMs), formatDuration(endMs)) +
                        "  (" + formatDuration(endMs - startMs) + ")",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f),
                )
                IconButton(
                    onClick = {
                        player.seekTo(startMs)
                        player.play()
                    },
                    enabled = progress == null,
                ) { Icon(Icons.Rounded.Replay, stringResource(R.string.edit_play_part)) }
                IconButton(
                    onClick = { if (player.isPlaying) player.pause() else player.play() },
                    enabled = progress == null,
                ) { Icon(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null) }
            }
            val p = progress
            if (p != null) {
                LinearProgressIndicator(progress = { p }, modifier = Modifier.fillMaxWidth())
                Text(stringResource(R.string.edit_working, (p * 100).toInt()), style = MaterialTheme.typography.bodySmall)
            } else {
                OptionRow(Icons.Rounded.ContentCut, stringResource(R.string.edit_cut), false) {
                    run(savedVideo) { cb ->
                        ClipMaker.exportVideo(context, uri, startMs, endMs, name = title, onProgress = cb)
                    }
                }
                OptionRow(Icons.Rounded.AudioFile, stringResource(R.string.edit_audio), false) {
                    run(savedAudio) { cb ->
                        ClipMaker.exportVideo(context, uri, startMs, endMs, audioOnly = true, name = title, onProgress = cb)
                    }
                }
                OptionRow(Icons.Rounded.Gif, stringResource(R.string.edit_gif), false) {
                    run(savedGif) { cb -> ClipMaker.exportGif(context, uri, startMs, endMs, cb) }
                }
            }
        }
    }
}

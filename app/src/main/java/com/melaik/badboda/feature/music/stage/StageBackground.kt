package com.melaik.badboda.feature.music.stage

import android.content.Context
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.view.Gravity
import android.view.TextureView
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import coil3.compose.AsyncImage
import com.melaik.badboda.feature.music.AlbumArtLoader
import com.melaik.badboda.feature.music.MusicPlayerState
import com.melaik.badboda.feature.music.Song
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The picture, video or cover filling the whole page, darkened behind the lyrics. */
@Composable
fun StageBackground(state: MusicPlayerState, file: File?, dim: Float, lyricsY: () -> Float, modifier: Modifier = Modifier) {
    Box(
        modifier
            .fillMaxSize()
            .background(Color(0xFF0B0F0E))
            .clipToBounds()
            .drawWithContent {
                drawContent()
                drawRect(Color.Black.copy(alpha = dim * 0.25f))
                val y = lyricsY()
                drawRect(
                    Brush.verticalGradient(
                        0f to Color.Black.copy(alpha = 0.28f),
                        0.14f to Color.Transparent,
                        (y - 0.28f).coerceIn(0.15f, 0.8f) to Color.Transparent,
                        (y - 0.06f).coerceIn(0.42f, 0.9f) to Color.Black.copy(alpha = dim),
                        1f to Color.Black.copy(alpha = (dim * 1.2f).coerceAtMost(1f)),
                    ),
                )
            },
    ) {
        if (file != null && StageStore.isVideo(file)) {
            LoopingVideo(file, playing = state.isPlaying, modifier = Modifier.fillMaxSize())
        } else {
            StillBackground(state, file)
        }
    }
}

@Composable
private fun StillBackground(state: MusicPlayerState, file: File?) {
    // a very slow push-in, so a still picture feels like film
    val zoom by rememberInfiniteTransition(label = "stage_zoom").animateFloat(
        initialValue = 1f,
        targetValue = 1.1f,
        animationSpec = infiniteRepeatable(tween(22_000, easing = LinearEasing), RepeatMode.Reverse),
        label = "stage_zoom_value",
    )
    val moving = Modifier.fillMaxSize().graphicsLayer {
        scaleX = zoom
        scaleY = zoom
    }
    if (file != null) {
        AsyncImage(model = file, contentDescription = null, contentScale = ContentScale.Crop, modifier = moving)
        return
    }
    val art = state.artworkUri
    if (state.isRadio) {
        AsyncImage(model = art?.toString(), contentDescription = null, contentScale = ContentScale.Crop, modifier = moving)
        return
    }
    val context = LocalContext.current
    val cover by produceState<ImageBitmap?>(null, state.mediaId) {
        value = state.currentSong?.let { bigCover(context, it) }
    }
    Crossfade(cover, animationSpec = tween(900), label = "stage_cover") { bitmap ->
        if (bitmap != null) {
            Image(bitmap, contentDescription = null, contentScale = ContentScale.Crop, modifier = moving)
        } else {
            Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFF29443A), Color(0xFF0B1512)))))
        }
    }
}

/** The cover at the size stored in the song file; the library's own small copy when there is none. */
private suspend fun bigCover(context: Context, song: Song): ImageBitmap? {
    val embedded = withContext(Dispatchers.IO) {
        runCatching {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, song.uri)
                retriever.embeddedPicture?.let { bytes ->
                    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
                    var sample = 1
                    while (minOf(options.outWidth, options.outHeight) / (sample * 2) >= 1080) sample *= 2
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
                }
            } finally {
                retriever.release()
            }
        }.getOrNull()
    }
    return embedded?.asImageBitmap() ?: AlbumArtLoader.load(context, song)
}

/** A silent video on repeat; it stops when the song stops. */
@Composable
private fun LoopingVideo(file: File, playing: Boolean, modifier: Modifier) {
    val context = LocalContext.current
    val player = remember(file) {
        ExoPlayer.Builder(context).build().apply {
            // no sound at all, so it never takes the audio from the song
            trackSelectionParameters = trackSelectionParameters.buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true)
                .build()
            volume = 0f
            repeatMode = Player.REPEAT_MODE_ONE
            setMediaItem(MediaItem.fromUri(Uri.fromFile(file)))
            prepare()
        }
    }
    LaunchedEffect(player, playing) { player.playWhenReady = playing }
    DisposableEffect(player) { onDispose { player.release() } }
    androidx.compose.runtime.key(player) {
        AndroidView(
            modifier = modifier,
            factory = { ctx ->
                val full = ViewGroup.LayoutParams.MATCH_PARENT
                val frame = AspectRatioFrameLayout(ctx).apply { resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM }
                val texture = TextureView(ctx)
                frame.addView(texture, FrameLayout.LayoutParams(full, full))
                player.addListener(object : Player.Listener {
                    override fun onVideoSizeChanged(size: VideoSize) {
                        if (size.height > 0) frame.setAspectRatio(size.width * size.pixelWidthHeightRatio / size.height)
                    }
                })
                player.setVideoTextureView(texture)
                FrameLayout(ctx).apply { addView(frame, FrameLayout.LayoutParams(full, full, Gravity.CENTER)) }
            },
        )
    }
}

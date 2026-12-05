package com.melaik.badboda.feature.player.ui

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.melaik.badboda.core.common.Utils
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.withContext

/** The video whose frames are shown above the seek bar while dragging. */
val LocalSeekPreviewUri = staticCompositionLocalOf<Uri?> { null }

/** Grabs small frames from a video, one at a time, off the main thread. */
private class FrameGrabber(private val context: Context, private val uri: Uri) {
    private var retriever: MediaMetadataRetriever? = null
    private var failed = false
    private val cache = object : LinkedHashMap<Long, ImageBitmap>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Long, ImageBitmap>?) = size > 60
    }

    private fun open(): MediaMetadataRetriever? {
        if (failed) return null
        retriever?.let { return it }
        return runCatching {
            MediaMetadataRetriever().apply {
                if (uri.scheme == "http" || uri.scheme == "https") {
                    setDataSource(uri.toString(), HashMap())
                } else {
                    setDataSource(context, uri)
                }
            }
        }.onFailure { failed = true }.getOrNull()?.also { retriever = it }
    }

    fun frame(bucketMs: Long): ImageBitmap? {
        cache[bucketMs]?.let { return it }
        val r = open() ?: return null
        val bitmap: Bitmap = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                r.getScaledFrameAtTime(
                    bucketMs * 1000,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                    320,
                    180,
                )
            } else {
                r.getFrameAtTime(bucketMs * 1000, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)?.let {
                    val scale = 320f / it.width.coerceAtLeast(1)
                    Bitmap.createScaledBitmap(it, 320, (it.height * scale).toInt().coerceAtLeast(1), true)
                }
            }
        }.getOrNull() ?: return null
        return bitmap.asImageBitmap().also { cache[bucketMs] = it }
    }

    fun release() {
        runCatching { retriever?.release() }
        retriever = null
    }
}

/** A small picture of the scene at [positionMs], shown while dragging the seek bar. */
@OptIn(ExperimentalCoroutinesApi::class, DelicateCoroutinesApi::class)
@Composable
fun SeekPreviewBubble(
    uri: Uri,
    positionMs: Long,
    durationMs: Long,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val worker = remember { Dispatchers.IO.limitedParallelism(1) }
    val grabber = remember(uri) { FrameGrabber(context.applicationContext, uri) }
    DisposableEffect(grabber) {
        onDispose { GlobalScope.launch(worker) { grabber.release() } }
    }
    var frame by remember(uri) { mutableStateOf<ImageBitmap?>(null) }
    val position by rememberUpdatedState(positionMs)
    // one frame per ~1% of the video (at least every 2 s) keeps dragging smooth
    val step = (durationMs / 100).coerceAtLeast(2_000L)
    LaunchedEffect(grabber, step) {
        snapshotFlow { (position / step) * step }
            .distinctUntilChanged()
            .collectLatest { bucket ->
                delay(40)
                withContext(worker) { grabber.frame(bucket) }?.let { frame = it }
            }
    }

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(Color.Black.copy(alpha = 0.85f))
            .border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(14.dp))
            .padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(width = 160.dp, height = 90.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color.DarkGray),
        ) {
            frame?.let {
                Image(
                    bitmap = it,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(width = 160.dp, height = 90.dp),
                )
            }
        }
        Text(
            text = Utils.formatDurationMillis(positionMs),
            style = MaterialTheme.typography.labelLarge,
            color = Color.White,
            modifier = Modifier.padding(top = 2.dp),
        )
    }
}

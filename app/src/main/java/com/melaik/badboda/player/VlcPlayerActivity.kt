package com.melaik.badboda.player

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.melaik.badboda.ui.BadbodaTheme
import kotlinx.coroutines.delay
import org.videolan.libvlc.LibVLC
import org.videolan.libvlc.Media
import org.videolan.libvlc.MediaPlayer
import org.videolan.libvlc.util.VLCVideoLayout

/**
 * Plays the files the main player can't open (WMV/ASF, RMVB, old AVI codecs, Theora…)
 * with the VLC engine (libVLC, LGPL 2.1+).
 */
class VlcPlayerActivity : androidx.activity.ComponentActivity() {
    private var libVlc: LibVLC? = null
    private var mp: MediaPlayer? = null
    private var pfd: ParcelFileDescriptor? = null
    private var key: String = ""
    private var title: String = ""

    private val playing = mutableStateOf(false)
    private val position = mutableLongStateOf(0L)
    private val length = mutableLongStateOf(0L)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
        val uri = intent.data ?: run { finish(); return }
        key = intent.getStringExtra(EXTRA_KEY) ?: uri.toString()
        title = intent.getStringExtra(EXTRA_TITLE) ?: uri.lastPathSegment.orEmpty().substringAfterLast('/')

        val vlc = LibVLC(this, arrayListOf("--audio-time-stretch"))
        libVlc = vlc
        val player = MediaPlayer(vlc)
        mp = player
        val media = when (uri.scheme) {
            "file" -> Media(vlc, uri.path!!)
            "content" -> mediaPath(uri)?.let { Media(vlc, it) } ?: runCatching {
                contentResolver.openFileDescriptor(uri, "r")?.also { pfd = it }?.let { Media(vlc, it.fileDescriptor) }
            }.getOrNull() ?: Media(vlc, uri)
            else -> Media(vlc, uri)
        }
        media.setHWDecoderEnabled(true, false)
        player.media = media
        media.release()
        player.setEventListener { e ->
            if (e.type != MediaPlayer.Event.TimeChanged && e.type != MediaPlayer.Event.PositionChanged) {
                android.util.Log.i("BadbodaVLC", "event 0x${Integer.toHexString(e.type)}")
            }
            when (e.type) {
                MediaPlayer.Event.Playing -> playing.value = true
                MediaPlayer.Event.Paused, MediaPlayer.Event.Stopped -> playing.value = false
                MediaPlayer.Event.TimeChanged -> position.longValue = e.timeChanged
                MediaPlayer.Event.LengthChanged -> length.longValue = e.lengthChanged
                MediaPlayer.Event.EndReached -> {
                    PlaybackMemory.save(this, key, 1L, 1L, title)
                    finish()
                }
                MediaPlayer.Event.EncounteredError -> {
                    android.widget.Toast.makeText(this, com.melaik.badboda.R.string.vlc_error, android.widget.Toast.LENGTH_LONG).show()
                    finish()
                }
            }
        }

        setContent {
            BadbodaTheme {
                var controls by remember { mutableStateOf(true) }
                var dragging by remember { mutableStateOf(false) }
                var dragValue by remember { mutableFloatStateOf(0f) }
                LaunchedEffect(controls, playing.value) {
                    if (controls && playing.value) {
                        delay(3500)
                        controls = false
                    }
                }
                Box(Modifier.fillMaxSize().background(Color.Black)) {
                    AndroidView(
                        factory = { ctx ->
                            VLCVideoLayout(ctx).also { layout ->
                                // TextureView keeps our controls drawable on top of the video
                                player.attachViews(layout, null, false, true)
                                val handedOver = intent.getLongExtra(EXTRA_START, -1L)
                                val start = if (handedOver >= 0) handedOver else PlaybackMemory.position(ctx, key)
                                player.play()
                                if (start > 0 && (handedOver >= 0 ||
                                    com.melaik.badboda.settings.AppSettings.current.resumeMode != com.melaik.badboda.settings.ResumeMode.START)
                                ) {
                                    player.setTime(start)
                                }
                            }
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                    // the video view takes touches for itself, so taps are caught by a layer above it
                    Box(Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, null) { controls = !controls })
                    if (controls) {
                        Row(
                            Modifier.fillMaxWidth().background(Color.Black.copy(alpha = 0.45f)).statusBarsPadding().padding(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconButton(onClick = { finish() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, null, tint = Color.White) }
                            Text(title, color = Color.White, maxLines = 1, modifier = Modifier.weight(1f))
                            Text("VLC", color = Color.White.copy(alpha = 0.6f), modifier = Modifier.padding(end = 12.dp))
                        }
                        Row(
                            Modifier.align(Alignment.Center),
                            horizontalArrangement = Arrangement.spacedBy(28.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RoundButton(Icons.Rounded.Replay10, 52) { player.setTime((player.time - 10_000).coerceAtLeast(0)) }
                            RoundButton(if (playing.value) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, 68) {
                                if (player.isPlaying) player.pause() else player.play()
                            }
                            RoundButton(Icons.Rounded.Forward10, 52) { player.setTime(player.time + 10_000) }
                        }
                        Column(
                            Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                                .background(Color.Black.copy(alpha = 0.45f)).navigationBarsPadding()
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                        ) {
                            val len = length.longValue.coerceAtLeast(1L)
                            val shownPos = if (dragging) (dragValue * len).toLong() else position.longValue
                            Row {
                                Text(formatTime(shownPos), color = Color.White)
                                Box(Modifier.weight(1f))
                                Text(formatTime(length.longValue), color = Color.White)
                            }
                            Slider(
                                value = if (dragging) dragValue else (position.longValue.toFloat() / len).coerceIn(0f, 1f),
                                onValueChange = {
                                    dragging = true
                                    dragValue = it
                                },
                                onValueChangeFinished = {
                                    player.setTime((dragValue * len).toLong())
                                    dragging = false
                                },
                                colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = Color.White),
                            )
                        }
                    }
                }
            }
        }
    }

    /** The file's real path for MediaStore items, which the VLC engine opens directly. */
    private fun mediaPath(uri: Uri): String? = runCatching {
        if (uri.authority != android.provider.MediaStore.AUTHORITY) return null
        @Suppress("DEPRECATION")
        contentResolver.query(uri, arrayOf(android.provider.MediaStore.MediaColumns.DATA), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }?.takeIf { java.io.File(it).canRead() }
    }.getOrNull()

    override fun onStop() {
        super.onStop()
        mp?.let { if (it.isPlaying) it.pause() }
        saveProgress()
    }

    private fun saveProgress() {
        val p = mp ?: return
        val len = p.length
        if (len > 0) PlaybackMemory.save(this, key, p.time, len, title)
    }

    override fun onDestroy() {
        super.onDestroy()
        mp?.let {
            it.setEventListener(null)
            it.stop()
            it.detachViews()
            it.release()
        }
        libVlc?.release()
        runCatching { pfd?.close() }
    }

    companion object {
        private const val EXTRA_KEY = "key"
        const val EXTRA_START = "start_ms"
        private const val EXTRA_TITLE = "title"

        /** Containers the main player has no reader for. */
        val VLC_ONLY = setOf("wmv", "asf", "wma", "wtv", "dvr-ms", "rv", "rm", "rmvb", "ra", "ogv", "divx", "xvid", "f4v", "vob", "dat", "swf", "mxf", "nut", "dv", "amv")

        fun intent(context: Context, uri: Uri, title: String?, key: String = uri.toString()): Intent =
            Intent(context, VlcPlayerActivity::class.java).setData(uri)
                .putExtra(EXTRA_KEY, key).putExtra(EXTRA_TITLE, title)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
}

@androidx.compose.runtime.Composable
private fun RoundButton(icon: androidx.compose.ui.graphics.vector.ImageVector, size: Int, onClick: () -> Unit) {
    Box(
        Modifier.size(size.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.4f)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, tint = Color.White, modifier = Modifier.size((size * 0.55f).dp))
    }
}

private fun formatTime(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    val h = s / 3600
    val m = (s % 3600) / 60
    val sec = s % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
}

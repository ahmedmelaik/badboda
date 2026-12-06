package com.melaik.badboda.player

import android.app.PictureInPictureParams
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import android.util.Rational
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.mutableStateOf
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import com.melaik.badboda.library.Video
import com.melaik.badboda.ui.BadbodaTheme

/** Full-screen video player. Opened from the library or from other apps ("Open with"). */
@androidx.annotation.OptIn(UnstableApi::class)
class PlayerActivity : androidx.fragment.app.FragmentActivity() {

    private var player: ExoPlayer? = null
    val inPip = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        hideSystemBars()

        val exo = ExoPlayer.Builder(this)
            .setRenderersFactory(
                DefaultRenderersFactory(this)
                    // software decoders (FFmpeg) are used when the phone can't decode a format
                    .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)
                    .setEnableDecoderFallback(true),
            )
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(),
                true,
            )
            .setHandleAudioBecomingNoisy(true)
            .setSeekBackIncrementMs(10_000)
            .setSeekForwardIncrementMs(10_000)
            .build()
        exo.addAnalyticsListener(object : androidx.media3.exoplayer.analytics.AnalyticsListener {
            override fun onAudioDecoderInitialized(
                eventTime: androidx.media3.exoplayer.analytics.AnalyticsListener.EventTime,
                decoderName: String,
                initializedTimestampMs: Long,
                initializationDurationMs: Long,
            ) {
                android.util.Log.i("Badboda", "audio decoder: $decoderName")
            }
        })
        player = exo
        exo.addListener(object : Player.Listener {
            override fun onVideoSizeChanged(videoSize: VideoSize) {
                updatePipParams()
                fitOrientation(videoSize)
            }
            override fun onIsPlayingChanged(isPlaying: Boolean) = updatePipParams()
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                // the previous video played to its end: mark it as watched
                val previous = currentKey
                if (previous != null && reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) {
                    PlaybackMemory.save(this@PlayerActivity, previous, 1L, 1L, null, asLastPlayed = false)
                }
                currentKey = mediaItem?.mediaId
                mediaItem?.let { item ->
                    folders[item.mediaId]?.let { PlaybackMemory.saveFolder(this@PlayerActivity, it, item.mediaId) }
                    val saved = if (com.melaik.badboda.settings.AppSettings.current.resumePlayback) PlaybackMemory.position(this@PlayerActivity, item.mediaId) else 0L
                    if (saved > 0 && reason != Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT) exo.seekTo(saved)
                }
            }
        })
        load(intent, exo)

        setContent {
            BadbodaTheme {
                PlayerScreen(
                    player = exo,
                    inPip = inPip.value,
                    onBack = { finish() },
                    onEnterPip = { enterPip() },
                    onCastConnected = { castCurrentVideo() },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        player?.let { saveCurrent(it); load(intent, it) }
    }

    private fun load(intent: Intent, exo: ExoPlayer) {
        val uris = intent.getStringArrayListExtra(EXTRA_URIS)
        folders = uris?.let { u ->
            val f = intent.getStringArrayListExtra(EXTRA_FOLDERS)
            if (f != null && f.size == u.size) u.zip(f).toMap() else null
        }.orEmpty()
        manualOrientation = false
        val titles = intent.getStringArrayListExtra(EXTRA_TITLES)
        val items: List<MediaItem>
        val start: Int
        if (uris != null && uris.isNotEmpty()) {
            items = uris.mapIndexed { i, u -> item(Uri.parse(u), titles?.getOrNull(i)) }
            start = intent.getIntExtra(EXTRA_INDEX, 0).coerceIn(0, items.lastIndex)
        } else {
            val data = intent.data ?: run { finish(); return }
            items = listOf(item(data, displayName(data)))
            start = 0
        }
        val startPos = if (com.melaik.badboda.settings.AppSettings.current.resumePlayback) PlaybackMemory.position(this, items[start].mediaId) else 0L
        exo.setMediaItems(items, start, startPos)
        exo.prepare()
        exo.playWhenReady = true
    }

    private fun item(uri: Uri, title: String?) = MediaItem.Builder()
        .setUri(uri)
        .setMediaId(uri.toString())
        .setMediaMetadata(MediaMetadata.Builder().setTitle(title ?: uri.lastPathSegment).build())
        .build()

    private fun displayName(uri: Uri): String? = runCatching {
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0)?.substringBeforeLast('.') else null
        }
    }.getOrNull() ?: uri.lastPathSegment?.substringBeforeLast('.')

    private var folders: Map<String, String> = emptyMap()
    private var currentKey: String? = null

    /** True after the rotate button was used, so the video's shape doesn't override it. */
    var manualOrientation = false

    private fun fitOrientation(size: VideoSize) {
        if (manualOrientation || size.width == 0 || size.height == 0 || isInPictureInPictureMode) return
        val w = size.width * size.pixelWidthHeightRatio
        requestedOrientation = if (size.height > w) {
            android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
        } else {
            android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        }
    }

    private fun saveCurrent(exo: ExoPlayer) {
        val item = exo.currentMediaItem ?: return
        folders[item.mediaId]?.let { PlaybackMemory.saveFolder(this, it, item.mediaId) }
        PlaybackMemory.save(this, item.mediaId, exo.currentPosition, exo.duration.coerceAtLeast(0), item.mediaMetadata.title?.toString())
    }

    private fun hideSystemBars() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }

    // ---- Chromecast ----

    private var lastCastUri: Uri? = null
    private var stopCastListening: (() -> Unit)? = null

    /** Sends the video that's playing to the connected TV and pauses it here. */
    private fun castCurrentVideo() {
        val exo = player ?: return
        val item = exo.currentMediaItem ?: return
        val uri = item.localConfiguration?.uri ?: return
        if (com.melaik.badboda.core.ui.cast.BadbodaCast.isConnected(this) && uri == lastCastUri) return
        lastCastUri = uri
        val ok = com.melaik.badboda.core.ui.cast.BadbodaCast.castMedia(
            context = this,
            uri = uri,
            mime = item.localConfiguration?.mimeType,
            title = item.mediaMetadata.title?.toString() ?: uri.lastPathSegment.orEmpty(),
            positionMs = exo.currentPosition,
            onLoadFailed = {
                android.widget.Toast.makeText(this, com.melaik.badboda.R.string.badboda_cast_unsupported, android.widget.Toast.LENGTH_LONG).show()
            },
        )
        if (ok) {
            exo.pause()
            android.widget.Toast.makeText(this, com.melaik.badboda.R.string.badboda_casting, android.widget.Toast.LENGTH_SHORT).show()
        } else {
            lastCastUri = null
            android.widget.Toast.makeText(this, com.melaik.badboda.R.string.badboda_cast_failed, android.widget.Toast.LENGTH_LONG).show()
        }
    }

    override fun onStart() {
        super.onStart()
        stopCastListening = com.melaik.badboda.core.ui.cast.BadbodaCast.listen(
            this,
            onConnected = { castCurrentVideo() },
            onDisconnected = { lastCastUri = null },
        )
        if (com.melaik.badboda.core.ui.cast.BadbodaCast.isConnected(this)) castCurrentVideo()
    }

    // ---- picture in picture ----

    private fun pipParams(): PictureInPictureParams? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return null
        val size = player?.videoSize
        val ratio = if (size != null && size.width > 0 && size.height > 0) {
            val r = size.width.toFloat() / size.height
            when {
                r > 2.39f -> Rational(239, 100)
                r < 1f / 2.39f -> Rational(100, 239)
                else -> Rational(size.width, size.height)
            }
        } else {
            Rational(16, 9)
        }
        return PictureInPictureParams.Builder().setAspectRatio(ratio).apply {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                setAutoEnterEnabled(player?.isPlaying == true && com.melaik.badboda.settings.AppSettings.current.autoPip)
                setSeamlessResizeEnabled(false)
            }
        }.build()
    }

    private fun updatePipParams() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            pipParams()?.let { runCatching { setPictureInPictureParams(it) } }
        }
    }

    private fun enterPip() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            pipParams()?.let { runCatching { enterPictureInPictureMode(it) } }
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        // Android 12+ enters by itself (auto-enter); older versions need this
        if (Build.VERSION.SDK_INT in Build.VERSION_CODES.O until Build.VERSION_CODES.S && player?.isPlaying == true &&
            com.melaik.badboda.settings.AppSettings.current.autoPip
        ) {
            enterPip()
        }
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        inPip.value = isInPictureInPictureMode
    }

    override fun onPause() {
        super.onPause()
        player?.let(::saveCurrent)
    }

    override fun onStop() {
        stopCastListening?.invoke()
        stopCastListening = null
        super.onStop()
        val pip = Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && isInPictureInPictureMode
        if (!pip) player?.pause()
    }

    override fun onDestroy() {
        player?.let { saveCurrent(it); it.release() }
        player = null
        super.onDestroy()
    }

    companion object {
        private const val EXTRA_URIS = "uris"
        private const val EXTRA_TITLES = "titles"
        private const val EXTRA_INDEX = "index"
        private const val EXTRA_FOLDERS = "folders"

        fun intent(context: Context, videos: List<Video>, index: Int) = Intent(context, PlayerActivity::class.java)
            .putStringArrayListExtra(EXTRA_URIS, ArrayList(videos.map { it.uri.toString() }))
            .putStringArrayListExtra(EXTRA_TITLES, ArrayList(videos.map { it.title }))
            .putExtra(EXTRA_INDEX, index)
            .putStringArrayListExtra(EXTRA_FOLDERS, ArrayList(videos.map { it.folderPath }))
    }
}

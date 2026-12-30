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

    /** The VLC engine, when it took over for a file the main player can't play. */
    private var vlc: VlcPlayer? = null

    /** Whichever engine is playing now; the player screen follows it. */
    private val current: Player? get() = vlc ?: player
    private val activePlayer = mutableStateOf<Player?>(null)
    private var session: androidx.media3.session.MediaSession? = null
    val inPip = mutableStateOf(false)

    /** Saved position of the video that was opened, while we ask "resume or start over?". */
    val resumeAsk = mutableStateOf<Long?>(null)

    /** Set when the player was rebuilt (decoder changed): continue without asking. */
    private var forceResume = false

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(com.melaik.badboda.core.common.AppLanguage.wrap(newBase))
        com.melaik.badboda.core.common.Tv.sizeOverride(newBase)?.let { applyOverrideConfiguration(it) }
    }

    private fun renderersFactory(): DefaultRenderersFactory {
        val mode = com.melaik.badboda.settings.AppSettings.current.decoderMode
        val factory = DefaultRenderersFactory(this).setEnableDecoderFallback(true)
        return when (mode) {
            // the phone's own decoders only
            com.melaik.badboda.settings.DecoderMode.HARDWARE ->
                factory.setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_OFF)
            // phone first, FFmpeg for what it can't play (AC3, DTS, TrueHD…)
            com.melaik.badboda.settings.DecoderMode.HYBRID ->
                factory.setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)
            // software first: FFmpeg for sound, the phone's software video decoders before hardware ones
            com.melaik.badboda.settings.DecoderMode.SOFTWARE ->
                factory.setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER)
                    .setMediaCodecSelector { mime, secure, tunneling ->
                        androidx.media3.exoplayer.mediacodec.MediaCodecUtil
                            .getDecoderInfos(mime, secure, tunneling)
                            .sortedBy { if (it.softwareOnly) 0 else 1 }
                    }
        }
    }

    /** Rebuilds the player with another decoder mode and continues where it was. */
    fun switchDecoder(mode: com.melaik.badboda.settings.DecoderMode) {
        com.melaik.badboda.settings.AppSettings.update { it.copy(decoderMode = mode) }
        current?.let(::saveCurrent)
        recreate()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean("force_resume", true)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        forceResume = savedInstanceState?.getBoolean("force_resume") == true
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        hideSystemBars()

        // files without a seek index (half-finished downloads, some recorders) still seek by estimate
        val extractors = androidx.media3.extractor.DefaultExtractorsFactory()
            .setConstantBitrateSeekingEnabled(true)
            .setConstantBitrateSeekingAlwaysEnabled(true)
            .setTsExtractorTimestampSearchBytes(1_500 * 188)
        val exo = ExoPlayer.Builder(this)
            .setRenderersFactory(renderersFactory())
            .setMediaSourceFactory(androidx.media3.exoplayer.source.DefaultMediaSourceFactory(this, extractors))
            // a bigger buffer rides over slow reads after a jump
            .setLoadControl(
                androidx.media3.exoplayer.DefaultLoadControl.Builder()
                    .setBufferDurationsMs(30_000, 120_000, 1_500, 3_000)
                    .build(),
            )
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(),
                true,
            )
            .setHandleAudioBecomingNoisy(true)
            .setSeekBackIncrementMs(10_000)
            .setSeekForwardIncrementMs(10_000)
            .build()
        // fast seek: land on the nearest key frame instead of decoding up to the exact spot,
        // which on videos with far-apart key frames can take long or stall the decoder
        if (com.melaik.badboda.settings.AppSettings.current.fastSeek) {
            exo.setSeekParameters(androidx.media3.exoplayer.SeekParameters.CLOSEST_SYNC)
        }
        // preferred subtitle language from the settings
        com.melaik.badboda.settings.AppSettings.current.subLanguage.takeIf { it.isNotBlank() }?.let { lang ->
            exo.trackSelectionParameters = exo.trackSelectionParameters.buildUpon()
                .setPreferredTextLanguage(lang)
                .build()
        }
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
        activePlayer.value = exo
        // Bluetooth / headset buttons (play, pause, next, previous) control the video
        session = runCatching {
            androidx.media3.session.MediaSession.Builder(this, exo).setId("badboda_video").build()
        }.getOrNull()
        exo.addListener(object : Player.Listener {
            override fun onVideoSizeChanged(videoSize: VideoSize) {
                updatePipParams()
                fitOrientation(videoSize)
            }
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                updatePipParams()
                if (isPlaying) retries = 0
            }

            // formats the main player can't read or decode go to the VLC engine
            override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                val code = error.errorCode
                val unsupported = code == androidx.media3.common.PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED ||
                    code == androidx.media3.common.PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED ||
                    code == androidx.media3.common.PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED ||
                    code == androidx.media3.common.PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES ||
                    code == androidx.media3.common.PlaybackException.ERROR_CODE_DECODER_INIT_FAILED ||
                    code == androidx.media3.common.PlaybackException.ERROR_CODE_DECODING_FAILED
                val item = exo.currentMediaItem
                val pos = exo.currentPosition
                val started = pos > 0 || exo.contentBufferedPosition > 0
                when {
                    // played fine until now (a jump went wrong): try again from the same spot
                    started && retries < 2 -> {
                        retries++
                        exo.seekTo(pos)
                        exo.prepare()
                        exo.play()
                    }
                    // the phone's decoders can't handle this file: the VLC engine takes over where it stopped
                    unsupported || started -> openInVlc(item, pos)
                }
            }

            override fun onTracksChanged(tracks: androidx.media3.common.Tracks) {
                // a video track that no decoder here can show (e.g. WMV3 inside AVI/MKV)
                val video = tracks.groups.filter { it.type == C.TRACK_TYPE_VIDEO }
                if (video.isNotEmpty() && video.none { g -> (0 until g.length).any { g.isTrackSupported(it) } }) {
                    openInVlc(exo.currentMediaItem, exo.currentPosition)
                    return
                }
                // a video file in which the main player found no picture at all
                // (e.g. MOV with ProRes / Animation / PNG frames): only sound or a running clock
                val item = exo.currentMediaItem
                if (tracks.groups.isNotEmpty() && video.isEmpty() && item != null && !isAudioFile(item)) {
                    openInVlc(item, exo.currentPosition)
                }
            }

            override fun onPlaybackStateChanged(state: Int) {
                // ready, but nothing it can play in the file
                if (state == Player.STATE_READY && exo.currentTracks.groups.isEmpty()) {
                    openInVlc(exo.currentMediaItem, exo.currentPosition)
                }
            }
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                if (vlc != null) return
                // the previous video played to its end: mark it as watched
                val previous = currentKey
                if (previous != null && reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) {
                    PlaybackMemory.save(this@PlayerActivity, previous, 1L, 1L, null, asLastPlayed = false)
                }
                currentKey = mediaItem?.mediaId
                // next/previous landed on a WMV, RMVB…: the VLC engine plays it
                if (mediaItem != null && fileExtension(Uri.parse(mediaItem.mediaId)) in VlcPlayerActivity.VLC_ONLY) {
                    openInVlc(mediaItem)
                    return
                }
                mediaItem?.let { item ->
                    folders[item.mediaId]?.let { PlaybackMemory.saveFolder(this@PlayerActivity, it, item.mediaId) }
                    val saved = if (com.melaik.badboda.settings.AppSettings.current.resumeMode != com.melaik.badboda.settings.ResumeMode.START) {
                        PlaybackMemory.position(this@PlayerActivity, item.mediaId)
                    } else {
                        0L
                    }
                    if (saved > 0 && reason != Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT) exo.seekTo(saved)
                }
            }
        })
        load(intent, exo)

        setContent {
            BadbodaTheme {
                val active = activePlayer.value ?: exo
                PlayerScreen(
                    player = active,
                    engine = if (active is VlcPlayer) "VLC" else null,
                    inPip = inPip.value,
                    onBack = { finish() },
                    onEnterPip = { enterPip() },
                    onCastConnected = { castCurrentVideo() },
                    resumeAt = resumeAsk.value,
                    onResumeAnswer = { resume, remember ->
                        val exo2 = current
                        if (exo2 != null) {
                            if (!resume) exo2.seekTo(0)
                            exo2.play()
                        }
                        if (remember) {
                            com.melaik.badboda.settings.AppSettings.update {
                                it.copy(resumeMode = if (resume) com.melaik.badboda.settings.ResumeMode.RESUME else com.melaik.badboda.settings.ResumeMode.START)
                            }
                        }
                        resumeAsk.value = null
                    },
                    onSwitchDecoder = { switchDecoder(it) },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        current?.let(::saveCurrent)
        player?.let { load(intent, it) }
    }

    private fun load(intent: Intent, exo: ExoPlayer) {
        dropVlc()
        val uris = intent.getStringArrayListExtra(EXTRA_URIS)
        folders = uris?.let { u ->
            val f = intent.getStringArrayListExtra(EXTRA_FOLDERS)
            if (f != null && f.size == u.size) u.zip(f).toMap() else null
        }.orEmpty()
        manualOrientation = false
        // a folder or a playlist: start again after the last video, if chosen in Settings
        val s = com.melaik.badboda.settings.AppSettings.current
        repeatAll = !uris.isNullOrEmpty() &&
            (if (intent.getBooleanExtra(EXTRA_PLAYLIST, false)) s.playlistRepeat else s.folderRepeat)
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
        val saved = PlaybackMemory.position(this, items[start].mediaId)
        val mode = com.melaik.badboda.settings.AppSettings.current.resumeMode
        val ask = saved > 0 && !forceResume && mode == com.melaik.badboda.settings.ResumeMode.ASK
        val startPos = when {
            saved <= 0 -> 0L
            forceResume -> saved
            mode == com.melaik.badboda.settings.ResumeMode.START -> 0L
            else -> saved
        }
        forceResume = false
        if (fileExtension(Uri.parse(items[start].mediaId)) in VlcPlayerActivity.VLC_ONLY) {
            openInVlc(items[start], startPos, items, start)
            vlc?.playWhenReady = !ask
            resumeAsk.value = if (ask) saved else null
            return
        }
        exo.repeatMode = if (repeatAll) Player.REPEAT_MODE_ALL else Player.REPEAT_MODE_OFF
        exo.setMediaItems(items, start, startPos)
        exo.prepare()
        // wait for the answer before playing
        exo.playWhenReady = !ask
        resumeAsk.value = if (ask) saved else null
    }

    private fun item(uri: Uri, title: String?) = MediaItem.Builder()
        .setUri(uri)
        .setMediaId(uri.toString())
        .setMediaMetadata(MediaMetadata.Builder().setTitle(title ?: uri.lastPathSegment).build())
        .build()

    private var retries = 0

    /**
     * Hands the queue to the VLC engine at [item], inside this same player screen (same controls,
     * gestures, PiP and headset buttons). [list] is the queue when the main player has none yet.
     */
    /** Start the list again after its last video (folder / playlist setting). */
    private var repeatAll = false

    private fun openInVlc(item: MediaItem?, startMs: Long = -1L, list: List<MediaItem>? = null, listIndex: Int = -1) {
        if (item == null || vlc != null) return
        val exo = player ?: return
        val items = list ?: (0 until exo.mediaItemCount).map { exo.getMediaItemAt(it) }
        if (items.isEmpty()) return
        val index = if (listIndex >= 0) listIndex else items.indexOfFirst { it.mediaId == item.mediaId }.coerceAtLeast(0)
        val start = when {
            startMs >= 0 -> startMs
            com.melaik.badboda.settings.AppSettings.current.resumeMode != com.melaik.badboda.settings.ResumeMode.START ->
                PlaybackMemory.position(this, item.mediaId)
            else -> 0L
        }
        exo.stop()
        val engine = VlcPlayer(this, items, index, start)
        engine.repeatAll = repeatAll
        engine.addListener(vlcListener)
        vlc = engine
        currentKey = items[index].mediaId
        runCatching { session?.player = engine }
        activePlayer.value = engine
    }

    private val thumbHandler = android.os.Handler(android.os.Looper.getMainLooper())

    /**
     * A few seconds into a video the VLC engine plays, one frame is copied off the screen and kept
     * as its thumbnail (only if it has none yet), so WMV/RMVB/… show a real picture in the library.
     * It's a single small copy per video, so it costs nothing noticeable.
     */
    private fun scheduleVlcThumb() {
        val engine = vlc ?: return
        val key = engine.currentMediaItem?.mediaId ?: return
        if (com.melaik.badboda.core.common.VlcThumbs.has(this, key)) return
        thumbHandler.removeCallbacksAndMessages(null)
        thumbHandler.postDelayed({
            if (vlc !== engine || !engine.isPlaying || engine.currentMediaItem?.mediaId != key || isInPictureInPictureMode) return@postDelayed
            engine.snapshot(480) { bmp ->
                if (bmp == null) return@snapshot
                Thread {
                    com.melaik.badboda.core.common.VlcThumbs.save(applicationContext, key, bmp)
                    bmp.recycle()
                }.start()
            }
        }, 4_000)
    }

    /** Back to the main player (a new video was opened). */
    private fun dropVlc() {
        val engine = vlc ?: return
        saveCurrent(engine)
        vlc = null
        player?.let { exo -> runCatching { session?.player = exo }; activePlayer.value = exo }
        engine.removeListener(vlcListener)
        engine.release()
    }

    private val vlcListener = object : Player.Listener {
        override fun onVideoSizeChanged(videoSize: VideoSize) {
            updatePipParams()
            fitOrientation(videoSize)
        }
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            updatePipParams()
            if (isPlaying) scheduleVlcThumb()
        }
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            val previous = currentKey
            if (previous != null && reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) {
                PlaybackMemory.save(this@PlayerActivity, previous, 1L, 1L, null, asLastPlayed = false)
            }
            currentKey = mediaItem?.mediaId
            mediaItem?.let { item -> folders[item.mediaId]?.let { PlaybackMemory.saveFolder(this@PlayerActivity, it, item.mediaId) } }
        }
    }

    private val audioExtensions = setOf("mp3", "m4a", "aac", "flac", "ogg", "opus", "wav", "amr", "mka", "oga")

    private fun isAudioFile(item: MediaItem): Boolean =
        fileExtension(Uri.parse(item.mediaId)) in audioExtensions

    private fun fileExtension(uri: Uri): String {
        val name = runCatching {
            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                if (it.moveToFirst()) it.getString(0) else null
            }
        }.getOrNull() ?: uri.lastPathSegment.orEmpty()
        return name.substringAfterLast('.', "").lowercase()
    }

    private fun displayName(uri: Uri): String? = runCatching {
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0)?.substringBeforeLast('.') else null
        }
    }.getOrNull() ?: uri.lastPathSegment?.substringBeforeLast('.')

    private var folders: Map<String, String> = emptyMap()
    private var currentKey: String? = null

    /** Set by the player screen: gets the remote's keys first (TV, keyboard). */
    var keyHandler: ((android.view.KeyEvent) -> Boolean)? = null

    override fun dispatchKeyEvent(event: android.view.KeyEvent): Boolean =
        keyHandler?.invoke(event) == true || super.dispatchKeyEvent(event)

    /** True after the rotate button was used, so the video's shape doesn't override it. */
    var manualOrientation = false

    private fun fitOrientation(size: VideoSize) {
        // a TV is always landscape; asking for portrait there can turn the whole picture
        if (com.melaik.badboda.core.common.Tv.isTv) return
        if (manualOrientation || size.width == 0 || size.height == 0 || isInPictureInPictureMode) return
        val w = size.width * size.pixelWidthHeightRatio
        requestedOrientation = if (size.height > w) {
            android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
        } else {
            android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        }
    }

    private fun saveCurrent(exo: Player) {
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
        val exo = current ?: return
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
        val size = current?.videoSize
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
                setAutoEnterEnabled(current?.isPlaying == true && com.melaik.badboda.settings.AppSettings.current.autoPip)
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
        if (Build.VERSION.SDK_INT in Build.VERSION_CODES.O until Build.VERSION_CODES.S && current?.isPlaying == true &&
            com.melaik.badboda.settings.AppSettings.current.autoPip
        ) {
            enterPip()
        }
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        inPip.value = isInPictureInPictureMode
        // the small window was closed (swiped away or X): stop the video, don't keep playing sound
        if (!isInPictureInPictureMode && !lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)) {
            current?.let { saveCurrent(it); it.pause() }
            finish()
        }
    }

    override fun onPause() {
        super.onPause()
        current?.let(::saveCurrent)
    }

    override fun onStop() {
        stopCastListening?.invoke()
        stopCastListening = null
        super.onStop()
        val pip = Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && isInPictureInPictureMode
        if (!pip) current?.pause()
    }

    override fun onDestroy() {
        thumbHandler.removeCallbacksAndMessages(null)
        session?.release()
        session = null
        val engine = vlc
        if (engine != null) {
            saveCurrent(engine)
            engine.release()
            vlc = null
        } else {
            player?.let(::saveCurrent)
        }
        player?.release()
        player = null
        super.onDestroy()
    }

    companion object {
        private const val EXTRA_URIS = "uris"
        private const val EXTRA_TITLES = "titles"
        private const val EXTRA_INDEX = "index"
        private const val EXTRA_FOLDERS = "folders"
        private const val EXTRA_PLAYLIST = "playlist"

        fun intent(context: Context, videos: List<Video>, index: Int, playlist: Boolean = false) = Intent(context, PlayerActivity::class.java)
            .putExtra(EXTRA_PLAYLIST, playlist)
            .putStringArrayListExtra(EXTRA_URIS, ArrayList(videos.map { it.uri.toString() }))
            .putStringArrayListExtra(EXTRA_TITLES, ArrayList(videos.map { it.title }))
            .putExtra(EXTRA_INDEX, index)
            .putStringArrayListExtra(EXTRA_FOLDERS, ArrayList(videos.map { it.folderPath }))
    }
}

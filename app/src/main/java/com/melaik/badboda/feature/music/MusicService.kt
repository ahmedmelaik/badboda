package com.melaik.badboda.feature.music

import android.os.SystemClock
import com.melaik.badboda.core.common.BadbodaStats
import android.app.PendingIntent
import android.content.Intent
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.melaik.badboda.feature.music.widget.MusicWidget
import com.melaik.badboda.feature.music.widget.WidgetNowPlaying
import com.melaik.badboda.feature.music.stage.SongStage
import com.melaik.badboda.feature.music.stage.StageStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Background music playback for Badboda's Music tab, with the standard
 * media notification and lock-screen controls. Also runs the sleep timer,
 * equalizer, playback speed, audiobook progress and the home-screen widget.
 */
class MusicService : MediaSessionService() {

    private var mediaSession: MediaSession? = null
    private var exoPlayer: ExoPlayer? = null
    private var equalizer: EqualizerController? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var sleepJob: Job? = null
    private var widgetArtId: String? = null
    private var widgetArt: Bitmap? = null

    override fun onCreate() {
        super.onCreate()
        MusicStore.init(this)
        // FFmpeg decoders as a fallback, so formats the phone can't play itself still work
        val renderers = runCatching {
            SoundTap.renderers(applicationContext)
                .setExtensionRendererMode(androidx.media3.exoplayer.DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)
                .setEnableDecoderFallback(true)
        }.getOrNull()
        val player = ExoPlayer.Builder(this)
            .apply { renderers?.let { setRenderersFactory(it) } }
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .setUsage(C.USAGE_MEDIA)
                    .build(),
                true,
            )
            .setHandleAudioBecomingNoisy(true)
            .build()
        exoPlayer = player
        player.setPlaybackSpeed(MusicStore.playbackSpeed.value)

        val builder = MediaSession.Builder(this, player).setId(SESSION_ID)
        packageManager.getLaunchIntentForPackage(packageName)?.let { launchIntent ->
            builder.setSessionActivity(
                PendingIntent.getActivity(
                    this,
                    0,
                    launchIntent,
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                ),
            )
        }
        mediaSession = builder.build()
        restoreQueue(player)
        audioSession.value = player.audioSessionId
        attachEqualizer(player.audioSessionId)

        player.addListener(
            object : Player.Listener {
                override fun onPlaybackParametersChanged(playbackParameters: androidx.media3.common.PlaybackParameters) {
                    SoundTap.onPlayback(player.isPlaying, playbackParameters.speed)
                }

                override fun onIsPlayingChanged(isPlaying: Boolean) {
                    SoundTap.onPlayback(isPlaying, player.playbackParameters.speed)
                    saveBookProgress()
                    saveQueue()
                    handler.removeCallbacks(progressSaver)
                    if (isPlaying) handler.postDelayed(progressSaver, SAVE_INTERVAL_MS)
                }

                override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                    saveBookProgress()
                    saveQueue()
                    itemListenedMs = 0L
                    itemCounted = false
                    StageStore.partOf(mediaItem?.mediaId)?.let { player.seekTo(it.partFrom) }
                    if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) {
                        fadeInStartedAt = SystemClock.elapsedRealtime()
                    } else {
                        fadeInStartedAt = 0L
                    }
                }

                override fun onAudioSessionIdChanged(audioSessionId: Int) {
                    audioSession.value = audioSessionId
                    attachEqualizer(audioSessionId)
                }

                override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                    // "end of track" sleep timer fired
                    if (!playWhenReady && reason == Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM) {
                        player.pauseAtEndOfMediaItems = false
                        SleepTimer.cancel()
                    }
                }

                override fun onEvents(player: Player, events: Player.Events) {
                    // only redraw the home-screen widget when something it shows changed
                    if (events.containsAny(
                            Player.EVENT_MEDIA_ITEM_TRANSITION,
                            Player.EVENT_IS_PLAYING_CHANGED,
                            Player.EVENT_MEDIA_METADATA_CHANGED,
                        )
                    ) {
                        updateWidget()
                    }
                    if (events.contains(Player.EVENT_IS_PLAYING_CHANGED) && player.isPlaying) errorsInARow = 0
                }

                override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                    val current = player.currentMediaItem
                    if (current?.mediaId?.startsWith(RADIO_PREFIX) == true) {
                        retryRadio(current)
                        return
                    }
                    // a broken or unsupported file shouldn't stop the whole queue: skip it
                    errorsInARow++
                    if (errorsInARow <= MAX_SKIPS && player.hasNextMediaItem()) {
                        player.seekToNextMediaItem()
                        player.prepare()
                        player.play()
                    }
                }
            },
        )

        // a station started fine: it may be retried again later
        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (isPlaying) player.currentMediaItem?.mediaId?.let { radioRetried.remove(it) }
            }
        })

        // Equalizer settings
        scope.launch {
            combine(MusicStore.eqEnabled, MusicStore.eqPreset, MusicStore.eqCustom) { on, preset, custom ->
                Triple(on, preset, custom)
            }.collect { (on, preset, custom) -> equalizer?.apply(on, preset, custom) }
        }
        // Sleep timer
        scope.launch {
            SleepTimer.current.collect { state -> onSleepTimer(state) }
        }
        // songs set to play only from one time to another
        StageStore.init(this)
        scope.launch {
            while (true) {
                val part = if (player.isPlaying) StageStore.partOf(player.currentMediaItem?.mediaId) else null
                if (part != null) keepInPart(player, part)
                delay(if (part != null) 50L else 300L)
            }
        }
        // listening stats, play counts and crossfade
        scope.launch {
            var pendingStatsMs = 0L
            var lastTick = SystemClock.elapsedRealtime()
            while (true) {
                // tick often only while playing; idle checks are cheap and rare
                delay(if (player.isPlaying) TICK_MS else 1_000L)
                val now = SystemClock.elapsedRealtime()
                val step = (now - lastTick).coerceIn(0L, 2_000L)
                lastTick = now
                if (!player.isPlaying) {
                    if (pendingStatsMs > 0) {
                        BadbodaStats.addMusic(this@MusicService, pendingStatsMs, lastArtist)
                        pendingStatsMs = 0L
                    }
                    continue
                }
                val item = player.currentMediaItem
                lastArtist = item?.mediaMetadata?.artist?.toString()
                pendingStatsMs += step
                itemListenedMs += step
                if (pendingStatsMs >= 10_000L) {
                    BadbodaStats.addMusic(this@MusicService, pendingStatsMs, lastArtist)
                    pendingStatsMs = 0L
                }
                val songId = item?.mediaId?.toLongOrNull()
                if (!itemCounted && songId != null) {
                    val dur = player.duration
                    val needed = if (dur > 0) minOf(30_000L, dur / 2) else 30_000L
                    if (itemListenedMs >= needed) {
                        itemCounted = true
                        MusicStore.recordPlay(songId)
                    }
                }
                applyCrossfade(player)
            }
        }
        updateWidget()
    }

    private fun keepInPart(player: ExoPlayer, part: SongStage) {
        val position = player.currentPosition
        when {
            position < part.partFrom - 250 -> player.seekTo(part.partFrom)
            position < part.partTo -> Unit
            part.partLoop || player.repeatMode == Player.REPEAT_MODE_ONE -> player.seekTo(part.partFrom)
            player.hasNextMediaItem() -> player.seekToNextMediaItem()
            else -> {
                player.pause()
                player.seekTo(part.partFrom)
            }
        }
    }

    private var errorsInARow = 0
    private var itemListenedMs = 0L
    private var itemCounted = false
    private var lastArtist: String? = null
    private var fadeInStartedAt = 0L

    /** Lowers the volume at the end of a song and raises it at the start of the next. */
    private fun applyCrossfade(player: ExoPlayer) {
        if (SleepTimer.current.value != null) return
        val fadeMs = MusicStore.crossfadeSeconds.value * 1000L
        if (fadeMs <= 0L) {
            if (player.volume != 1f) player.volume = 1f
            return
        }
        var volume = 1f
        val duration = player.duration
        if (duration != C.TIME_UNSET && duration > fadeMs * 2 && player.hasNextMediaItem()) {
            val remaining = duration - player.currentPosition
            if (remaining < fadeMs) volume = (remaining.toFloat() / fadeMs).coerceIn(0.05f, 1f)
        }
        if (fadeInStartedAt > 0L) {
            val since = SystemClock.elapsedRealtime() - fadeInStartedAt
            if (since < fadeMs) {
                volume = minOf(volume, (since.toFloat() / fadeMs).coerceIn(0.05f, 1f))
            } else {
                fadeInStartedAt = 0L
            }
        }
        if (player.volume != volume) player.volume = volume
    }

    private fun attachEqualizer(sessionId: Int) {
        if (sessionId <= 0) return
        equalizer?.release()
        equalizer = EqualizerController(sessionId).also {
            it.apply(MusicStore.eqEnabled.value, MusicStore.eqPreset.value, MusicStore.eqCustom.value)
        }
    }

    private fun onSleepTimer(state: SleepTimerState?) {
        val player = exoPlayer ?: return
        sleepJob?.cancel()
        player.volume = 1f
        player.pauseAtEndOfMediaItems = state?.endOfTrack == true
        val endAt = state?.endAtMillis ?: return
        sleepJob = scope.launch {
            val fadeMs = 12_000L
            val untilFade = endAt - System.currentTimeMillis() - fadeMs
            if (untilFade > 0) delay(untilFade)
            // gentle fade-out, then pause
            val steps = 24
            for (i in steps downTo 0) {
                player.volume = i / steps.toFloat()
                delay(fadeMs / steps)
            }
            player.pause()
            player.volume = 1f
            SleepTimer.cancel()
        }
    }

    private fun updateWidget() {
        val player = exoPlayer ?: return
        val item = player.currentMediaItem
        val id = item?.mediaId
        val state = WidgetNowPlaying(
            title = item?.mediaMetadata?.title?.toString(),
            artist = item?.mediaMetadata?.artist?.toString(),
            isPlaying = player.isPlaying,
            art = if (id == widgetArtId) widgetArt else null,
        )
        MusicWidget.update(this, state)
        if (id != null && id != widgetArtId) {
            widgetArtId = id
            widgetArt = null
            val song = id.toLongOrNull()?.let { TagEditor.songById(it) }
            if (song != null) {
                scope.launch {
                    val bitmap = AlbumArtLoader.load(this@MusicService, song)?.asAndroidBitmap()
                    val small = bitmap?.let {
                        withContext(Dispatchers.Default) {
                            Bitmap.createScaledBitmap(it.copy(Bitmap.Config.ARGB_8888, false), 240, 240, true)
                        }
                    }
                    if (widgetArtId == id) {
                        widgetArt = small
                        MusicWidget.update(this@MusicService, state.copy(art = small, isPlaying = player.isPlaying))
                    }
                }
            }
        }
    }

    private val handler = Handler(Looper.getMainLooper())
    private val progressSaver = object : Runnable {
        override fun run() {
            saveBookProgress()
            saveQueue()
            handler.postDelayed(this, SAVE_INTERVAL_MS)
        }
    }

    private fun saveBookProgress() {
        val player = mediaSession?.player ?: return
        val item = player.currentMediaItem ?: return
        val folder = item.mediaMetadata.extras?.getString(EXTRA_FOLDER) ?: return
        if (!MusicStore.isAudiobookFolder(folder)) return
        val songId = item.mediaId.toLongOrNull() ?: return
        MusicStore.saveBookProgress(folder, songId, player.currentPosition)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? =
        mediaSession

    override fun onTaskRemoved(rootIntent: Intent?) {
        saveQueue()
        val player = mediaSession?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        saveBookProgress()
        saveQueue()
        handler.removeCallbacks(progressSaver)
        scope.cancel()
        equalizer?.release()
        equalizer = null
        MusicWidget.update(this, WidgetNowPlaying())
        mediaSession?.run {
            player.release()
            release()
        }
        mediaSession = null
        exoPlayer = null
        audioSession.value = 0
        super.onDestroy()
    }

    companion object {
        const val SESSION_ID = "badboda_music"

        /** Audio session of the music player, used by the real-time visualizer. */
        val audioSession = MutableStateFlow(0)
        private const val SAVE_INTERVAL_MS = 5_000L
        private const val TICK_MS = 150L
        private const val MAX_SKIPS = 5
    }

    private val radioRetried = HashSet<String>()

    /** A station that stopped working: ask the directory for its current address and try once more. */
    private fun retryRadio(item: androidx.media3.common.MediaItem) {
        val p = exoPlayer ?: return
        val id = item.mediaId
        val station = item.mediaMetadata.extras?.getString("radio_json")?.let {
            runCatching { kotlinx.serialization.json.Json.decodeFromString(RadioStation.serializer(), it) }.getOrNull()
        }
        if (station == null || !radioRetried.add(id)) {
            android.widget.Toast.makeText(this, com.melaik.badboda.R.string.badboda_radio_failed, android.widget.Toast.LENGTH_LONG).show()
            return
        }
        scope.launch {
            val fresh = RadioRepository.refresh(station)
            val index = p.currentMediaItemIndex
            if (fresh != null && index >= 0 && p.currentMediaItem?.mediaId == id) {
                p.replaceMediaItem(index, fresh.toMediaItem())
                p.prepare()
                p.play()
            } else {
                android.widget.Toast.makeText(this@MusicService, com.melaik.badboda.R.string.badboda_radio_failed, android.widget.Toast.LENGTH_LONG).show()
            }
        }
    }


    // ── picking up where you left off ──
    // The queue, the song and the spot in it are saved while playing, and put back (paused)
    // the next time the app starts, so the mini player shows the song ready to continue.

    private val queuePrefs by lazy { getSharedPreferences("music_queue", MODE_PRIVATE) }

    // the list itself is only rewritten when it changed; the 5-second ticks just store the spot
    private var savedQueueKey = 0

    private fun saveQueue() {
        val player = exoPlayer ?: return
        if (restoring || player.mediaItemCount == 0) return
        val key = (0 until player.mediaItemCount).fold(player.mediaItemCount) { h, i -> 31 * h + player.getMediaItemAt(i).mediaId.hashCode() }
        if (key == savedQueueKey) {
            queuePrefs.edit()
                .putInt("index", player.currentMediaItemIndex)
                .putLong("position", player.currentPosition.coerceAtLeast(0))
                .apply()
            return
        }
        savedQueueKey = key
        val ids = (0 until player.mediaItemCount).map { player.getMediaItemAt(it) }
        // songs are saved by id; radio stations with their details
        val entries = ids.map { item ->
            if (item.mediaId.startsWith(RADIO_PREFIX)) {
                "r:" + (item.mediaMetadata.extras?.getString("radio_json") ?: return)
            } else {
                "s:" + (item.mediaId.toLongOrNull() ?: return)
            }
        }
        queuePrefs.edit()
            .putString("items", org.json.JSONArray(entries.takeLast(2000)).toString())
            .putInt("index", player.currentMediaItemIndex)
            .putLong("position", player.currentPosition.coerceAtLeast(0))
            .apply()
    }

    @Volatile private var restoring = false

    private fun restoreQueue(player: ExoPlayer) {
        val raw = queuePrefs.getString("items", null) ?: return
        val index = queuePrefs.getInt("index", 0)
        val position = queuePrefs.getLong("position", 0)
        restoring = true
        scope.launch {
            try {
                val entries = runCatching { org.json.JSONArray(raw) }.getOrNull() ?: return@launch
                val songs = MusicLibrary.loadSongs(this@MusicService).associateBy { it.id }
                val items = (0 until entries.length()).mapNotNull { i ->
                    val e = entries.optString(i)
                    when {
                        e.startsWith("s:") -> e.substring(2).toLongOrNull()?.let { songs[it] }?.toMediaItem()
                        e.startsWith("r:") -> runCatching {
                            kotlinx.serialization.json.Json.decodeFromString(RadioStation.serializer(), e.substring(2)).toMediaItem()
                        }.getOrNull()
                        else -> null
                    }
                }
                // something started playing meanwhile: leave it alone
                if (items.isEmpty() || player.mediaItemCount > 0) return@launch
                val start = index.coerceIn(0, items.lastIndex)
                player.setMediaItems(items, start, if (start == index) position else 0L)
                player.playWhenReady = false
                player.prepare()
            } finally {
                restoring = false
            }
        }
    }

}

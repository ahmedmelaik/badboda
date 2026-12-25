package com.melaik.badboda.feature.music

import android.content.ComponentName
import android.content.ContentUris
import android.content.Context
import android.os.Bundle
import android.provider.MediaStore
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

private const val EXTRA_ALBUM_ID = "badboda_album_id"
const val EXTRA_FOLDER = "badboda_folder"

/** App-wide connection to [MusicService]. */
object BadbodaMusic {
    private val controllerState = MutableStateFlow<MediaController?>(null)
    val controller: StateFlow<MediaController?> = controllerState.asStateFlow()

    private var connecting = false
    private val pending = mutableListOf<(MediaController) -> Unit>()

    fun connect(context: Context) {
        if (controllerState.value != null || connecting) return
        connecting = true
        val app = context.applicationContext
        val token = SessionToken(app, ComponentName(app, MusicService::class.java))
        val future = MediaController.Builder(app, token).buildAsync()
        future.addListener(
            {
                connecting = false
                val controller = runCatching { future.get() }.getOrNull() ?: return@addListener
                controllerState.value = controller
                val actions = pending.toList()
                pending.clear()
                actions.forEach { it(controller) }
            },
            ContextCompat.getMainExecutor(app),
        )
    }

    /** Runs [action] on the controller, connecting to the music service first if needed. */
    fun control(context: Context, action: (MediaController) -> Unit) = withController(context, action)

    private fun withController(context: Context, action: (MediaController) -> Unit) {
        val controller = controllerState.value
        if (controller != null) {
            action(controller)
        } else {
            pending += action
            connect(context)
        }
    }

    fun playSongs(
        context: Context,
        songs: List<Song>,
        startIndex: Int = 0,
        shuffle: Boolean = false,
        startPositionMs: Long = 0L,
    ) {
        if (songs.isEmpty()) return
        val generation = ++queueGeneration
        withController(context) { controller ->
            controller.shuffleModeEnabled = shuffle
            val start = if (shuffle) songs.indices.random() else startIndex.coerceIn(0, songs.lastIndex)
            val position = if (shuffle) 0L else startPositionMs
            if (songs.size <= QUICK_START_LIMIT) {
                controller.setMediaItems(songs.map { it.toMediaItem() }, start, position)
                controller.prepare()
                controller.play()
                return@withController
            }
            // big lists: start the chosen song right away, then fill the queue around it
            // in small pieces so the app doesn't freeze while sending thousands of songs
            controller.setMediaItem(songs[start].toMediaItem(), position)
            controller.prepare()
            controller.play()
            val before = songs.subList(0, start)
            val after = songs.subList(start + 1, songs.size)
            val chunks = mutableListOf<Pair<Int?, List<Song>>>()
            after.chunked(QUEUE_CHUNK).forEach { chunks += null to it }
            var insertAt = 0
            before.chunked(QUEUE_CHUNK).forEach {
                chunks += insertAt to it
                insertAt += it.size
            }
            fun addNext(i: Int) {
                if (i >= chunks.size || generation != queueGeneration) return
                val (index, part) = chunks[i]
                val items = part.map { it.toMediaItem() }
                if (index == null) controller.addMediaItems(items) else controller.addMediaItems(index, items)
                queueHandler.postDelayed({ addNext(i + 1) }, 40)
            }
            queueHandler.postDelayed({ addNext(0) }, 300)
        }
    }

    private const val QUICK_START_LIMIT = 150
    private const val QUEUE_CHUNK = 200
    private var queueGeneration = 0
    private val queueHandler = android.os.Handler(android.os.Looper.getMainLooper())

    /** Call before replacing the queue some other way, so pending pieces aren't added to it. */
    fun cancelQueueFill() {
        queueGeneration++
    }
}

fun Song.toMediaItem(): MediaItem = MediaItem.Builder()
    .setMediaId(id.toString())
    .setUri(uri)
    .setMediaMetadata(
        MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(artist)
            .setAlbumTitle(album)
            .setArtworkUri(MusicLibrary.albumArtUri(albumId))
            .setExtras(
                Bundle().apply {
                    putLong(EXTRA_ALBUM_ID, albumId)
                    putString(EXTRA_FOLDER, folderPath)
                },
            )
            .build(),
    )
    .build()

/** Snapshot of what's playing, kept in sync with the controller for Compose. */
@Stable
class MusicPlayerState {
    var controller by mutableStateOf<MediaController?>(null)
        internal set
    var mediaId by mutableStateOf<String?>(null)
        private set
    var title by mutableStateOf("")
        private set
    var artist by mutableStateOf("")
        private set
    var albumId by mutableLongStateOf(-1L)
        private set
    var isPlaying by mutableStateOf(false)
        private set
    var positionMs by mutableLongStateOf(0L)
        internal set
    var durationMs by mutableLongStateOf(0L)
        internal set
    var shuffle by mutableStateOf(false)
        private set
    var repeatMode by mutableIntStateOf(Player.REPEAT_MODE_OFF)
        private set
    var queue by mutableStateOf<List<MediaItem>>(emptyList())
        private set
    var currentIndex by mutableIntStateOf(0)
        private set
    var speed by mutableStateOf(1f)
        private set
    var artworkUri by mutableStateOf<android.net.Uri?>(null)
        private set

    val isRadio: Boolean get() = mediaId?.startsWith(RADIO_PREFIX) == true

    val hasMedia: Boolean get() = mediaId != null

    /** The currently playing song as a [Song] (for album art). */
    val currentSong: Song?
        get() {
            val id = mediaId?.toLongOrNull() ?: return null
            MusicLibrary.cachedSongs().firstOrNull { it.id == id }?.let { return it }
            val uri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)
            return Song(id, uri, title, artist, "", albumId, durationMs, 0)
        }

    internal fun sync(player: Player) {
        val item = player.currentMediaItem
        mediaId = item?.mediaId
        title = item?.mediaMetadata?.title?.toString().orEmpty()
        artist = item?.mediaMetadata?.artist?.toString().orEmpty()
        albumId = item?.mediaMetadata?.extras?.getLong(EXTRA_ALBUM_ID, -1L) ?: -1L
        isPlaying = player.isPlaying
        shuffle = player.shuffleModeEnabled
        repeatMode = player.repeatMode
        currentIndex = player.currentMediaItemIndex
        // the queue list only changes when its songs do; rebuilding it on every event made the
        // up-next list re-check all its rows each time
        val count = player.mediaItemCount
        val sameQueue = count == queue.size && (0 until count).all { player.getMediaItemAt(it).mediaId == queue[it].mediaId }
        if (!sameQueue) queue = List(count) { player.getMediaItemAt(it) }
        positionMs = player.currentPosition
        durationMs = player.duration.coerceAtLeast(0L)
        speed = player.playbackParameters.speed
        artworkUri = item?.mediaMetadata?.artworkUri
    }

    fun changeSpeed(value: Float) {
        controller?.setPlaybackSpeed(value)
        MusicStore.setPlaybackSpeed(value)
    }

    /** Folder of the current song (to know if it's an audiobook). */
    val currentFolder: String?
        get() = controller?.currentMediaItem?.mediaMetadata?.extras?.getString(EXTRA_FOLDER)

    fun togglePlay() {
        val c = controller ?: return
        if (c.isPlaying) {
            c.pause()
        } else {
            if (c.playbackState == Player.STATE_ENDED) c.seekTo(0, 0L)
            if (c.playbackState == Player.STATE_IDLE) c.prepare()
            c.play()
        }
    }

    fun next() = controller?.seekToNextMediaItem()

    /** Stops the music and clears the queue, which hides the mini player. */
    fun close() {
        controller?.run {
            stop()
            clearMediaItems()
        }
    }
    fun previous() = controller?.seekToPreviousMediaItem()
    fun seekTo(ms: Long) = controller?.seekTo(ms)
    fun playAt(index: Int) = controller?.run {
        seekToDefaultPosition(index)
        play()
    }

    fun toggleShuffle() {
        controller?.let { it.shuffleModeEnabled = !it.shuffleModeEnabled }
    }

    fun cycleRepeat() {
        controller?.let {
            it.repeatMode = when (it.repeatMode) {
                Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                else -> Player.REPEAT_MODE_OFF
            }
        }
    }
}

@Composable
fun rememberMusicPlayerState(): MusicPlayerState {
    val context = LocalContext.current
    MusicStore.init(context)
    val controller by BadbodaMusic.controller.collectAsState()
    val state = remember { MusicPlayerState() }

    LaunchedEffect(Unit) { BadbodaMusic.connect(context) }

    DisposableEffect(controller) {
        val c = controller
        state.controller = c
        if (c == null) return@DisposableEffect onDispose { }
        state.sync(c)
        val listener = object : Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) {
                state.sync(player)
            }
        }
        c.addListener(listener)
        onDispose { c.removeListener(listener) }
    }

    LaunchedEffect(controller, state.isPlaying) {
        val c = controller ?: return@LaunchedEffect
        while (true) {
            state.positionMs = c.currentPosition
            state.durationMs = c.duration.coerceAtLeast(0L)
            if (!state.isPlaying) break
            delay(250)
        }
    }
    return state
}

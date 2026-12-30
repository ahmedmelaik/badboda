package com.melaik.badboda.player

import android.content.Context
import android.net.Uri
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.TextureView
import android.view.View
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.SimpleBasePlayer
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import org.videolan.libvlc.LibVLC
import org.videolan.libvlc.Media
import org.videolan.libvlc.MediaPlayer
import org.videolan.libvlc.interfaces.IMedia

/**
 * The VLC engine (libVLC, LGPL) behind the normal Media3 [Player] interface, so the app's own
 * player screen — controls, gestures, A-B, speed, PiP, headset buttons — works the same for the
 * formats the main player can't open (WMV/ASF, RMVB, ProRes MOV…).
 */
@UnstableApi
class VlcPlayer(
    private val context: Context,
    items: List<MediaItem>,
    startIndex: Int,
    startPositionMs: Long,
) : SimpleBasePlayer(Looper.getMainLooper()) {

    private val libVlc = LibVLC(context, arrayListOf("--audio-time-stretch"))
    private val mp = MediaPlayer(libVlc)

    private var playlist: List<MediaItem> = items

    /** Start the list again after its last item. */
    var repeatAll = false
    private var index = startIndex.coerceIn(0, (items.size - 1).coerceAtLeast(0))
    private var playWhenReady = true
    private var state = Player.STATE_BUFFERING
    private var lengthMs = C.TIME_UNSET
    private var videoSize = VideoSize.UNKNOWN
    private var speed = 1f
    private var error: PlaybackException? = null
    private var firstFrame = false
    private var released = false
    private var pfd: ParcelFileDescriptor? = null

    /** Where a seek is going, shown until VLC reports the new time (so the bar doesn't jump back). */
    private var seekTarget: Long? = null
    private var lastTime = 0L

    private var videoView: View? = null
    private val sizeWatcher = View.OnLayoutChangeListener { v, _, _, _, _, _, _, _, _ ->
        if (v.width > 0 && v.height > 0) mp.vlcVout.setWindowSize(v.width, v.height)
    }

    init {
        mp.setEventListener(::onEvent)
        if (playlist.isNotEmpty()) load(index, startPositionMs)
    }

    private fun uriOf(item: MediaItem): Uri = item.localConfiguration?.uri ?: Uri.parse(item.mediaId)

    private fun load(i: Int, startMs: Long) {
        index = i
        lengthMs = C.TIME_UNSET
        videoSize = VideoSize.UNKNOWN
        error = null
        state = Player.STATE_BUFFERING
        seekTarget = null
        lastTime = startMs.coerceAtLeast(0)
        runCatching { pfd?.close() }
        pfd = null
        val media = mediaFor(uriOf(playlist[i]))
        media.setHWDecoderEnabled(true, false)
        if (startMs > 0) media.addOption(":start-time=${startMs / 1000.0}")
        mp.media = media
        media.release()
        mp.rate = speed
        // VLC always starts playing; a paused start is paused as soon as it does
        mp.play()
        invalidateState()
    }

    /** MediaStore files are opened by their real path, other content by a file descriptor. */
    private fun mediaFor(uri: Uri): Media = when (uri.scheme) {
        "file" -> Media(libVlc, uri.path!!)
        "content" -> mediaPath(uri)?.let { Media(libVlc, it) }
            ?: runCatching {
                context.contentResolver.openFileDescriptor(uri, "r")?.also { pfd = it }?.let { Media(libVlc, it.fileDescriptor) }
            }.getOrNull()
            ?: Media(libVlc, uri)
        else -> Media(libVlc, uri)
    }

    private fun mediaPath(uri: Uri): String? = runCatching {
        if (uri.authority != android.provider.MediaStore.AUTHORITY) return null
        @Suppress("DEPRECATION")
        context.contentResolver.query(uri, arrayOf(android.provider.MediaStore.MediaColumns.DATA), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }?.takeIf { java.io.File(it).canRead() }
    }.getOrNull()

    private fun onEvent(e: MediaPlayer.Event) {
        if (released) return
        when (e.type) {
            MediaPlayer.Event.Opening -> state = Player.STATE_BUFFERING
            MediaPlayer.Event.Playing -> {
                state = Player.STATE_READY
                if (!playWhenReady) mp.pause()
            }
            MediaPlayer.Event.Paused -> if (state != Player.STATE_ENDED) state = Player.STATE_READY
            MediaPlayer.Event.Buffering -> if (e.buffering >= 100f && state == Player.STATE_BUFFERING) state = Player.STATE_READY
            MediaPlayer.Event.TimeChanged -> {
                lastTime = e.timeChanged
                seekTarget = null
                return // position is read live; no need to rebuild the state every tick
            }
            MediaPlayer.Event.LengthChanged -> lengthMs = e.lengthChanged
            MediaPlayer.Event.Vout -> if (e.voutCount > 0) {
                readVideoSize()
                firstFrame = true
            }
            MediaPlayer.Event.ESAdded, MediaPlayer.Event.ESSelected -> readVideoSize()
            MediaPlayer.Event.EndReached -> {
                if (index < playlist.lastIndex) {
                    load(index + 1, 0)
                    return
                }
                if (repeatAll && playlist.isNotEmpty()) {
                    load(0, 0)
                    return
                }
                lastTime = lengthMs.coerceAtLeast(0)
                state = Player.STATE_ENDED
            }
            MediaPlayer.Event.EncounteredError -> {
                error = PlaybackException("VLC could not play this file", null, PlaybackException.ERROR_CODE_DECODING_FAILED)
                state = Player.STATE_IDLE
            }
            else -> return
        }
        invalidateState()
    }

    private fun readVideoSize() {
        val t = mp.currentVideoTrack ?: return
        if (t.width <= 0 || t.height <= 0) return
        val sar = if (t.sarNum > 0 && t.sarDen > 0) t.sarNum.toFloat() / t.sarDen else 1f
        val size = VideoSize(t.width, t.height, sar)
        if (size != videoSize) videoSize = size
    }

    override fun getState(): State {
        val commands = Player.Commands.Builder().addAll(
            Player.COMMAND_PLAY_PAUSE,
            Player.COMMAND_PREPARE,
            Player.COMMAND_STOP,
            Player.COMMAND_RELEASE,
            Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM,
            Player.COMMAND_SEEK_TO_DEFAULT_POSITION,
            Player.COMMAND_SEEK_BACK,
            Player.COMMAND_SEEK_FORWARD,
            Player.COMMAND_SEEK_TO_MEDIA_ITEM,
            Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM,
            Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
            Player.COMMAND_SEEK_TO_PREVIOUS,
            Player.COMMAND_SEEK_TO_NEXT,
            Player.COMMAND_SET_SPEED_AND_PITCH,
            Player.COMMAND_GET_CURRENT_MEDIA_ITEM,
            Player.COMMAND_GET_TIMELINE,
            Player.COMMAND_GET_METADATA,
            Player.COMMAND_SET_MEDIA_ITEM,
            Player.COMMAND_SET_VIDEO_SURFACE,
        ).build()
        val items = playlist.mapIndexed { i, item ->
            MediaItemData.Builder(i)
                .setMediaItem(item)
                .setDurationUs(if (i == index && lengthMs > 0) lengthMs * 1000 else C.TIME_UNSET)
                .setIsSeekable(true)
                .build()
        }
        if (released) return State.Builder().setAvailableCommands(Player.Commands.EMPTY).build()
        val newFrame = firstFrame
        firstFrame = false
        return State.Builder()
            .setAvailableCommands(commands)
            .setPlayWhenReady(playWhenReady, Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST)
            .setPlaybackState(if (playlist.isEmpty() || error != null) Player.STATE_IDLE else state)
            .setPlayerError(error)
            .setPlaylist(items)
            .setCurrentMediaItemIndex(if (playlist.isEmpty()) C.INDEX_UNSET else index)
            .setContentPositionMs {
                seekTarget ?: if (!released && mp.isPlaying) mp.time.coerceAtLeast(0) else lastTime
            }
            .setPlaybackParameters(PlaybackParameters(speed))
            .setVideoSize(videoSize)
            .setNewlyRenderedFirstFrame(newFrame)
            .setSeekBackIncrementMs(10_000)
            .setSeekForwardIncrementMs(10_000)
            .build()
    }

    override fun handleSetPlayWhenReady(playWhenReady: Boolean): ListenableFuture<*> {
        if (released) return Futures.immediateVoidFuture()
        this.playWhenReady = playWhenReady
        if (playWhenReady) {
            if (state == Player.STATE_ENDED) load(index, 0) else mp.play()
        } else {
            mp.pause()
        }
        return Futures.immediateVoidFuture()
    }

    override fun handlePrepare(): ListenableFuture<*> {
        if (released) return Futures.immediateVoidFuture()
        if (error != null && playlist.isNotEmpty()) load(index, lastTime)
        return Futures.immediateVoidFuture()
    }

    override fun handleStop(): ListenableFuture<*> {
        if (released) return Futures.immediateVoidFuture()
        mp.stop()
        state = Player.STATE_IDLE
        return Futures.immediateVoidFuture()
    }

    override fun handleRelease(): ListenableFuture<*> {
        if (released) return Futures.immediateVoidFuture()
        // order matters: stop, take the picture off the screen's surface, then free the engine
        runCatching { mp.setEventListener(null) }
        runCatching { mp.stop() }
        detachVideo()
        released = true
        runCatching { mp.release() }
        runCatching { libVlc.release() }
        runCatching { pfd?.close() }
        return Futures.immediateVoidFuture()
    }

    override fun handleSeek(mediaItemIndex: Int, positionMs: Long, seekCommand: Int): ListenableFuture<*> {
        if (released) return Futures.immediateVoidFuture()
        val target = if (positionMs == C.TIME_UNSET) 0L else positionMs.coerceAtLeast(0)
        if (mediaItemIndex != C.INDEX_UNSET && mediaItemIndex != index) {
            load(mediaItemIndex, target)
        } else {
            if (state == Player.STATE_ENDED) {
                load(index, target)
            } else {
                seekTarget = target
                lastTime = target
                mp.setTime(target)
            }
        }
        return Futures.immediateVoidFuture()
    }

    override fun handleSetPlaybackParameters(playbackParameters: PlaybackParameters): ListenableFuture<*> {
        if (released) return Futures.immediateVoidFuture()
        speed = playbackParameters.speed
        mp.rate = speed
        return Futures.immediateVoidFuture()
    }

    override fun handleSetMediaItems(mediaItems: MutableList<MediaItem>, startIndex: Int, startPositionMs: Long): ListenableFuture<*> {
        playlist = mediaItems.toList()
        if (playlist.isNotEmpty()) {
            val i = if (startIndex == C.INDEX_UNSET) 0 else startIndex.coerceIn(0, playlist.lastIndex)
            load(i, if (startPositionMs == C.TIME_UNSET) 0 else startPositionMs)
        } else {
            mp.stop()
        }
        return Futures.immediateVoidFuture()
    }

    override fun handleSetVideoOutput(videoOutput: Any): ListenableFuture<*> {
        if (released) return Futures.immediateVoidFuture()
        detachVideo()
        val vout = mp.vlcVout
        when (videoOutput) {
            is SurfaceView -> vout.setVideoView(videoOutput)
            is TextureView -> vout.setVideoView(videoOutput)
            is SurfaceHolder -> vout.setVideoSurface(videoOutput.surface, videoOutput)
            is android.view.Surface -> vout.setVideoSurface(videoOutput, null)
            else -> return Futures.immediateVoidFuture()
        }
        vout.attachViews()
        (videoOutput as? View)?.let { v ->
            videoView = v
            v.addOnLayoutChangeListener(sizeWatcher)
            if (v.width > 0 && v.height > 0) vout.setWindowSize(v.width, v.height)
        }
        return Futures.immediateVoidFuture()
    }

    override fun handleClearVideoOutput(videoOutput: Any?): ListenableFuture<*> {
        detachVideo()
        return Futures.immediateVoidFuture()
    }

    // the screen may let go of its surface after the engine was freed: never touch it then
    private fun detachVideo() {
        videoView?.removeOnLayoutChangeListener(sizeWatcher)
        videoView = null
        if (released) return
        runCatching { if (mp.vlcVout.areViewsAttached()) mp.vlcVout.detachViews() }
    }

    /**
     * Copies the picture on screen (a single frame, scaled down) — used once per video to give
     * formats Android can't make thumbnails of a real picture in the library.
     */
    fun snapshot(maxWidth: Int, onResult: (android.graphics.Bitmap?) -> Unit) {
        val view = videoView as? SurfaceView
        val size = videoSize
        if (released || view == null || size.width <= 0 || size.height <= 0 || !view.holder.surface.isValid) {
            onResult(null)
            return
        }
        val w = minOf(maxWidth, size.width).coerceAtLeast(2)
        val h = (w.toLong() * size.height / (size.width * size.pixelWidthHeightRatio)).toInt().coerceAtLeast(2)
        val bmp = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
        runCatching {
            android.view.PixelCopy.request(view, bmp, { code ->
                onResult(if (code == android.view.PixelCopy.SUCCESS) bmp else null)
            }, android.os.Handler(Looper.getMainLooper()))
        }.onFailure { onResult(null) }
    }

    // ---- tracks (VLC's own lists, shown in the tracks panel) ----

    data class VlcTrack(val id: Int, val name: String)

    fun audioTracks(): List<VlcTrack> = mp.audioTracks.orEmpty().filter { it.id >= 0 }.map { VlcTrack(it.id, it.name) }
    fun subtitleTracks(): List<VlcTrack> = mp.spuTracks.orEmpty().filter { it.id >= 0 }.map { VlcTrack(it.id, it.name) }
    val audioTrack: Int get() = mp.audioTrack
    val subtitleTrack: Int get() = mp.spuTrack
    fun selectAudio(id: Int) { mp.setAudioTrack(id) }
    fun selectSubtitle(id: Int) { mp.setSpuTrack(id) }

    /** Adds a subtitle file and shows it. */
    fun addSubtitle(uri: Uri) {
        mp.addSlave(IMedia.Slave.Type.Subtitle, uri, true)
    }
}

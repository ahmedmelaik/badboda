package com.melaik.badboda.player

import androidx.compose.foundation.indication
import androidx.compose.foundation.focusable
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.focus.focusRequester
import com.melaik.badboda.core.common.launchSafely
import android.app.Activity
import android.content.Context
import android.content.pm.ActivityInfo
import android.media.AudioManager
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.height
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.runtime.collectAsState
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.layout.layout
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.runtime.CompositionLocalProvider
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.melaik.badboda.R
import com.melaik.badboda.feature.player.clip.ClipMakerView
import com.melaik.badboda.library.formatDuration
import com.melaik.badboda.ui.Palette
import kotlinx.coroutines.delay
import kotlin.math.abs

private enum class Fit(val mode: Int, val label: Int) {
    FIT(AspectRatioFrameLayout.RESIZE_MODE_FIT, R.string.zoom_fit),
    FILL(AspectRatioFrameLayout.RESIZE_MODE_ZOOM, R.string.zoom_fill),
    STRETCH(AspectRatioFrameLayout.RESIZE_MODE_FILL, R.string.zoom_stretch),
}

private enum class Panel { NONE, TRACKS, SPEED, CLIP, ONLINE_SUBS, DECODER }

/** Video surface + our own controls and gestures. */
@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(
    player: Player,
    inPip: Boolean,
    onBack: () -> Unit,
    onEnterPip: () -> Unit,
    onCastConnected: () -> Unit = {},
    resumeAt: Long? = null,
    onResumeAnswer: (resume: Boolean, remember: Boolean) -> Unit = { _, _ -> },
    onSwitchDecoder: (com.melaik.badboda.settings.DecoderMode) -> Unit = {},
    /** Set when another engine plays the video (shown on the decoder chip), e.g. "VLC". */
    engine: String? = null,
) {
    val context = LocalContext.current
    val activity = context as Activity
    val appSettings by com.melaik.badboda.settings.AppSettings.flow.collectAsState()
    var showControls by remember { mutableStateOf(true) }
    var locked by remember { mutableStateOf(false) }
    var fit by remember { mutableStateOf(Fit.FIT) }
    var panel by remember { mutableStateOf(Panel.NONE) }
    var isPlaying by remember { mutableStateOf(player.isPlaying) }
    var position by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(0L) }
    var title by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var hint by remember { mutableStateOf<String?>(null) }
    var hintTick by remember { mutableIntStateOf(0) }
    var scrubbing by remember { mutableStateOf<Long?>(null) }
    var interaction by remember { mutableIntStateOf(0) }
    val errorText = stringResource(R.string.playback_error)

    DisposableEffect(player) {
        val l = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
                if (playing) error = null
            }
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                title = mediaItem?.mediaMetadata?.title?.toString().orEmpty()
                error = null
            }
            override fun onPlayerError(e: PlaybackException) { error = errorText }
        }
        player.addListener(l)
        title = player.mediaMetadata.title?.toString().orEmpty()
        onDispose { player.removeListener(l) }
    }
    // A-B repeat: play one part again and again
    var abA by remember { mutableStateOf<Long?>(null) }
    var abB by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(title) {
        abA = null
        abB = null
    }
    LaunchedEffect(player) {
        while (true) {
            position = player.currentPosition
            duration = player.duration.coerceAtLeast(0L)
            val a = abA
            val b = abB
            if (a != null && b != null && position >= b) {
                player.seekTo(a)
                position = a
            }
            delay(if (abB != null) 60 else 200)
        }
    }
    val abStartText = stringResource(R.string.ab_set_a)
    val abOnText = stringResource(R.string.ab_on)
    val abOffText = stringResource(R.string.ab_off)
    // hide the controls a few seconds after the last touch while playing
    LaunchedEffect(showControls, isPlaying, interaction, panel) {
        if (showControls && isPlaying && panel == Panel.NONE) {
            delay(3500)
            showControls = false
        }
    }
    LaunchedEffect(hintTick) {
        if (hint != null) {
            delay(900)
            hint = null
        }
    }
    BackHandler(enabled = panel != Panel.NONE) { panel = Panel.NONE }


    fun flash(text: String) { hint = text; hintTick++ }

    // TV remote: with the controls hidden, OK plays/pauses and shows them, left/right jump
    // 10 seconds; with them shown the D-pad moves between the buttons. Back hides them first.
    val tv = com.melaik.badboda.core.common.Tv.isTv
    val playFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    BackHandler(enabled = tv && showControls && panel == Panel.NONE && !locked && !inPip) { showControls = false }
    LaunchedEffect(showControls, locked, panel) {
        if (showControls && !locked && tv && panel == Panel.NONE) {
            // the controls fade in: try a few times until the play button is there
            repeat(6) {
                delay(120)
                if (runCatching { playFocus.requestFocus() }.isSuccess) return@LaunchedEffect
            }
        }
    }
    DisposableEffect(player) {
        val host = activity as? PlayerActivity
        host?.keyHandler = handler@{ e ->
            val down = e.action == android.view.KeyEvent.ACTION_DOWN
            fun jump(ms: Long) {
                val d = player.duration.coerceAtLeast(0L)
                val target = (player.currentPosition + ms).coerceIn(0L, if (d > 0) d else Long.MAX_VALUE)
                player.seekTo(target)
                position = target
                flash((if (ms > 0) "+" else "−") + "${kotlin.math.abs(ms) / 1000}s")
            }
            fun toggle() {
                if (player.playbackState == Player.STATE_ENDED) player.seekTo(0)
                if (player.isPlaying) player.pause() else player.play()
            }
            when (e.keyCode) {
                android.view.KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, android.view.KeyEvent.KEYCODE_HEADSETHOOK -> {
                    if (down && e.repeatCount == 0) { toggle(); showControls = true; interaction++ }
                    return@handler true
                }
                android.view.KeyEvent.KEYCODE_MEDIA_PLAY -> { if (down) player.play(); return@handler true }
                android.view.KeyEvent.KEYCODE_MEDIA_PAUSE -> { if (down) { player.pause(); showControls = true }; return@handler true }
                android.view.KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> { if (down) jump(10_000); return@handler true }
                android.view.KeyEvent.KEYCODE_MEDIA_REWIND -> { if (down) jump(-10_000); return@handler true }
                android.view.KeyEvent.KEYCODE_MEDIA_NEXT -> { if (down && player.hasNextMediaItem()) player.seekToNextMediaItem(); return@handler true }
                android.view.KeyEvent.KEYCODE_MEDIA_PREVIOUS -> { if (down && player.hasPreviousMediaItem()) player.seekToPreviousMediaItem(); return@handler true }
            }
            if (panel != Panel.NONE || inPip) return@handler false
            if (locked) {
                // locked: keys only bring back the unlock button
                if (down && e.keyCode != android.view.KeyEvent.KEYCODE_BACK) { showControls = true; interaction++ }
                return@handler false
            }
            if (!showControls) {
                when (e.keyCode) {
                    android.view.KeyEvent.KEYCODE_DPAD_LEFT -> { if (down) jump(-10_000); true }
                    android.view.KeyEvent.KEYCODE_DPAD_RIGHT -> { if (down) jump(10_000); true }
                    android.view.KeyEvent.KEYCODE_DPAD_CENTER, android.view.KeyEvent.KEYCODE_ENTER,
                    android.view.KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                        if (down && e.repeatCount == 0) { toggle(); showControls = true; interaction++ }
                        true
                    }
                    android.view.KeyEvent.KEYCODE_DPAD_UP, android.view.KeyEvent.KEYCODE_DPAD_DOWN,
                    android.view.KeyEvent.KEYCODE_MENU -> {
                        if (down) { showControls = true; interaction++ }
                        true
                    }
                    else -> false
                }
            } else {
                // any key keeps the controls up a bit longer
                if (down) interaction++
                false
            }
        }
        onDispose { if (host?.keyHandler != null) host.keyHandler = null }
    }

    val subtitlePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) addSubtitle(context, player, uri)
    }

    // gestures always work in left-to-right terms (left side = brightness)
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        useController = false
                        setShutterBackgroundColor(android.graphics.Color.BLACK)
                        this.player = player
                    }
                },
                update = {
                    // the engine can change mid-video (main player → VLC): move the picture over
                    if (it.player !== player) it.player = player
                    it.resizeMode = fit.mode
                    it.subtitleView?.let { sv -> applySubtitleStyle(sv, appSettings) }
                },
                modifier = Modifier.fillMaxSize(),
            )

            if (!inPip) {
                GestureLayer(
                    player = player,
                    locked = locked,
                    onTap = { showControls = !showControls; interaction++ },
                    onHint = ::flash,
                    onScrub = { scrubbing = it },
                )
            }

            if (resumeAt != null && !inPip) {
                ResumeDialog(positionMs = resumeAt, onAnswer = onResumeAnswer)
            }

            hint?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.headlineSmall,
                    color = Color.White,
                    modifier = Modifier.align(Alignment.Center)
                        .clip(RoundedCornerShape(18.dp)).background(Color.Black.copy(alpha = 0.55f))
                        .padding(horizontal = 22.dp, vertical = 12.dp),
                )
            }
            val previewUri = remember(title) {
                player.currentMediaItem?.localConfiguration?.uri
            }
            scrubbing?.let { pos ->
                if (previewUri != null && duration > 0) {
                    com.melaik.badboda.feature.player.ui.SeekPreviewBubble(
                        uri = previewUri,
                        positionMs = pos,
                        durationMs = duration,
                        modifier = Modifier.align(Alignment.Center).width(240.dp),
                    )
                } else {
                    Text(
                        "${formatDuration(pos)} / ${formatDuration(duration)}",
                        style = MaterialTheme.typography.headlineMedium,
                        color = Color.White,
                        modifier = Modifier.align(Alignment.Center)
                            .clip(RoundedCornerShape(18.dp)).background(Color.Black.copy(alpha = 0.55f))
                            .padding(horizontal = 22.dp, vertical = 12.dp),
                    )
                }
            }
            error?.let {
                Text(
                    it,
                    color = Color.White,
                    modifier = Modifier.align(Alignment.Center).padding(24.dp),
                )
            }

            if (!inPip) {
                AnimatedVisibility(
                    visible = showControls,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    if (locked) {
                        Box(Modifier.fillMaxSize().safeDrawingPadding()) {
                            RoundButton(Icons.Rounded.Lock, Modifier.align(Alignment.CenterStart).padding(16.dp)) {
                                locked = false
                                interaction++
                            }
                        }
                    } else {
                        Controls(
                            title = title,
                            isPlaying = isPlaying,
                            position = scrubbing ?: position,
                            duration = duration,
                            hasPrev = player.hasPreviousMediaItem(),
                            hasNext = player.hasNextMediaItem(),
                            fitLabel = stringResource(fit.label),
                            onBack = onBack,
                            onPlayPause = {
                                if (player.playbackState == Player.STATE_ENDED) player.seekTo(0)
                                if (player.isPlaying) player.pause() else player.play()
                                interaction++
                            },
                            onSeek = { player.seekTo(it); interaction++ },
                            onInteract = { interaction++ },
                            previewUri = player.currentMediaItem?.localConfiguration?.uri,
                            onSeekEnd = { scrubbing = null },
                            onPrev = { player.seekToPreviousMediaItem() },
                            onNext = { player.seekToNextMediaItem() },
                            onLock = { locked = true },
                            tv = tv,
                            playFocus = playFocus,
                            onJump = { ms ->
                                val d = player.duration.coerceAtLeast(0L)
                                val target = (player.currentPosition + ms).coerceIn(0L, if (d > 0) d else Long.MAX_VALUE)
                                player.seekTo(target)
                                interaction++
                            },
                            abA = abA,
                            abB = abB,
                            onAb = {
                                val now = player.currentPosition
                                when {
                                    abA == null -> {
                                        abA = now
                                        android.widget.Toast.makeText(context, abStartText, android.widget.Toast.LENGTH_SHORT).show()
                                    }
                                    abB == null && now > abA!! + 500 -> {
                                        abB = now
                                        player.seekTo(abA!!)
                                        android.widget.Toast.makeText(context, abOnText, android.widget.Toast.LENGTH_SHORT).show()
                                    }
                                    else -> {
                                        abA = null
                                        abB = null
                                        android.widget.Toast.makeText(context, abOffText, android.widget.Toast.LENGTH_SHORT).show()
                                    }
                                }
                                interaction++
                            },
                            onFit = { fit = Fit.entries[(fit.ordinal + 1) % Fit.entries.size]; interaction++ },
                            onRotate = { rotate(activity) },
                            onPip = onEnterPip,
                            onTracks = { panel = Panel.TRACKS },
                            onSpeed = { panel = Panel.SPEED },
                            onClip = { panel = Panel.CLIP },
                            onCastConnected = onCastConnected,
                            decoderLabel = engine ?: decoderShort(appSettings.decoderMode),
                            onDecoder = { panel = Panel.DECODER },
                        )
                    }
                }
                when (panel) {
                    Panel.CLIP, Panel.ONLINE_SUBS -> Unit
                    Panel.TRACKS -> TracksPanel(
                        player = player,
                        onSearchOnline = { panel = Panel.ONLINE_SUBS },
                        onOpenSubtitle = {
                            panel = Panel.NONE
                            subtitlePicker.launchSafely(context, arrayOf("application/x-subrip", "text/*", "application/octet-stream", "*/*"))
                        },
                        onClose = { panel = Panel.NONE },
                    )
                    Panel.SPEED -> SpeedPanel(
                        current = player.playbackParameters.speed,
                        onPick = {
                            player.playbackParameters = PlaybackParameters(it)
                            panel = Panel.NONE
                        },
                        onClose = { panel = Panel.NONE },
                    )
                    Panel.DECODER -> SidePanel(title = stringResource(R.string.decoder_title), onClose = { panel = Panel.NONE }) {
                        listOf(
                            com.melaik.badboda.settings.DecoderMode.HYBRID to R.string.decoder_hybrid,
                            com.melaik.badboda.settings.DecoderMode.HARDWARE to R.string.decoder_hardware,
                            com.melaik.badboda.settings.DecoderMode.SOFTWARE to R.string.decoder_software,
                        ).forEach { (mode, label) ->
                            PanelRow(stringResource(label), selected = mode == appSettings.decoderMode) {
                                panel = Panel.NONE
                                if (mode != appSettings.decoderMode) onSwitchDecoder(mode)
                            }
                        }
                    }
                    Panel.NONE -> Unit
                }
                ClipMakerView(
                    show = panel == Panel.CLIP,
                    player = player,
                    onDismiss = { panel = Panel.NONE },
                )
                if (panel == Panel.ONLINE_SUBS) {
                    com.melaik.badboda.feature.player.subtitle.OnlineSubtitleDialog(
                        player = player,
                        onDismiss = { panel = Panel.NONE },
                    )
                }
            }
        }
    }
}

private fun rotate(activity: Activity) {
    (activity as? PlayerActivity)?.manualOrientation = true
    val landscape = activity.resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
    activity.requestedOrientation = if (landscape) {
        ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
    } else {
        ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
    }
}

internal fun addSubtitle(context: Context, player: Player, uri: Uri) {
    val item = player.currentMediaItem ?: return
    val name = uri.lastPathSegment.orEmpty().lowercase()
    if (player is VlcPlayer) {
        runCatching {
            context.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        player.addSubtitle(SubtitleEncoding.toUtf8(context, uri, name) ?: uri)
        return
    }
    val mime = when {
        name.endsWith(".vtt") -> MimeTypes.TEXT_VTT
        name.endsWith(".ass") || name.endsWith(".ssa") -> MimeTypes.TEXT_SSA
        name.endsWith(".ttml") || name.endsWith(".xml") -> MimeTypes.APPLICATION_TTML
        else -> MimeTypes.APPLICATION_SUBRIP
    }
    runCatching {
        context.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    // text subtitles are re-saved as UTF-8 in the chosen (or detected) encoding, so Arabic shows right
    val readable = if (mime == MimeTypes.APPLICATION_TTML) uri else SubtitleEncoding.toUtf8(context, uri, name) ?: uri
    val sub = MediaItem.SubtitleConfiguration.Builder(readable)
        .setMimeType(mime)
        .setSelectionFlags(androidx.media3.common.C.SELECTION_FLAG_DEFAULT)
        .build()
    val updated = item.buildUpon()
        .setSubtitleConfigurations(item.localConfiguration?.subtitleConfigurations.orEmpty() + sub)
        .build()
    val pos = player.currentPosition
    val index = player.currentMediaItemIndex
    player.replaceMediaItem(index, updated)
    player.seekTo(index, pos)
    player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
        .setTrackTypeDisabled(androidx.media3.common.C.TRACK_TYPE_TEXT, false)
        .build()
}

/**
 * Taps, double taps and drags on the video:
 * double tap left/right = 10 s back/forward, middle = play/pause;
 * drag sideways = seek, drag up/down on the left = brightness, on the right = volume.
 */
@Composable
private fun GestureLayer(
    player: Player,
    locked: Boolean,
    onTap: () -> Unit,
    onHint: (String) -> Unit,
    onScrub: (Long?) -> Unit,
) {
    val context = LocalContext.current
    val activity = context as Activity
    val audio = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val brightnessLabel = stringResource(R.string.brightness)
    val volumeLabel = stringResource(R.string.volume)
    var brightness by remember {
        mutableFloatStateOf(activity.window.attributes.screenBrightness.takeIf { it >= 0 } ?: 0.5f)
    }

    Box(
        Modifier.fillMaxSize()
            .pointerInput(locked) {
                detectTapGestures(
                    onTap = { onTap() },
                    onDoubleTap = { p ->
                        if (!locked) {
                            val third = size.width / 3f
                            when {
                                p.x < third -> { player.seekBack(); onHint("« 10") }
                                p.x > third * 2 -> { player.seekForward(); onHint("10 »") }
                                else -> if (player.isPlaying) player.pause() else player.play()
                            }
                        }
                    },
                )
            }
            .pointerInput(locked) {
                if (locked) return@pointerInput
                var axis = 0 // 0 undecided, 1 horizontal, 2 vertical
                var startPos = 0L
                var target = 0L
                var leftSide = true
                var acc = 0f
                // drags that start near the screen's edges belong to Android (back gesture, bars)
                val sideEdge = maxOf(56.dp.toPx(), size.width * 0.12f)
                val topEdge = 40.dp.toPx()
                detectDragGestures(
                    onDragStart = { o ->
                        val nearEdge = o.x < sideEdge || o.x > size.width - sideEdge ||
                            o.y < topEdge || o.y > size.height - topEdge
                        axis = if (nearEdge) -1 else 0
                        acc = 0f
                        startPos = player.currentPosition
                        target = startPos
                        leftSide = o.x < size.width / 2f
                    },
                    onDragEnd = {
                        if (axis == 1) { player.seekTo(target); onScrub(null) }
                    },
                    onDragCancel = { onScrub(null) },
                    onDrag = { change, drag ->
                        if (axis == -1) return@detectDragGestures
                        change.consume()
                        if (axis == 0) axis = if (abs(drag.x) > abs(drag.y)) 1 else 2
                        if (axis == 1) {
                            acc += drag.x
                            // full screen width = 90 seconds
                            val delta = (acc / size.width * 90_000).toLong()
                            val max = player.duration.takeIf { it > 0 } ?: Long.MAX_VALUE
                            target = (startPos + delta).coerceIn(0L, max)
                            onScrub(target)
                        } else {
                            val step = -drag.y / size.height
                            if (leftSide) {
                                brightness = (brightness + step).coerceIn(0.01f, 1f)
                                activity.window.attributes = activity.window.attributes.apply { screenBrightness = brightness }
                                onHint("$brightnessLabel ${(brightness * 100).toInt()}%")
                            } else {
                                acc += step
                                val maxVol = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                                if (abs(acc) * maxVol >= 1f) {
                                    val dir = if (acc > 0) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER
                                    audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, dir, 0)
                                    acc = 0f
                                }
                                val v = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
                                onHint("$volumeLabel ${v * 100 / maxVol.coerceAtLeast(1)}%")
                            }
                        }
                    },
                )
            },
    )
}

@Composable
private fun RoundButton(icon: ImageVector, modifier: Modifier = Modifier, size: Int = 48, onClick: () -> Unit) {
    Box(
        modifier = modifier.size(size.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.45f)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, tint = Color.White, modifier = Modifier.size((size * 0.5f).dp)) }
}

@Composable
private fun Controls(
    title: String,
    isPlaying: Boolean,
    position: Long,
    duration: Long,
    hasPrev: Boolean,
    hasNext: Boolean,
    fitLabel: String,
    onBack: () -> Unit,
    onPlayPause: () -> Unit,
    onSeek: (Long) -> Unit,
    onSeekEnd: () -> Unit,
    onInteract: () -> Unit,
    previewUri: android.net.Uri?,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onLock: () -> Unit,
    tv: Boolean,
    playFocus: androidx.compose.ui.focus.FocusRequester,
    onJump: (Long) -> Unit,
    abA: Long?,
    abB: Long?,
    onAb: () -> Unit,
    onFit: () -> Unit,
    onRotate: () -> Unit,
    onPip: () -> Unit,
    onTracks: () -> Unit,
    onSpeed: () -> Unit,
    onClip: () -> Unit,
    onCastConnected: () -> Unit,
    decoderLabel: String,
    onDecoder: () -> Unit,
) {
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f)).safeDrawingPadding()) {
        Row(
            Modifier.fillMaxWidth().align(Alignment.TopCenter).padding(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, null, tint = Color.White) }
            Text(
                title,
                color = Color.White,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            com.melaik.badboda.core.ui.cast.CastButton(
                modifier = Modifier.size(44.dp),
                onConnected = onCastConnected,
            )
            IconButton(onClick = onClip) {
                Icon(Icons.Rounded.ContentCut, stringResource(R.string.badboda_clip_short), tint = Color.White)
            }
            Text(
                decoderLabel,
                style = MaterialTheme.typography.labelLarge,
                color = Color.White,
                modifier = Modifier.clip(RoundedCornerShape(8.dp))
                    .border(1.dp, Color.White.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                    .clickable(onClick = onDecoder)
                    .semantics { contentDescription = "decoder" }
                    .padding(horizontal = 7.dp, vertical = 3.dp),
            )
            IconButton(onClick = onSpeed) { Icon(Icons.Rounded.Speed, stringResource(R.string.speed), tint = Color.White) }
            IconButton(onClick = onTracks) { Icon(Icons.Rounded.Subtitles, stringResource(R.string.tracks), tint = Color.White) }
        }

        Row(
            Modifier.align(Alignment.Center),
            horizontalArrangement = Arrangement.spacedBy(36.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RoundButton(Icons.Rounded.SkipPrevious, size = 52, onClick = { if (hasPrev) onPrev() })
            Box(
                Modifier.size(76.dp).focusRequester(playFocus).clip(CircleShape).background(Palette.Accent).clickable(onClick = onPlayPause),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    null,
                    tint = Palette.OnAccent,
                    modifier = Modifier.size(42.dp),
                )
            }
            RoundButton(Icons.Rounded.SkipNext, size = 52, onClick = { if (hasNext) onNext() })
        }

        Column(Modifier.fillMaxWidth().align(Alignment.BottomCenter).padding(horizontal = 16.dp, vertical = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                var dragValue by remember { mutableStateOf<Float?>(null) }
                val shownPosition = dragValue?.let { (it * duration).toLong() } ?: position
                Text(formatDuration(shownPosition), color = Color.White, style = MaterialTheme.typography.labelLarge)
                val fraction = dragValue ?: if (duration > 0) position.toFloat() / duration else 0f
                val seekKeys = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                androidx.compose.foundation.layout.BoxWithConstraints(
                    Modifier.weight(1f).padding(horizontal = 12.dp).then(
                        if (tv) {
                            Modifier.onKeyEvent { e ->
                                val n = e.nativeKeyEvent
                                when (n.keyCode) {
                                    android.view.KeyEvent.KEYCODE_DPAD_LEFT -> { if (n.action == android.view.KeyEvent.ACTION_DOWN) onJump(-10_000); true }
                                    android.view.KeyEvent.KEYCODE_DPAD_RIGHT -> { if (n.action == android.view.KeyEvent.ACTION_DOWN) onJump(10_000); true }
                                    else -> false
                                }
                            }
                                .focusable(interactionSource = seekKeys)
                                .indication(seekKeys, androidx.compose.foundation.LocalIndication.current)
                                .padding(vertical = 8.dp)
                        } else {
                            Modifier
                        },
                    ),
                ) {
                    // seeking happens once, when the finger is lifted: no lag while dragging
                    MinimalSeekBar(
                        fraction = fraction,
                        dragging = dragValue != null,
                        onDrag = {
                            dragValue = it
                            onInteract()
                        },
                        onDragEnd = {
                            dragValue?.let { onSeek((it * duration).toLong()) }
                            dragValue = null
                            onSeekEnd()
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    // marks for the repeated part
                    if (duration > 0) {
                        val knob = 8.dp
                        listOfNotNull(abA, abB).forEach { mark ->
                            val x = knob + (maxWidth - knob * 2) * (mark.toFloat() / duration).coerceIn(0f, 1f)
                            Box(
                                Modifier.align(Alignment.CenterStart).offset(x = x - 1.5.dp, y = (-12).dp)
                                    .size(width = 3.dp, height = 12.dp).clip(RoundedCornerShape(2.dp))
                                    .background(Color.White),
                            )
                        }
                    }
                    // the picture of that moment follows the slider's knob, above it
                    val drag = dragValue
                    if (drag != null && previewUri != null && duration > 0) {
                        val bubbleWidth = 200.dp
                        val knob = 8.dp
                        val center = knob + (maxWidth - knob * 2) * drag
                        val left = (center - bubbleWidth / 2).coerceIn(-48.dp, (maxWidth - bubbleWidth + 48.dp).coerceAtLeast(-48.dp))
                        val density = androidx.compose.ui.platform.LocalDensity.current
                        com.melaik.badboda.feature.player.ui.SeekPreviewBubble(
                            uri = previewUri,
                            positionMs = (drag * duration).toLong(),
                            durationMs = duration,
                            modifier = Modifier
                                .layout { measurable, _ ->
                                    val placeable = measurable.measure(
                                        androidx.compose.ui.unit.Constraints.fixedWidth(with(density) { bubbleWidth.roundToPx() }),
                                    )
                                    layout(0, 0) {
                                        placeable.place(
                                            with(density) { left.roundToPx() },
                                            -placeable.height - with(density) { 6.dp.roundToPx() },
                                        )
                                    }
                                },
                        )
                    }
                }
                Text(formatDuration(duration), color = Color.White, style = MaterialTheme.typography.labelLarge)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (!tv) {
                    IconButton(onClick = onLock) { Icon(Icons.Rounded.LockOpen, stringResource(R.string.lock), tint = Color.White) }
                    IconButton(onClick = onRotate) { Icon(Icons.Rounded.ScreenRotation, stringResource(R.string.rotate), tint = Color.White) }
                }
                val abActive = abA != null
                Text(
                    if (abA != null && abB == null) "A–?" else "A–B",
                    style = MaterialTheme.typography.labelLarge,
                    color = if (abActive) Color.Black else Color.White,
                    modifier = Modifier.clip(RoundedCornerShape(50))
                        .background(if (abActive) Palette.Accent else Color.Transparent)
                        .clickable(onClick = onAb)
                        .semantics { contentDescription = "A-B" }
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                )
                Row(
                    Modifier.clip(RoundedCornerShape(50)).clickable(onClick = onFit).padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.AspectRatio, stringResource(R.string.resize), tint = Color.White)
                    Text(fitLabel, color = Color.White, modifier = Modifier.padding(start = 6.dp))
                }
                Spacer(Modifier.weight(1f))
                if (!tv) {
                    IconButton(onClick = onPip) {
                        Icon(Icons.Rounded.PictureInPictureAlt, stringResource(R.string.pip), tint = Color.White)
                    }
                }
            }
        }
    }
}

@Composable
private fun SpeedPanel(current: Float, onPick: (Float) -> Unit, onClose: () -> Unit) {
    SidePanel(title = stringResource(R.string.speed), onClose = onClose) {
        listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f).forEach { s ->
            PanelRow(text = "${s}x", selected = abs(s - current) < 0.01f) { onPick(s) }
        }
    }
}

@Composable
fun SidePanel(title: String, onClose: () -> Unit, content: @Composable () -> Unit) {
    // TV remote: the focus goes into the panel, onto its first choice
    val inside = remember { androidx.compose.ui.focus.FocusRequester() }
    if (com.melaik.badboda.core.common.Tv.isTv) {
        LaunchedEffect(Unit) {
            repeat(5) {
                delay(100)
                if (runCatching { inside.requestFocus() }.isSuccess) return@LaunchedEffect
            }
        }
    }
    // tapping outside closes it; a tap area, not a button, so the remote never lands on it
    Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { onClose() } }) {
        Column(
            Modifier.align(Alignment.CenterEnd).focusRequester(inside).safeDrawingPadding().padding(12.dp).width(300.dp)
                .clip(RoundedCornerShape(24.dp)).background(Palette.Surface.copy(alpha = 0.97f))
                .clickable(enabled = false) {}
                .padding(vertical = 12.dp),
        ) {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                color = Palette.Accent,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
            )
            content()
        }
    }
}

@Composable
fun PanelRow(text: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        text,
        color = if (selected) Palette.Accent else Palette.Text,
        style = MaterialTheme.typography.bodyLarge,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 12.dp),
    )
}

fun decoderShort(mode: com.melaik.badboda.settings.DecoderMode): String = when (mode) {
    com.melaik.badboda.settings.DecoderMode.HYBRID -> "HW+"
    com.melaik.badboda.settings.DecoderMode.HARDWARE -> "HW"
    com.melaik.badboda.settings.DecoderMode.SOFTWARE -> "SW"
}

/** Applies the subtitle look from the settings (font, color, background, size). */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
fun applySubtitleStyle(view: androidx.media3.ui.SubtitleView, s: com.melaik.badboda.settings.Settings) {
    val typeface = when (s.subFont) {
        com.melaik.badboda.settings.SubtitleFont.DEFAULT -> android.graphics.Typeface.DEFAULT
        com.melaik.badboda.settings.SubtitleFont.SANS -> android.graphics.Typeface.SANS_SERIF
        com.melaik.badboda.settings.SubtitleFont.SERIF -> android.graphics.Typeface.SERIF
        com.melaik.badboda.settings.SubtitleFont.MONO -> android.graphics.Typeface.MONOSPACE
        com.melaik.badboda.settings.SubtitleFont.BOLD -> android.graphics.Typeface.DEFAULT_BOLD
    }
    val (edge, background) = when (s.subBackground) {
        com.melaik.badboda.settings.SubtitleBackground.NONE ->
            androidx.media3.ui.CaptionStyleCompat.EDGE_TYPE_NONE to android.graphics.Color.TRANSPARENT
        com.melaik.badboda.settings.SubtitleBackground.OUTLINE ->
            androidx.media3.ui.CaptionStyleCompat.EDGE_TYPE_OUTLINE to android.graphics.Color.TRANSPARENT
        com.melaik.badboda.settings.SubtitleBackground.SHADOW ->
            androidx.media3.ui.CaptionStyleCompat.EDGE_TYPE_DROP_SHADOW to android.graphics.Color.TRANSPARENT
        com.melaik.badboda.settings.SubtitleBackground.BOX ->
            androidx.media3.ui.CaptionStyleCompat.EDGE_TYPE_NONE to 0xB3000000.toInt()
    }
    view.setStyle(
        androidx.media3.ui.CaptionStyleCompat(
            s.subColor,
            background,
            android.graphics.Color.TRANSPARENT,
            edge,
            android.graphics.Color.BLACK,
            typeface,
        ),
    )
    view.setApplyEmbeddedStyles(false)
    view.setFractionalTextSize(androidx.media3.ui.SubtitleView.DEFAULT_TEXT_SIZE_FRACTION * s.subSize)
}

/** "Continue from 12:34 or start over?" with a "remember my choice" box. */
@Composable
private fun ResumeDialog(positionMs: Long, onAnswer: (resume: Boolean, remember: Boolean) -> Unit) {
    var remember by remember { mutableStateOf(false) }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = { onAnswer(true, false) },
        title = { Text(stringResource(R.string.resume_title)) },
        text = {
            Column {
                Text(stringResource(R.string.resume_text, formatDuration(positionMs)))
                Row(
                    Modifier.padding(top = 10.dp).clickable { remember = !remember },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    androidx.compose.material3.Checkbox(checked = remember, onCheckedChange = { remember = it })
                    Text(stringResource(R.string.resume_remember))
                }
            }
        },
        confirmButton = {
            androidx.compose.material3.TextButton(onClick = { onAnswer(true, remember) }) {
                Text(stringResource(R.string.resume_continue))
            }
        },
        dismissButton = {
            androidx.compose.material3.TextButton(onClick = { onAnswer(false, remember) }) {
                Text(stringResource(R.string.resume_start_over))
            }
        },
    )
}

/** A thin, quiet seek bar: a line and a small dot that grows while you drag it. */
@Composable
private fun MinimalSeekBar(
    fraction: Float,
    dragging: Boolean,
    onDrag: (Float) -> Unit,
    onDragEnd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = Palette.Accent
    val thumb by androidx.compose.animation.core.animateDpAsState(if (dragging) 8.dp else 5.dp, label = "thumb")
    val line by androidx.compose.animation.core.animateDpAsState(if (dragging) 5.dp else 3.dp, label = "line")
    val latestDrag by androidx.compose.runtime.rememberUpdatedState(onDrag)
    val latestEnd by androidx.compose.runtime.rememberUpdatedState(onDragEnd)
    androidx.compose.foundation.Canvas(
        modifier
            .height(32.dp)
            .pointerInput(Unit) {
                val pad = 8.dp.toPx()
                fun at(x: Float) = ((x - pad) / (size.width - pad * 2)).coerceIn(0f, 1f)
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    latestDrag(at(down.position.x))
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break
                        change.consume()
                        latestDrag(at(change.position.x))
                    }
                    latestEnd()
                }
            },
    ) {
        val pad = 8.dp.toPx()
        val y = size.height / 2
        val w = size.width - pad * 2
        val x = pad + w * fraction.coerceIn(0f, 1f)
        val stroke = line.toPx()
        drawLine(Color.White.copy(alpha = 0.28f), Offset(pad, y), Offset(pad + w, y), stroke, StrokeCap.Round)
        drawLine(accent, Offset(pad, y), Offset(x, y), stroke, StrokeCap.Round)
        drawCircle(accent, thumb.toPx(), Offset(x, y))
    }
}

/** Reads subtitle files in the right text encoding (auto-detected unless chosen in the settings). */
object SubtitleEncoding {
    val choices = listOf("auto", "UTF-8", "windows-1256", "ISO-8859-6", "windows-1252", "ISO-8859-1", "windows-1251", "windows-1254", "UTF-16")

    fun detect(bytes: ByteArray): java.nio.charset.Charset {
        if (bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()) return Charsets.UTF_8
        if (bytes.size >= 2 && (bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte() || bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte())) {
            return Charsets.UTF_16
        }
        val utf8 = Charsets.UTF_8.newDecoder()
            .onMalformedInput(java.nio.charset.CodingErrorAction.REPORT)
            .onUnmappableCharacter(java.nio.charset.CodingErrorAction.REPORT)
        if (runCatching { utf8.decode(java.nio.ByteBuffer.wrap(bytes)) }.isSuccess) return Charsets.UTF_8
        // not UTF-8: Arabic files are almost always Windows-1256; bytes in 0xC1..0xFE are Arabic letters there
        val high = bytes.count { (it.toInt() and 0xFF) in 0xC1..0xFE }
        return if (high > bytes.size / 20) java.nio.charset.Charset.forName("windows-1256") else java.nio.charset.Charset.forName("windows-1252")
    }

    fun toUtf8(context: Context, uri: Uri, name: String): Uri? = runCatching {
        val bytes = context.contentResolver.openInputStream(uri)!!.use { it.readBytes() }
        val chosen = com.melaik.badboda.settings.AppSettings.current.subEncoding
        val charset = if (chosen == "auto") detect(bytes) else java.nio.charset.Charset.forName(chosen)
        val text = String(bytes, charset).removePrefix("\uFEFF")
        val ext = name.substringAfterLast('.', "srt").take(4)
        val dir = java.io.File(context.cacheDir, "subs").apply { mkdirs() }
        val out = java.io.File(dir, "sub_${System.currentTimeMillis()}.$ext")
        out.writeText(text, Charsets.UTF_8)
        Uri.fromFile(out)
    }.getOrNull()
}

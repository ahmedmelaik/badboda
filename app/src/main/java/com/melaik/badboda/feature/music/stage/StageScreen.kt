package com.melaik.badboda.feature.music.stage

import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AvTimer
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.Player
import kotlin.math.abs
import com.melaik.badboda.R
import com.melaik.badboda.core.ui.components.LocalTopLevelBottomBarVisibleSetter
import com.melaik.badboda.core.ui.designsystem.AppIcons
import com.melaik.badboda.feature.music.LyricsRepository
import com.melaik.badboda.feature.music.LyricsResult
import com.melaik.badboda.feature.music.MusicPlayerState
import com.melaik.badboda.feature.music.formatMusicTime
import com.melaik.badboda.feature.music.rememberMusicPlayerState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class StagePanel { NONE, STYLE, EFFECTS, PART, TIMING, VIZ, EXPORT, EDITOR }

/** Now Playing as a lyric video: a picture or video fills the page and the words appear as they are sung. */
@Composable
fun StageScreen(onNavigateUp: () -> Unit, onOpenQueue: () -> Unit) {
    val context = LocalContext.current
    remember { StageStore.init(context) }
    val state = rememberMusicPlayerState()
    val style by StageStore.style.collectAsState()
    val songs by StageStore.songs.collectAsState()
    val customFont by StageStore.customFont.collectAsState()
    val song = state.mediaId?.let { songs[it] }
    val file = remember(song, style.background) { StageStore.backgroundFile(context, song, style) }

    var panel by remember { mutableStateOf(StagePanel.NONE) }
    // set when a motion is picked: the line behind the panel then shows it
    var demoFrom by remember { mutableStateOf<Float?>(null) }
    LaunchedEffect(panel) { if (panel != StagePanel.STYLE) demoFrom = null }
    // null = not filming; otherwise how much of the video is done
    var filming by remember { mutableStateOf<Float?>(null) }
    var filmed by remember { mutableStateOf<Uri?>(null) }
    var filmJob by remember { mutableStateOf<Job?>(null) }
    val scope = rememberCoroutineScope()
    BackHandler(enabled = filming != null) { filmJob?.cancel() }
    var controls by remember { mutableStateOf(true) }
    var touches by remember { mutableIntStateOf(0) }
    LaunchedEffect(controls, touches, state.isPlaying, panel) {
        if (controls && state.isPlaying && panel == StagePanel.NONE) {
            delay(4_500)
            controls = false
        }
    }
    LaunchedEffect(state.isPlaying, filming) { if (!state.isPlaying && filming == null) controls = true }

    val setBottomBarVisible = LocalTopLevelBottomBarVisibleSetter.current
    DisposableEffect(Unit) {
        setBottomBarVisible(false)
        onDispose { setBottomBarVisible(true) }
    }
    StageWindow(keepOn = state.isPlaying || filming != null, showBars = filming == null && (controls || panel != StagePanel.NONE))

    // the song's position on every frame, so the words move smoothly
    val position = remember { mutableLongStateOf(0L) }
    val offset by rememberUpdatedState(song?.offsetMs ?: 0L)
    LaunchedEffect(state.controller, state.isPlaying, state.mediaId) {
        val player = state.controller ?: return@LaunchedEffect
        while (true) {
            position.longValue = player.currentPosition - offset
            if (state.isPlaying) withFrameNanos { } else delay(150)
        }
    }

    // the time of the picture: 30 steps a second are enough for it, and spare the battery
    val clock = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        var start = 0L
        var last = 0L
        while (true) withFrameNanos { now ->
            if (start == 0L) start = now
            if (now - last >= 30_000_000L) {
                last = now
                clock.floatValue = (now - start) / 1e9f
            }
        }
    }

    val version by LyricsRepository.changes.collectAsState()
    val lyrics by produceState<LyricsResult>(LyricsResult.Loading, state.mediaId, version) {
        value = LyricsResult.Loading
        val current = state.currentSong
        value = if (current == null) LyricsResult.NotFound else LyricsRepository.lyricsFor(context, current)
    }
    val lines = remember(lyrics) { (lyrics as? LyricsResult.Found)?.lyrics?.lines().orEmpty() }

    val choosing = panel != StagePanel.NONE && panel != StagePanel.EDITOR
    BackHandler(enabled = choosing) { panel = StagePanel.NONE }

    // the lyrics follow the finger; the new place is saved when it lifts
    var drag by remember { mutableStateOf<Offset?>(null) }
    val place by rememberUpdatedState(Offset(style.x, style.y))
    val canDrag by rememberUpdatedState(panel == StagePanel.NONE && filming == null)
    val busy by rememberUpdatedState(filming != null)

    // the moving drawing follows the finger in the same way
    var vizDrag by remember { mutableStateOf<Offset?>(null) }
    var vizBounds by remember { mutableStateOf(Rect.Zero) }
    val vizPlace by rememberUpdatedState(Offset(style.viz.x, style.viz.y))
    val vizShown by rememberUpdatedState(style.viz.kind != null)
    val vizRestingY by animateFloatAsState(
        targetValue = vizDrag?.y ?: if (panel == StagePanel.VIZ) 0.22f else style.viz.y,
        animationSpec = if (vizDrag != null) snap() else tween(350),
        label = "viz_y",
    )
    val backdrop = rememberGraphicsLayer()
    val cover by produceState<ImageBitmap?>(null, state.mediaId) {
        value = state.currentSong?.let { bigCover(context, it) }
    }

    // the lyrics step out of the way of the buttons and the style panel
    val targetY = when {
        choosing -> 0.24f
        controls -> style.y.coerceAtMost(0.58f)
        else -> style.y
    }
    val lyricsY by animateFloatAsState(
        targetValue = drag?.y ?: targetY,
        animationSpec = if (drag != null) snap() else tween(350),
        label = "stage_y",
    )

    val currentY by rememberUpdatedState({ lyricsY })
    Box(
        Modifier.fillMaxSize().pointerInput(Unit) {
            detectDragGestures(
                onDragStart = { at ->
                    // only a pull that starts on the lyrics, or close to them
                    val shown = currentY()
                    val toLyrics = abs(at.y - shown * size.height)
                    if (canDrag && vizShown && vizBounds.contains(at) && abs(at.y - vizBounds.center.y) <= toLyrics) {
                        controls = false
                        vizDrag = vizPlace
                    } else if (canDrag && abs(at.y - shown * size.height) < 120.dp.toPx()) {
                        controls = false
                        drag = Offset(place.x, shown)
                    }
                },
                onDrag = { change, by ->
                    vizDrag?.let {
                        change.consume()
                        vizDrag = Offset((it.x + by.x / size.width).coerceIn(0f, 1f), (it.y + by.y / size.height).coerceIn(0.04f, 0.96f))
                    }
                    drag?.let {
                        change.consume()
                        drag = Offset(
                            (it.x + by.x / size.width).coerceIn(-0.4f, 0.4f),
                            (it.y + by.y / size.height).coerceIn(0.12f, 0.9f),
                        )
                    }
                },
                onDragEnd = {
                    vizDrag?.let { end ->
                        // close to the middle means the middle
                        val x = if (abs(end.x - 0.5f) < 0.035f) 0.5f else end.x
                        StageStore.updateStyle { it.copy(viz = it.viz.copy(x = x, y = end.y)) }
                    }
                    vizDrag = null
                    drag?.let { end -> StageStore.updateStyle { it.copy(x = centred(end.x), y = end.y) } }
                    drag = null
                },
                onDragCancel = {
                    drag = null
                    vizDrag = null
                },
            )
        }.clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
        ) {
            when {
                busy -> Unit
                choosing -> panel = StagePanel.NONE
                else -> controls = !controls
            }
        },
    ) {
        StageBackground(
            state = state,
            file = file,
            dim = style.dim,
            effects = song?.effects ?: style.effects,
            clock = { clock.floatValue },
            lyricsY = { lyricsY },
            // glass needs the picture a second time, to blur it
            modifier = if (!style.viz.isGlass) Modifier else Modifier.drawWithContent {
                backdrop.record { this@drawWithContent.drawContent() }
                drawLayer(backdrop)
            },
        )
        if (style.viz.kind != null && (panel == StagePanel.NONE || panel == StagePanel.VIZ)) {
            StageVisualizer(
                choice = style.viz,
                state = state,
                cover = cover,
                at = { Offset(vizDrag?.x ?: style.viz.x, vizRestingY) },
                clock = { clock.floatValue },
                backdrop = backdrop,
                onBounds = { vizBounds = it },
            )
        }

        if (panel != StagePanel.VIZ) StageLyrics(
            lines = lines,
            position = { position.longValue },
            style = drag?.let { style.copy(x = centred(it.x), y = it.y) } ?: style,
            family = StageStore.family(style.font, customFont),
            modifier = Modifier
                .align(BiasAlignment(0f, lyricsY * 2 - 1))
                .padding(horizontal = 20.dp),
            preview = panel == StagePanel.STYLE || drag != null,
            demoFrom = demoFrom.takeIf { panel == StagePanel.STYLE },
            clock = { clock.floatValue },
        )
        if (style.watermark.isNotBlank()) {
            Watermark(style.watermark.trim(), clock = { clock.floatValue }, modifier = Modifier.align(Alignment.BottomCenter))
        }
        if (lines.isEmpty() && panel == StagePanel.NONE && filming == null && style.viz.kind == null && !state.isRadio && state.hasMedia) {
            NoLyrics(
                result = lyrics,
                onWrite = { panel = StagePanel.EDITOR },
                modifier = Modifier.align(BiasAlignment(0f, 0.05f)),
            )
        }

        AnimatedVisibility(
            visible = controls && filming == null && panel == StagePanel.NONE,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter),
        ) {
            StageTopBar(
                state = state,
                onNavigateUp = onNavigateUp,
                onEdit = { panel = StagePanel.EDITOR },
                onStyle = { panel = StagePanel.STYLE },
                onEffects = { panel = StagePanel.EFFECTS },
                onViz = { panel = StagePanel.VIZ },
            )
        }
        AnimatedVisibility(
            visible = controls && filming == null && panel == StagePanel.NONE,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            // player buttons and the time bar run left to right in every language
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                StageControls(state, song?.takeIf { it.hasPart }, { panel = StagePanel.PART }, song?.offsetMs ?: 0L, { panel = StagePanel.TIMING }, { panel = StagePanel.EXPORT }, onOpenQueue) { touches++ }
            }
        }
        AnimatedVisibility(
            visible = panel == StagePanel.STYLE,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            StageStylePanel(mediaId = state.mediaId, onMotion = { demoFrom = clock.floatValue }, onClose = { panel = StagePanel.NONE })
        }
        AnimatedVisibility(
            visible = panel == StagePanel.EFFECTS,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            StageEffectsPanel(state = state, file = file, onClose = { panel = StagePanel.NONE })
        }
        AnimatedVisibility(
            visible = panel == StagePanel.PART,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            StagePartPanel(state = state, position = { position.longValue + offset }, onClose = { panel = StagePanel.NONE })
        }
        AnimatedVisibility(
            visible = panel == StagePanel.TIMING,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            StageTimingPanel(mediaId = state.mediaId, onClose = { panel = StagePanel.NONE })
        }
        AnimatedVisibility(
            visible = panel == StagePanel.VIZ,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            StageVizPanel(cover = cover, onClose = { panel = StagePanel.NONE })
        }
        AnimatedVisibility(
            visible = panel == StagePanel.EXPORT,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            StageExportPanel(
                state = state,
                part = song?.takeIf { it.hasPart },
                onPart = { panel = StagePanel.PART },
                onClose = { panel = StagePanel.NONE },
                onStart = { from, to, wide ->
                    val window = context.activity()?.window
                    val player = state.controller
                    val now = state.currentSong
                    if (window != null && player != null && now != null) {
                        panel = StagePanel.NONE
                        controls = false
                        filming = 0f
                        filmJob = scope.launch {
                            StageStore.partSuspended = true
                            try {
                                filmed = VideoExport.export(context, window, player, now, from, to, wide) { filming = it }
                            } catch (e: CancellationException) {
                                player.pause()
                                throw e
                            } catch (e: Throwable) {
                                android.util.Log.e("VideoExport", "failed", e)
                                player.pause()
                                Toast.makeText(context, R.string.stage_video_failed, Toast.LENGTH_LONG).show()
                            } finally {
                                StageStore.partSuspended = false
                                filming = null
                            }
                        }
                    }
                },
            )
        }
        // in windows of their own, so the camera doesn't see them
        filming?.let { FilmingNote(it) { filmJob?.cancel() } }
        filmed?.let { uri -> FilmedNote(uri) { filmed = null } }
        val current = state.currentSong
        if (panel == StagePanel.EDITOR && current != null) {
            LyricsEditor(
                song = current,
                state = state,
                current = (lyrics as? LyricsResult.Found)?.lyrics,
                onClose = { panel = StagePanel.NONE },
            )
        }
    }
}

/** The maker's name at the foot of the page, with a soft gleam passing over it now and then. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Watermark(text: String, clock: () -> Float, modifier: Modifier) {
    Text(
        text,
        color = Color.White.copy(alpha = 0.62f),
        fontSize = 12.sp,
        overflow = TextOverflow.Ellipsis,
        maxLines = 1,
        style = TextStyle(
            textDirection = TextDirection.Content,
            shadow = Shadow(Color.Black.copy(alpha = 0.55f), Offset(0f, 1f), 6f),
        ),
        modifier = modifier
            // the same place whether the system bars show or not
            .windowInsetsPadding(WindowInsets.navigationBarsIgnoringVisibility)
            .padding(start = 20.dp, end = 20.dp, bottom = 10.dp)
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                val band = size.height * 3f
                // two seconds to cross, then a rest
                val x = (clock() % 5f) / 2f * (size.width + band * 2) - band
                drawRect(
                    Brush.linearGradient(
                        0f to Color.Transparent,
                        0.5f to Color.White,
                        1f to Color.Transparent,
                        start = Offset(x - band / 2, 0f),
                        end = Offset(x + band / 2, size.height),
                    ),
                    blendMode = BlendMode.SrcAtop,
                )
            },
    )
}

/** Close to the middle means the middle. */
private fun centred(x: Float) = if (abs(x) < 0.05f) 0f else x

@Composable
private fun NoLyrics(result: LyricsResult, onWrite: () -> Unit, modifier: Modifier) {
    if (result == LyricsResult.Loading) return
    Column(
        modifier.padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        val text = if (result is LyricsResult.Found) R.string.stage_lyrics_untimed else R.string.stage_lyrics_none
        Text(stringResource(text), color = Color.White, textAlign = TextAlign.Center, fontSize = 17.sp)
        val action = if (result is LyricsResult.Found) R.string.stage_sync else R.string.stage_write_lyrics
        TextButton(onClick = onWrite, modifier = Modifier.clip(CircleShape).background(Color.White)) {
            Text(stringResource(action), color = Color.Black, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 12.dp))
        }
    }
}

@Composable
private fun StageTopBar(state: MusicPlayerState, onNavigateUp: () -> Unit, onEdit: () -> Unit, onStyle: () -> Unit, onEffects: () -> Unit, onViz: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StageButton(AppIcons.CollapseDown, R.string.stage_back, onClick = onNavigateUp)
        Column(Modifier.weight(1f).padding(horizontal = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                state.title,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                state.artist,
                color = Color.White.copy(alpha = 0.75f),
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (!state.isRadio) StageButton(Icons.Rounded.Lyrics, R.string.stage_edit_lyrics, onClick = onEdit)
        StageButton(Icons.Rounded.GraphicEq, R.string.stage_viz_title, onClick = onViz)
        StageButton(Icons.Rounded.AutoAwesome, R.string.stage_effects, onClick = onEffects)
        StageButton(Icons.Rounded.Palette, R.string.stage_style, onClick = onStyle)
    }
}

@Composable
private fun StageControls(
    state: MusicPlayerState,
    part: SongStage?,
    onPart: () -> Unit,
    shift: Long,
    onShift: () -> Unit,
    onExport: () -> Unit,
    onOpenQueue: () -> Unit,
    onTouch: () -> Unit,
) {
    Column(
        Modifier.fillMaxWidth().navigationBarsPadding()
            // the last strip of the page belongs to the watermark
            .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 34.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        var dragging by remember { mutableStateOf<Float?>(null) }
        val duration = state.durationMs.coerceAtLeast(1L)
        val value = dragging ?: (state.positionMs.toFloat() / duration).coerceIn(0f, 1f)
        Slider(
            value = value,
            onValueChange = {
                dragging = it
                onTouch()
            },
            onValueChangeFinished = {
                dragging?.let { 
                    val to = (it * duration).toLong()
                    state.seekTo(if (part == null) to else to.coerceIn(part.partFrom, (part.partTo - 300).coerceAtLeast(part.partFrom)))
                }
                dragging = null
                onTouch()
            },
            colors = SliderDefaults.colors(
                thumbColor = Color.White,
                activeTrackColor = Color.White,
                inactiveTrackColor = Color.White.copy(alpha = 0.3f),
            ),
            modifier = Modifier.widthIn(max = 640.dp).systemGestureExclusion(),
        )
        Row(Modifier.widthIn(max = 640.dp).fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(formatMusicTime((value * duration).toLong()), color = Color.White, fontSize = 13.sp)
            if (!state.isRadio && state.durationMs > 0) {
                Row(
                    Modifier.weight(1f, fill = false).padding(horizontal = 6.dp).horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    SmallChip(
                        Icons.Rounded.ContentCut,
                        if (part != null) partTime(part.partFrom) + "\u200E – \u200E" + partTime(part.partTo) else stringResource(R.string.stage_part),
                        on = part != null,
                        onClick = onPart,
                    )
                    SmallChip(
                        Icons.Rounded.AvTimer,
                        if (shift != 0L) "%+.1f".format(shift / 1000f) else stringResource(R.string.stage_shift),
                        on = shift != 0L,
                        onClick = onShift,
                    )
                    SmallChip(Icons.Rounded.Movie, stringResource(R.string.stage_video), on = false, onClick = onExport)
                }
            }
            Text(formatMusicTime(state.durationMs), color = Color.White, fontSize = 13.sp)
        }
        Row(
            Modifier.widthIn(max = 480.dp).fillMaxWidth().padding(top = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StageButton(
                if (state.repeatMode == Player.REPEAT_MODE_ONE) AppIcons.MusicRepeatOne else AppIcons.MusicRepeat,
                R.string.stage_repeat,
                faded = state.repeatMode == Player.REPEAT_MODE_OFF,
            ) {
                state.cycleRepeat()
                onTouch()
            }
            StageButton(AppIcons.MusicPrevious, R.string.stage_previous, size = 36) {
                state.previous()
                onTouch()
            }
            Box(
                Modifier.size(72.dp).clip(CircleShape).background(Color.White).clickable {
                    state.togglePlay()
                    onTouch()
                },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    if (state.isPlaying) AppIcons.MusicPause else AppIcons.Play,
                    contentDescription = stringResource(R.string.stage_play),
                    tint = Color.Black,
                    modifier = Modifier.size(40.dp),
                )
            }
            StageButton(AppIcons.MusicNext, R.string.stage_next, size = 36) {
                state.next()
                onTouch()
            }
            StageButton(AppIcons.MusicQueue, R.string.stage_queue, onClick = onOpenQueue)
        }
    }
}

@Composable
private fun SmallChip(icon: ImageVector, label: String, on: Boolean, onClick: () -> Unit) {
    val ink = if (on) Color.Black else Color.White
    Row(
        Modifier.clip(CircleShape)
            .background(if (on) Color.White else Color.White.copy(alpha = 0.16f))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(icon, contentDescription = null, tint = ink, modifier = Modifier.size(16.dp))
        Text(label, color = ink, fontSize = 13.sp, maxLines = 1)
    }
}

@Composable
internal fun StageButton(icon: ImageVector, label: Int, size: Int = 26, faded: Boolean = false, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.size(48.dp)) {
        Icon(
            icon,
            contentDescription = stringResource(label),
            tint = Color.White.copy(alpha = if (faded) 0.55f else 1f),
            modifier = Modifier.size(size.dp),
        )
    }
}

/** Keeps the screen on while playing, and hides the system bars together with the buttons. */
@Composable
private fun StageWindow(keepOn: Boolean, showBars: Boolean) {
    val view = LocalView.current
    val window = LocalContext.current.activity()?.window
    DisposableEffect(view, keepOn) {
        view.keepScreenOn = keepOn
        onDispose { view.keepScreenOn = false }
    }
    DisposableEffect(window, showBars) {
        if (window != null) {
            WindowCompat.getInsetsController(window, view).apply {
                systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                if (showBars) show(WindowInsetsCompat.Type.systemBars()) else hide(WindowInsetsCompat.Type.systemBars())
            }
        }
        onDispose { }
    }
    DisposableEffect(window) {
        val bars = window?.let { WindowCompat.getInsetsController(it, view) }
        val light = bars?.isAppearanceLightStatusBars ?: false
        bars?.isAppearanceLightStatusBars = false
        onDispose {
            bars?.isAppearanceLightStatusBars = light
            bars?.show(WindowInsetsCompat.Type.systemBars())
        }
    }
}

private tailrec fun Context.activity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.activity()
    else -> null
}

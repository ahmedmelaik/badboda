package com.melaik.badboda.feature.music.stage

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Lyrics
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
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
import com.melaik.badboda.R
import com.melaik.badboda.core.ui.components.LocalTopLevelBottomBarVisibleSetter
import com.melaik.badboda.core.ui.designsystem.AppIcons
import com.melaik.badboda.feature.music.LyricsRepository
import com.melaik.badboda.feature.music.LyricsResult
import com.melaik.badboda.feature.music.MusicPlayerState
import com.melaik.badboda.feature.music.formatMusicTime
import com.melaik.badboda.feature.music.rememberMusicPlayerState
import kotlinx.coroutines.delay

private enum class StagePanel { NONE, STYLE, EFFECTS, EDITOR }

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
    var controls by remember { mutableStateOf(true) }
    var touches by remember { mutableIntStateOf(0) }
    LaunchedEffect(controls, touches, state.isPlaying, panel) {
        if (controls && state.isPlaying && panel == StagePanel.NONE) {
            delay(4_500)
            controls = false
        }
    }
    LaunchedEffect(state.isPlaying) { if (!state.isPlaying) controls = true }

    val setBottomBarVisible = LocalTopLevelBottomBarVisibleSetter.current
    DisposableEffect(Unit) {
        setBottomBarVisible(false)
        onDispose { setBottomBarVisible(true) }
    }
    StageWindow(keepOn = state.isPlaying, showBars = controls || panel != StagePanel.NONE)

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

    val choosing = panel == StagePanel.STYLE || panel == StagePanel.EFFECTS
    BackHandler(enabled = choosing) { panel = StagePanel.NONE }

    // the lyrics step out of the way of the buttons and the style panel
    val targetY = when {
        choosing -> 0.24f
        controls -> style.y.coerceAtMost(0.58f)
        else -> style.y
    }
    val lyricsY by animateFloatAsState(targetY, tween(350), label = "stage_y")

    Box(
        Modifier.fillMaxSize().clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
        ) {
            if (choosing) panel = StagePanel.NONE else controls = !controls
        },
    ) {
        StageBackground(
            state = state,
            file = file,
            dim = style.dim,
            effects = song?.effects ?: style.effects,
            clock = { clock.floatValue },
            lyricsY = { lyricsY },
        )

        StageLyrics(
            lines = lines,
            position = { position.longValue },
            style = style,
            family = StageStore.family(style.font, customFont),
            modifier = Modifier
                .align(BiasAlignment(0f, lyricsY * 2 - 1))
                .padding(horizontal = 20.dp),
            preview = panel == StagePanel.STYLE,
        )
        if (lines.isEmpty() && panel == StagePanel.NONE && !state.isRadio && state.hasMedia) {
            NoLyrics(
                result = lyrics,
                onWrite = { panel = StagePanel.EDITOR },
                modifier = Modifier.align(BiasAlignment(0f, 0.05f)),
            )
        }

        AnimatedVisibility(
            visible = controls && panel == StagePanel.NONE,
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
            )
        }
        AnimatedVisibility(
            visible = controls && panel == StagePanel.NONE,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            // player buttons and the time bar run left to right in every language
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                StageControls(state, onOpenQueue) { touches++ }
            }
        }
        AnimatedVisibility(
            visible = panel == StagePanel.STYLE,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            StageStylePanel(mediaId = state.mediaId, onClose = { panel = StagePanel.NONE })
        }
        AnimatedVisibility(
            visible = panel == StagePanel.EFFECTS,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            StageEffectsPanel(state = state, file = file, onClose = { panel = StagePanel.NONE })
        }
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
private fun StageTopBar(state: MusicPlayerState, onNavigateUp: () -> Unit, onEdit: () -> Unit, onStyle: () -> Unit, onEffects: () -> Unit) {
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
        StageButton(Icons.Rounded.AutoAwesome, R.string.stage_effects, onClick = onEffects)
        StageButton(Icons.Rounded.Palette, R.string.stage_style, onClick = onStyle)
    }
}

@Composable
private fun StageControls(state: MusicPlayerState, onOpenQueue: () -> Unit, onTouch: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp),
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
                dragging?.let { state.seekTo((it * duration).toLong()) }
                dragging = null
                onTouch()
            },
            colors = SliderDefaults.colors(
                thumbColor = Color.White,
                activeTrackColor = Color.White,
                inactiveTrackColor = Color.White.copy(alpha = 0.3f),
            ),
            modifier = Modifier.widthIn(max = 640.dp),
        )
        Row(Modifier.widthIn(max = 640.dp).fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(formatMusicTime((value * duration).toLong()), color = Color.White, fontSize = 13.sp)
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
internal fun StageButton(icon: ImageVector, label: Int, size: Int = 26, faded: Boolean = false, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.size(52.dp)) {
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

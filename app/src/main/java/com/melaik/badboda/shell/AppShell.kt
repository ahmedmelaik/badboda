package com.melaik.badboda.shell

import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.Column
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideInHorizontally
import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.togetherWith
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import com.melaik.badboda.R
import com.melaik.badboda.core.ui.components.LocalNavigationBottomPadding
import com.melaik.badboda.core.ui.components.LocalTopLevelBottomBarVisibleSetter
import com.melaik.badboda.core.ui.components.TopLevelFabKey
import com.melaik.badboda.core.ui.components.TopLevelFabs
import com.melaik.badboda.core.ui.designsystem.AppIcons
import com.melaik.badboda.feature.backup.BackupRoute
import com.melaik.badboda.feature.backup.BackupScreen
import com.melaik.badboda.feature.music.MusicRadioRoute
import com.melaik.badboda.feature.music.MusicRoute
import com.melaik.badboda.feature.music.MusicSettingsRoute
import com.melaik.badboda.feature.music.MusicSettingsScreen
import com.melaik.badboda.feature.music.musicNavGraph
import com.melaik.badboda.feature.stats.StatsRoute
import com.melaik.badboda.feature.videopicker.composables.RecentVideo
import com.melaik.badboda.feature.videopicker.composables.VideoHomeHeader
import com.melaik.badboda.library.LibraryScreen
import com.melaik.badboda.library.PermissionScreen
import com.melaik.badboda.library.Video
import com.melaik.badboda.library.VideoPlaylistsScreen
import com.melaik.badboda.library.VideoSearchScreen
import androidx.compose.runtime.collectAsState
import com.melaik.badboda.player.PlaybackMemory
import kotlinx.serialization.Serializable

@Serializable
object VideoRoute : NavKey

@Serializable
object SettingsRoute : NavKey

@Serializable
object VideoSearchRoute : NavKey

@Serializable
object VideoPlaylistsRoute : NavKey

@Serializable
object LockerRoute : NavKey

@Serializable
object PhotosRoute : NavKey

@Serializable
data class PhotoViewerRoute(val album: String?, val photoId: Long) : NavKey

@Serializable
data class PhotoEditorRoute(val uri: String, val name: String) : NavKey

@Serializable
data class VideoEditRoute(val uri: String, val title: String, val durationMs: Long) : NavKey

/** The main app: Video and Music tabs, a round play button, and every other page. */
@Composable
fun AppShell(
    onPlayVideos: (List<Video>, Int) -> Unit,
    onPlayUri: (Uri) -> Unit,
    onPickFile: () -> Unit,
) {
    val backStack = rememberNavBackStack(VideoRoute, MusicRoute)
    var barVisible by remember { mutableStateOf(true) }
    val top = backStack.lastOrNull()
    val onTab = top == VideoRoute || top == MusicRoute || top == MusicRadioRoute || top == PhotosRoute
    val currentTab = when {
        top == MusicRadioRoute && backStack.size == 2 -> ShellTab.RADIO
        backStack.contains(PhotosRoute) -> ShellTab.PHOTOS
        backStack.contains(MusicRoute) -> ShellTab.MUSIC
        else -> ShellTab.VIDEO
    }

    fun switchTo(route: NavKey) {
        backStack.clear()
        backStack.add(VideoRoute)
        if (route != VideoRoute) backStack.add(route)
    }
    val navigateUp: () -> Unit = { if (backStack.size > 1) backStack.removeAt(backStack.lastIndex) }

    // keep the music mini player in reach on the other tabs too
    val musicController by com.melaik.badboda.feature.music.BadbodaMusic.controller.collectAsState()
    val showMini = musicController != null && (top == VideoRoute || top == PhotosRoute || top == MusicRadioRoute) && barVisible
    val musicState = if (musicController != null) com.melaik.badboda.feature.music.rememberMusicPlayerState() else null
    val miniVisible = showMini && musicState?.hasMedia == true
    // landscape: the tabs move to a rail on the side, so the short screen keeps its height
    // by width, as Android's adaptive-layout guidance suggests: phones in landscape and tablets
    // (600 dp and wider) get the side rail, narrow screens keep the bottom bar
    val config = androidx.compose.ui.platform.LocalConfiguration.current
    val landscape = config.screenWidthDp >= 600 && config.screenWidthDp > config.screenHeightDp * 0.9f
    val railShown = landscape && onTab && barVisible

    CompositionLocalProvider(
        LocalNavigationBottomPadding provides when {
            !onTab -> 0.dp
            landscape -> if (miniVisible) 88.dp else 16.dp
            miniVisible -> 172.dp
            else -> 96.dp
        },
        LocalTopLevelBottomBarVisibleSetter provides { barVisible = it },
    ) {
        Box(Modifier.fillMaxSize()) {
            NavDisplay(
                backStack = backStack,
                onBack = navigateUp,
                modifier = Modifier.padding(start = if (railShown) RAIL_WIDTH else 0.dp),
                // short fade when opening a page; going back is instant (no animation to wait for)
                transitionSpec = {
                    androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(150)) togetherWith
                        androidx.compose.animation.ExitTransition.None
                },
                popTransitionSpec = { androidx.compose.animation.EnterTransition.None togetherWith androidx.compose.animation.ExitTransition.None },
                predictivePopTransitionSpec = { androidx.compose.animation.EnterTransition.None togetherWith androidx.compose.animation.ExitTransition.None },
                entryProvider = entryProvider {
                    entry<VideoRoute> {
                        VideoHome(
                            onPlay = onPlayVideos,
                            onPlayUri = onPlayUri,
                            onPickFile = onPickFile,
                            onMusic = { switchTo(MusicRoute) },
                            onLocker = { backStack.add(LockerRoute) },
                            onPhotos = { switchTo(PhotosRoute) },
                            onStats = { backStack.add(StatsRoute) },
                            onPlaylists = { backStack.add(VideoPlaylistsRoute) },
                            onSearch = { backStack.add(VideoSearchRoute) },
                            onEdit = { v -> backStack.add(VideoEditRoute(v.uri.toString(), v.title, v.durationMs)) },
                            onSettings = { backStack.add(SettingsRoute) },
                        )
                    }
                    entry<VideoEditRoute> { r ->
                        com.melaik.badboda.library.VideoEditScreen(
                            uri = Uri.parse(r.uri),
                            title = r.title,
                            durationMs = r.durationMs,
                            onBack = navigateUp,
                        )
                    }
                    entry<PhotosRoute> {
                        com.melaik.badboda.gallery.GalleryScreen(onOpen = { album, id -> backStack.add(PhotoViewerRoute(album, id)) })
                    }
                    entry<PhotoViewerRoute> { r ->
                        com.melaik.badboda.gallery.PhotoViewer(
                            album = r.album,
                            startId = r.photoId,
                            onBack = navigateUp,
                            onEdit = { p -> backStack.add(PhotoEditorRoute(p.uri.toString(), p.name)) },
                        )
                    }
                    entry<PhotoEditorRoute> { r ->
                        com.melaik.badboda.gallery.editor.PhotoEditorScreen(uri = Uri.parse(r.uri), name = r.name, onBack = navigateUp)
                    }
                    entry<LockerRoute> { com.melaik.badboda.library.LockerScreen(onBack = navigateUp, onPlay = onPlayVideos) }
                    entry<VideoSearchRoute> { VideoSearchScreen(onBack = navigateUp, onPlay = onPlayVideos) }
                    entry<VideoPlaylistsRoute> { VideoPlaylistsScreen(onBack = navigateUp, onPlay = onPlayVideos) }
                    musicNavGraph(backStack)
                    entry<BackupRoute> { BackupScreen(onNavigateUp = navigateUp) }
                    entry<MusicSettingsRoute> { MusicSettingsScreen(onNavigateUp = navigateUp) }
                    entry<SettingsRoute> {
                        SettingsScreen(
                            onNavigateUp = navigateUp,
                            onMusicSettings = { backStack.add(MusicSettingsRoute) },
                            onBackup = { backStack.add(BackupRoute) },
                            onStats = { backStack.add(StatsRoute) },
                        )
                    }
                },
            )
            if (miniVisible && musicState != null) {
                com.melaik.badboda.feature.music.MiniPlayer(
                    state = musicState,
                    onOpen = { backStack.add(com.melaik.badboda.feature.music.MusicNowPlayingRoute) },
                    modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding()
                        .padding(start = if (railShown) RAIL_WIDTH else 0.dp)
                        .padding(horizontal = 12.dp).padding(bottom = if (landscape) 8.dp else 96.dp + 8.dp),
                )
            }
            AnimatedVisibility(
                visible = onTab && barVisible,
                enter = fadeIn() + if (landscape) slideInHorizontally { -it } else slideInVertically { it },
                exit = fadeOut() + if (landscape) slideOutHorizontally { -it } else slideOutVertically { it },
                modifier = Modifier.align(if (landscape) Alignment.CenterStart else Alignment.BottomCenter),
            ) {
                TabBar(
                    vertical = landscape,
                    current = currentTab,
                    onVideo = { switchTo(VideoRoute) },
                    onMusic = { switchTo(MusicRoute) },
                    onRadio = { switchTo(MusicRadioRoute) },
                    onPhotos = { switchTo(PhotosRoute) },
                )
            }
        }
    }
}

private enum class ShellTab { VIDEO, MUSIC, RADIO, PHOTOS }

private val RAIL_WIDTH = 76.dp

/** The first focus on a TV is given once per app start, not on every return to a tab. */
private var tvStartFocused = false

@Composable
private fun RailTab(icon: ImageVector, label: String, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier = Modifier.size(48.dp).clip(CircleShape)
            .background(if (selected) colors.primary else androidx.compose.ui.graphics.Color.Transparent)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, label, tint = if (selected) colors.onPrimary else colors.onSurfaceVariant)
    }
}

@Composable
private fun TabBar(
    current: ShellTab,
    onVideo: () -> Unit,
    onMusic: () -> Unit,
    onRadio: () -> Unit,
    onPhotos: () -> Unit,
    vertical: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    val fab = when (current) {
        ShellTab.VIDEO -> TopLevelFabs.states[TopLevelFabKey.VIDEO]
        ShellTab.MUSIC -> TopLevelFabs.states[TopLevelFabKey.MUSIC]
        ShellTab.RADIO, ShellTab.PHOTOS -> null
    }
    if (vertical) {
        // side rail for landscape: icons only, same pill look
        Column(
            modifier = Modifier.navigationBarsPadding().statusBarsPadding().padding(start = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                modifier = Modifier.shadow(12.dp, RoundedCornerShape(50)).clip(RoundedCornerShape(50))
                    .background(colors.surfaceContainerHigh).padding(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                // TV: start with the focus on the current tab, so the remote has a place to start
                val first = remember { androidx.compose.ui.focus.FocusRequester() }
                val tv = com.melaik.badboda.core.common.Tv.isTv
                LaunchedEffect(tv) {
                    if (tv && !tvStartFocused) tvStartFocused = runCatching { first.requestFocus() }.isSuccess
                }
                Box(Modifier.focusRequester(first)) {
                    RailTab(AppIcons.Video, stringResource(R.string.videos), current == ShellTab.VIDEO, onVideo)
                }
                RailTab(AppIcons.Music, stringResource(R.string.music), current == ShellTab.MUSIC, onMusic)
                RailTab(AppIcons.Radio, stringResource(R.string.badboda_radio), current == ShellTab.RADIO, onRadio)
                RailTab(androidx.compose.material.icons.Icons.Rounded.PhotoLibrary, stringResource(R.string.photos), current == ShellTab.PHOTOS, onPhotos)
            }
            if (fab != null) {
                Spacer(Modifier.height(12.dp))
                Box(
                    modifier = Modifier.size(52.dp).shadow(12.dp, CircleShape).clip(CircleShape)
                        .background(colors.primary).clickable { fab.onClick() },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(fab.icon, null, tint = colors.onPrimary, modifier = Modifier.size(26.dp))
                }
            }
        }
        return
    }
    Row(
        modifier = Modifier.navigationBarsPadding().padding(bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier.shadow(12.dp, RoundedCornerShape(50)).clip(RoundedCornerShape(50))
                .background(colors.surfaceContainerHigh).padding(6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Tab(AppIcons.Video, stringResource(R.string.videos), current == ShellTab.VIDEO, onVideo)
            Tab(AppIcons.Music, stringResource(R.string.music), current == ShellTab.MUSIC, onMusic)
            Tab(AppIcons.Radio, stringResource(R.string.badboda_radio), current == ShellTab.RADIO, onRadio)
            Tab(androidx.compose.material.icons.Icons.Rounded.PhotoLibrary, stringResource(R.string.photos), current == ShellTab.PHOTOS, onPhotos)
        }
        AnimatedVisibility(visible = fab != null) {
            Row {
                Spacer(Modifier.width(12.dp))
                Box(
                    modifier = Modifier.size(60.dp).shadow(12.dp, CircleShape).clip(CircleShape)
                        .background(colors.primary).clickable { fab?.onClick?.invoke() },
                    contentAlignment = Alignment.Center,
                ) {
                    fab?.let { Icon(it.icon, null, tint = colors.onPrimary, modifier = Modifier.size(30.dp)) }
                }
            }
        }
    }
}

@Composable
private fun Tab(icon: ImageVector, label: String, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.height(48.dp).clip(RoundedCornerShape(50))
            .background(if (selected) colors.primary.copy(alpha = 0.18f) else colors.surfaceContainerHigh)
            .clickable(onClick = onClick).padding(horizontal = 15.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, label, tint = if (selected) colors.primary else colors.onSurfaceVariant)
        AnimatedVisibility(visible = selected) {
            Text(
                label,
                style = MaterialTheme.typography.labelLarge,
                color = colors.primary,
                modifier = Modifier.padding(start = 8.dp),
            )
        }
    }
}

@Composable
private fun VideoHome(
    onPlay: (List<Video>, Int) -> Unit,
    onPlayUri: (Uri) -> Unit,
    onPickFile: () -> Unit,
    onMusic: () -> Unit,
    onLocker: () -> Unit,
    onPhotos: () -> Unit,
    onStats: () -> Unit,
    onPlaylists: () -> Unit,
    onSearch: () -> Unit,
    onEdit: (Video) -> Unit,
    onSettings: () -> Unit,
) {
    val context = LocalContext.current
    val permission = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_VIDEO else Manifest.permission.READ_EXTERNAL_STORAGE
    var granted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED)
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    LaunchedEffect(Unit) { if (!granted) ask.launch(permission) }
    if (!granted) {
        PermissionScreen(onAllow = { ask.launch(permission) })
        return
    }
    val changes by PlaybackMemory.changes.collectAsState()
    val recent = remember(changes) { PlaybackMemory.lastPlayed(context) }
    LibraryScreen(
        onPlay = onPlay,
        onSearch = onSearch,
        onContinue = recent?.let { r -> { onPlayUri(Uri.parse(r.uriString)) } },
        onPickFile = onPickFile,
        onEdit = onEdit,
        header = {
            VideoHomeHeader(
                recentlyPlayedVideo = recent,
                excludedFolders = com.melaik.badboda.settings.AppSettings.flow.collectAsState().value.excludedFolders,
                onPlay = onPlayUri,
                onMusic = onMusic,
                onLocker = onLocker,
                onPhotos = onPhotos,
                onStats = onStats,
                onPlaylists = onPlaylists,
                onPickFile = onPickFile,
                onSettings = onSettings,
            )
        },
    )
}

/** Turns the last played video into the "continue watching" card. */
private fun PlaybackMemory.lastPlayed(context: android.content.Context): RecentVideo? {
    val last = last(context) ?: return null
    return RecentVideo(uriString = last.uri, displayName = last.title, playedPercentage = last.progress)
}

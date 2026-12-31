package com.melaik.badboda.feature.music

import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import android.Manifest
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import com.google.accompanist.permissions.isGranted
import com.google.accompanist.permissions.rememberPermissionState
import com.melaik.badboda.R
import com.melaik.badboda.R as CoreR
import com.melaik.badboda.core.ui.cast.BadbodaCast
import com.melaik.badboda.core.ui.cast.CastButton
import com.melaik.badboda.core.ui.components.LocalTopLevelBottomBarVisibleSetter
import com.melaik.badboda.core.ui.designsystem.AppIcons
import com.melaik.badboda.core.ui.theme.themedArtShape
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalPermissionsApi::class)
@Composable
fun NowPlayingScreen(onNavigateUp: () -> Unit) {
    val context = LocalContext.current
    val state = rememberMusicPlayerState()


    // Page color follows the cover of the song that's playing.
    val themePrimary = MaterialTheme.colorScheme.primary
    // the cover itself, shown big and faint behind everything
    val cover by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, state.mediaId) {
        val song = state.currentSong
        value = if (song == null) null else AlbumArtLoader.load(context, song)
    }
    val coverColor by produceState<Color?>(null, cover) {
        value = cover?.let { withContext(Dispatchers.Default) { it.dominantColor() } }
    }
    // The colour change is animated only where it's drawn (read inside draw lambdas), so a new
    // song doesn't recompose the whole page and its up-next list on every frame of the fade.
    val target = coverColor ?: lerp(themePrimary, Color.Black, 0.35f)
    val baseAnim = animateColorAsState(
        targetValue = target,
        animationSpec = tween(durationMillis = 900),
        label = "cover_color",
    )
    val base = target
    val baseScheme = MaterialTheme.colorScheme
    val coverScheme = remember(base, baseScheme) { baseScheme.copy(
        onSurface = Color.White,
        onSurfaceVariant = Color.White.copy(alpha = 0.72f),
        onBackground = Color.White,
        surfaceContainer = lerp(base, Color.Black, 0.5f),
        surfaceContainerHigh = lerp(base, Color.Black, 0.38f),
        surfaceContainerHighest = lerp(base, Color.Black, 0.3f),
        outlineVariant = Color.White.copy(alpha = 0.2f),
    ) }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .drawBehind { drawRect(lerp(baseAnim.value, Color.Black, 0.12f)) },
    ) {
        // 1) the cover, very see-through, fading away towards the middle of the screen
        androidx.compose.animation.Crossfade(
            targetState = cover,
            animationSpec = tween(durationMillis = 900),
            label = "cover_background",
            modifier = Modifier.fillMaxWidth().fillMaxHeight(0.72f),
        ) { bmp ->
            if (bmp != null) {
                androidx.compose.foundation.Image(
                    bitmap = bmp,
                    contentDescription = null,
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            alpha = 0.38f
                            compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen
                        }
                        .drawWithContent {
                            drawContent()
                            drawRect(
                                brush = Brush.verticalGradient(
                                    0f to Color.Black,
                                    0.45f to Color.Black.copy(alpha = 0.7f),
                                    1f to Color.Transparent,
                                ),
                                blendMode = androidx.compose.ui.graphics.BlendMode.DstIn,
                            )
                        },
                )
            }
        }
        // 2) the cover's color, getting darker going down, so text stays easy to read
        Box(
            Modifier.fillMaxSize().drawBehind {
                val c = baseAnim.value
                drawRect(
                    Brush.verticalGradient(
                        0f to Color.Transparent,
                        0.45f to lerp(c, Color.Black, 0.45f).copy(alpha = 0.6f),
                        1f to lerp(c, Color.Black, 0.85f),
                    ),
                )
            },
        )
        MaterialTheme(colorScheme = coverScheme, typography = MaterialTheme.typography, shapes = MaterialTheme.shapes) {
            CompositionLocalProvider(LocalContentColor provides Color.White) {
                NowPlayingContent(
                    state = state,
                    onNavigateUp = onNavigateUp,
                    micGranted = false,
                )
            }
        }
    }
}

@Composable
private fun NowPlayingContent(
    state: MusicPlayerState,
    onNavigateUp: () -> Unit,
    micGranted: Boolean,
) {
    val setBottomBarVisible = LocalTopLevelBottomBarVisibleSetter.current
    DisposableEffect(Unit) {
        setBottomBarVisible(false)
        onDispose { setBottomBarVisible(true) }
    }
    val glow = MaterialTheme.colorScheme.primary
    val favorites by MusicStore.favorites.collectAsState()
    var showLyrics by remember { mutableStateOf(false) }
    val songsById = remember { MusicLibrary.cachedSongs().associateBy { it.id.toString() } }

    // the cover / visualizer / lyrics block: on top in portrait, on the left in landscape
    val art: @Composable (Modifier) -> Unit = { mod ->
        Box(
            modifier = mod.drawBehind {
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(glow.copy(alpha = 0.45f), Color.Transparent),
                        center = Offset(size.width / 2, size.height / 2),
                        radius = size.maxDimension * 0.7f,
                    ),
                    radius = size.maxDimension * 0.7f,
                )
            },
        ) {
                if (showLyrics) {
                    LyricsPanel(
                        state = state,
                        modifier = Modifier.fillMaxWidth().aspectRatio(0.9f),
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) { MusicStore.nextVisualizerStyle() },
                        contentAlignment = Alignment.Center,
                    ) {
                        val visualizerStyle by MusicStore.visualizerStyle.collectAsState()
                        if (visualizerStyle == VisualizerStyle.VINYL) {
                            VinylPlayer(
                                song = state.currentSong,
                                isPlaying = state.isPlaying,
                                accent = MaterialTheme.colorScheme.primary,
                                radioArtwork = if (state.isRadio) state.artworkUri?.toString() else null,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                        AudioVisualizerRing(
                            isPlaying = state.isPlaying,
                            permissionGranted = micGranted,
                            style = visualizerStyle,
                            color = MaterialTheme.colorScheme.primary,
                            secondaryColor = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.fillMaxSize(),
                        )
                        AlbumArt(
                            song = state.currentSong,
                            modifier = Modifier
                                .fillMaxSize(0.76f)
                                .shadow(elevation = 18.dp, shape = themedArtShape() ?: CircleShape),
                            shape = CircleShape,
                            iconSize = 96.dp,
                        )
                        if (state.isRadio && state.artworkUri != null) {
                            coil3.compose.AsyncImage(
                                model = state.artworkUri.toString(),
                                contentDescription = null,
                                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxSize(0.76f)
                                    .clip(themedArtShape() ?: CircleShape),
                            )
                        }
                        }
                    }
                }
        }
    }
    val config = androidx.compose.ui.platform.LocalConfiguration.current
    val wide = config.screenWidthDp > config.screenHeightDp && config.screenWidthDp >= 560

    Row(Modifier.fillMaxSize()) {
    if (wide) {
        // landscape: big cover on the left, title / controls / up next scroll on the right
        Box(
            Modifier.weight(0.42f).fillMaxHeight().statusBarsPadding().navigationBarsPadding().padding(16.dp),
            contentAlignment = Alignment.Center,
        ) {
            art(Modifier.fillMaxHeight().aspectRatio(1f, matchHeightConstraintsFirst = true))
        }
    }
    LazyColumn(
        modifier = Modifier.weight(if (wide) 0.58f else 1f).fillMaxHeight(),
        contentPadding = PaddingValues(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth().statusBarsPadding().padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilledTonalIconButton(onClick = onNavigateUp) {
                    Icon(AppIcons.CollapseDown, contentDescription = null)
                }
                Text(
                    text = stringResource(R.string.music_now_playing),
                    style = MaterialTheme.typography.titleMedium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
                val castScope = rememberCoroutineScope()
                val castContext = LocalContext.current
                CastButton(
                    modifier = Modifier.size(48.dp),
                    onConnected = {
                        castScope.launch { castCurrentSong(castContext, state) }
                    },
                )
            }
        }

        if (!wide) {
            item {
                art(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 12.dp))
            }
        }

        item {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = state.title,
                    style = MaterialTheme.typography.headlineSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = state.artist,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val currentId = state.mediaId?.toLongOrNull()
                if (currentId != null) {
                    var showAdd by remember { mutableStateOf(false) }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        IconButton(onClick = { MusicStore.toggleFavorite(currentId) }) {
                            val fav = currentId in favorites
                            Icon(
                                if (fav) AppIcons.MusicFavorite else AppIcons.MusicFavoriteOutline,
                                contentDescription = stringResource(R.string.music_favorites),
                                tint = if (fav) Color(0xFFFF4D6D) else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        FilterChip(
                            selected = showLyrics,
                            onClick = { showLyrics = !showLyrics },
                            label = { Text(stringResource(R.string.music_lyrics)) },
                            leadingIcon = {
                                Icon(
                                    AppIcons.MusicQueue,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                            },
                            shape = RoundedCornerShape(50),
                            modifier = Modifier.align(Alignment.CenterVertically),
                        )
                        LocalOpenTagEditor.current?.let { openEditor ->
                            IconButton(onClick = { openEditor(currentId) }) {
                                Icon(
                                    AppIcons.Edit,
                                    contentDescription = stringResource(R.string.music_edit_tags),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        IconButton(onClick = { showAdd = true }) {
                            Icon(
                                AppIcons.PlaylistAdd,
                                contentDescription = stringResource(R.string.music_add_to_playlist),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    if (showAdd) {
                        AddToPlaylistDialog(songId = currentId, onDismiss = { showAdd = false })
                    }
                }
            }
        }

        item { SeekBar(state = state) }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = state::toggleShuffle) {
                    Icon(
                        AppIcons.MusicShuffle,
                        contentDescription = null,
                        tint = if (state.shuffle) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
                GlossyControlButton(
                    icon = AppIcons.MusicPrevious,
                    onClick = { state.previous() },
                    size = 56.dp,
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    iconTint = MaterialTheme.colorScheme.onSurface,
                )
                GlossyControlButton(
                    icon = if (state.isPlaying) AppIcons.MusicPause else AppIcons.Play,
                    onClick = state::togglePlay,
                    size = 86.dp,
                )
                GlossyControlButton(
                    icon = AppIcons.MusicNext,
                    onClick = { state.next() },
                    size = 56.dp,
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    iconTint = MaterialTheme.colorScheme.onSurface,
                )
                IconButton(onClick = state::cycleRepeat) {
                    Icon(
                        if (state.repeatMode == Player.REPEAT_MODE_ONE) {
                            AppIcons.MusicRepeatOne
                        } else {
                            AppIcons.MusicRepeat
                        },
                        contentDescription = null,
                        tint = if (state.repeatMode != Player.REPEAT_MODE_OFF) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
            }
        }

        item { NowPlayingTools(state = state) }

        if (state.queue.size > 1) {
            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(top = 16.dp, bottom = 4.dp),
                ) {
                    Icon(AppIcons.MusicQueue, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text(text = stringResource(R.string.music_up_next), style = MaterialTheme.typography.titleMedium)
                }
            }
            itemsIndexed(state.queue, key = { index, item -> "$index-${item.mediaId}" }) { index, item ->
                val isCurrent = index == state.currentIndex
                // looked up in a map built once, not by scanning (and re-filtering) every song per row
                val song = songsById[item.mediaId]
                    ?: Song(
                        id = item.mediaId.toLongOrNull() ?: 0L,
                        uri = android.net.Uri.EMPTY,
                        title = item.mediaMetadata.title?.toString().orEmpty(),
                        artist = item.mediaMetadata.artist?.toString().orEmpty(),
                        album = "",
                        albumId = -1L,
                        durationMs = 0L,
                        dateAdded = 0L,
                    )
                SongRow(song = song, isCurrent = isCurrent, onClick = { state.playAt(index) })
            }
        }

        item { Spacer(modifier = Modifier.navigationBarsPadding().height(24.dp)) }
    }
    }
}

/** Sends the song that's playing (with its cover) to the connected TV. */
private suspend fun castCurrentSong(context: android.content.Context, state: MusicPlayerState) {
    val song = state.currentSong ?: return
    val art = AlbumArtLoader.load(context, song)?.let { bitmap ->
        withContext(Dispatchers.Default) {
            java.io.ByteArrayOutputStream().use { out ->
                bitmap.asAndroidBitmap().copy(android.graphics.Bitmap.Config.ARGB_8888, false)
                    .compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, out)
                out.toByteArray()
            }
        }
    }
    val ok = BadbodaCast.castMedia(
        context = context,
        uri = song.uri,
        mime = null,
        title = song.title,
        subtitle = song.artist,
        positionMs = state.positionMs,
        isAudio = true,
        artwork = art,
    )
    if (ok) {
        state.controller?.pause()
        android.widget.Toast.makeText(context, CoreR.string.badboda_casting, android.widget.Toast.LENGTH_SHORT).show()
    } else {
        android.widget.Toast.makeText(context, CoreR.string.badboda_cast_failed, android.widget.Toast.LENGTH_LONG).show()
    }
}

@Composable
private fun SeekBar(state: MusicPlayerState) {
    var dragging by remember { mutableStateOf<Float?>(null) }
    val duration = state.durationMs.coerceAtLeast(1L)
    val position = dragging ?: (state.positionMs.toFloat() / duration).coerceIn(0f, 1f)
    Column(modifier = Modifier.fillMaxWidth()) {
        Slider(
            value = position,
            onValueChange = { dragging = it },
            onValueChangeFinished = {
                dragging?.let { state.seekTo((it * duration).toLong()) }
                dragging = null
            },
            colors = SliderDefaults.colors(
                thumbColor = MaterialTheme.colorScheme.primary,
                activeTrackColor = MaterialTheme.colorScheme.primary,
                inactiveTrackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.15f),
            ),
        )
        Row(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = formatMusicTime((position * duration).toLong()),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = formatMusicTime(state.durationMs),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Songs of one album or artist. */
@Composable
fun MusicCollectionScreen(
    kind: String,
    key: String,
    title: String,
    onNavigateUp: () -> Unit,
    onOpenNowPlaying: () -> Unit,
) {
    val context = LocalContext.current
    val state = rememberMusicPlayerState()
    val playlists by MusicStore.playlists.collectAsState()
    val songs = remember(kind, key, playlists) {
        val all = if (kind == "audiobook") MusicLibrary.allCachedSongs() else MusicLibrary.cachedSongs()
        when (kind) {
            "album" -> all.filter { it.albumId.toString() == key }
            "artist" -> all.filter { it.artist == key }
            "folder" -> all.filter { it.folderPath == key }
            "audiobook" -> MusicLibrary.bookChapters(all, key)
            "playlist" -> {
                val byId = all.associateBy { it.id }
                MusicStore.playlist(key)?.songIds?.mapNotNull { byId[it] }.orEmpty()
            }
            else -> emptyList()
        }
    }
    val playlistName = if (kind == "playlist") {
        playlists.firstOrNull { it.id == key }?.name ?: title
    } else {
        title
    }
    var showRename by remember { mutableStateOf(false) }
    val bottomPadding = com.melaik.badboda.core.ui.components.LocalNavigationBottomPadding.current

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = bottomPadding + 110.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().statusBarsPadding().padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilledTonalIconButton(onClick = onNavigateUp) {
                        Icon(AppIcons.ArrowBack, contentDescription = null)
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    if (kind == "playlist") {
                        FilledTonalIconButton(onClick = { showRename = true }) {
                            Icon(AppIcons.Edit, contentDescription = stringResource(R.string.music_rename))
                        }
                        FilledTonalIconButton(
                            onClick = {
                                MusicStore.deletePlaylist(key)
                                onNavigateUp()
                            },
                        ) {
                            Icon(
                                AppIcons.Delete,
                                contentDescription = stringResource(R.string.music_delete_playlist),
                            )
                        }
                    }
                }
            }
            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.9f),
                            RoundedCornerShape(30.dp),
                        )
                        .padding(14.dp),
                ) {
                    AlbumArt(
                        song = songs.firstOrNull(),
                        modifier = Modifier.size(110.dp),
                        shape = RoundedCornerShape(26.dp),
                        iconSize = 48.dp,
                    )
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = playlistName,
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = stringResource(R.string.music_song_count_short, songs.size),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (kind == "audiobook") {
                            val progress = remember(key, state.mediaId) { MusicStore.bookProgress(key) }
                            val index = progress?.let { (id, _) -> songs.indexOfFirst { it.id == id } }
                                ?.takeIf { it >= 0 }
                            Button(
                                onClick = {
                                    BadbodaMusic.playSongs(
                                        context,
                                        songs,
                                        startIndex = index ?: 0,
                                        startPositionMs = if (index != null) progress?.second ?: 0L else 0L,
                                    )
                                },
                                shape = RoundedCornerShape(50),
                            ) {
                                Icon(AppIcons.Play, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.size(6.dp))
                                Text(
                                    text = if (index != null) {
                                        stringResource(
                                            com.melaik.badboda.R.string.badboda_chapter_at,
                                            index + 1,
                                            formatMusicTime(progress?.second ?: 0L),
                                        )
                                    } else {
                                        stringResource(R.string.music_play_all)
                                    },
                                    maxLines = 1,
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            GlossyControlButton(
                                icon = AppIcons.Play,
                                onClick = { BadbodaMusic.playSongs(context, songs) },
                                size = 48.dp,
                            )
                            GlossyControlButton(
                                icon = AppIcons.MusicShuffle,
                                onClick = { BadbodaMusic.playSongs(context, songs, shuffle = true) },
                                size = 48.dp,
                                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                                iconTint = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            }
            itemsIndexed(songs, key = { _, song -> song.id }) { index, song ->
                SongRow(
                    song = song,
                    isCurrent = state.mediaId == song.id.toString(),
                    onClick = { BadbodaMusic.playSongs(context, songs, startIndex = index) },
                    playlistId = if (kind == "playlist") key else null,
                )
            }
        }
        MiniPlayer(
            state = state,
            onOpen = onOpenNowPlaying,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 12.dp)
                .padding(bottom = bottomPadding + 8.dp),
        )
    }

    if (showRename) {
        PlaylistNameDialog(
            title = stringResource(R.string.music_rename),
            initial = playlistName,
            onConfirm = {
                MusicStore.renamePlaylist(key, it)
                showRename = false
            },
            onDismiss = { showRename = false },
        )
    }
}

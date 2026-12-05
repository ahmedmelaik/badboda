package com.melaik.badboda.library

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.video.videoFrameMillis
import com.melaik.badboda.R
import com.melaik.badboda.player.PlaybackMemory
import com.melaik.badboda.ui.Palette

@Composable
fun PermissionScreen(onAllow: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().background(Color.Transparent).padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(Icons.Rounded.VideoLibrary, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(72.dp))
        Text(
            stringResource(R.string.grant_access),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(top = 20.dp),
        )
        Text(
            stringResource(R.string.grant_access_desc),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp, bottom = 24.dp),
        )
        Button(onClick = onAllow) { Text(stringResource(R.string.allow)) }
    }
}

/** Folders first; tap one to see its videos as big cards. */
@Composable
fun LibraryScreen(
    onPlay: (List<Video>, Int) -> Unit,
    header: @Composable () -> Unit = {},
) {
    val context = LocalContext.current
    var videos by remember { mutableStateOf<List<Video>?>(null) }
    var openFolder by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { videos = VideoLibrary.load(context) }
    val folders = remember(videos) { VideoLibrary.folders(videos.orEmpty()) }
    val folder = folders.firstOrNull { it.path == openFolder }
    BackHandler(enabled = folder != null) { openFolder = null }

    Box(Modifier.fillMaxSize().background(Color.Transparent)) {
        when {
            videos == null -> CircularProgressIndicator(Modifier.align(Alignment.Center))
            folder == null -> FolderGrid(folders, header = header, onOpen = { openFolder = it.path })
            else -> VideoGrid(folder, onBack = { openFolder = null }, onPlay = onPlay)
        }
    }
}

@Composable
private fun Header(title: String, subtitle: String?, onBack: (() -> Unit)?) {
    Row(
        modifier = Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 8.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, null) }
        }
        Column(modifier = Modifier.padding(horizontal = 12.dp)) {
            Text(title, style = MaterialTheme.typography.headlineSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun Thumb(video: Video, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    AsyncImage(
        model = ImageRequest.Builder(context).data(video.uri).videoFrameMillis(1500).build(),
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = modifier.background(MaterialTheme.colorScheme.surfaceVariant),
    )
}

@Composable
private fun FolderGrid(folders: List<Folder>, header: @Composable () -> Unit, onOpen: (Folder) -> Unit) {
    val bottom = com.melaik.badboda.core.ui.components.LocalNavigationBottomPadding.current
    LazyVerticalGrid(
        columns = GridCells.Adaptive(160.dp),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = bottom + 24.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.fillMaxSize().navigationBarsPadding(),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Header(stringResource(R.string.app_name), stringResource(R.string.tagline), onBack = null)
        }
        item(span = { GridItemSpan(maxLineSpan) }) { header() }
        if (folders.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    stringResource(R.string.no_videos),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(24.dp),
                )
            }
        }
        items(folders, key = { it.path }) { folder ->
            Column(
                modifier = Modifier.clip(RoundedCornerShape(22.dp)).clickable { onOpen(folder) },
            ) {
                com.melaik.badboda.feature.videopicker.composables.BadbodaFolderThumb(
                    folderPath = folder.path,
                    showPreviews = true,
                    modifier = Modifier.fillMaxWidth().aspectRatio(1.25f),
                ) {
                    Row(
                        modifier = Modifier.align(Alignment.BottomStart).padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            stringResource(R.string.videos_count, folder.videos.size),
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White,
                            modifier = Modifier.clip(RoundedCornerShape(50)).background(Color.Black.copy(alpha = 0.5f))
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                        Text(
                            "",
                            modifier = Modifier.padding(start = 6.dp),
                        )
                    }
                }
                Text(
                    folder.name,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 4.dp, top = 8.dp, bottom = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun VideoGrid(folder: Folder, onBack: () -> Unit, onPlay: (List<Video>, Int) -> Unit) {
    val context = LocalContext.current
    val bottom = com.melaik.badboda.core.ui.components.LocalNavigationBottomPadding.current
    LazyVerticalGrid(
        columns = GridCells.Adaptive(300.dp),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = bottom + 24.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
        modifier = Modifier.fillMaxSize().navigationBarsPadding(),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Header(folder.name, stringResource(R.string.videos_count, folder.videos.size), onBack = onBack)
        }
        items(folder.videos.size, key = { folder.videos[it].id }) { i ->
            val video = folder.videos[i]
            val progress = remember(video.uri) { PlaybackMemory.progress(context, video.uri.toString(), video.durationMs) }
            Column(Modifier.clip(RoundedCornerShape(22.dp)).clickable { onPlay(folder.videos, i) }) {
                Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(22.dp))) {
                    Thumb(video, Modifier.fillMaxSize())
                    Box(
                        Modifier.align(Alignment.Center).size(52.dp).clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.45f)),
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Rounded.PlayArrow, null, tint = Color.White, modifier = Modifier.size(30.dp)) }
                    Text(
                        formatDuration(video.durationMs),
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White,
                        modifier = Modifier.align(Alignment.BottomEnd).padding(10.dp)
                            .clip(RoundedCornerShape(50)).background(Color.Black.copy(alpha = 0.6f))
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                    if (progress > 0.01f) {
                        Box(
                            Modifier.align(Alignment.BottomStart).padding(start = 12.dp, end = 12.dp, bottom = 44.dp)
                                .fillMaxWidth().clip(RoundedCornerShape(50)).background(Color.Black.copy(alpha = 0.4f)),
                        ) {
                            Box(
                                Modifier.fillMaxWidth(progress.coerceIn(0f, 1f)).padding(vertical = 3.dp)
                                    .clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.primary),
                            )
                        }
                    }
                }
                Text(
                    video.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 6.dp, end = 6.dp, top = 10.dp, bottom = 4.dp),
                )
            }
        }
    }
}

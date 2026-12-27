package com.melaik.badboda.feature.music

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.melaik.badboda.R
import com.melaik.badboda.core.ui.components.GlossyIcon
import com.melaik.badboda.core.ui.components.LocalNavigationBottomPadding
import com.melaik.badboda.core.ui.components.badbodaGlossyColorFor
import com.melaik.badboda.core.ui.designsystem.AppIcons
import com.melaik.badboda.R as CoreR

/** Music settings: choose which folders show up in the Music tab. */
@Composable
fun MusicSettingsScreen(onNavigateUp: () -> Unit) {
    val context = LocalContext.current
    MusicStore.init(context)
    var allSongs by remember { mutableStateOf(MusicLibrary.allCachedSongs()) }
    LaunchedEffect(Unit) { allSongs = MusicLibrary.loadSongs(context) }
    val excluded by MusicStore.excludedFolders.collectAsState()
    val books by MusicStore.audiobookFolders.collectAsState()
    val folders = remember(allSongs) { MusicLibrary.folders(allSongs) }
    val bottomPadding = LocalNavigationBottomPadding.current

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = bottomPadding + 24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth().statusBarsPadding().padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                FilledTonalIconButton(onClick = onNavigateUp) {
                    Icon(AppIcons.ArrowBack, contentDescription = null)
                }
                Text(
                    text = stringResource(CoreR.string.badboda_music_settings),
                    style = MaterialTheme.typography.titleLarge,
                )
            }
        }
        item {
            val current by MusicStore.visualizerStyle.collectAsState()
            Column(
                modifier = Modifier.padding(vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = stringResource(R.string.music_visualizer_style),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = stringResource(R.string.music_visualizer_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    VisualizerStyle.entries.forEach { style ->
                        FilterChip(
                            selected = style == current,
                            onClick = { MusicStore.setVisualizerStyle(style) },
                            label = { Text(stringResource(style.labelRes())) },
                        )
                    }
                }
            }
        }
        item {
            val fade by MusicStore.crossfadeSeconds.collectAsState()
            Column(
                modifier = Modifier.padding(vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = stringResource(CoreR.string.badboda_crossfade),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = stringResource(CoreR.string.badboda_crossfade_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(0, 2, 4, 6, 8, 12).forEach { sec ->
                        FilterChip(
                            selected = fade == sec,
                            onClick = { MusicStore.setCrossfade(sec) },
                            label = {
                                Text(
                                    if (sec == 0) {
                                        stringResource(CoreR.string.badboda_off)
                                    } else {
                                        stringResource(CoreR.string.badboda_seconds, sec)
                                    },
                                )
                            },
                        )
                    }
                }
            }
        }
        item {
            val bulk by LyricsBulkDownloader.state.collectAsState()
            Column(
                modifier = Modifier.padding(vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = stringResource(CoreR.string.badboda_lyrics_offline),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = stringResource(CoreR.string.badboda_lyrics_offline_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                val state = bulk
                if (state != null) {
                    androidx.compose.material3.LinearProgressIndicator(
                        progress = { if (state.total == 0) 1f else state.done / state.total.toFloat() },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        text = stringResource(CoreR.string.badboda_lyrics_progress, state.done, state.total, state.found),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                androidx.compose.material3.FilledTonalButton(
                    onClick = {
                        if (state?.running == true) LyricsBulkDownloader.stop() else LyricsBulkDownloader.start(context)
                    },
                ) {
                    Text(
                        stringResource(
                            if (state?.running == true) CoreR.string.badboda_lyrics_stop else CoreR.string.badboda_lyrics_start,
                        ),
                    )
                }
                // lyrics are also saved as "Song name.lrc" next to each song; Music and similar
                // folders need the user's permission once
                Text(
                    text = stringResource(R.string.music_lyrics_files_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                var lyricTrees by remember { mutableStateOf(LyricsFiles.trees(context)) }
                val pickLyricsFolder = androidx.activity.compose.rememberLauncherForActivityResult(
                    androidx.activity.result.contract.ActivityResultContracts.OpenDocumentTree(),
                ) { tree ->
                    if (tree != null) {
                        LyricsFiles.addTree(context, tree)
                        lyricTrees = LyricsFiles.trees(context)
                    }
                }
                lyricTrees.forEach { tree ->
                    androidx.compose.foundation.layout.Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            LyricsFiles.pathOf(tree).removePrefix("/storage/emulated/0/"),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                        )
                        androidx.compose.material3.TextButton(onClick = {
                            LyricsFiles.removeTree(context, tree)
                            lyricTrees = LyricsFiles.trees(context)
                        }) { Text(stringResource(R.string.music_lyrics_files_remove)) }
                    }
                }
                androidx.compose.material3.OutlinedButton(onClick = { pickLyricsFolder.launch(null) }) {
                    Text(stringResource(R.string.music_lyrics_files_allow))
                }
            }
        }
        item {
            Column(modifier = Modifier.padding(vertical = 8.dp)) {
                Text(
                    text = stringResource(CoreR.string.badboda_music_folders),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = stringResource(CoreR.string.badboda_music_folders_desc) + "\n" +
                        stringResource(R.string.music_audiobook_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        items(folders, key = { it.key }) { folder ->
            val isExcluded = folder.key in excluded
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.92f))
                    .clickable { MusicStore.setFolderExcluded(folder.key, !isExcluded) }
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                GlossyIcon(
                    imageVector = AppIcons.Folder,
                    color = if (isExcluded) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        badbodaGlossyColorFor(folder.title)
                    },
                    size = 44.dp,
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = folder.title,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = stringResource(R.string.music_song_count_short, folder.songs.size) +
                            " • " + folder.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                val isBook = folder.key in books
                FilterChip(
                    selected = isBook,
                    onClick = { MusicStore.setAudiobookFolder(folder.key, !isBook) },
                    label = { Text(stringResource(CoreR.string.badboda_audiobooks)) },
                    leadingIcon = {
                        Icon(AppIcons.Audiobook, contentDescription = null, modifier = Modifier.size(16.dp))
                    },
                )
                Switch(
                    checked = !isExcluded,
                    onCheckedChange = { MusicStore.setFolderExcluded(folder.key, !it) },
                )
            }
        }
    }
}

private fun VisualizerStyle.labelRes(): Int = when (this) {
    VisualizerStyle.BARS -> R.string.music_visualizer_bars
    VisualizerStyle.DOTS -> R.string.music_visualizer_dots
    VisualizerStyle.WAVE -> R.string.music_visualizer_wave
    VisualizerStyle.SPIKES -> R.string.music_visualizer_spikes
    VisualizerStyle.PULSE -> R.string.music_visualizer_pulse
}

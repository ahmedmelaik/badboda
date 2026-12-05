package com.melaik.badboda.feature.music

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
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
import com.melaik.badboda.core.ui.designsystem.AppIcons
import kotlinx.coroutines.delay

private enum class ToolDialog { SLEEP, SPEED, EQ, BOOKMARKS }

/** Row of tools under the Now Playing controls: sleep timer, speed, equalizer, bookmarks. */
@Composable
fun NowPlayingTools(state: MusicPlayerState) {
    var dialog by remember { mutableStateOf<ToolDialog?>(null) }
    val sleep by SleepTimer.current.collectAsState()
    val folder = state.currentFolder
    val isBook = remember(folder, state.mediaId) { folder != null && MusicStore.isAudiobookFolder(folder) }

    // remaining sleep time, refreshed every second
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(sleep) {
        while (sleep?.endAtMillis != null) {
            now = System.currentTimeMillis()
            delay(1000)
        }
    }
    val sleepLabel = when {
        sleep?.endOfTrack == true -> stringResource(R.string.music_sleep_end_short)
        sleep?.endAtMillis != null -> stringResource(
            R.string.music_sleep_left,
            formatMusicTime(((sleep?.endAtMillis ?: 0L) - now).coerceAtLeast(0L)),
        )
        else -> stringResource(R.string.music_sleep_timer)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
    ) {
        ToolChip(AppIcons.SleepTimer, sleepLabel, selected = sleep != null) { dialog = ToolDialog.SLEEP }
        ToolChip(AppIcons.Speed, "${formatSpeed(state.speed)}x", selected = state.speed != 1f) {
            dialog = ToolDialog.SPEED
        }
        val eqPreset by MusicStore.eqPreset.collectAsState()
        val eqOn by MusicStore.eqEnabled.collectAsState()
        ToolChip(
            AppIcons.Equalizer,
            stringResource(R.string.music_equalizer),
            selected = eqOn && eqPreset != EqPreset.FLAT,
        ) { dialog = ToolDialog.EQ }
        if (isBook) {
            ToolChip(AppIcons.Bookmark, stringResource(R.string.music_bookmarks), selected = false) {
                dialog = ToolDialog.BOOKMARKS
            }
        }
    }

    when (dialog) {
        ToolDialog.SLEEP -> SleepDialog(onDismiss = { dialog = null })
        ToolDialog.SPEED -> SpeedDialog(state = state, onDismiss = { dialog = null })
        ToolDialog.EQ -> EqualizerDialog(onDismiss = { dialog = null })
        ToolDialog.BOOKMARKS -> if (folder != null) {
            BookmarksDialog(state = state, folder = folder, onDismiss = { dialog = null })
        }
        null -> Unit
    }
}

@Composable
private fun ToolChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label, maxLines = 1) },
        leadingIcon = { Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp)) },
        shape = RoundedCornerShape(50),
    )
}

private fun formatSpeed(speed: Float): String =
    if (speed % 1f == 0f) "%.1f".format(speed) else "%.2f".format(speed).trimEnd('0')

@Composable
private fun SleepDialog(onDismiss: () -> Unit) {
    val sleep by SleepTimer.current.collectAsState()
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(AppIcons.SleepTimer, contentDescription = null) },
        title = { Text(stringResource(R.string.music_sleep_timer)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf(5, 10, 15, 30, 45, 60, 90).forEach { minutes ->
                    DialogRow(stringResource(R.string.music_sleep_minutes, minutes)) {
                        SleepTimer.startMinutes(minutes)
                        onDismiss()
                    }
                }
                DialogRow(stringResource(R.string.music_sleep_end_of_track)) {
                    SleepTimer.startEndOfTrack()
                    onDismiss()
                }
                if (sleep != null) {
                    DialogRow(stringResource(R.string.music_sleep_off)) {
                        SleepTimer.cancel()
                        onDismiss()
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.music_cancel)) } },
        shape = RoundedCornerShape(28.dp),
    )
}

@Composable
private fun DialogRow(text: String, onClick: () -> Unit) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp),
    )
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun SpeedDialog(state: MusicPlayerState, onDismiss: () -> Unit) {
    var speed by remember { mutableStateOf(state.speed) }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(AppIcons.Speed, contentDescription = null) },
        title = { Text("${stringResource(R.string.music_speed)}  ${formatSpeed(speed)}x") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Slider(
                    value = speed,
                    onValueChange = { speed = (Math.round(it * 20) / 20f) },
                    onValueChangeFinished = { state.changeSpeed(speed) },
                    valueRange = 0.5f..2.5f,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f).forEach { value ->
                        FilterChip(
                            selected = speed == value,
                            onClick = {
                                speed = value
                                state.changeSpeed(value)
                            },
                            label = { Text("${formatSpeed(value)}x") },
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.music_done)) } },
        shape = RoundedCornerShape(28.dp),
    )
}

private fun EqPreset.labelRes(): Int = when (this) {
    EqPreset.FLAT -> R.string.music_eq_flat
    EqPreset.BASS -> R.string.music_eq_bass
    EqPreset.VOCAL -> R.string.music_eq_vocal
    EqPreset.TREBLE -> R.string.music_eq_treble
    EqPreset.ROCK -> R.string.music_eq_rock
    EqPreset.POP -> R.string.music_eq_pop
    EqPreset.CLASSICAL -> R.string.music_eq_classical
    EqPreset.JAZZ -> R.string.music_eq_jazz
    EqPreset.SPOKEN -> R.string.music_eq_spoken
    EqPreset.CUSTOM -> R.string.music_eq_custom
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun EqualizerDialog(onDismiss: () -> Unit) {
    val enabled by MusicStore.eqEnabled.collectAsState()
    val preset by MusicStore.eqPreset.collectAsState()
    val bands by MusicStore.eqCustom.collectAsState()
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(AppIcons.Equalizer, contentDescription = null) },
        title = { Text(stringResource(R.string.music_equalizer)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.music_eq_enabled),
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.weight(1f),
                    )
                    Switch(checked = enabled, onCheckedChange = { MusicStore.setEqEnabled(it) })
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    EqPreset.entries.forEach { p ->
                        FilterChip(
                            selected = p == preset,
                            onClick = { MusicStore.setEqPreset(p) },
                            label = { Text(stringResource(p.labelRes())) },
                            enabled = enabled,
                        )
                    }
                }
                val labels = listOf("60", "230", "910", "3.6k", "14k")
                bands.forEachIndexed { i, db ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            labels[i],
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.width(40.dp),
                        )
                        Slider(
                            value = db,
                            onValueChange = { MusicStore.setEqBand(i, Math.round(it).toFloat()) },
                            valueRange = -12f..12f,
                            enabled = enabled,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            "${if (db > 0) "+" else ""}${db.toInt()}",
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.width(32.dp),
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.music_done)) } },
        shape = RoundedCornerShape(28.dp),
    )
}

@Composable
private fun BookmarksDialog(state: MusicPlayerState, folder: String, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val all by MusicStore.bookmarks.collectAsState()
    val list = all[folder].orEmpty().sortedByDescending { it.createdAt }
    val chapters = remember(folder) { MusicLibrary.bookChapters(MusicLibrary.allCachedSongs(), folder) }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(AppIcons.Bookmark, contentDescription = null) },
        title = { Text(stringResource(R.string.music_bookmarks)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = {
                    val id = state.mediaId?.toLongOrNull() ?: return@TextButton
                    MusicStore.addBookmark(folder, BookBookmark(songId = id, positionMs = state.positionMs, label = state.title))
                    Toast.makeText(context, context.getString(R.string.music_bookmark_added), Toast.LENGTH_SHORT).show()
                }) {
                    Icon(AppIcons.BookmarkAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text(stringResource(R.string.music_add_bookmark), modifier = Modifier.padding(start = 6.dp))
                }
                if (list.isEmpty()) {
                    Text(stringResource(R.string.music_no_bookmarks), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                LazyColumn(modifier = Modifier.heightIn(max = 320.dp)) {
                    items(list, key = { it.createdAt }) { mark ->
                        val chapterIndex = chapters.indexOfFirst { it.id == mark.songId }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    if (chapterIndex >= 0) {
                                        BadbodaMusic.playSongs(context, chapters, chapterIndex, startPositionMs = mark.positionMs)
                                    }
                                    onDismiss()
                                }
                                .padding(horizontal = 8.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    mark.label.ifBlank { chapters.getOrNull(chapterIndex)?.title.orEmpty() },
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    formatMusicTime(mark.positionMs),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            IconButton(onClick = { MusicStore.removeBookmark(folder, mark) }) {
                                Icon(AppIcons.Delete, contentDescription = null)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.music_done)) } },
        shape = RoundedCornerShape(28.dp),
    )
}

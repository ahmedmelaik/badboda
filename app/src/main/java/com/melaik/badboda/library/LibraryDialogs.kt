package com.melaik.badboda.library

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Gif
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material.icons.rounded.ViewModule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.melaik.badboda.R
import com.melaik.badboda.feature.player.clip.ClipMaker
import com.melaik.badboda.settings.FolderView
import com.melaik.badboda.settings.VideoLayout
import kotlinx.coroutines.launch

@Composable
private fun OptionRow(icon: ImageVector, label: String, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
            .background(if (selected) colors.primary.copy(alpha = 0.16f) else colors.surfaceContainerHigh)
            .clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = if (selected) colors.primary else colors.onSurfaceVariant)
        Text(
            label,
            style = MaterialTheme.typography.bodyLarge,
            color = if (selected) colors.primary else colors.onSurface,
            modifier = Modifier.padding(start = 14.dp),
        )
    }
}

@Composable
fun ViewOptionsDialog(
    layout: VideoLayout,
    folderView: FolderView,
    onLayout: (VideoLayout) -> Unit,
    onFolderView: (FolderView) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.lib_ok)) } },
        title = { Text(stringResource(R.string.lib_view)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OptionRow(Icons.Rounded.ViewModule, stringResource(R.string.lib_layout_grid), layout == VideoLayout.GRID) { onLayout(VideoLayout.GRID) }
                OptionRow(Icons.Rounded.ViewAgenda, stringResource(R.string.lib_layout_cards), layout == VideoLayout.CARDS) { onLayout(VideoLayout.CARDS) }
                OptionRow(Icons.AutoMirrored.Rounded.ViewList, stringResource(R.string.lib_layout_list), layout == VideoLayout.LIST) { onLayout(VideoLayout.LIST) }
                Text(
                    stringResource(R.string.lib_folders_section),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 8.dp),
                )
                OptionRow(Icons.Rounded.Apps, stringResource(R.string.lib_folders_flat), folderView == FolderView.FLAT) { onFolderView(FolderView.FLAT) }
                OptionRow(Icons.Rounded.AccountTree, stringResource(R.string.lib_folders_tree), folderView == FolderView.TREE) { onFolderView(FolderView.TREE) }
            }
        },
    )
}

@Composable
fun FolderPickerDialog(title: String, folders: List<String>, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.lib_cancel)) } },
        title = { Text(title) },
        text = {
            LazyColumn(Modifier.heightIn(max = 420.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(folders) { f ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .clickable { onPick(f) }.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.Folder, null, tint = MaterialTheme.colorScheme.primary)
                        Column(Modifier.padding(start = 12.dp)) {
                            Text(f.substringAfterLast('/'), style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                VideoFileOps.shortPath(f),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        },
    )
}

@Composable
fun ConfirmDialog(text: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onConfirm) { Text(stringResource(R.string.lib_ok)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.lib_cancel)) } },
        text = { Text(text) },
    )
}

@Composable
fun TextInputDialog(title: String, initial: String, onDismiss: () -> Unit, onDone: (String) -> Unit) {
    var value by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = { onDone(value.trim()) }) { Text(stringResource(R.string.lib_ok)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.lib_cancel)) } },
        title = { Text(title) },
        text = { OutlinedTextField(value = value, onValueChange = { value = it }, singleLine = true) },
    )
}

@Composable
fun PlaylistPickerDialog(onDismiss: () -> Unit, onPick: (String) -> Unit) {
    val context = LocalContext.current
    val names = remember { VideoPlaylists.names(context) }
    var creating by remember { mutableStateOf(names.isEmpty()) }
    if (creating) {
        TextInputDialog(
            title = stringResource(R.string.lib_new_playlist),
            initial = "",
            onDismiss = onDismiss,
            onDone = { if (it.isNotBlank()) onPick(it) else onDismiss() },
        )
        return
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.lib_cancel)) } },
        title = { Text(stringResource(R.string.lib_add_playlist)) },
        text = {
            LazyColumn(Modifier.heightIn(max = 420.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                item {
                    OptionRow(Icons.Rounded.Add, stringResource(R.string.lib_new_playlist), false) { creating = true }
                }
                items(names) { n ->
                    OptionRow(Icons.AutoMirrored.Rounded.ViewList, n, false) { onPick(n) }
                }
            }
        },
    )
}

/** Simple editing: pick a part of the video, then save its sound, the part itself, or a GIF. */
@Composable
fun VideoEditDialog(video: Video, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val duration = video.durationMs.coerceAtLeast(1L)
    var range by remember { mutableStateOf(0f..1f) }
    var progress by remember { mutableStateOf<Float?>(null) }
    val startMs = (range.start * duration).toLong()
    val endMs = (range.endInclusive * duration).toLong().coerceAtLeast(startMs + 500)
    val savedAudio = stringResource(R.string.edit_saved_audio)
    val savedVideo = stringResource(R.string.edit_saved_video)
    val savedGif = stringResource(R.string.edit_saved_gif)
    val failed = stringResource(R.string.edit_failed)

    fun run(saved: String, block: suspend ((Float) -> Unit) -> Result<*>) {
        progress = 0f
        scope.launch {
            val result = block { p -> progress = p }
            progress = null
            Toast.makeText(context, if (result.isSuccess) saved else failed, Toast.LENGTH_LONG).show()
            if (result.isSuccess) onDismiss()
        }
    }

    AlertDialog(
        onDismissRequest = { if (progress == null) onDismiss() },
        confirmButton = {},
        dismissButton = {
            if (progress == null) TextButton(onClick = onDismiss) { Text(stringResource(R.string.lib_cancel)) }
        },
        title = { Text(stringResource(R.string.edit_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(video.title, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                RangeSlider(value = range, onValueChange = { range = it }, enabled = progress == null)
                Text(
                    stringResource(R.string.edit_from_to, formatDuration(startMs), formatDuration(endMs)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                val p = progress
                if (p != null) {
                    LinearProgressIndicator(progress = { p }, modifier = Modifier.fillMaxWidth())
                    Text(stringResource(R.string.edit_working, (p * 100).toInt()), style = MaterialTheme.typography.bodySmall)
                } else {
                    OptionRow(Icons.Rounded.AudioFile, stringResource(R.string.edit_audio), false) {
                        run(savedAudio) { cb ->
                            ClipMaker.exportVideo(context, video.uri, startMs, endMs, audioOnly = true, name = video.title, onProgress = cb)
                        }
                    }
                    OptionRow(Icons.Rounded.ContentCut, stringResource(R.string.edit_cut), false) {
                        run(savedVideo) { cb ->
                            ClipMaker.exportVideo(context, video.uri, startMs, endMs, name = video.title, onProgress = cb)
                        }
                    }
                    OptionRow(Icons.Rounded.Gif, stringResource(R.string.edit_gif), false) {
                        run(savedGif) { cb -> ClipMaker.exportGif(context, video.uri, startMs, endMs, cb) }
                    }
                }
            }
        },
    )
}

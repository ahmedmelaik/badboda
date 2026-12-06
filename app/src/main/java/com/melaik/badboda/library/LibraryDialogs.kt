package com.melaik.badboda.library

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material.icons.rounded.ViewModule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.melaik.badboda.settings.FolderView
import com.melaik.badboda.settings.VideoLayout

@Composable
internal fun OptionRow(icon: ImageVector, label: String, selected: Boolean, onClick: () -> Unit) {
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

/** One small square icon choice in the Layout dialog. */
@Composable
private fun IconChoice(icon: ImageVector, label: String, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier.size(56.dp).clip(RoundedCornerShape(16.dp))
            .background(if (selected) colors.primary else colors.surfaceContainerHigh)
            .clickable(onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, tint = if (selected) colors.onPrimary else colors.onSurfaceVariant, modifier = Modifier.size(26.dp))
    }
}

@Composable
private fun ChoiceGroup(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { content() }
    }
}

/** Layout: icons only, so the dialog stays small. */
@Composable
fun ViewOptionsDialog(
    layout: VideoLayout,
    folderView: FolderView,
    onLayout: (VideoLayout) -> Unit,
    onFolderView: (FolderView) -> Unit,
    folderLayout: com.melaik.badboda.settings.FolderLayout,
    onFolderLayout: (com.melaik.badboda.settings.FolderLayout) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.lib_ok)) } },
        title = { Text(stringResource(R.string.lib_layout)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                ChoiceGroup(stringResource(R.string.lib_videos_layout)) {
                    IconChoice(Icons.AutoMirrored.Rounded.ViewList, stringResource(R.string.lib_layout_list), layout == VideoLayout.LIST) { onLayout(VideoLayout.LIST) }
                    IconChoice(Icons.Rounded.ViewModule, stringResource(R.string.lib_layout_grid), layout == VideoLayout.GRID) { onLayout(VideoLayout.GRID) }
                    IconChoice(Icons.Rounded.ViewAgenda, stringResource(R.string.lib_layout_cards), layout == VideoLayout.CARDS) { onLayout(VideoLayout.CARDS) }
                }
                ChoiceGroup(stringResource(R.string.lib_folder_style)) {
                    IconChoice(
                        Icons.AutoMirrored.Rounded.ViewList,
                        stringResource(R.string.lib_folder_list),
                        folderLayout == com.melaik.badboda.settings.FolderLayout.LIST,
                    ) { onFolderLayout(com.melaik.badboda.settings.FolderLayout.LIST) }
                    IconChoice(
                        Icons.Rounded.Folder,
                        stringResource(R.string.lib_folder_grid),
                        folderLayout == com.melaik.badboda.settings.FolderLayout.GRID,
                    ) { onFolderLayout(com.melaik.badboda.settings.FolderLayout.GRID) }
                }
                ChoiceGroup(stringResource(R.string.lib_folder_browse)) {
                    IconChoice(Icons.Rounded.Apps, stringResource(R.string.lib_folders_flat), folderView == FolderView.FLAT) { onFolderView(FolderView.FLAT) }
                    IconChoice(Icons.Rounded.AccountTree, stringResource(R.string.lib_folders_tree), folderView == FolderView.TREE) { onFolderView(FolderView.TREE) }
                }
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
                            Text(com.melaik.badboda.core.common.StorageNames.label(f), style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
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

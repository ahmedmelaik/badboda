package com.melaik.badboda.feature.music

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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.unit.dp
import com.melaik.badboda.R
import com.melaik.badboda.core.ui.components.GlossyIcon
import com.melaik.badboda.core.ui.components.badbodaGlossyColorFor
import com.melaik.badboda.core.ui.designsystem.AppIcons

/** Pick an existing playlist (or make a new one) for a song. */
@Composable
fun AddToPlaylistDialog(songId: Long, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val playlists by MusicStore.playlists.collectAsState()
    var creating by remember { mutableStateOf(false) }

    if (creating) {
        PlaylistNameDialog(
            title = stringResource(R.string.music_new_playlist),
            onConfirm = { name ->
                val playlist = MusicStore.createPlaylist(name, firstSongId = songId)
                Toast.makeText(
                    context,
                    context.getString(R.string.music_added_to, playlist.name),
                    Toast.LENGTH_SHORT,
                ).show()
                onDismiss()
            },
            onDismiss = onDismiss,
        )
        return
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.music_add_to_playlist)) },
        text = {
            LazyColumn(
                modifier = Modifier.heightIn(max = 360.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                item {
                    PlaylistPickRow(
                        title = stringResource(R.string.music_new_playlist),
                        subtitle = null,
                        isNew = true,
                        onClick = { creating = true },
                    )
                }
                items(playlists, key = { it.id }) { playlist ->
                    PlaylistPickRow(
                        title = playlist.name,
                        subtitle = stringResource(R.string.music_song_count_short, playlist.songIds.size),
                        isNew = false,
                        onClick = {
                            MusicStore.addToPlaylist(playlist.id, songId)
                            Toast.makeText(
                                context,
                                context.getString(R.string.music_added_to, playlist.name),
                                Toast.LENGTH_SHORT,
                            ).show()
                            onDismiss()
                        },
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.music_cancel)) }
        },
        shape = RoundedCornerShape(28.dp),
    )
}

@Composable
private fun PlaylistPickRow(title: String, subtitle: String?, isNew: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        GlossyIcon(
            imageVector = if (isNew) AppIcons.Add else AppIcons.MusicQueue,
            color = badbodaGlossyColorFor(title),
            size = 40.dp,
        )
        Column {
            Text(text = title, style = MaterialTheme.typography.titleSmall)
            subtitle?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** Text input dialog used to create or rename a playlist. */
@Composable
fun PlaylistNameDialog(
    title: String,
    initial: String = "",
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                singleLine = true,
                label = { Text(stringResource(R.string.music_playlist_name)) },
                shape = RoundedCornerShape(16.dp),
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(name) },
                enabled = name.isNotBlank(),
            ) { Text(stringResource(R.string.music_create)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.music_cancel)) }
        },
        shape = RoundedCornerShape(28.dp),
    )
}

/** Row used for playlists and folders in the Music tab. */
@Composable
fun MusicGroupRow(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.9f))
            .clickable(onClick = onClick)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        GlossyIcon(imageVector = icon, color = badbodaGlossyColorFor(title), size = 48.dp, iconSize = 24.dp)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            )
        }
    }
}

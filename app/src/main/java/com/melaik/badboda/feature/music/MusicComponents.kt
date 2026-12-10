package com.melaik.badboda.feature.music

import androidx.compose.material.icons.rounded.Close
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.melaik.badboda.R
import com.melaik.badboda.core.ui.components.GlossyBubble
import com.melaik.badboda.core.ui.designsystem.AppIcons
import com.melaik.badboda.core.ui.theme.LocalBadbodaStyle
import com.melaik.badboda.core.ui.theme.themedArtShape
import kotlin.math.abs

/** Album cover with a colorful glossy fallback when the song has no artwork. */
@Composable
fun AlbumArt(
    song: Song?,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(14.dp),
    iconSize: Dp = 24.dp,
) {
    val context = LocalContext.current
    val art by produceState(
        initialValue = song?.let { AlbumArtLoader.cached(it.albumId) },
        song?.albumId,
        song?.id,
    ) {
        value = song?.let { AlbumArtLoader.load(context, it) }
    }
    val palette = LocalBadbodaStyle.current.glossyColors
    val base = palette[abs((song?.albumId ?: 0L).hashCode()) % palette.size]
    val finalShape = themedArtShape() ?: shape

    Box(
        modifier = modifier
            .clip(finalShape)
            .background(
                Brush.linearGradient(
                    listOf(lerp(base, Color.White, 0.25f), base, lerp(base, Color.Black, 0.25f)),
                ),
            ),
        contentAlignment = Alignment.Center,
    ) {
        val bitmap = art
        if (bitmap != null) {
            Image(
                bitmap = bitmap,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Icon(
                imageVector = AppIcons.MusicNote,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(iconSize),
            )
        }
    }
}

/** Big round glossy control button (play/pause etc.). */
@Composable
fun GlossyControlButton(
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 56.dp,
    color: Color = MaterialTheme.colorScheme.primary,
    iconTint: Color = MaterialTheme.colorScheme.onPrimary,
    contentDescription: String? = null,
) {
    Box(
        modifier = modifier
            .size(size)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(bounded = false, radius = size / 2),
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        GlossyBubble(color = color, modifier = Modifier.fillMaxSize())
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = iconTint,
            modifier = Modifier.size(size * 0.5f),
        )
    }
}

/** Floating mini player shown above the bottom navigation while music plays. */
@Composable
fun MiniPlayer(
    state: MusicPlayerState,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (!state.hasMedia) return
    val progress = if (state.durationMs > 0) {
        (state.positionMs.toFloat() / state.durationMs).coerceIn(0f, 1f)
    } else {
        0f
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .shadow(elevation = 10.dp, shape = RoundedCornerShape(26.dp))
            .clip(RoundedCornerShape(26.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(onClick = onOpen),
    ) {
        Row(
            modifier = Modifier.padding(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            AlbumArt(
                song = state.currentSong,
                modifier = Modifier.size(48.dp),
                shape = RoundedCornerShape(16.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = state.title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = state.artist,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            GlossyControlButton(
                icon = if (state.isPlaying) AppIcons.MusicPause else AppIcons.Play,
                onClick = state::togglePlay,
                size = 44.dp,
            )
            GlossyControlButton(
                icon = AppIcons.MusicNext,
                onClick = { state.next() },
                size = 38.dp,
                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                iconTint = MaterialTheme.colorScheme.onSurface,
            )
            androidx.compose.material3.IconButton(onClick = state::close, modifier = Modifier.size(34.dp)) {
                androidx.compose.material3.Icon(
                    androidx.compose.material.icons.Icons.Rounded.Close,
                    contentDescription = androidx.compose.ui.res.stringResource(com.melaik.badboda.R.string.music_close_player),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(progress)
                    .background(MaterialTheme.colorScheme.primary),
            )
        }
    }
}

/** One song row: cover, title/artist, favorite heart and a menu; highlighted while playing. */
@Composable
fun SongRow(
    song: Song,
    isCurrent: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    playlistId: String? = null,
) {
    val favorites by MusicStore.favorites.collectAsState()
    val isFavorite = song.id in favorites
    var menuOpen by remember { mutableStateOf(false) }
    var showAddDialog by remember { mutableStateOf(false) }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(
                if (isCurrent) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                } else {
                    MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.9f)
                },
            )
            .clickable(onClick = onClick)
            .padding(start = 8.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        AlbumArt(song = song, modifier = Modifier.size(52.dp), shape = RoundedCornerShape(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = song.title,
                style = MaterialTheme.typography.titleSmall,
                color = if (isCurrent) MaterialTheme.colorScheme.primary else Color.Unspecified,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (isCurrent) {
                    Icon(
                        imageVector = AppIcons.MusicPlaying,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(14.dp).padding(end = 2.dp),
                    )
                }
                Text(
                    text = "${song.artist} • ${formatMusicTime(song.durationMs)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        IconButton(onClick = { MusicStore.toggleFavorite(song.id) }, modifier = Modifier.size(40.dp)) {
            Icon(
                imageVector = if (isFavorite) AppIcons.MusicFavorite else AppIcons.MusicFavoriteOutline,
                contentDescription = stringResource(R.string.music_favorites),
                tint = if (isFavorite) Color(0xFFFF4D6D) else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Box {
            IconButton(onClick = { menuOpen = true }, modifier = Modifier.size(40.dp)) {
                Icon(AppIcons.MoreVert, contentDescription = null)
            }
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.music_add_to_playlist)) },
                    leadingIcon = { Icon(AppIcons.PlaylistAdd, contentDescription = null) },
                    onClick = {
                        menuOpen = false
                        showAddDialog = true
                    },
                )
                LocalOpenTagEditor.current?.let { openEditor ->
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.music_edit_tags)) },
                        leadingIcon = { Icon(AppIcons.Edit, contentDescription = null) },
                        onClick = {
                            menuOpen = false
                            openEditor(song.id)
                        },
                    )
                }
                if (playlistId != null) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.music_remove_from_playlist)) },
                        leadingIcon = { Icon(AppIcons.Delete, contentDescription = null) },
                        onClick = {
                            menuOpen = false
                            MusicStore.removeFromPlaylist(playlistId, song.id)
                        },
                    )
                }
            }
        }
    }

    if (showAddDialog) {
        AddToPlaylistDialog(songId = song.id, onDismiss = { showAddDialog = false })
    }
}

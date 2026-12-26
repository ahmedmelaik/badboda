package com.melaik.badboda.feature.videopicker.composables

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.video.videoFramePercent
import coil3.request.crossfade
import com.melaik.badboda.core.common.Utils
import com.melaik.badboda.R
import com.melaik.badboda.core.ui.components.raised
import com.melaik.badboda.core.ui.components.raisedColors
import com.melaik.badboda.core.ui.designsystem.AppIcons
import com.melaik.badboda.core.ui.theme.BadbodaIconStyle
import com.melaik.badboda.core.ui.theme.LocalBadbodaStyle
import com.melaik.badboda.core.ui.theme.themedArtShape
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** A video found on the device, for the home header. */
/** The video to continue, shown at the top of the home page. */
data class RecentVideo(
    val uriString: String,
    val displayName: String,
    val playedPercentage: Float?,
)

private data class HomeVideo(
    val uri: Uri,
    val title: String,
    val durationMs: Long,
)

/**
 * Home page header for videos (same idea as the Music home): a carousel of
 * video posters, a "continue watching" card and a "recently added" row,
 * shown above the folders.
 */
@Composable
fun VideoHomeHeader(
    recentlyPlayedVideo: RecentVideo?,
    excludedFolders: List<String> = emptyList(),
    onPlay: (Uri) -> Unit,
    onMusic: () -> Unit,
    onPhotos: () -> Unit,
    onLocker: () -> Unit,
    onStats: () -> Unit,
    onPlaylists: () -> Unit,
    onPickFile: () -> Unit,
    onSettings: () -> Unit,
) {
    val context = LocalContext.current
    val recent by produceState(initialValue = RecentCache.list, excludedFolders) {
        value = withContext(Dispatchers.IO) {
            queryRecentVideos(context.applicationContext, excludedFolders)
        }
        RecentCache.list = value
    }

    Column(
        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        QuickActions(
            onMusic = onMusic,
            onPhotos = onPhotos,
            onLocker = onLocker,
            onStats = onStats,
            onPlaylists = onPlaylists,
            onPickFile = onPickFile,
            onSettings = onSettings,
        )

        recentlyPlayedVideo?.let { video ->
            ContinueWatchingCard(video = video, onPlay = { onPlay(video.uriString.toUri()) })
        }

        if (recent.isNotEmpty()) {
            Text(
                text = stringResource(R.string.badboda_recently_added),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(horizontal = 8.dp),
            )
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(horizontal = 8.dp),
            ) {
                items(recent.take(15), key = { it.uri.toString() }) { video ->
                    Column(
                        modifier = Modifier
                            .width(170.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .clickable { onPlay(video.uri) },
                    ) {
                        VideoThumb(
                            uri = video.uri,
                            modifier = Modifier.fillMaxWidth().aspectRatio(16f / 10f),
                            shape = RoundedCornerShape(18.dp),
                        ) {
                            DurationChip(
                                durationMs = video.durationMs,
                                modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp),
                            )
                        }
                        Text(
                            text = video.title,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 6.dp, start = 2.dp),
                        )
                    }
                }
            }
        }

        Text(
            text = stringResource(R.string.folders),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(horizontal = 8.dp),
        )
    }
}

private data class QuickAction(
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val label: Int,
    val color: Color,
    val onClick: () -> Unit,
)

/**
 * Big raised shortcut tiles (Playlists, Vault, Pick file, Trash, History, Settings)
 * that replace the old Playlists / More tabs.
 */
@Composable
private fun QuickActions(
    onMusic: () -> Unit,
    onPhotos: () -> Unit,
    onLocker: () -> Unit,
    onStats: () -> Unit,
    onPlaylists: () -> Unit,
    onPickFile: () -> Unit,
    onSettings: () -> Unit,
) {
    val themePalette = LocalBadbodaStyle.current.glossyColors.distinct()
    val palette = if (themePalette.size >= 6) {
        themePalette
    } else {
        themePalette + listOf(
            Color(0xFF3D5AFE), Color(0xFFFF8A3D), Color(0xFF2ECC71),
            Color(0xFFFF5C8A), Color(0xFF00B8F0), Color(0xFF8E5CFF),
        ).filterNot { it in themePalette }
    }
    fun c(i: Int) = palette[i % palette.size]
    val actions = listOf(
        QuickAction(AppIcons.Music, R.string.music, c(0), onMusic),
        QuickAction(androidx.compose.material.icons.Icons.Rounded.PhotoLibrary, R.string.photos, c(1), onPhotos),
        QuickAction(AppIcons.Lock, R.string.locker, c(2), onLocker),
        QuickAction(AppIcons.DashBoard, R.string.badboda_stats, c(3), onStats),
        QuickAction(AppIcons.Playlist, R.string.playlists, c(4), onPlaylists),
        QuickAction(AppIcons.Settings, R.string.settings, c(5), onSettings),
    )
    val colors = raisedColors()
    val iconStyle = LocalBadbodaStyle.current.iconStyle
    Column(
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // landscape / wide screens: all six shortcuts in one row, so the list starts higher
        val config = androidx.compose.ui.platform.LocalConfiguration.current
        val perRow = if (config.screenWidthDp >= 600 && config.screenWidthDp > config.screenHeightDp) 6 else 3
        actions.chunked(perRow).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { action ->
                    val tileColor = action.color
                    val shape = RoundedCornerShape(20.dp)
                    val scheme = MaterialTheme.colorScheme
                    val iconTint: Color
                    val labelColor: Color
                    val look: Modifier
                    when (iconStyle) {
                        BadbodaIconStyle.SQUIRCLE -> {
                            // calm: light card, thin outline, green line icon
                            iconTint = scheme.primary
                            labelColor = scheme.onSurface
                            look = Modifier
                                .clip(shape)
                                .background(scheme.surfaceContainerLowest)
                                .border(1.dp, scheme.outlineVariant, shape)
                        }

                        BadbodaIconStyle.GLASS -> {
                            // frosted glass card
                            iconTint = Color.White
                            labelColor = Color.White
                            look = Modifier
                                .clip(shape)
                                .background(
                                    Brush.verticalGradient(
                                        listOf(Color.White.copy(alpha = 0.20f), Color.White.copy(alpha = 0.08f)),
                                    ),
                                )
                                .border(1.dp, Color.White.copy(alpha = 0.32f), shape)
                        }

                        BadbodaIconStyle.GRADIENT -> {
                            // two-tone diagonal gradient tile
                            val next = palette[(actions.indexOf(action) + 1) % palette.size]
                            iconTint = Color.White
                            labelColor = Color.White
                            look = Modifier
                                .clip(shape)
                                .background(Brush.linearGradient(listOf(tileColor, lerp(tileColor, next, 0.55f))))
                        }

                        BadbodaIconStyle.RAISED -> {
                            val content = if (tileColor.luminance() > 0.55f) Color(0xFF1A1A1A) else Color.White
                            iconTint = content
                            labelColor = content
                            look = Modifier
                                .raised(color = tileColor, colors = colors, cornerRadius = 20.dp)
                                .clip(shape)
                        }

                        BadbodaIconStyle.SOFT_TILE -> {
                            // twilight: dark soft tile, pastel icon, lavender glow at the bottom
                            iconTint = lerp(tileColor, Color.White, 0.3f)
                            labelColor = scheme.onSurface
                            look = Modifier
                                .clip(shape)
                                .background(
                                    Brush.verticalGradient(
                                        listOf(scheme.surfaceContainerHighest, lerp(scheme.surfaceContainerHighest, tileColor, 0.25f)),
                                    ),
                                )
                        }

                        BadbodaIconStyle.OUTLINE_CIRCLE -> {
                            // sunset: warm see-through tile with a thin light edge
                            iconTint = Color.White
                            labelColor = Color.White
                            look = Modifier
                                .clip(shape)
                                .background(
                                    Brush.verticalGradient(
                                        listOf(Color.White.copy(alpha = 0.16f), tileColor.copy(alpha = 0.35f)),
                                    ),
                                )
                                .border(1.5.dp, Color.White.copy(alpha = 0.45f), shape)
                        }

                        BadbodaIconStyle.CUTOUT -> {
                            // dunes: dark card, icon in a solid white circle
                            iconTint = Color(0xFF1C1C1E)
                            labelColor = scheme.onSurface
                            look = Modifier
                                .clip(shape)
                                .background(
                                    Brush.verticalGradient(
                                        listOf(lerp(scheme.surfaceContainerHigh, tileColor, 0.35f), scheme.surfaceContainer),
                                    ),
                                )
                        }

                        BadbodaIconStyle.NEUMORPH -> {
                            // soft: tile is the page color, raised with light/dark shadows, colorful icon
                            iconTint = tileColor
                            labelColor = scheme.onSurface
                            look = Modifier
                                .raised(color = scheme.surfaceContainer, colors = colors, cornerRadius = 20.dp)
                                .clip(shape)
                        }

                        BadbodaIconStyle.PASTEL_SQUARE -> {
                            // breeze: white card with a soft outline and a pastel wash of the tile color
                            iconTint = lerp(tileColor, Color.Black, 0.15f)
                            labelColor = scheme.onSurface
                            look = Modifier
                                .clip(shape)
                                .background(
                                    Brush.verticalGradient(
                                        listOf(Color.White, lerp(Color.White, tileColor, 0.18f)),
                                    ),
                                )
                                .border(1.dp, lerp(Color.White, tileColor, 0.35f), shape)
                        }

                        BadbodaIconStyle.TINTED -> {
                            val content = if (tileColor.luminance() > 0.55f) Color(0xFF1A1A1A) else Color.White
                            iconTint = content
                            labelColor = content
                            look = Modifier
                                .clip(shape)
                                .background(
                                    Brush.linearGradient(listOf(lerp(tileColor, Color.White, 0.12f), tileColor)),
                                )
                        }
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .then(look)
                            .clickable(onClick = action.onClick)
                            .padding(vertical = 11.dp, horizontal = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (iconStyle == BadbodaIconStyle.CUTOUT) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(Color.White),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = action.icon,
                                    contentDescription = null,
                                    tint = iconTint,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        } else {
                            Icon(
                                imageVector = action.icon,
                                contentDescription = null,
                                tint = iconTint,
                                modifier = Modifier.size(26.dp),
                            )
                        }
                        Text(
                            text = stringResource(action.label),
                            style = MaterialTheme.typography.labelMedium,
                            color = labelColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ContinueWatchingCard(video: RecentVideo, onPlay: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.92f))
            .clickable(onClick = onPlay)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        VideoThumb(
            uri = video.uriString.toUri(),
            modifier = Modifier.width(120.dp).aspectRatio(16f / 10f),
            shape = RoundedCornerShape(16.dp),
        ) {
            video.playedPercentage?.let { progress ->
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .height(4.dp)
                        .background(Color.Black.copy(alpha = 0.4f)),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(progress.coerceIn(0f, 1f))
                            .background(MaterialTheme.colorScheme.primary),
                    )
                }
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.badboda_continue_watching),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                text = video.displayName,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                AppIcons.Play,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(24.dp),
            )
        }
    }
}

@Composable
private fun VideoThumb(
    uri: Uri,
    modifier: Modifier = Modifier,
    shape: androidx.compose.ui.graphics.Shape,
    overlay: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit = {},
) {
    val context = LocalContext.current
    Box(
        modifier = modifier
            .clip(themedArtShape() ?: shape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        Icon(
            AppIcons.Video,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
            modifier = Modifier.align(Alignment.Center).size(36.dp),
        )
        AsyncImage(
            model = ImageRequest.Builder(context).data(uri.toString()).videoFramePercent(com.melaik.badboda.library.thumbFramePercent(uri.toString())).crossfade(true).build(),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        overlay()
    }
}

@Composable
private fun DurationChip(durationMs: Long, modifier: Modifier = Modifier) {
    if (durationMs <= 0) return
    Text(
        text = Utils.formatDurationMillis(durationMs),
        style = MaterialTheme.typography.labelSmall,
        color = Color.White,
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(Color.Black.copy(alpha = 0.55f))
            .padding(horizontal = 6.dp, vertical = 2.dp),
    )
}

@Suppress("DEPRECATION")
private fun queryRecentVideos(context: Context, excluded: List<String>): List<HomeVideo> = runCatching {
    val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
    } else {
        MediaStore.Video.Media.EXTERNAL_CONTENT_URI
    }
    context.contentResolver.query(
        collection,
        arrayOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.DISPLAY_NAME,
            MediaStore.Video.Media.DURATION,
            MediaStore.Video.Media.DATA,
        ),
        null,
        null,
        "${MediaStore.Video.Media.DATE_ADDED} DESC",
    )?.use { cursor ->
        val idCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
        val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
        val durCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
        val dataCol = cursor.getColumnIndex(MediaStore.Video.Media.DATA)
        buildList {
            while (size < 30 && cursor.moveToNext()) {
                val path = if (dataCol >= 0) cursor.getString(dataCol).orEmpty() else ""
                if (excluded.any { path.startsWith("$it/") }) continue
                val id = cursor.getLong(idCol)
                add(
                    HomeVideo(
                        uri = ContentUris.withAppendedId(collection, id),
                        title = cursor.getString(nameCol).orEmpty().substringBeforeLast('.'),
                        durationMs = cursor.getLong(durCol),
                    ),
                )
            }
        }
    }.orEmpty()
}.getOrDefault(emptyList())

/** The last "recently added" list, shown at once when the home page opens again. */
private object RecentCache {
    @Volatile var list: List<HomeVideo> = emptyList()
}

package com.melaik.badboda.feature.stats

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavKey
import com.melaik.badboda.core.common.BadbodaStats
import com.melaik.badboda.R
import com.melaik.badboda.core.ui.components.LocalNavigationBottomPadding
import com.melaik.badboda.core.ui.designsystem.AppIcons
import com.melaik.badboda.feature.music.MusicLibrary
import com.melaik.badboda.feature.music.MusicStore
import kotlinx.serialization.Serializable

@Serializable
object StatsRoute : NavKey

@Composable
private fun formatTime(ms: Long): String {
    val minutes = ms / 60_000
    return stringResource(R.string.badboda_stats_hm, (minutes / 60).toInt(), (minutes % 60).toInt())
}

/** How much you watch and listen, and what you play the most. */
@Composable
fun StatsScreen(onNavigateUp: () -> Unit) {
    val context = LocalContext.current
    MusicStore.init(context)
    val summary = remember { BadbodaStats.summary(context) }
    var topSongs by remember { mutableStateOf<List<Pair<String, Int>>>(emptyList()) }
    LaunchedEffect(Unit) {
        val songs = MusicLibrary.loadSongs(context).associateBy { it.id }
        topSongs = MusicStore.playCounts.value.entries
            .sortedByDescending { it.value }
            .mapNotNull { (id, count) -> songs[id]?.let { "${it.title} — ${it.artist}" to count } }
            .take(5)
    }
    val videoColor = MaterialTheme.colorScheme.primary
    val musicColor = MaterialTheme.colorScheme.tertiary
    val bottomPadding = LocalNavigationBottomPadding.current

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = bottomPadding + 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth().statusBarsPadding().padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                FilledTonalIconButton(onClick = onNavigateUp) { Icon(AppIcons.ArrowBack, null) }
                Text(stringResource(R.string.badboda_stats), style = MaterialTheme.typography.titleLarge)
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatTile(
                    icon = AppIcons.Video,
                    color = videoColor,
                    title = stringResource(R.string.badboda_stats_watching),
                    week = formatTime(summary.weekVideoMs),
                    total = formatTime(summary.videoTotalMs),
                    modifier = Modifier.weight(1f),
                )
                StatTile(
                    icon = AppIcons.Music,
                    color = musicColor,
                    title = stringResource(R.string.badboda_stats_listening),
                    week = formatTime(summary.weekMusicMs),
                    total = formatTime(summary.musicTotalMs),
                    modifier = Modifier.weight(1f),
                )
            }
        }
        item {
            Card {
                Text(stringResource(R.string.badboda_stats_last7), style = MaterialTheme.typography.titleMedium)
                val max = summary.days.maxOf { it.videoMs + it.musicMs }.coerceAtLeast(60_000L)
                val track = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
                Canvas(modifier = Modifier.fillMaxWidth().height(140.dp).padding(top = 12.dp)) {
                    val n = summary.days.size
                    val slot = size.width / n
                    val barW = slot * 0.5f
                    summary.days.forEachIndexed { i, day ->
                        val x = i * slot + (slot - barW) / 2
                        drawRoundRect(track, Offset(x, 0f), Size(barW, size.height), CornerRadius(barW / 2))
                        val vh = size.height * day.videoMs / max
                        val mh = size.height * day.musicMs / max
                        if (mh > 0) {
                            drawRoundRect(musicColor, Offset(x, size.height - mh), Size(barW, mh), CornerRadius(barW / 2))
                        }
                        if (vh > 0) {
                            drawRoundRect(
                                videoColor,
                                Offset(x, size.height - mh - vh),
                                Size(barW, vh),
                                CornerRadius(barW / 2),
                            )
                        }
                    }
                }
                Row(modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
                    summary.days.forEach { day ->
                        Text(
                            day.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            modifier = Modifier.weight(1f),
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        )
                    }
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier.padding(top = 8.dp),
                ) {
                    Legend(videoColor, stringResource(R.string.badboda_stats_watching))
                    Legend(musicColor, stringResource(R.string.badboda_stats_listening))
                }
            }
        }
        item {
            Card {
                Text(stringResource(R.string.badboda_stats_top_artists), style = MaterialTheme.typography.titleMedium)
                if (summary.topArtists.isEmpty()) {
                    Text(
                        stringResource(R.string.badboda_stats_nothing),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                summary.topArtists.forEachIndexed { i, (name, ms) ->
                    RankRow(rank = i + 1, text = name, value = formatTime(ms))
                }
            }
        }
        item {
            Card {
                Text(stringResource(R.string.badboda_stats_top_songs), style = MaterialTheme.typography.titleMedium)
                if (topSongs.isEmpty()) {
                    Text(
                        stringResource(R.string.badboda_stats_nothing),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                topSongs.forEachIndexed { i, (name, count) ->
                    RankRow(rank = i + 1, text = name, value = stringResource(R.string.badboda_stats_times, count))
                }
            }
        }
    }
}

@Composable
private fun Card(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) { content() }
}

@Composable
private fun StatTile(
    icon: ImageVector,
    color: Color,
    title: String,
    week: String,
    total: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(24.dp))
            .background(color.copy(alpha = 0.18f))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            modifier = Modifier.size(40.dp).clip(CircleShape).background(color),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, null, tint = MaterialTheme.colorScheme.surface) }
        Text(title, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 6.dp))
        Text(week, style = MaterialTheme.typography.headlineSmall)
        Text(
            stringResource(R.string.badboda_stats_this_week),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            stringResource(R.string.badboda_stats_all_time, total),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun Legend(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(color))
        Text(label, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun RankRow(rank: Int, text: String, value: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            "$rank",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(width = 22.dp, height = 24.dp),
        )
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(value, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

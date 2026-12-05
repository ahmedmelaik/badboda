package com.melaik.badboda.feature.music

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.melaik.badboda.R as CoreR
import com.melaik.badboda.core.ui.designsystem.AppIcons
import com.melaik.badboda.core.ui.theme.LocalBadbodaStyle

private const val MONTH_MS = 30L * 24 * 60 * 60 * 1000

/** Songs you play the most. */
fun mostPlayed(songs: List<Song>, counts: Map<Long, Int>): List<Song> =
    songs.filter { (counts[it.id] ?: 0) > 0 }
        .sortedByDescending { counts[it.id] ?: 0 }
        .take(50)

/** Songs you haven't heard for a month (or never). */
fun notHeardLately(songs: List<Song>, lastPlayed: Map<Long, Long>): List<Song> {
    val now = System.currentTimeMillis()
    val old = songs.filter { (lastPlayed[it.id] ?: 0L) < now - MONTH_MS }
    val pool = old.ifEmpty { songs.sortedBy { lastPlayed[it.id] ?: 0L }.take(50) }
    return pool.shuffled().take(50)
}

private data class MixCard(
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val onClick: () -> Unit,
)

@Composable
fun SmartMixesRow(songs: List<Song>, onOpenRadio: () -> Unit, onOpenStats: () -> Unit) {
    val context = LocalContext.current
    val counts by MusicStore.playCounts.collectAsState()
    val lastPlayed by MusicStore.lastPlayed.collectAsState()
    val top = remember(songs, counts) { mostPlayed(songs, counts) }
    val songsCount = stringResource(CoreR.string.badboda_mix_songs, top.size)
    val listenMore = stringResource(CoreR.string.badboda_mix_listen_more)
    val cards = listOf(
        MixCard(
            title = stringResource(CoreR.string.badboda_mix_most),
            subtitle = if (top.isEmpty()) listenMore else songsCount,
            icon = AppIcons.MusicFavorite,
            onClick = {
                if (top.isEmpty()) {
                    Toast.makeText(context, listenMore, Toast.LENGTH_SHORT).show()
                } else {
                    BadbodaMusic.playSongs(context, top)
                }
            },
        ),
        MixCard(
            title = stringResource(CoreR.string.badboda_mix_forgotten),
            subtitle = stringResource(CoreR.string.badboda_mix_forgotten_desc),
            icon = AppIcons.History,
            onClick = { BadbodaMusic.playSongs(context, notHeardLately(songs, lastPlayed)) },
        ),
        MixCard(
            title = stringResource(CoreR.string.badboda_radio),
            subtitle = stringResource(CoreR.string.badboda_radio_desc),
            icon = AppIcons.Audio,
            onClick = onOpenRadio,
        ),
        MixCard(
            title = stringResource(CoreR.string.badboda_stats),
            subtitle = stringResource(CoreR.string.badboda_stats_short),
            icon = AppIcons.DashBoard,
            onClick = onOpenStats,
        ),
    )
    val palette = LocalBadbodaStyle.current.glossyColors
    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 6.dp)) {
        Text(stringResource(CoreR.string.badboda_mix_title), style = MaterialTheme.typography.titleMedium)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(cards.withIndex().toList(), key = { it.index }) { (i, card) ->
                val base = palette[(i + 1) % palette.size]
                Column(
                    modifier = Modifier
                        .size(width = 150.dp, height = 112.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(lerp(base, Color.White, 0.15f), lerp(base, Color.Black, 0.25f)),
                            ),
                        )
                        .clickable(onClick = card.onClick)
                        .padding(14.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Icon(card.icon, null, tint = Color.White, modifier = Modifier.size(26.dp))
                    Column {
                        Text(
                            card.title,
                            style = MaterialTheme.typography.titleSmall,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            card.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.85f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

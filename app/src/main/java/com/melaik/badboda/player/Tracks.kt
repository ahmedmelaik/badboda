package com.melaik.badboda.player

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import com.melaik.badboda.R
import com.melaik.badboda.ui.Palette
import java.util.Locale

private fun Format.label(fallback: String): String {
    val lang = language?.takeIf { it.isNotBlank() && it != "und" }?.let {
        Locale.forLanguageTag(it).getDisplayLanguage(Locale.getDefault()).ifBlank { it }
    }
    val extra = buildList {
        label?.takeIf { it.isNotBlank() }?.let(::add)
        if (channelCount > 0) add(if (channelCount > 2) "${channelCount}ch" else if (channelCount == 2) "stereo" else "mono")
    }
    return listOfNotNull(lang, extra.joinToString(" · ").ifBlank { null }).joinToString(" · ").ifBlank { fallback }
}

/** Audio and subtitle tracks of the current video, plus "open a subtitle file". */
@Composable
fun TracksPanel(player: androidx.media3.common.Player, onSearchOnline: () -> Unit, onOpenSubtitle: () -> Unit, onClose: () -> Unit) {
    var refresh by remember { mutableIntStateOf(0) }
    if (player is VlcPlayer) {
        VlcTracksPanel(player, onSearchOnline, onOpenSubtitle, onClose)
        return
    }
    val tracks: Tracks = remember(refresh) { player.currentTracks }
    val trackLabel = stringResource(R.string.track_n, 0).dropLast(1)
    SidePanel(title = stringResource(R.string.tracks), onClose = onClose) {
        Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
            Section(stringResource(R.string.audio))
            var n = 0
            tracks.groups.filter { it.type == C.TRACK_TYPE_AUDIO }.forEach { group ->
                for (i in 0 until group.length) {
                    n++
                    if (!group.isTrackSupported(i)) continue
                    val f = group.getTrackFormat(i)
                    PanelRow(f.label("$trackLabel$n"), selected = group.isTrackSelected(i)) {
                        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                            .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, i))
                            .build()
                        refresh++
                    }
                }
            }
            Section(stringResource(R.string.subtitles))
            val textOff = player.trackSelectionParameters.disabledTrackTypes.contains(C.TRACK_TYPE_TEXT)
            PanelRow(stringResource(R.string.off), selected = textOff || tracks.groups.none { it.type == C.TRACK_TYPE_TEXT && it.isSelected }) {
                player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                    .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                    .build()
                refresh++
            }
            n = 0
            tracks.groups.filter { it.type == C.TRACK_TYPE_TEXT }.forEach { group ->
                for (i in 0 until group.length) {
                    n++
                    val f = group.getTrackFormat(i)
                    PanelRow(f.label("$trackLabel$n"), selected = !textOff && group.isTrackSelected(i)) {
                        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                            .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, i))
                            .build()
                        refresh++
                    }
                }
            }
            PanelRow(stringResource(R.string.badboda_subs_online), selected = false, onClick = onSearchOnline)
            PanelRow(stringResource(R.string.open_subtitle), selected = false, onClick = onOpenSubtitle)
        }
    }
}

@Composable
private fun Section(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = Palette.SubText,
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 2.dp),
    )
}

/** The same panel for videos played by the VLC engine, from VLC's own track lists. */
@Composable
private fun VlcTracksPanel(player: VlcPlayer, onSearchOnline: () -> Unit, onOpenSubtitle: () -> Unit, onClose: () -> Unit) {
    var refresh by remember { mutableIntStateOf(0) }
    val audio = remember(refresh) { player.audioTracks() }
    val subs = remember(refresh) { player.subtitleTracks() }
    val audioNow = remember(refresh) { player.audioTrack }
    val subNow = remember(refresh) { player.subtitleTrack }
    SidePanel(title = stringResource(R.string.tracks), onClose = onClose) {
        Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
            Section(stringResource(R.string.audio))
            audio.forEach { t ->
                PanelRow(t.name, selected = t.id == audioNow) { player.selectAudio(t.id); refresh++ }
            }
            Section(stringResource(R.string.subtitles))
            PanelRow(stringResource(R.string.off), selected = subNow < 0) { player.selectSubtitle(-1); refresh++ }
            subs.forEach { t ->
                PanelRow(t.name, selected = t.id == subNow) { player.selectSubtitle(t.id); refresh++ }
            }
            PanelRow(stringResource(R.string.badboda_subs_online), selected = false, onClick = onSearchOnline)
            PanelRow(stringResource(R.string.open_subtitle), selected = false, onClick = onOpenSubtitle)
        }
    }
}

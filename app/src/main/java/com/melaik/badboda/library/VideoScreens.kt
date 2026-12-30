package com.melaik.badboda.library

import com.melaik.badboda.core.common.tvLeaveWithArrows
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.melaik.badboda.R

@Composable
private fun TopBar(title: String, onBack: () -> Unit, actions: @Composable () -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().statusBarsPadding().padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, null) }
        Text(
            title,
            style = MaterialTheme.typography.headlineSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        actions()
    }
}

/** Search every video by its name or its folder's name. */
@Composable
fun VideoSearchScreen(onBack: () -> Unit, onPlay: (List<Video>, Int) -> Unit) {
    val context = LocalContext.current
    var all by remember { mutableStateOf<List<Video>>(emptyList()) }
    LaunchedEffect(Unit) { all = VideoLibrary.load(context) }
    var query by rememberSaveable { mutableStateOf("") }
    val words = query.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
    val results = remember(all, query) {
        if (words.isEmpty()) emptyList() else all.filter { v ->
            val text = (v.title + " " + v.folderPath.substringAfterLast('/')).lowercase()
            words.all { it in text }
        }
    }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    Column(Modifier.fillMaxSize().navigationBarsPadding().padding(horizontal = 12.dp)) {
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, null) }
            TextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                placeholder = { Text(stringResource(R.string.lib_search_hint)) },
                leadingIcon = { Icon(Icons.Rounded.Search, null) },
                trailingIcon = {
                    if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Rounded.Close, null) }
                },
                shape = RoundedCornerShape(50),
                colors = TextFieldDefaults.colors(
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                ),
                modifier = Modifier.weight(1f).focusRequester(focus).tvLeaveWithArrows(),
            )
        }
        if (words.isNotEmpty() && results.isEmpty()) {
            Text(
                stringResource(R.string.lib_no_results),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(24.dp),
            )
        }
        LazyColumn(
            contentPadding = PaddingValues(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(results, key = { it.id }) { v ->
                VideoRow(v, onClick = { onPlay(results, results.indexOf(v)) })
            }
        }
    }
}

/** Video playlists: open one to play it or remove videos from it. */
@Composable
fun VideoPlaylistsScreen(onBack: () -> Unit, onPlay: (List<Video>, Int) -> Unit) {
    val context = LocalContext.current
    val changes by VideoPlaylists.changes.collectAsState()
    var all by remember { mutableStateOf<List<Video>>(emptyList()) }
    LaunchedEffect(Unit) { all = VideoLibrary.load(context) }
    val byUri = remember(all) { all.associateBy { it.uri.toString() } }
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    val names = remember(changes) { VideoPlaylists.names(context) }
    val current = open
    androidx.activity.compose.BackHandler(enabled = current != null) { open = null }

    if (current == null) {
        Column(Modifier.fillMaxSize().navigationBarsPadding().padding(horizontal = 12.dp)) {
            TopBar(stringResource(R.string.lib_video_playlists), onBack)
            if (names.isEmpty()) {
                Text(
                    stringResource(R.string.lib_no_playlists),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(24.dp),
                )
            }
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(names) { n ->
                    val count = remember(n, changes) { VideoPlaylists.items(context, n).size }
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .clickable { open = n }.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.PlaylistPlay, null, tint = MaterialTheme.colorScheme.primary)
                        Column(Modifier.weight(1f).padding(start = 14.dp)) {
                            Text(n, style = MaterialTheme.typography.titleMedium)
                            Text(
                                stringResource(R.string.videos_count, count),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
        return
    }

    val list = remember(current, changes, byUri) { VideoPlaylists.items(context, current).mapNotNull { byUri[it] } }
    Column(Modifier.fillMaxSize().navigationBarsPadding().padding(horizontal = 12.dp)) {
        TopBar(current, onBack = { open = null }) {
            IconButton(onClick = {
                VideoPlaylists.delete(context, current)
                open = null
            }) { Icon(Icons.Rounded.Delete, stringResource(R.string.lib_delete_playlist)) }
        }
        if (list.isNotEmpty()) {
            Button(onClick = { playPlaylist(context, list, 0) }, modifier = Modifier.padding(start = 8.dp, bottom = 8.dp)) {
                Icon(Icons.Rounded.PlayArrow, null)
                Text(stringResource(R.string.lib_play_all), modifier = Modifier.padding(start = 6.dp))
            }
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
            items(list, key = { it.id }) { v ->
                VideoRow(v, onClick = { playPlaylist(context, list, list.indexOf(v)) }) {
                    IconButton(onClick = { VideoPlaylists.remove(context, current, v.uri.toString()) }) {
                        Icon(Icons.Rounded.Close, stringResource(R.string.lib_remove))
                    }
                }
            }
        }
    }
}

/** A playlist opens with its own "after the last video" setting (repeat or stop). */
private fun playPlaylist(context: android.content.Context, list: List<Video>, index: Int) {
    context.startActivity(com.melaik.badboda.player.PlayerActivity.intent(context, list, index, playlist = true))
}

package com.melaik.badboda.feature.music

import com.melaik.badboda.core.common.launchSafely
import android.app.Activity
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.melaik.badboda.R
import com.melaik.badboda.core.ui.components.LocalNavigationBottomPadding
import com.melaik.badboda.core.ui.designsystem.AppIcons
import kotlinx.coroutines.launch

/** Opens the tag editor for a song id; provided by the Music navigation. */
val LocalOpenTagEditor = staticCompositionLocalOf<((Long) -> Unit)?> { null }

/**
 * Edit a song's tags (title, artist, album…) and cover art: by hand, from an
 * online search, or with an image from the phone. Changes are written into the file.
 */
@Composable
fun TagEditorScreen(songId: Long, onNavigateUp: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val song = remember(songId) { TagEditor.songById(songId) }
    val bottomPadding = LocalNavigationBottomPadding.current

    var loading by remember { mutableStateOf(true) }
    var tags by remember { mutableStateOf(SongTags()) }
    var cover by remember { mutableStateOf<ByteArray?>(null) }
    var coverChanged by remember { mutableStateOf(false) }
    var removeCover by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var searching by remember { mutableStateOf(false) }
    var results by remember { mutableStateOf<List<OnlineTagResult>?>(null) }

    LaunchedEffect(songId) {
        if (song != null) {
            val (t, art) = TagEditor.read(context, song)
            tags = t
            cover = art
        }
        loading = false
    }

    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            scope.launch {
                TagEditor.imageFromUri(context, uri)?.let {
                    cover = it
                    coverChanged = true
                    removeCover = false
                }
            }
        }
    }

    lateinit var permissionLauncher: ActivityResultLauncher<IntentSenderRequest>

    fun doSave() {
        val s = song ?: return
        saving = true
        scope.launch {
            val result = TagEditor.save(
                context = context,
                song = s,
                tags = tags,
                artwork = if (coverChanged) cover else null,
                removeArtwork = removeCover,
            )
            saving = false
            when (result) {
                TagSaveResult.Saved -> {
                    MusicLibrary.loadSongs(context, forceRefresh = true)
                    Toast.makeText(context, context.getString(R.string.music_tag_saved), Toast.LENGTH_SHORT).show()
                    onNavigateUp()
                }

                is TagSaveResult.NeedsPermission ->
                    permissionLauncher.launch(IntentSenderRequest.Builder(result.intentSender).build())

                is TagSaveResult.Failed -> Toast.makeText(
                    context,
                    context.getString(R.string.music_tag_failed, result.message),
                    Toast.LENGTH_LONG,
                ).show()
            }
        }
    }

    permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult(),
    ) { res ->
        if (res.resultCode == Activity.RESULT_OK) doSave()
    }

    fun searchOnline() {
        searching = true
        scope.launch {
            val query = listOf(tags.title, tags.artist).filter { it.isNotBlank() }.joinToString(" ")
                .ifBlank { song?.title.orEmpty() }
            results = TagEditor.searchOnline(query)
            searching = false
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = bottomPadding + 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth().statusBarsPadding().padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                FilledTonalIconButton(onClick = onNavigateUp) {
                    Icon(AppIcons.ArrowBack, contentDescription = null)
                }
                Text(
                    text = stringResource(R.string.music_edit_tags),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f),
                )
                if (loading || saving) CircularProgressIndicator(modifier = Modifier.size(24.dp))
            }
        }

        // cover + cover actions
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(140.dp)
                        .clip(RoundedCornerShape(28.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                    contentAlignment = Alignment.Center,
                ) {
                    val bytes = cover
                    val bitmap = remember(bytes) {
                        bytes?.let { runCatching { android.graphics.BitmapFactory.decodeByteArray(it, 0, it.size) }.getOrNull() }
                    }
                    if (bitmap != null && !removeCover) {
                        Image(
                            bitmap = bitmap.asImageBitmap(),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Icon(
                            AppIcons.MusicNote,
                            contentDescription = null,
                            modifier = Modifier.size(56.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(onClick = { pickImage.launchSafely(context, "image/*") }) {
                        Text(stringResource(R.string.music_tag_pick_cover))
                    }
                    FilledTonalButton(onClick = { searchOnline() }, enabled = !searching) {
                        Text(stringResource(R.string.music_tag_cover_online))
                    }
                    TextButton(onClick = {
                        removeCover = true
                        coverChanged = false
                        cover = null
                    }) {
                        Text(stringResource(R.string.music_tag_remove_cover))
                    }
                }
            }
        }

        item {
            Button(
                onClick = { searchOnline() },
                enabled = !searching && !loading,
                shape = RoundedCornerShape(50),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(AppIcons.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.size(8.dp))
                Text(
                    stringResource(
                        if (searching) R.string.music_tag_searching else R.string.music_tag_search_online,
                    ),
                )
            }
        }

        item { TagField(R.string.music_tag_title, tags.title) { tags = tags.copy(title = it) } }
        item { TagField(R.string.music_tag_artist, tags.artist) { tags = tags.copy(artist = it) } }
        item { TagField(R.string.music_tag_album, tags.album) { tags = tags.copy(album = it) } }
        item { TagField(R.string.music_tag_album_artist, tags.albumArtist) { tags = tags.copy(albumArtist = it) } }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TagField(R.string.music_tag_year, tags.year, Modifier.weight(1f), number = true) {
                    tags = tags.copy(year = it)
                }
                TagField(R.string.music_tag_track, tags.track, Modifier.weight(1f), number = true) {
                    tags = tags.copy(track = it)
                }
            }
        }
        item { TagField(R.string.music_tag_genre, tags.genre) { tags = tags.copy(genre = it) } }

        item {
            Button(
                onClick = { doSave() },
                enabled = !saving && !loading && song != null,
                shape = RoundedCornerShape(50),
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            ) {
                Text(stringResource(R.string.music_tag_save), style = MaterialTheme.typography.titleSmall)
            }
        }
    }

    results?.let { list ->
        OnlineResultsDialog(
            results = list,
            onDismiss = { results = null },
            onPick = { picked ->
                results = null
                tags = picked.tags
                picked.artworkUrl?.let { url ->
                    scope.launch {
                        TagEditor.download(url)?.let {
                            cover = it
                            coverChanged = true
                            removeCover = false
                        }
                    }
                }
            },
        )
    }
}

@Composable
private fun TagField(
    label: Int,
    value: String,
    modifier: Modifier = Modifier.fillMaxWidth(),
    number: Boolean = false,
    onChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(stringResource(label)) },
        singleLine = true,
        shape = RoundedCornerShape(16.dp),
        keyboardOptions = if (number) KeyboardOptions(keyboardType = KeyboardType.Number) else KeyboardOptions.Default,
        modifier = modifier,
    )
}

@Composable
private fun OnlineResultsDialog(
    results: List<OnlineTagResult>,
    onDismiss: () -> Unit,
    onPick: (OnlineTagResult) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.music_tag_pick_result)) },
        text = {
            if (results.isEmpty()) {
                Text(stringResource(R.string.music_tag_no_results))
            } else {
                Column {
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 420.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        items(results) { r ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable { onPick(r) }
                                    .padding(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                AsyncImage(
                                    model = r.thumbnailUrl,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.size(54.dp).clip(RoundedCornerShape(12.dp)),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        r.tags.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        "${r.tags.artist} • ${r.tags.album}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        r.tags.year,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                    Text(
                        stringResource(R.string.music_tag_source),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.music_cancel)) } },
        shape = RoundedCornerShape(28.dp),
    )
}

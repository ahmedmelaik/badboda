package com.melaik.badboda.feature.player.subtitle

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.media3.common.Player
import com.melaik.badboda.R
import kotlinx.coroutines.launch

/** Search SubDL for Arabic subtitles of what's playing and add one with a tap. */
@Composable
fun OnlineSubtitleDialog(player: Player, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val item = player.currentMediaItem
    val fileName = remember(item) {
        item?.mediaMetadata?.title?.toString()?.takeIf { it.isNotBlank() }
            ?: item?.localConfiguration?.uri?.lastPathSegment
            ?: item?.mediaId?.substringAfterLast('/')
            ?: ""
    }
    val guess = remember(fileName) { OnlineSubtitles.guess(fileName) }

    var apiKey by remember { mutableStateOf(OnlineSubtitles.apiKey(context)) }
    var editingKey by remember { mutableStateOf(apiKey.isBlank()) }
    var keyInput by remember { mutableStateOf(apiKey) }
    var query by remember { mutableStateOf(guess.title) }
    var loading by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var results by remember { mutableStateOf<List<OnlineSubtitle>>(emptyList()) }
    var searchTick by remember { mutableStateOf(0) }
    var lang by remember { mutableStateOf(OnlineSubtitles.language(context)) }

    LaunchedEffect(apiKey, searchTick, lang) {
        if (apiKey.isBlank() || editingKey) return@LaunchedEffect
        loading = true
        message = null
        val result = OnlineSubtitles.search(apiKey, guess.copy(title = query.trim()), fileName, language = lang)
        loading = false
        result.onSuccess {
            results = it
            if (it.isEmpty()) message = context.getString(R.string.badboda_subs_none)
        }.onFailure {
            results = emptyList()
            message = context.getString(R.string.badboda_subs_none)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.badboda_subs_online)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (editingKey) {
                    Text(
                        text = stringResource(R.string.badboda_subs_key_help),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    TextButton(onClick = {
                        runCatching {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW, OnlineSubtitles.KEY_PAGE.toUri())
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                            )
                        }
                    }) { Text(stringResource(R.string.badboda_subs_get_key)) }
                    OutlinedTextField(
                        value = keyInput,
                        onValueChange = { keyInput = it },
                        singleLine = true,
                        label = { Text(stringResource(R.string.badboda_subs_key)) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = query,
                            onValueChange = { query = it },
                            singleLine = true,
                            label = { Text(stringResource(R.string.badboda_subs_title)) },
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = { searchTick++ }) {
                            Text(stringResource(R.string.badboda_subs_search))
                        }
                    }
                    androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(OnlineSubtitles.languages) { (code, name) ->
                            val on = code == lang
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.clickable {
                                    lang = code
                                    OnlineSubtitles.saveLanguage(context, code)
                                },
                            ) {
                                Text(
                                    name,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                )
                            }
                        }
                    }
                    if (guess.season != null) {
                        Text(
                            text = "S%02dE%02d".format(guess.season, guess.episode ?: 0),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Box(modifier = Modifier.fillMaxWidth().heightIn(min = 80.dp, max = 320.dp)) {
                        when {
                            loading -> CircularProgressIndicator(
                                modifier = Modifier.align(Alignment.Center).size(36.dp),
                            )
                            message != null -> Text(
                                text = message.orEmpty(),
                                modifier = Modifier.align(Alignment.Center),
                            )
                            else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(results) { sub ->
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant,
                                        modifier = Modifier.fillMaxWidth().clickable {
                                            loading = true
                                            scope.launch {
                                                val uri = OnlineSubtitles.download(context, sub, guess)
                                                loading = false
                                                uri.onSuccess {
                                                    (player as? androidx.media3.exoplayer.ExoPlayer)?.let { exo -> com.melaik.badboda.player.addSubtitle(context, exo, it) }
                                                    Toast.makeText(
                                                        context,
                                                        R.string.badboda_subs_added,
                                                        Toast.LENGTH_SHORT,
                                                    ).show()
                                                    onDismiss()
                                                }.onFailure {
                                                    message = context.getString(R.string.badboda_subs_failed)
                                                }
                                            }
                                        },
                                    ) {
                                        Text(
                                            text = sub.releaseName,
                                            style = MaterialTheme.typography.bodyMedium,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.padding(12.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (editingKey) {
                Button(
                    enabled = keyInput.isNotBlank(),
                    onClick = {
                        OnlineSubtitles.saveApiKey(context, keyInput)
                        apiKey = keyInput.trim()
                        editingKey = false
                        searchTick++
                    },
                ) { Text(stringResource(R.string.badboda_subs_save_key)) }
            } else {
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.badboda_close)) }
            }
        },
        dismissButton = {
            if (!editingKey) {
                TextButton(onClick = { editingKey = true }) {
                    Text(stringResource(R.string.badboda_subs_key))
                }
            }
        },
    )
}

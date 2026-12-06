package com.melaik.badboda.library

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.melaik.badboda.R
import kotlinx.coroutines.launch

@Composable
private fun PinField(value: String, onChange: (String) -> Unit, label: String, focus: FocusRequester? = null) {
    OutlinedTextField(
        value = value,
        onValueChange = { v -> onChange(v.filter { it.isDigit() }.take(8)) },
        singleLine = true,
        label = { Text(label) },
        supportingText = { Text(stringResource(R.string.locker_pin_hint)) },
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
        modifier = Modifier.fillMaxWidth().let { m -> focus?.let { m.focusRequester(it) } ?: m },
    )
}

/** Asks for a new PIN twice. */
@Composable
fun PinSetupDialog(onDismiss: () -> Unit, onDone: () -> Unit) {
    val context = LocalContext.current
    var first by remember { mutableStateOf("") }
    var second by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val mismatch = stringResource(R.string.locker_pin_mismatch)
    val saved = stringResource(R.string.locker_pin_set)
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Lock, null) },
        title = { Text(stringResource(R.string.locker_create_pin)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                PinField(first, { first = it; error = null }, stringResource(R.string.locker_create_pin))
                PinField(second, { second = it; error = null }, stringResource(R.string.locker_confirm_pin))
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(
                enabled = first.length >= 4,
                onClick = {
                    if (first != second) {
                        error = mismatch
                    } else {
                        Locker.setPin(context, first)
                        Toast.makeText(context, saved, Toast.LENGTH_SHORT).show()
                        onDone()
                    }
                },
            ) { Text(stringResource(R.string.lib_ok)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.lib_cancel)) } },
    )
}

/** Hidden videos, opened with the PIN. */
@Composable
fun LockerScreen(onBack: () -> Unit, onPlay: (List<Video>, Int) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var unlocked by rememberSaveable { mutableStateOf(false) }
    var hasPin by remember { mutableStateOf(Locker.hasPin(context)) }
    var changingPin by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().navigationBarsPadding().padding(horizontal = 12.dp)) {
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, null) }
            Icon(Icons.Rounded.Lock, null, tint = MaterialTheme.colorScheme.primary)
            Text(
                stringResource(R.string.locker),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.weight(1f).padding(start = 10.dp),
            )
            if (unlocked) {
                IconButton(onClick = { changingPin = true }) { Icon(Icons.Rounded.Key, stringResource(R.string.locker_change_pin)) }
            }
        }

        if (!hasPin) {
            PinSetupDialog(onDismiss = onBack, onDone = {
                hasPin = true
                unlocked = true
            })
            return@Column
        }
        if (!unlocked) {
            UnlockPanel(onUnlocked = { unlocked = true })
            return@Column
        }
        if (changingPin) {
            PinSetupDialog(onDismiss = { changingPin = false }, onDone = { changingPin = false })
        }

        val changes by Locker.changes.collectAsState()
        val items = remember(changes) { Locker.items(context) }
        val groups = remember(items) { items.groupBy { it.originalFolder }.toSortedMap() }
        var progress by remember { mutableStateOf<Float?>(null) }
        val restoredText = stringResource(R.string.locker_restored)
        fun restore(list: List<Locker.Item>) {
            progress = 0f
            scope.launch {
                val n = Locker.unhide(context, list) { p -> progress = p }
                progress = null
                Toast.makeText(context, restoredText.format(n), Toast.LENGTH_SHORT).show()
            }
        }

        Text(
            stringResource(R.string.locker_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
        progress?.let { p ->
            LinearProgressIndicator(progress = { p }, modifier = Modifier.fillMaxWidth().padding(8.dp))
            Text(stringResource(R.string.locker_restoring, (p * 100).toInt()), style = MaterialTheme.typography.bodySmall)
        }
        if (items.isEmpty()) {
            Text(
                stringResource(R.string.locker_empty),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(24.dp),
            )
        }
        LazyColumn(
            contentPadding = PaddingValues(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            groups.forEach { (folder, list) ->
                item(key = "g:$folder") {
                    Row(
                        Modifier.fillMaxWidth().padding(top = 10.dp).clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.Folder, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                        Text(
                            folder.substringAfterLast('/') + "  (${list.size})",
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f).padding(start = 8.dp),
                        )
                        TextButton(onClick = { restore(list) }, enabled = progress == null) {
                            Text(stringResource(R.string.locker_unhide_all))
                        }
                    }
                }
                val videos = list.map { it.toVideo() }
                items(list, key = { it.id }) { item ->
                    VideoRow(
                        video = item.toVideo(),
                        onClick = { onPlay(videos, list.indexOf(item)) },
                    ) {
                        IconButton(onClick = { restore(listOf(item)) }, enabled = progress == null) {
                            Icon(Icons.Rounded.LockOpen, stringResource(R.string.locker_unhide))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun UnlockPanel(onUnlocked: () -> Unit) {
    val context = LocalContext.current
    var pin by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    Column(
        Modifier.fillMaxWidth().padding(top = 48.dp, start = 24.dp, end = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(Icons.Rounded.Lock, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(56.dp))
        Text(stringResource(R.string.locker_enter_pin), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        PinField(pin, { pin = it; wrong = false }, stringResource(R.string.locker_enter_pin), focus)
        if (wrong) Text(stringResource(R.string.locker_wrong_pin), color = MaterialTheme.colorScheme.error)
        Button(
            enabled = pin.length >= 4,
            onClick = { if (Locker.checkPin(context, pin)) onUnlocked() else wrong = true },
        ) { Text(stringResource(R.string.locker_unlock)) }
    }
}

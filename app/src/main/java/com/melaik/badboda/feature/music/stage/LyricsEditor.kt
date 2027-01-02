package com.melaik.badboda.feature.music.stage

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melaik.badboda.R
import com.melaik.badboda.core.ui.designsystem.AppIcons
import com.melaik.badboda.feature.music.LyricsRepository
import com.melaik.badboda.feature.music.MusicPlayerState
import com.melaik.badboda.feature.music.Song
import com.melaik.badboda.feature.music.SongLyrics
import com.melaik.badboda.feature.music.parseLrc
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Lyrics as lines of words, with the blank lines dropped. */
internal fun splitLyrics(text: String): List<List<String>> = text.lines()
    .map { line -> line.trim().split(Regex("\\s+")).filter { it.isNotBlank() } }
    .filter { it.isNotEmpty() }

internal fun stamp(ms: Long): String {
    val t = ms.coerceAtLeast(0)
    return "%02d:%02d.%03d".format(java.util.Locale.ROOT, t / 60_000, t / 1000 % 60, t % 1000)
}

/** Builds LRC text from tapped times: one time per word, or one per line when [byWord] is false. */
internal fun buildLrc(lines: List<List<String>>, times: List<Long>, byWord: Boolean): String {
    var i = 0
    return lines.joinToString("\n") { words ->
        if (byWord) {
            val row = words.map { w -> times[i++] to w }
            "[${stamp(row.first().first)}]" + row.joinToString(" ") { (t, w) -> "<${stamp(t)}>$w" }
        } else {
            "[${stamp(times[i++])}]" + words.joinToString(" ")
        }
    }
}

/** Type, paste or import the lyrics, then tap along with the song to time them. */
@Composable
fun LyricsEditor(song: Song, state: MusicPlayerState, current: SongLyrics?, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var text by rememberSaveable(song.id) {
        mutableStateOf(
            current?.lines()?.takeIf { it.isNotEmpty() }?.joinToString("\n") { it.text } ?: current?.plain.orEmpty(),
        )
    }
    var syncing by rememberSaveable(song.id) { mutableStateOf(false) }
    val timed = remember(text) { parseLrc(text).isNotEmpty() }
    // sentence by sentence; lyrics that already have times open here
    val before = remember(current) { current?.lines().orEmpty() }
    var byLines by rememberSaveable(song.id) { mutableStateOf(before.isNotEmpty()) }
    var lines by remember { mutableStateOf<List<EditLine>>(emptyList()) }
    DisposableEffect(Unit) {
        StageStore.partSuspended = true
        onDispose { StageStore.partSuspended = false }
    }

    fun save(lyrics: SongLyrics) {
        scope.launch {
            LyricsRepository.saveCustom(context, song.id, lyrics)
            onClose()
        }
    }

    val pickFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val loaded = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openInputStream(uri)!!.use { it.readBytes() }
                            .takeIf { it.size < 500_000 && it.none { b -> b == 0.toByte() } }
                            ?.toString(Charsets.UTF_8)?.removePrefix("\uFEFF")
                    }.getOrNull()
                }
                if (loaded != null) text = loaded else Toast.makeText(context, R.string.stage_file_failed, Toast.LENGTH_LONG).show()
            }
        }
    }
    BackHandler { if (syncing) syncing = false else onClose() }

    Column(
        Modifier
            .fillMaxSize()
            .background(Color(0xF50B0F0E))
            .clickable(remember { MutableInteractionSource() }, indication = null) { }
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(if (syncing) R.string.stage_sync else R.string.stage_edit_lyrics),
                color = Color.White,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            StageButton(AppIcons.Close, R.string.stage_close) { if (syncing) syncing = false else onClose() }
        }
        if (syncing) {
            SyncStep(song, state, remember(text) { splitLyrics(text) }) { lrc ->
                save(SongLyrics(synced = lrc, plain = text))
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Choice(stringResource(R.string.stage_tab_lines), selected = byLines) { byLines = true }
                Choice(stringResource(R.string.stage_tab_text), selected = !byLines) {
                    if (byLines && lines.isNotEmpty()) text = lines.joinToString("\n") { it.text }
                    byLines = false
                }
            }
        }
        if (!syncing && byLines) {
            val first = remember {
                when {
                    timed -> editLines(parseLrc(text), text)
                    // the text was not touched since it was timed
                    before.isNotEmpty() && text.trim() == before.joinToString("\n") { it.text }.trim() -> editLines(before, text)
                    lines.isNotEmpty() && text.trim() == lines.joinToString("\n") { it.text }.trim() -> lines
                    else -> editLines(emptyList(), text)
                }
            }
            LinesEditor(state, first, Modifier.fillMaxWidth().weight(1f)) { lines = it }
            if (lines.any { it.text.isNotBlank() }) {
                val waiting = lines.count { it.start == null && it.text.isNotBlank() }
                if (waiting > 0) {
                    Text(stringResource(R.string.stage_lines_waiting, waiting), color = Color(0xFFFF9E7A), fontSize = 14.sp)
                }
                Choice(stringResource(R.string.stage_save), selected = true) {
                    save(SongLyrics(synced = linesToLrc(lines), plain = lines.joinToString("\n") { it.text }))
                }
            }
        } else if (!syncing) {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                placeholder = { Text(stringResource(R.string.stage_lyrics_hint), color = Color.White.copy(alpha = 0.6f)) },
                textStyle = TextStyle(fontSize = 18.sp, lineHeight = 30.sp, textDirection = TextDirection.Content),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    cursorColor = Color.White,
                    focusedBorderColor = Color.White,
                    unfocusedBorderColor = Color.White.copy(alpha = 0.4f),
                ),
                modifier = Modifier.fillMaxWidth().weight(1f),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Choice(stringResource(R.string.stage_import_lyrics), selected = false) { pickFile.launch(arrayOf("*/*")) }
                if (text.isNotBlank()) {
                    if (timed) {
                        // the pasted or imported text already carries its times
                        Choice(stringResource(R.string.stage_save), selected = true) { save(SongLyrics(synced = text)) }
                    } else {
                        Choice(stringResource(R.string.stage_sync), selected = true) { syncing = true }
                    }
                }
            }
        }
    }
}

@Composable
private fun SyncStep(song: Song, state: MusicPlayerState, lines: List<List<String>>, onDone: (String) -> Unit) {
    var byWord by rememberSaveable { mutableStateOf(true) }
    var times by remember(byWord) { mutableStateOf(listOf<Long>()) }
    // the line of every tap
    val lineOf = remember(lines, byWord) {
        if (byWord) lines.flatMapIndexed { i, words -> words.map { i } } else lines.indices.toList()
    }

    fun restart() {
        times = emptyList()
        state.seekTo(0L)
        state.controller?.play()
    }
    LaunchedEffect(byWord) { restart() }

    // if the next song starts, the taps no longer belong to this one
    val stillHere = state.mediaId == song.id.toString()
    val done = times.size
    val line = lineOf.getOrNull(done) ?: lines.lastIndex

    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Choice(stringResource(R.string.stage_by_word), selected = byWord) { byWord = true }
            Choice(stringResource(R.string.stage_by_line), selected = !byWord) { byWord = false }
        }
        Text(
            stringResource(if (byWord) R.string.stage_sync_word_help else R.string.stage_sync_line_help),
            color = Color.White.copy(alpha = 0.8f),
            fontSize = 15.sp,
        )
        Column(
            Modifier.fillMaxWidth().weight(1f),
            verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
        ) {
            val firstOfLine = lineOf.indexOf(line)
            val inLine = if (byWord) done - firstOfLine else 0
            Text(
                buildAnnotatedString {
                    lines[line].forEachIndexed { i, word ->
                        val sung = byWord && i < inLine
                        val now = if (byWord) i == inLine else true
                        withStyle(
                            SpanStyle(color = if (now) Color(0xFFFFD166) else Color.White.copy(alpha = if (sung) 0.4f else 1f)),
                        ) { append(word) }
                        append(" ")
                    }
                },
                fontSize = 30.sp,
                lineHeight = 46.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            lines.getOrNull(line + 1)?.let {
                Text(
                    it.joinToString(" "),
                    color = Color.White.copy(alpha = 0.55f),
                    fontSize = 20.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Choice(stringResource(R.string.stage_redo_line), selected = false) {
                // back to the start of this line, or of the one before when nothing in it was tapped yet
                val at = lineOf.indexOf(line)
                val target = if (done > at) line else (line - 1).coerceAtLeast(0)
                val first = lineOf.indexOf(target)
                val resume = times.getOrNull(first)?.minus(2_500) ?: 0L
                times = times.take(first)
                state.seekTo(resume.coerceAtLeast(0L))
                state.controller?.play()
            }
            Choice(stringResource(R.string.stage_restart), selected = false) { restart() }
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(150.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(if (stillHere) Color.White else Color.White.copy(alpha = 0.3f))
                .clickable(enabled = stillHere && done < lineOf.size) {
                    val now = state.controller?.currentPosition ?: return@clickable
                    times = times + maxOf(now, times.lastOrNull() ?: 0L)
                    if (times.size == lineOf.size) onDone(buildLrc(lines, times, byWord))
                },
            contentAlignment = Alignment.Center,
        ) {
            Text(
                stringResource(if (byWord) R.string.stage_tap_word else R.string.stage_tap_line),
                color = Color.Black,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

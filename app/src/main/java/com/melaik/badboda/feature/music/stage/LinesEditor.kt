package com.melaik.badboda.feature.music.stage

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melaik.badboda.R
import com.melaik.badboda.core.ui.designsystem.AppIcons
import com.melaik.badboda.feature.music.LyricLine
import com.melaik.badboda.feature.music.MusicPlayerState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** One sentence being written: when it starts, when it goes (null = when the next one starts). */
@Serializable
data class EditLine(
    val id: Int,
    val text: String,
    val start: Long? = null,
    val end: Long? = null,
    /** The times of its words, if they were tapped before; kept while the text stays the same. */
    val wordTimes: List<Long> = emptyList(),
)

internal fun editLines(timed: List<LyricLine>, text: String): List<EditLine> {
    if (timed.isEmpty()) return splitLyrics(text).mapIndexed { i, words -> EditLine(i, words.joinToString(" ")) }
    val out = mutableListOf<EditLine>()
    timed.forEach { line ->
        if (line.text.isBlank()) {
            out.lastOrNull()?.takeIf { it.end == null }?.let { out[out.lastIndex] = it.copy(end = line.timeMs) }
        } else {
            out += EditLine(out.size, line.text, line.timeMs, null, line.words.map { it.timeMs })
        }
    }
    return out
}

/** LRC text; a sentence's end is written as an empty line at that time. */
internal fun linesToLrc(lines: List<EditLine>): String {
    var last = 0L
    // a sentence without a time follows the one before it
    val timed = lines.filter { it.text.isNotBlank() }.map { line ->
        val start = line.start ?: (last + 3_000)
        last = line.end ?: start
        line.copy(start = start)
    }.sortedBy { it.start }
    return timed.mapIndexed { i, line ->
        val words = line.text.trim().split(Regex("\\s+"))
        val body = if (line.wordTimes.size == words.size) {
            words.indices.joinToString(" ") { "<${stamp(line.wordTimes[it])}>${words[it]}" }
        } else {
            words.joinToString(" ")
        }
        val next = timed.getOrNull(i + 1)?.start ?: Long.MAX_VALUE
        val end = line.end?.takeIf { it > line.start!! && it < next - 50 }
        "[${stamp(line.start!!)}]$body" + if (end != null) "\n[${stamp(end)}]" else ""
    }.joinToString("\n")
}

/** Every sentence with its own start and end, set from the playing song or in small steps. */
@Composable
internal fun LinesEditor(state: MusicPlayerState, first: List<EditLine>, modifier: Modifier, onChange: (List<EditLine>) -> Unit) {
    val scope = rememberCoroutineScope()
    val list = rememberLazyListState()
    var saved by rememberSaveable { mutableStateOf(Json.encodeToString(first)) }
    val lines = remember(saved) { Json.decodeFromString<List<EditLine>>(saved) }
    var open by rememberSaveable { mutableStateOf(first.firstOrNull { it.start == null }?.id ?: first.firstOrNull()?.id ?: -1) }
    LaunchedEffect(saved) { onChange(lines) }

    var now by remember { mutableLongStateOf(0L) }
    LaunchedEffect(state.controller) {
        while (true) {
            now = state.controller?.currentPosition ?: 0L
            delay(80)
        }
    }
    fun put(next: List<EditLine>) {
        // in the order they are sung, once they all have a time
        saved = Json.encodeToString(if (next.all { it.start != null }) next.sortedBy { it.start } else next)
    }
    fun edit(id: Int, change: (EditLine) -> EditLine) = put(lines.map { if (it.id == id) change(it) else it })
    fun setStart(line: EditLine, ms: Long) = edit(line.id) {
        val start = ms.coerceAtLeast(0)
        val moved = start - (it.start ?: start)
        it.copy(start = start, end = it.end?.takeIf { e -> e > start + 200 }, wordTimes = it.wordTimes.map { t -> t + moved })
    }
    fun playFrom(ms: Long) {
        state.seekTo(ms.coerceAtLeast(0))
        state.controller?.play()
    }

    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = list, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(lines, key = { it.id }) { line ->
                val i = lines.indexOf(line)
                val until = line.end ?: lines.drop(i + 1).firstNotNullOfOrNull { it.start } ?: Long.MAX_VALUE
                val sung = line.start != null && now >= line.start && now < until
                val shape = RoundedCornerShape(20.dp)
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(shape)
                        .background(Color.White.copy(alpha = if (open == line.id) 0.14f else 0.07f))
                        .border(2.dp, if (sung) Color(0xFFFFD166) else Color.Transparent, shape)
                        .clickable { open = if (open == line.id) -1 else line.id }
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (open != line.id) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(
                                line.start?.let { partTime(it) } ?: "--:--",
                                color = if (line.start == null) Color(0xFFFF9E7A) else Color(0xFFFFD166),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                line.text.ifBlank { stringResource(R.string.stage_line_empty) },
                                color = Color.White,
                                fontSize = 17.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    } else {
                        var typed by remember(line.id) { mutableStateOf(line.text) }
                        OutlinedTextField(
                            value = typed,
                            onValueChange = { t ->
                                typed = t.replace('\n', ' ')
                                edit(line.id) { it.copy(text = typed, wordTimes = emptyList()) }
                            },
                            placeholder = { Text(stringResource(R.string.stage_line_hint), color = Color.White.copy(alpha = 0.6f)) },
                            textStyle = TextStyle(fontSize = 18.sp, textDirection = TextDirection.Content),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                cursorColor = Color.White,
                                focusedBorderColor = Color.White,
                                unfocusedBorderColor = Color.White.copy(alpha = 0.4f),
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        LineTime(R.string.stage_line_start, line.start, { setStart(line, (line.start ?: now) + it) }) { setStart(line, now) }
                        LineTime(R.string.stage_line_end, line.end, { step ->
                            val from = line.end ?: until.takeIf { it != Long.MAX_VALUE } ?: now
                            edit(line.id) { it.copy(end = (from + step).coerceAtLeast((it.start ?: 0) + 200)) }
                        }) { edit(line.id) { it.copy(end = now.coerceAtLeast((it.start ?: 0) + 200)) } }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Choice(stringResource(R.string.stage_line_play), selected = false) { playFrom((line.start ?: now) - 800) }
                            if (line.end != null) {
                                Choice(stringResource(R.string.stage_line_no_end), selected = false) { edit(line.id) { it.copy(end = null) } }
                            }
                            Box(Modifier.weight(1f))
                            StageButton(Icons.Rounded.Delete, R.string.stage_line_delete) { put(lines.filterNot { it.id == line.id }) }
                        }
                    }
                }
            }
        }
        // the song under the thumb
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                Modifier.size(52.dp).clip(CircleShape).background(Color.White).clickable { state.togglePlay() },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    if (state.isPlaying) AppIcons.MusicPause else AppIcons.Play,
                    contentDescription = stringResource(R.string.stage_play),
                    tint = Color.Black,
                    modifier = Modifier.size(28.dp),
                )
            }
            Choice("-3", selected = false) { state.seekTo((now - 3_000).coerceAtLeast(0)) }
            Text(partTime(now), color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(62.dp))
            Choice(stringResource(R.string.stage_line_add), selected = true) {
                val id = (lines.maxOfOrNull { it.id } ?: -1) + 1
                // right after the sentence being sung now
                val at = lines.indexOfLast { it.start != null && it.start <= now } + 1
                put(lines.toMutableList().apply { add(if (at == 0 && lines.any { it.start == null }) lines.size else at, EditLine(id, "", now)) })
                open = id
                scope.launch {
                    delay(120)
                    list.animateScrollToItem(at.coerceIn(0, lines.size))
                }
            }
        }
    }
}

@Composable
private fun LineTime(label: Int, ms: Long?, onStep: (Long) -> Unit, onNow: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(stringResource(label), color = Color.White.copy(alpha = 0.8f), fontSize = 14.sp, modifier = Modifier.width(50.dp))
        Text(
            ms?.let { partTime(it) } ?: "--:--",
            color = Color.White,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            modifier = Modifier.weight(1f),
        )
        Choice("−", selected = false) { onStep(-100) }
        Choice("+", selected = false) { onStep(100) }
        Choice(stringResource(R.string.stage_part_here), selected = ms == null, onClick = onNow)
    }
}

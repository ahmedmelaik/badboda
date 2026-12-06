package com.melaik.badboda.library

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.melaik.badboda.R
import com.melaik.badboda.player.PlaybackMemory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.DateFormat
import java.util.Date
import java.util.Locale

private data class StreamInfo(
    val videoCodec: String? = null,
    val frameRate: String? = null,
    val bitrate: String? = null,
    val audio: List<String> = emptyList(),
    val subtitles: List<String> = emptyList(),
)

private fun codecName(mime: String): String = when (mime) {
    MediaFormat.MIMETYPE_VIDEO_AVC -> "H.264"
    MediaFormat.MIMETYPE_VIDEO_HEVC -> "H.265 / HEVC"
    MediaFormat.MIMETYPE_VIDEO_VP9 -> "VP9"
    MediaFormat.MIMETYPE_VIDEO_VP8 -> "VP8"
    "video/av01" -> "AV1"
    MediaFormat.MIMETYPE_VIDEO_MPEG4 -> "MPEG-4"
    MediaFormat.MIMETYPE_VIDEO_MPEG2 -> "MPEG-2"
    MediaFormat.MIMETYPE_AUDIO_AAC -> "AAC"
    MediaFormat.MIMETYPE_AUDIO_AC3 -> "AC3"
    MediaFormat.MIMETYPE_AUDIO_EAC3 -> "E-AC3"
    MediaFormat.MIMETYPE_AUDIO_MPEG -> "MP3"
    MediaFormat.MIMETYPE_AUDIO_OPUS -> "Opus"
    MediaFormat.MIMETYPE_AUDIO_VORBIS -> "Vorbis"
    MediaFormat.MIMETYPE_AUDIO_FLAC -> "FLAC"
    "audio/vnd.dts", "audio/vnd.dts.hd" -> "DTS"
    "audio/true-hd" -> "TrueHD"
    else -> mime.substringAfter('/').uppercase()
}

private suspend fun readStreams(context: Context, video: Video): StreamInfo = withContext(Dispatchers.IO) {
    var info = StreamInfo()
    runCatching {
        val ex = MediaExtractor()
        try {
            ex.setDataSource(context, video.uri, null)
            val audio = mutableListOf<String>()
            val subs = mutableListOf<String>()
            for (i in 0 until ex.trackCount) {
                val f = ex.getTrackFormat(i)
                val mime = f.getString(MediaFormat.KEY_MIME).orEmpty()
                val lang = runCatching { f.getString(MediaFormat.KEY_LANGUAGE) }.getOrNull()
                    ?.takeIf { it.isNotBlank() && it != "und" }
                    ?.let { Locale.forLanguageTag(it).displayLanguage.ifBlank { it } }
                when {
                    mime.startsWith("video/") -> {
                        val fps = runCatching { f.getInteger(MediaFormat.KEY_FRAME_RATE) }.getOrNull()
                        info = info.copy(videoCodec = codecName(mime), frameRate = fps?.let { "$it fps" })
                    }
                    mime.startsWith("audio/") -> {
                        val ch = runCatching { f.getInteger(MediaFormat.KEY_CHANNEL_COUNT) }.getOrNull()
                        val rate = runCatching { f.getInteger(MediaFormat.KEY_SAMPLE_RATE) }.getOrNull()
                        audio += listOfNotNull(
                            codecName(mime),
                            ch?.let { if (it == 6) "5.1" else if (it == 8) "7.1" else if (it == 2) "Stereo" else "$it ch" },
                            rate?.let { "${it / 1000.0} kHz" },
                            lang,
                        ).joinToString(" · ")
                    }
                    mime.startsWith("text/") || mime.contains("subrip") || mime.contains("ssa") ->
                        subs += listOfNotNull(codecName(mime), lang).joinToString(" · ")
                }
            }
            info = info.copy(audio = audio, subtitles = subs)
        } finally {
            ex.release()
        }
    }
    runCatching {
        val r = MediaMetadataRetriever()
        try {
            r.setDataSource(context, video.uri)
            val br = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toLongOrNull()
            if (br != null && br > 0) info = info.copy(bitrate = "%.1f Mbps".format(br / 1_000_000.0))
        } finally {
            r.release()
        }
    }
    info
}

@Composable
private fun InfoLine(label: String, value: String?) {
    if (value.isNullOrBlank()) return
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(110.dp),
        )
        Text(value, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
    }
}

private fun copyText(context: Context, text: String, done: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("path", text))
    Toast.makeText(context, done, Toast.LENGTH_SHORT).show()
}

/** Everything about one video: file, place, size, picture and sound details. */
@Composable
fun VideoInfoDialog(video: Video, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val streams by produceState<StreamInfo?>(null, video.uri) { value = readStreams(context, video) }
    val modified = remember(video.path) { File(video.path).lastModified().takeIf { it > 0 } }
    val dateFormat = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
    val copied = stringResource(R.string.info_copied)
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.lib_ok)) } },
        dismissButton = {
            TextButton(onClick = { copyText(context, video.path, copied) }) { Text(stringResource(R.string.info_copy_path)) }
        },
        title = { Text(stringResource(R.string.info_title)) },
        text = {
            SelectionContainer {
                Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState())) {
                    InfoLine(stringResource(R.string.info_name), video.title)
                    InfoLine(stringResource(R.string.info_file), video.fileName)
                    InfoLine(stringResource(R.string.info_location), video.folderPath)
                    InfoLine(stringResource(R.string.info_size), formatSize(video.sizeBytes))
                    InfoLine(stringResource(R.string.info_duration), formatDuration(video.durationMs))
                    InfoLine(
                        stringResource(R.string.info_resolution),
                        if (video.width > 0) "${video.width} × ${video.height}  (${resolutionLabel(video.width, video.height)})" else null,
                    )
                    val s = streams
                    InfoLine(stringResource(R.string.info_video_codec), s?.videoCodec)
                    InfoLine(stringResource(R.string.info_frame_rate), s?.frameRate)
                    InfoLine(stringResource(R.string.info_bitrate), s?.bitrate)
                    s?.audio?.forEachIndexed { i, a ->
                        InfoLine(stringResource(R.string.info_audio) + if (s.audio.size > 1) " ${i + 1}" else "", a)
                    }
                    if (s != null && s.subtitles.isNotEmpty()) {
                        InfoLine(stringResource(R.string.info_subtitles), s.subtitles.joinToString("\n"))
                    }
                    InfoLine(stringResource(R.string.info_added), dateFormat.format(Date(video.dateAdded * 1000)))
                    InfoLine(stringResource(R.string.info_modified), modified?.let { dateFormat.format(Date(it)) })
                }
            }
        },
    )
}

/** A folder's place, how many videos, total size and how many were watched. */
@Composable
fun FolderInfoDialog(path: String, videos: List<Video>, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val watched = remember(videos) {
        videos.count { PlaybackMemory.status(context, it.uri.toString()) == PlaybackMemory.Status.WATCHED }
    }
    val copied = stringResource(R.string.info_copied)
    val dateFormat = DateFormat.getDateInstance(DateFormat.MEDIUM)
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.lib_ok)) } },
        dismissButton = {
            TextButton(onClick = { copyText(context, path, copied) }) { Text(stringResource(R.string.info_copy_path)) }
        },
        title = { Text(stringResource(R.string.info_folder_title)) },
        text = {
            SelectionContainer {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    InfoLine(stringResource(R.string.info_name), com.melaik.badboda.core.common.StorageNames.label(path))
                    InfoLine(stringResource(R.string.info_location), path)
                    InfoLine(stringResource(R.string.info_videos), videos.size.toString())
                    InfoLine(stringResource(R.string.info_size), formatSize(videos.sumOf { it.sizeBytes }))
                    InfoLine(stringResource(R.string.info_duration), formatDuration(videos.sumOf { it.durationMs }))
                    InfoLine(stringResource(R.string.info_watched), "$watched / ${videos.size}")
                    InfoLine(
                        stringResource(R.string.info_modified),
                        videos.maxOfOrNull { it.dateAdded }?.let { dateFormat.format(Date(it * 1000)) },
                    )
                }
            }
        },
    )
}

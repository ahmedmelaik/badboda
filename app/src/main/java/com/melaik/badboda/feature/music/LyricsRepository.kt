package com.melaik.badboda.feature.music

import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import android.content.Context
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

/** One word with its start time (from enhanced LRC "<mm:ss.xx>" tags, or estimated). */
data class LyricWord(val timeMs: Long, val text: String)

data class LyricLine(val timeMs: Long, val text: String, val words: List<LyricWord> = emptyList())

@Serializable
data class SongLyrics(
    val synced: String? = null,
    val plain: String? = null,
) {
    /** Time-stamped lines when the lyrics are synced, otherwise empty. */
    fun lines(): List<LyricLine> = parseLrc(synced.orEmpty())
    val hasContent: Boolean get() = !synced.isNullOrBlank() || !plain.isNullOrBlank()
}

sealed interface LyricsResult {
    data object Loading : LyricsResult
    data class Found(val lyrics: SongLyrics) : LyricsResult
    data object NotFound : LyricsResult
    data object Offline : LyricsResult
}

/**
 * Finds lyrics online using LRCLIB (free, open lyrics database, no account needed),
 * then keeps them on the device so they work offline next time.
 */
object LyricsRepository {
    private const val BASE = "https://lrclib.net/api"
    private const val USER_AGENT =
        "BadbodaVideoPlayer/1.0 (https://github.com/ahmedmelaik/video-player)"

    private val json = Json { ignoreUnknownKeys = true }
    private val memory = ConcurrentHashMap<Long, SongLyrics>()
    private val misses = ConcurrentHashMap.newKeySet<Long>()
    private val changesState = kotlinx.coroutines.flow.MutableStateFlow(0)

    /** Goes up every time the user saves lyrics, so open pages read them again. */
    val changes: kotlinx.coroutines.flow.StateFlow<Int> = changesState

    /** Lyrics the user wrote, imported or timed; they replace whatever was found online. */
    suspend fun saveCustom(context: Context, songId: Long, lyrics: SongLyrics) = withContext(Dispatchers.IO) {
        memory[songId] = lyrics
        misses -= songId
        writeCache(context, songId, lyrics)
        changesState.value++
    }

    /** Lyrics stored inside the song file itself. */
    private fun embedded(song: Song): SongLyrics? = runCatching {
        if (song.filePath.isBlank()) return@runCatching null
        val text = org.jaudiotagger.audio.AudioFileIO.read(File(song.filePath)).tag
            ?.getFirst(org.jaudiotagger.tag.FieldKey.LYRICS)?.trim().orEmpty()
        when {
            text.isEmpty() -> null
            parseLrc(text).isNotEmpty() -> SongLyrics(synced = text)
            else -> SongLyrics(plain = text)
        }
    }.getOrNull()

    suspend fun lyricsFor(context: Context, song: Song, forceRefresh: Boolean = false): LyricsResult =
        withContext(Dispatchers.IO) {
            if (!forceRefresh) {
                memory[song.id]?.let { return@withContext LyricsResult.Found(it) }
                if (song.id in misses) return@withContext LyricsResult.NotFound
                readCache(context, song.id)?.let {
                    memory[song.id] = it
                    return@withContext LyricsResult.Found(it)
                }
            }
            val inFile = embedded(song)
            val online = if (inFile?.synced != null) {
                Result.success(inFile)
            } else {
                runCatching { fetchOnline(song) }.map { found -> found?.takeIf { !it.synced.isNullOrBlank() } ?: inFile ?: found }
                    .recoverCatching { inFile ?: throw it }
            }
            online.fold(
                onSuccess = { lyrics ->
                    if (lyrics != null && lyrics.hasContent) {
                        memory[song.id] = lyrics
                        writeCache(context, song.id, lyrics)
                        LyricsResult.Found(lyrics)
                    } else {
                        misses += song.id
                        LyricsResult.NotFound
                    }
                },
                onFailure = { LyricsResult.Offline },
            )
        }

    private fun fetchOnline(song: Song): SongLyrics? {
        val title = cleanTitle(song.title)
        val artist = song.artist.takeUnless { it.startsWith("Unknown") }.orEmpty()
        val seconds = (song.durationMs / 1000).toInt()

        // 1) exact match by title + artist (+ duration)
        if (artist.isNotBlank()) {
            val params = buildString {
                append("track_name=").append(enc(title))
                append("&artist_name=").append(enc(artist))
                if (song.album.isNotBlank() && !song.album.startsWith("Unknown")) {
                    append("&album_name=").append(enc(song.album))
                }
                if (seconds > 0) append("&duration=").append(seconds)
            }
            httpGet("$BASE/get?$params")?.let { body ->
                val obj = json.parseToJsonElement(body) as? JsonObject
                obj?.toLyrics()?.takeIf { it.hasContent }?.let { return it }
            }
        }

        // 2) search and take the best result
        val query = if (artist.isNotBlank()) {
            "track_name=${enc(title)}&artist_name=${enc(artist)}"
        } else {
            "q=${enc(title)}"
        }
        val results = httpGet("$BASE/search?$query")
            ?.let { json.parseToJsonElement(it) as? JsonArray }
            .orEmpty()
            .mapNotNull { it as? JsonObject }
        val best = results
            .sortedWith(
                compareByDescending<JsonObject> { !it.str("syncedLyrics").isNullOrBlank() }
                    .thenBy { obj ->
                        val d = obj["duration"]?.jsonPrimitive?.contentOrNull?.toDoubleOrNull() ?: 0.0
                        if (seconds > 0) kotlin.math.abs(d - seconds) else 0.0
                    },
            )
            .firstOrNull { obj ->
                // a different length means a different song with the same name
                val d = obj["duration"]?.jsonPrimitive?.contentOrNull?.toDoubleOrNull()
                seconds <= 0 || d == null || kotlin.math.abs(d - seconds) <= 12
            }
        return best?.toLyrics()
    }

    private fun JsonObject.str(key: String): String? {
        val el: JsonElement = this[key] ?: return null
        if (el is JsonNull) return null
        return el.jsonPrimitive.contentOrNull
    }

    private fun JsonObject.toLyrics(): SongLyrics? {
        val synced = str("syncedLyrics")
        val plain = str("plainLyrics")
        if (synced.isNullOrBlank() && plain.isNullOrBlank()) return null
        return SongLyrics(synced = synced, plain = plain)
    }

    private fun httpGet(url: String): String? {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000
            readTimeout = 15_000
            setRequestProperty("User-Agent", USER_AGENT)
            setRequestProperty("Accept", "application/json")
        }
        try {
            return when (connection.responseCode) {
                200 -> connection.inputStream.bufferedReader().use { it.readText() }
                404 -> null
                else -> error("HTTP ${connection.responseCode}")
            }
        } finally {
            connection.disconnect()
        }
    }

    private fun enc(value: String) = URLEncoder.encode(value, "UTF-8")

    /** Removes "(Official Video)", "[Lyrics]", "feat. X" and similar noise from titles. */
    internal fun cleanTitle(title: String): String = title
        .replace(Regex("""\s*[(\[][^)\]]*(official|video|lyric|audio|remaster|hd|4k|mv)[^)\]]*[)\]]""", RegexOption.IGNORE_CASE), "")
        .replace(Regex("""\s+(feat\.|ft\.|featuring)\s+.*$""", RegexOption.IGNORE_CASE), "")
        .trim()
        .ifBlank { title }

    /** True when this song's lyrics are already saved on the phone (or known to be missing). */
    fun isSaved(context: Context, songId: Long): Boolean =
        memory.containsKey(songId) || songId in misses || cacheFile(context, songId).exists()

    private fun cacheFile(context: Context, songId: Long) =
        File(File(context.filesDir, "lyrics").apply { mkdirs() }, "$songId.json")

    private fun readCache(context: Context, songId: Long): SongLyrics? = runCatching {
        val file = cacheFile(context, songId)
        if (file.exists()) json.decodeFromString<SongLyrics>(file.readText()) else null
    }.getOrNull()

    private fun writeCache(context: Context, songId: Long, lyrics: SongLyrics) {
        runCatching { cacheFile(context, songId).writeText(json.encodeToString(lyrics)) }
    }
}

private val timeTag = Regex("""\[(\d{1,2}):(\d{2})(?:[.:](\d{1,3}))?]""")

private val wordTag = Regex("""<(\d{1,2}):(\d{2})(?:[.:](\d{1,3}))?>""")

/** Reads enhanced-LRC word tags: "<00:12.10>Hello <00:12.60>world". */
private fun parseWordTags(text: String): List<LyricWord> {
    val matches = wordTag.findAll(text).toList()
    if (matches.isEmpty()) return emptyList()
    return matches.mapIndexedNotNull { i, m ->
        val end = if (i + 1 < matches.size) matches[i + 1].range.first else text.length
        val word = text.substring(m.range.last + 1, end).trim()
        if (word.isEmpty()) return@mapIndexedNotNull null
        val fraction = m.groupValues[3]
        val ms = when (fraction.length) {
            0 -> 0L
            1 -> fraction.toLong() * 100
            2 -> fraction.toLong() * 10
            else -> fraction.take(3).toLong()
        }
        LyricWord((m.groupValues[1].toLong() * 60 + m.groupValues[2].toLong()) * 1000 + ms, word)
    }
}

/**
 * Word timings for karaoke: real ones when the lyrics have them, otherwise the
 * line's time is shared between its words by their length.
 */
fun LyricLine.wordTimings(nextLineMs: Long?): List<LyricWord> {
    if (words.isNotEmpty()) return words
    val parts = text.split(' ').filter { it.isNotBlank() }
    if (parts.isEmpty()) return emptyList()
    val span = ((nextLineMs ?: (timeMs + 4000)) - timeMs).coerceIn(600L, 12_000L) * 0.92f
    val totalChars = parts.sumOf { it.length + 1 }.toFloat()
    var t = timeMs.toFloat()
    return parts.map { w ->
        val word = LyricWord(t.toLong(), w)
        t += span * ((w.length + 1) / totalChars)
        word
    }
}

/** Parses LRC text like "[01:02.34] line" into sorted timed lines. */
fun parseLrc(lrc: String): List<LyricLine> {
    if (lrc.isBlank()) return emptyList()
    val lines = mutableListOf<LyricLine>()
    lrc.lineSequence().forEach { raw ->
        val tags = timeTag.findAll(raw).toList()
        if (tags.isEmpty()) return@forEach
        val rawText = raw.substring(tags.last().range.last + 1)
        val words = parseWordTags(rawText)
        val text = rawText.replace(wordTag, "").replace(Regex("\\s+"), " ").trim()
        tags.forEach { tag ->
            val min = tag.groupValues[1].toLong()
            val sec = tag.groupValues[2].toLong()
            val fraction = tag.groupValues[3]
            val ms = when (fraction.length) {
                0 -> 0L
                1 -> fraction.toLong() * 100
                2 -> fraction.toLong() * 10
                else -> fraction.take(3).toLong()
            }
            lines += LyricLine(timeMs = (min * 60 + sec) * 1000 + ms, text = text, words = words)
        }
    }
    return lines.sortedBy { it.timeMs }
}


/** Progress of "download all lyrics". */
data class LyricsBulkState(
    val done: Int,
    val total: Int,
    val found: Int,
    val running: Boolean,
)

/** Downloads lyrics for the whole library once, so they work without internet. */
object LyricsBulkDownloader {
    private val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.IO)
    private var job: kotlinx.coroutines.Job? = null
    private val stateFlow = kotlinx.coroutines.flow.MutableStateFlow<LyricsBulkState?>(null)
    val state: kotlinx.coroutines.flow.StateFlow<LyricsBulkState?> = stateFlow

    fun start(context: Context) {
        if (job?.isActive == true) return
        val app = context.applicationContext
        job = scope.launch {
            val songs = MusicLibrary.visible(MusicLibrary.loadSongs(app))
            val todo = songs.filterNot { LyricsRepository.isSaved(app, it.id) }
            var found = songs.size - todo.size
            stateFlow.value = LyricsBulkState(songs.size - todo.size, songs.size, found, running = true)
            var offlineInARow = 0
            for ((i, song) in todo.withIndex()) {
                if (!isActive) break
                when (LyricsRepository.lyricsFor(app, song)) {
                    is LyricsResult.Found -> { found++; offlineInARow = 0 }
                    LyricsResult.Offline -> offlineInARow++
                    else -> offlineInARow = 0
                }
                stateFlow.value = LyricsBulkState(songs.size - todo.size + i + 1, songs.size, found, running = true)
                if (offlineInARow >= 5) break // no internet
                kotlinx.coroutines.delay(250)
            }
            stateFlow.value = stateFlow.value?.copy(running = false)
        }
    }

    fun stop() {
        job?.cancel()
        stateFlow.value = stateFlow.value?.copy(running = false)
    }
}

package com.melaik.badboda.feature.player.subtitle

import android.content.Context
import android.net.Uri
import java.io.ByteArrayInputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.util.zip.ZipInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

data class OnlineSubtitle(
    val title: String,
    val releaseName: String,
    val downloadUrl: String,
    val language: String,
)

/** What we guessed about the video from its file name. */
data class VideoGuess(
    val title: String,
    val year: Int?,
    val season: Int?,
    val episode: Int?,
)

/**
 * Finds subtitles on SubDL (big Arabic library). Needs a free key from
 * subdl.com, typed once by the user.
 */
object OnlineSubtitles {
    private const val PREFS = "badboda_online_subs"
    private const val KEY_API = "subdl_key"
    const val KEY_PAGE = "https://subdl.com/panel/api"

    fun apiKey(context: Context): String =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_API, "").orEmpty()

    fun saveApiKey(context: Context, key: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_API, key.trim()).apply()
    }

    /** SubDL language codes offered in the search, with their names. */
    val languages = listOf(
        "AR" to "العربية", "EN" to "English", "FR" to "Français", "ES" to "Español", "DE" to "Deutsch",
        "TR" to "Türkçe", "IT" to "Italiano", "PT" to "Português", "BR_PT" to "Português (BR)", "RU" to "Русский",
        "FA" to "فارسی", "UR" to "اردو", "HI" to "हिन्दी", "ID" to "Indonesia", "MS" to "Melayu", "NL" to "Nederlands",
        "PL" to "Polski", "ZH" to "中文", "JA" to "日本語", "KO" to "한국어", "HE" to "עברית", "EL" to "Ελληνικά",
        "SV" to "Svenska", "RO" to "Română", "VI" to "Tiếng Việt", "TH" to "ไทย", "BN" to "বাংলা",
    )

    fun language(context: Context): String =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("lang", "AR") ?: "AR"

    fun saveLanguage(context: Context, code: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("lang", code).apply()
    }

    private val junk = Regex(
        "(?i)\\b(480p|576p|720p|1080p|2160p|4k|uhd|hdr|hdr10|dv|x264|x265|h264|h265|hevc|avc|aac|ac3|dts|ddp?5\\.1|" +
            "web-?dl|webrip|web|bluray|blu-ray|brrip|bdrip|dvdrip|hdtv|hdrip|remux|proper|repack|extended|" +
            "unrated|imax|10bit|8bit|yts|yify|rarbg|psa|amzn|nf|hmax|dsnp)\\b.*",
    )

    fun guess(name: String): VideoGuess {
        var base = name.substringAfterLast('/').substringBeforeLast('.')
        base = base.replace(Regex("[\\[(].*?[\\])]"), " ")
        val se = Regex("(?i)s(\\d{1,2})[ ._-]?e(\\d{1,3})").find(base)
            ?: Regex("(?i)\\b(\\d{1,2})x(\\d{2})\\b").find(base)
        val year = Regex("\\b(19\\d{2}|20\\d{2})\\b").find(base)
        var cut = base.length
        se?.let { cut = minOf(cut, it.range.first) }
        year?.let { cut = minOf(cut, it.range.first) }
        var title = base.substring(0, cut).replace(Regex("[._]+"), " ")
        title = title.replace(junk, "").replace(Regex("\\s+"), " ").trim(' ', '-')
        if (title.isBlank()) title = base.replace(Regex("[._]+"), " ").trim()
        return VideoGuess(
            title = title,
            year = year?.value?.toIntOrNull(),
            season = se?.groupValues?.get(1)?.toIntOrNull(),
            episode = se?.groupValues?.get(2)?.toIntOrNull(),
        )
    }

    suspend fun search(
        apiKey: String,
        guess: VideoGuess,
        fileName: String?,
        language: String = "AR",
    ): Result<List<OnlineSubtitle>> = withContext(Dispatchers.IO) {
        runCatching {
            fun enc(v: String) = URLEncoder.encode(v, "UTF-8")
            val params = buildList {
                add("api_key=${enc(apiKey)}")
                add("film_name=${enc(guess.title)}")
                add("languages=$language")
                add("subs_per_page=30")
                if (guess.season != null) {
                    add("type=tv")
                    add("season_number=${guess.season}")
                    guess.episode?.let { add("episode_number=$it") }
                } else {
                    add("type=movie")
                    guess.year?.let { add("year=$it") }
                }
            }
            val body = httpGet("https://api.subdl.com/api/v1/subtitles?" + params.joinToString("&")).decodeToString()
            val root = JSONObject(body)
            if (!root.optBoolean("status", false)) {
                error(root.optString("error", "not found"))
            }
            val subs = root.optJSONArray("subtitles") ?: return@runCatching emptyList()
            val list = (0 until subs.length()).mapNotNull { i ->
                val o = subs.getJSONObject(i)
                val url = o.optString("url").takeIf { it.isNotBlank() } ?: return@mapNotNull null
                OnlineSubtitle(
                    title = o.optString("name").ifBlank { guess.title },
                    releaseName = o.optString("release_name").ifBlank { o.optString("name") },
                    downloadUrl = if (url.startsWith("http")) url else "https://dl.subdl.com$url",
                    language = o.optString("lang", language),
                )
            }
            // releases that look like our file first
            val words = fileName.orEmpty().lowercase().split(Regex("[^a-z0-9]+")).filter { it.length > 1 }.toSet()
            list.sortedByDescending { sub ->
                sub.releaseName.lowercase().split(Regex("[^a-z0-9]+")).count { it in words }
            }
        }
    }

    /** Downloads, unzips and saves the subtitle as UTF-8. Returns a file Uri. */
    suspend fun download(
        context: Context,
        subtitle: OnlineSubtitle,
        guess: VideoGuess,
    ): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            val bytes = httpGet(subtitle.downloadUrl)
            val exts = listOf(".srt", ".ass", ".ssa", ".vtt", ".sub")
            var bestName: String? = null
            var bestData: ByteArray? = null
            if (bytes.size > 4 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()) {
                ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
                    val candidates = mutableListOf<Pair<String, ByteArray>>()
                    while (true) {
                        val entry = zip.nextEntry ?: break
                        val name = entry.name
                        if (!entry.isDirectory && exts.any { name.lowercase().endsWith(it) }) {
                            candidates += name to zip.readBytes()
                        }
                    }
                    val episodeTag = if (guess.season != null && guess.episode != null) {
                        Regex("(?i)s0?${guess.season}[ ._-]?e0?${guess.episode}(?!\\d)")
                    } else {
                        null
                    }
                    val pick = candidates.firstOrNull { c -> episodeTag?.containsMatchIn(c.first) == true }
                        ?: candidates.firstOrNull { it.first.lowercase().endsWith(".srt") }
                        ?: candidates.firstOrNull()
                    bestName = pick?.first
                    bestData = pick?.second
                }
            } else {
                bestName = "subtitle.srt"
                bestData = bytes
            }
            val data = bestData ?: error("empty")
            val ext = bestName!!.substringAfterLast('.', "srt").lowercase()
            val text = decode(data)
            val dir = File(context.filesDir, "subtitles").apply { mkdirs() }
            val safe = guess.title.replace(Regex("[^\\p{L}\\p{N} ._-]"), "").take(60).ifBlank { "subtitle" }
            val code = subtitle.language.lowercase().substringBefore('_').take(3).ifBlank { "und" }
            val file = File(dir, "$safe.$code.${System.currentTimeMillis() % 100000}.$ext")
            file.writeText(text, Charsets.UTF_8)
            Uri.fromFile(file)
        }
    }

    /** Arabic subtitles are often in Windows-1256; turn anything into proper text. */
    private fun decode(data: ByteArray): String {
        if (data.size >= 3 && data[0] == 0xEF.toByte() && data[1] == 0xBB.toByte() && data[2] == 0xBF.toByte()) {
            return String(data, 3, data.size - 3, Charsets.UTF_8)
        }
        if (data.size >= 2 && data[0] == 0xFF.toByte() && data[1] == 0xFE.toByte()) {
            return String(data, Charsets.UTF_16LE).trimStart('﻿')
        }
        if (data.size >= 2 && data[0] == 0xFE.toByte() && data[1] == 0xFF.toByte()) {
            return String(data, Charsets.UTF_16BE).trimStart('﻿')
        }
        return try {
            Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(data))
                .toString()
        } catch (_: CharacterCodingException) {
            String(data, runCatching { Charset.forName("windows-1256") }.getOrDefault(Charsets.ISO_8859_1))
        }
    }

    private fun httpGet(url: String): ByteArray {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 15_000
        conn.readTimeout = 30_000
        conn.instanceFollowRedirects = true
        conn.setRequestProperty("User-Agent", "BadbodaPlayer/1.0")
        return try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val bytes = stream?.use { it.readBytes() } ?: ByteArray(0)
            if (code !in 200..299 && !url.contains("api.subdl.com")) error("HTTP $code")
            bytes
        } finally {
            conn.disconnect()
        }
    }
}

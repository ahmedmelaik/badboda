package com.melaik.badboda.core.common

import android.content.Context
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import org.json.JSONObject

/** Simple on-device counters: how long you watch videos and listen to music. */
object BadbodaStats {
    private const val PREFS = "badboda_stats"
    private const val KEY_VIDEO = "video_total"
    private const val KEY_MUSIC = "music_total"
    private const val KEY_ARTISTS = "artists"
    private const val KEY_DAYS = "days"
    private const val KEY_SINCE = "since"

    data class Day(val label: String, val videoMs: Long, val musicMs: Long)

    data class Summary(
        val videoTotalMs: Long,
        val musicTotalMs: Long,
        val weekVideoMs: Long,
        val weekMusicMs: Long,
        val topArtists: List<Pair<String, Long>>,
        val days: List<Day>,
        val sinceMillis: Long,
    )

    private val dayFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    @Synchronized
    fun addVideo(context: Context, ms: Long) = add(context, ms, video = true, artist = null)

    @Synchronized
    fun addMusic(context: Context, ms: Long, artist: String?) = add(context, ms, video = false, artist = artist)

    private fun add(context: Context, ms: Long, video: Boolean, artist: String?) {
        if (ms <= 0) return
        val p = prefs(context)
        val e = p.edit()
        if (!p.contains(KEY_SINCE)) e.putLong(KEY_SINCE, System.currentTimeMillis())
        val totalKey = if (video) KEY_VIDEO else KEY_MUSIC
        e.putLong(totalKey, p.getLong(totalKey, 0L) + ms)

        val days = runCatching { JSONObject(p.getString(KEY_DAYS, "{}")!!) }.getOrDefault(JSONObject())
        val today = dayFormat.format(Date())
        val day = days.optJSONObject(today) ?: JSONObject()
        val field = if (video) "v" else "m"
        day.put(field, day.optLong(field, 0L) + ms)
        days.put(today, day)
        // keep about a month
        val names = days.keys().asSequence().toList().sorted()
        names.dropLast(35).forEach { days.remove(it) }
        e.putString(KEY_DAYS, days.toString())

        if (!video && !artist.isNullOrBlank() && !artist.equals("Unknown artist", ignoreCase = true)) {
            val artists = runCatching { JSONObject(p.getString(KEY_ARTISTS, "{}")!!) }.getOrDefault(JSONObject())
            artists.put(artist, artists.optLong(artist, 0L) + ms)
            e.putString(KEY_ARTISTS, artists.toString())
        }
        e.apply()
    }

    fun summary(context: Context): Summary {
        val p = prefs(context)
        val days = runCatching { JSONObject(p.getString(KEY_DAYS, "{}")!!) }.getOrDefault(JSONObject())
        val cal = Calendar.getInstance()
        val labels = SimpleDateFormat("EEE", Locale.getDefault())
        val week = (6 downTo 0).map { back ->
            val c = (cal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -back) }
            val key = dayFormat.format(c.time)
            val d = days.optJSONObject(key)
            Day(labels.format(c.time), d?.optLong("v", 0L) ?: 0L, d?.optLong("m", 0L) ?: 0L)
        }
        val artists = runCatching { JSONObject(p.getString(KEY_ARTISTS, "{}")!!) }.getOrDefault(JSONObject())
        val top = artists.keys().asSequence().map { it to artists.optLong(it) }
            .sortedByDescending { it.second }.take(5).toList()
        return Summary(
            videoTotalMs = p.getLong(KEY_VIDEO, 0L),
            musicTotalMs = p.getLong(KEY_MUSIC, 0L),
            weekVideoMs = week.sumOf { it.videoMs },
            weekMusicMs = week.sumOf { it.musicMs },
            topArtists = top,
            days = week,
            sinceMillis = p.getLong(KEY_SINCE, System.currentTimeMillis()),
        )
    }
}

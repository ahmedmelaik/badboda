package com.melaik.badboda.player

import android.content.Context

/** Remembers where each video was stopped, so it can continue from there. */
object PlaybackMemory {
    private const val PREFS = "playback_memory"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun position(context: Context, key: String): Long = prefs(context).getLong(key, 0L)

    data class Last(val uri: String, val title: String, val progress: Float?)

    /** The last video that was played, for the "continue watching" card. */
    fun last(context: Context): Last? {
        val p = prefs(context)
        val uri = p.getString("#last_uri", null) ?: return null
        val pr = progress(context, uri, 0L)
        if (pr <= 0f) return null
        return Last(uri, p.getString("#last_title", null).orEmpty(), pr)
    }

    fun save(context: Context, key: String, positionMs: Long, durationMs: Long, title: String? = null) {
        val e = prefs(context).edit()
        e.putString("#last_uri", key).putString("#last_title", title ?: key.substringAfterLast('/'))
        // near the end counts as finished: start from the beginning next time
        if (durationMs > 0 && positionMs > durationMs - 3_000) e.remove(key) else e.putLong(key, positionMs)
        e.putLong("$key#d", durationMs).apply()
    }

    /** 0..1 how much of the video was watched (0 if never). */
    fun progress(context: Context, key: String, durationMs: Long): Float {
        val p = prefs(context)
        val d = if (durationMs > 0) durationMs else p.getLong("$key#d", 0L)
        val pos = p.getLong(key, 0L)
        return if (d > 0) pos.toFloat() / d else 0f
    }
}

package com.melaik.badboda.player

import android.content.Context

/** Remembers where each video was stopped, so it can continue from there. */
object PlaybackMemory {
    private const val PREFS = "playback_memory"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun position(context: Context, key: String): Long = prefs(context).getLong(key, 0L)

    fun save(context: Context, key: String, positionMs: Long, durationMs: Long) {
        val e = prefs(context).edit()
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

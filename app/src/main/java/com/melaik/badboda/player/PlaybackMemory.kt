package com.melaik.badboda.player

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Remembers where each video was stopped, so it can continue from there. */
object PlaybackMemory {
    private const val PREFS = "playback_memory"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private val _changes = MutableStateFlow(0)

    /** Goes up every time something is saved, so lists can refresh their progress bars. */
    val changes: StateFlow<Int> = _changes

    fun position(context: Context, key: String): Long = prefs(context).getLong(key, 0L)

    enum class Status { NEW, IN_PROGRESS, WATCHED }

    /** When the video was last played (0 = never). */
    fun lastPlayedAt(context: Context, key: String): Long = prefs(context).getLong("$key#t", 0L)

    fun status(context: Context, key: String): Status {
        val p = prefs(context)
        return when {
            p.getBoolean("$key#w", false) && p.getLong(key, 0L) == 0L -> Status.WATCHED
            p.contains("$key#d") -> Status.IN_PROGRESS
            else -> Status.NEW
        }
    }

    /** The video that was played last inside this folder. */
    fun lastInFolder(context: Context, folderPath: String): String? =
        prefs(context).getString("#folder:$folderPath", null)

    fun saveFolder(context: Context, folderPath: String, key: String) {
        if (folderPath.isBlank()) return
        prefs(context).edit().putString("#folder:$folderPath", key).apply()
        _changes.value++
    }

    data class Last(val uri: String, val title: String, val progress: Float?)

    /** The last video that was played, finished or not. */
    fun lastUri(context: Context): String? = prefs(context).getString("#last_uri", null)

    /** The last video that was played, for the "continue watching" card. */
    fun last(context: Context): Last? {
        val p = prefs(context)
        val uri = p.getString("#last_uri", null) ?: return null
        val pr = progress(context, uri, 0L)
        if (pr <= 0f) return null
        return Last(uri, p.getString("#last_title", null).orEmpty(), pr)
    }

    fun save(
        context: Context,
        key: String,
        positionMs: Long,
        durationMs: Long,
        title: String? = null,
        asLastPlayed: Boolean = true,
    ) {
        val e = prefs(context).edit()
        if (asLastPlayed) e.putLong("$key#t", System.currentTimeMillis())
        if (asLastPlayed) e.putString("#last_uri", key).putString("#last_title", title ?: key.substringAfterLast('/'))
        // near the end counts as finished: start from the beginning next time
        if (durationMs > 0 && positionMs > durationMs - 3_000) {
            e.remove(key).putBoolean("$key#w", true)
        } else {
            e.putLong(key, positionMs)
            if (durationMs > 0 && positionMs > durationMs * 0.9) e.putBoolean("$key#w", true)
        }
        e.putLong("$key#d", durationMs).apply()
        _changes.value++
    }

    /** 0..1 how much of the video was watched (0 if never). */
    fun progress(context: Context, key: String, durationMs: Long): Float {
        val p = prefs(context)
        val d = if (durationMs > 0) durationMs else p.getLong("$key#d", 0L)
        val pos = p.getLong(key, 0L)
        return if (d > 0) pos.toFloat() / d else 0f
    }
}

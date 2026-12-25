package com.melaik.badboda.library

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Remembers when each folder was last opened, to count the videos added to it since then. */
object FolderSeen {
    private const val PREFS = "folder_seen"
    private val _changes = MutableStateFlow(0)
    val changes: StateFlow<Int> = _changes

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** The first time the app looked: videos before this don't count as new. */
    private fun baseline(context: Context): Long {
        val p = prefs(context)
        val b = p.getLong("#baseline", 0L)
        if (b > 0) return b
        val now = System.currentTimeMillis() / 1000
        p.edit().putLong("#baseline", now).apply()
        return now
    }

    /** New videos in [folder] (and the folders inside it). */
    fun newCount(context: Context, folder: String, videos: List<Video>, exact: Boolean = false): Int {
        val p = prefs(context)
        val base = baseline(context)
        return videos.count { v ->
            val seen = p.getLong(v.folderPath, base)
            v.dateAdded > seen && (v.folderPath == folder || (!exact && v.folderPath.startsWith("$folder/")))
        }
    }

    /** New videos per folder, counted in one pass over all videos. */
    fun newCounts(context: Context, videos: List<Video>): Map<String, Int> {
        val p = prefs(context)
        val base = baseline(context)
        val seen = HashMap<String, Long>()
        val counts = HashMap<String, Int>()
        for (v in videos) {
            val since = seen.getOrPut(v.folderPath) { p.getLong(v.folderPath, base) }
            if (v.dateAdded > since) counts[v.folderPath] = (counts[v.folderPath] ?: 0) + 1
        }
        return counts
    }

    /** [folder]'s new videos from [counts] (with the folders inside it unless [exact]). */
    fun countIn(counts: Map<String, Int>, folder: String, exact: Boolean): Int =
        if (exact) counts[folder] ?: 0
        else counts.entries.sumOf { (k, n) -> if (k == folder || k.startsWith("$folder/")) n else 0 }

    fun markSeen(context: Context, folder: String) {
        prefs(context).edit().putLong(folder, System.currentTimeMillis() / 1000).apply()
        _changes.value++
    }
}

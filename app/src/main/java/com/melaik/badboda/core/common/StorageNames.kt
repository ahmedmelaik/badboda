package com.melaik.badboda.core.common

import android.content.Context
import android.os.Environment
import com.melaik.badboda.R

/** Friendly names for the top of each storage ("0" is really the phone's internal storage). */
object StorageNames {
    private var internal = "Internal storage"
    private var sdCard = "SD card"

    fun init(context: Context) {
        internal = context.getString(R.string.storage_internal)
        sdCard = context.getString(R.string.storage_sd)
    }

    private val internalRoot: String
        get() = runCatching { Environment.getExternalStorageDirectory().absolutePath }.getOrDefault("/storage/emulated/0").trimEnd('/')

    /** The top folder of a storage: internal storage or an SD card. */
    fun isStorageRoot(path: String): Boolean {
        val p = path.trimEnd('/')
        return p == internalRoot || Regex("^/storage/emulated/\\d+$").matches(p) ||
            Regex("^/storage/[A-Za-z0-9-]+$").matches(p) && !p.endsWith("/emulated")
    }

    /** Name to show for a folder. */
    fun label(path: String, fallback: String = path.trimEnd('/').substringAfterLast('/')): String {
        val p = path.trimEnd('/')
        return when {
            p == internalRoot || Regex("^/storage/emulated/\\d+$").matches(p) -> internal
            Regex("^/storage/[A-Za-z0-9-]+$").matches(p) && !p.endsWith("/emulated") -> sdCard
            else -> fallback.ifBlank { "/" }
        }
    }

    /**
     * True if [folder] is hidden by the excluded list. Excluding a folder hides its subfolders
     * too, except for a whole storage: then only the files right at its top are hidden.
     */
    fun excludedBy(excluded: Collection<String>, folder: String): Boolean = excluded.any { ex ->
        folder == ex || (!isStorageRoot(ex) && folder.startsWith("$ex/"))
    }
}

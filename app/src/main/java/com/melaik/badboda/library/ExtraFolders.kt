package com.melaik.badboda.library

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Folders the user picked so videos Android doesn't list as media show up too
 * (RMVB/RM, DivX, VOB…: the phone's media index files them as "documents", so a normal
 * media permission can't see them). The VLC engine plays them.
 */
object ExtraFolders {
    val extensions = setOf("rmvb", "rm", "divx", "xvid", "f4v", "amv", "vob", "dat", "mxf", "nut", "dv", "asf", "wmv")
    @Volatile private var cache: Pair<Long, List<Video>>? = null

    fun folders(context: Context): List<Uri> =
        context.contentResolver.persistedUriPermissions
            .filter { it.isReadPermission && runCatching { DocumentsContract.isTreeUri(it.uri) }.getOrDefault(false) }
            .map { it.uri }
            // folders granted only for saving lyrics files aren't video folders
            .filterNot { it in com.melaik.badboda.feature.music.LyricsFiles.trees(context) }

    fun add(context: Context, tree: Uri) {
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                tree,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
            )
        }
        forget()
    }

    fun remove(context: Context, tree: Uri) {
        runCatching {
            context.contentResolver.releasePersistableUriPermission(tree, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        forget()
    }

    fun forget() {
        cache = null
        VideoLibrary.invalidate()
    }

    /** Drops the kept list only (the library is already reloading). */
    fun dropCache() {
        cache = null
    }

    /** "primary:Movies/Old" → "/storage/emulated/0/Movies/Old", so they join the same folders as the rest. */
    fun pathOf(documentId: String): String {
        val volume = documentId.substringBefore(':')
        val rel = documentId.substringAfter(':', "")
        val root = if (volume == "primary") "/storage/emulated/0" else "/storage/$volume"
        return if (rel.isEmpty()) root else "$root/$rel"
    }

    /** A readable name for a picked folder. */
    fun label(tree: Uri): String =
        runCatching { pathOf(DocumentsContract.getTreeDocumentId(tree)).removePrefix("/storage/emulated/0/").ifBlank { "/" } }
            .getOrDefault(tree.toString())

    suspend fun scan(context: Context): List<Video> = withContext(Dispatchers.IO) {
        cache?.let { (time, list) -> if (System.currentTimeMillis() - time < RESCAN_MS) return@withContext list }
        val found = mutableListOf<Video>()
        for (tree in folders(context)) {
            runCatching { walk(context, tree, DocumentsContract.getTreeDocumentId(tree), 0, found) }
        }
        val list = found.distinctBy { it.path }
        cache = System.currentTimeMillis() to list
        list
    }

    private fun walk(context: Context, tree: Uri, parentId: String, depth: Int, out: MutableList<Video>) {
        if (depth > 10 || out.size > 3000) return
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parentId)
        val cols = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED,
        )
        val dirs = mutableListOf<String>()
        context.contentResolver.query(children, cols, null, null, null)?.use { c ->
            while (c.moveToNext()) {
                val id = c.getString(0) ?: continue
                val name = c.getString(1) ?: continue
                val mime = c.getString(2)
                if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                    if (!name.startsWith(".")) dirs += id
                    continue
                }
                val ext = name.substringAfterLast('.', "").lowercase()
                if (ext !in extensions) continue
                val path = pathOf(id)
                out += Video(
                    id = -(path.hashCode().toLong().let { if (it < 0) -it else it } + 1),
                    uri = DocumentsContract.buildDocumentUriUsingTree(tree, id),
                    title = name.substringBeforeLast('.'),
                    path = path,
                    folderPath = path.substringBeforeLast('/'),
                    durationMs = 0L,
                    sizeBytes = c.getLong(3),
                    height = 0,
                    dateAdded = c.getLong(4) / 1000,
                    width = 0,
                    fileName = name,
                )
            }
        }
        for (d in dirs) walk(context, tree, d, depth + 1, out)
    }
}

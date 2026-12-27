package com.melaik.badboda.feature.music

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * Lyrics as ".lrc" files beside the songs ("My Song.mp3" → "My Song.lrc"), the way other players
 * and car stereos read them. Android only lets an app write plain files into Download/Documents by
 * itself; for Music and other folders the user grants the folder once in Music settings.
 */
object LyricsFiles {
    private const val PREFS = "lyrics_files"
    private val failed = ConcurrentHashMap.newKeySet<Long>()

    private fun baseName(song: Song): String? =
        song.filePath.takeIf { it.isNotBlank() }?.substringAfterLast('/')?.substringBeforeLast('.')

    fun sidecar(song: Song): File? = song.filePath.takeIf { it.isNotBlank() }?.let { File(it.substringBeforeLast('.') + ".lrc") }

    /** Lyrics already saved next to the song (from this app or anywhere else). */
    fun read(song: Song): SongLyrics? = runCatching {
        val f = sidecar(song)?.takeIf { it.canRead() && it.length() > 0 } ?: return null
        val text = f.readText()
        if (Regex("""\[\d{1,2}:\d{2}""").containsMatchIn(text)) SongLyrics(synced = text) else SongLyrics(plain = text)
    }.getOrNull()

    /** Writes the song's .lrc if it isn't there yet. Quiet when the folder can't be written. */
    fun save(context: Context, song: Song, lyrics: SongLyrics) {
        if (song.id in failed) return
        val f = sidecar(song) ?: return
        if (f.exists()) return
        val text = lyrics.synced?.takeIf { it.isNotBlank() } ?: lyrics.plain ?: return
        val ok = runCatching { f.writeText(text); true }.getOrDefault(false) || writeThroughTree(context, song, text)
        if (!ok) failed += song.id
    }

    // ---- folders granted for writing (Music settings) ----

    fun trees(context: Context): List<Uri> =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getStringSet("trees", emptySet()).orEmpty().map(Uri::parse)

    fun addTree(context: Context, tree: Uri) {
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                tree, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
            )
        }
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        p.edit().putStringSet("trees", trees(context).map { it.toString() }.toSet() + tree.toString()).apply()
        failed.clear()
    }

    fun removeTree(context: Context, tree: Uri) {
        runCatching {
            context.contentResolver.releasePersistableUriPermission(
                tree, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
            )
        }
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        p.edit().putStringSet("trees", trees(context).map { it.toString() }.toSet() - tree.toString()).apply()
    }

    /** "primary:Music/Pop" → "/storage/emulated/0/Music/Pop". */
    fun pathOf(tree: Uri): String = runCatching {
        val id = DocumentsContract.getTreeDocumentId(tree)
        val volume = id.substringBefore(':')
        val rel = id.substringAfter(':', "")
        val root = if (volume == "primary") "/storage/emulated/0" else "/storage/$volume"
        if (rel.isEmpty()) root else "$root/$rel"
    }.getOrDefault("")

    private fun writeThroughTree(context: Context, song: Song, text: String): Boolean = runCatching {
        val folder = song.filePath.substringBeforeLast('/')
        val tree = trees(context).firstOrNull { t -> pathOf(t).let { it.isNotEmpty() && (folder == it || folder.startsWith("$it/")) } }
            ?: return false
        val treeId = DocumentsContract.getTreeDocumentId(tree)
        val rel = folder.removePrefix(pathOf(tree)).trim('/')
        val folderDocId = if (rel.isEmpty()) treeId else treeId.trimEnd('/') + (if (treeId.endsWith(":")) "" else "/") + rel
        val folderDoc = DocumentsContract.buildDocumentUriUsingTree(tree, folderDocId)
        val name = (baseName(song) ?: return false) + ".lrc"
        val doc = DocumentsContract.createDocument(context.contentResolver, folderDoc, "application/octet-stream", name) ?: return false
        context.contentResolver.openOutputStream(doc, "wt")?.use { it.write(text.toByteArray()) } ?: return false
        true
    }.getOrDefault(false)
}

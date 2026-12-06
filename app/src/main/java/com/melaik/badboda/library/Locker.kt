package com.melaik.badboda.library

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * Locker: videos moved into the app's own private folder, so other apps and the gallery
 * can't see them, and opened only with a PIN. Unhiding puts them back in their old folder.
 */
object Locker {
    private const val PREFS = "locker"

    data class Item(
        val id: String,
        val title: String,
        val fileName: String,
        val originalFolder: String,
        val file: String,
        val durationMs: Long,
        val sizeBytes: Long,
        val width: Int,
        val height: Int,
        val hiddenAt: Long,
    ) {
        fun toVideo(): Video = Video(
            id = id.hashCode().toLong(),
            uri = Uri.fromFile(File(file)),
            title = title,
            path = file,
            folderPath = originalFolder,
            durationMs = durationMs,
            sizeBytes = sizeBytes,
            height = height,
            dateAdded = hiddenAt / 1000,
            width = width,
            fileName = fileName,
        )
    }

    private val _changes = MutableStateFlow(0)
    val changes: StateFlow<Int> = _changes

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun dir(context: Context): File =
        File(context.getExternalFilesDir(null) ?: context.filesDir, "locker").apply {
            mkdirs()
            File(this, ".nomedia").takeIf { !it.exists() }?.createNewFile()
        }

    // ---- PIN ----

    fun hasPin(context: Context): Boolean = prefs(context).contains("pin")

    private fun hash(pin: String, salt: String): String =
        MessageDigest.getInstance("SHA-256").digest((salt + pin).toByteArray())
            .joinToString("") { "%02x".format(it) }

    fun setPin(context: Context, pin: String) {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }
        prefs(context).edit().putString("salt", salt).putString("pin", hash(pin, salt)).apply()
    }

    fun checkPin(context: Context, pin: String): Boolean {
        val p = prefs(context)
        val salt = p.getString("salt", null) ?: return false
        return p.getString("pin", null) == hash(pin, salt)
    }

    // ---- items ----

    fun items(context: Context): List<Item> {
        val raw = prefs(context).getString("items", null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            List(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                Item(
                    id = o.getString("id"),
                    title = o.getString("title"),
                    fileName = o.getString("fileName"),
                    originalFolder = o.getString("folder"),
                    file = o.getString("file"),
                    durationMs = o.optLong("duration"),
                    sizeBytes = o.optLong("size"),
                    width = o.optInt("w"),
                    height = o.optInt("h"),
                    hiddenAt = o.optLong("at"),
                )
            }.filter { File(it.file).exists() }
        }.getOrDefault(emptyList())
    }

    private fun save(context: Context, list: List<Item>) {
        val arr = JSONArray()
        list.forEach { i ->
            arr.put(
                JSONObject()
                    .put("id", i.id).put("title", i.title).put("fileName", i.fileName)
                    .put("folder", i.originalFolder).put("file", i.file)
                    .put("duration", i.durationMs).put("size", i.sizeBytes)
                    .put("w", i.width).put("h", i.height).put("at", i.hiddenAt),
            )
        }
        prefs(context).edit().putString("items", arr.toString()).apply()
        _changes.value++
    }

    /**
     * Copies the videos into the Locker. Returns the videos that were copied; their originals
     * still have to be deleted (see [VideoFileOps.deleteRequest]), or call [undo] if that fails.
     */
    suspend fun hide(context: Context, videos: List<Video>, onProgress: (Float) -> Unit): List<Video> =
        withContext(Dispatchers.IO) {
            val target = dir(context)
            val total = videos.sumOf { it.sizeBytes }.coerceAtLeast(1L)
            var copiedBytes = 0L
            val done = mutableListOf<Video>()
            val added = mutableListOf<Item>()
            for (v in videos) {
                val id = java.util.UUID.randomUUID().toString()
                val ext = v.fileName.substringAfterLast('.', "mp4")
                val file = File(target, "$id.$ext")
                val ok = runCatching {
                    context.contentResolver.openInputStream(v.uri)!!.use { input ->
                        file.outputStream().use { out ->
                            val buf = ByteArray(1 shl 16)
                            while (true) {
                                val n = input.read(buf)
                                if (n < 0) break
                                out.write(buf, 0, n)
                                copiedBytes += n
                                onProgress((copiedBytes.toFloat() / total).coerceAtMost(1f))
                            }
                        }
                    }
                }.isSuccess
                if (ok) {
                    done += v
                    added += Item(
                        id = id,
                        title = v.title,
                        fileName = v.fileName.ifBlank { "${v.title}.$ext" },
                        originalFolder = v.folderPath,
                        file = file.absolutePath,
                        durationMs = v.durationMs,
                        sizeBytes = v.sizeBytes,
                        width = v.width,
                        height = v.height,
                        hiddenAt = System.currentTimeMillis(),
                    )
                } else {
                    file.delete()
                }
            }
            save(context, items(context) + added)
            done
        }

    /** The originals could not be deleted: forget the copies made by [hide]. */
    suspend fun undo(context: Context, videos: List<Video>) = withContext(Dispatchers.IO) {
        val folders = videos.map { it.folderPath to it.fileName }.toSet()
        val all = items(context)
        val (drop, keep) = all.partition { (it.originalFolder to it.fileName) in folders }
        drop.forEach { File(it.file).delete() }
        save(context, keep)
    }

    /** Puts the videos back in their old folders (or Movies/Badboda if that's not possible). */
    @Suppress("DEPRECATION")
    suspend fun unhide(context: Context, list: List<Item>, onProgress: (Float) -> Unit): Int = withContext(Dispatchers.IO) {
        val root = Environment.getExternalStorageDirectory().absolutePath.trimEnd('/') + "/"
        var restored = 0
        val gone = mutableSetOf<String>()
        list.forEachIndexed { index, item ->
            val src = File(item.file)
            val ok = runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val rel = item.originalFolder.takeIf { it.startsWith(root) }?.removePrefix(root)?.trimEnd('/')?.plus("/")
                    val collection = MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                    fun insert(path: String): Uri? = runCatching {
                        context.contentResolver.insert(
                            collection,
                            ContentValues().apply {
                                put(MediaStore.MediaColumns.DISPLAY_NAME, item.fileName)
                                put(MediaStore.MediaColumns.RELATIVE_PATH, path)
                                put(MediaStore.MediaColumns.IS_PENDING, 1)
                            },
                        )
                    }.getOrNull()
                    val uri = rel?.let { insert(it) } ?: insert(Environment.DIRECTORY_MOVIES + "/Badboda/")
                        ?: error("no place")
                    context.contentResolver.openOutputStream(uri)!!.use { out -> src.inputStream().use { it.copyTo(out) } }
                    context.contentResolver.update(
                        uri,
                        ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) },
                        null,
                        null,
                    )
                } else {
                    val folder = File(item.originalFolder).apply { mkdirs() }
                    var dest = File(folder, item.fileName)
                    var n = 1
                    while (dest.exists()) dest = File(folder, item.fileName.substringBeforeLast('.') + " (${n++})." + item.fileName.substringAfterLast('.'))
                    src.copyTo(dest)
                    MediaScannerConnection.scanFile(context, arrayOf(dest.absolutePath), null, null)
                }
            }.isSuccess
            if (ok) {
                src.delete()
                gone += item.id
                restored++
            }
            onProgress((index + 1f) / list.size)
        }
        save(context, items(context).filterNot { it.id in gone })
        restored
    }
}

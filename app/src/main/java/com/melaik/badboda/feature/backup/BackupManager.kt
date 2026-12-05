package com.melaik.badboda.feature.backup

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import com.melaik.badboda.feature.music.BookBookmark
import com.melaik.badboda.feature.music.MusicLibrary
import com.melaik.badboda.feature.music.MusicPlaylist
import com.melaik.badboda.feature.music.MusicStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement

/** One stored value from the music settings file. */
@Serializable
data class StoredValue(
    val type: String,
    val text: String? = null,
    val set: List<String>? = null,
)

@Serializable
data class VideoPlaylistBackup(
    val name: String,
    val type: String,
    val source: String? = null,
    /** Real file paths when known (so they can be found on a new phone), else the original link. */
    val items: List<String> = emptyList(),
)

@Serializable
data class BadbodaBackup(
    val app: String = "badboda",
    val version: Int = 1,
    val createdAt: Long = System.currentTimeMillis(),
    /** App settings (theme, layout...), stored like the music data. */
    val settings: Map<String, StoredValue> = emptyMap(),
    val music: Map<String, StoredValue> = emptyMap(),
    /** Song id on the old phone → its file path, so ids can be matched again. */
    val songPaths: Map<String, String> = emptyMap(),
    val videoPlaylists: List<VideoPlaylistBackup> = emptyList(),
)

data class RestoreResult(val playlists: Int, val favorites: Int)

/** Saves and restores playlists, favorites, audiobooks and the theme in one file. */
object BackupManager {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
    }

    private fun dump(context: Context, name: String): Map<String, StoredValue> =
        context.getSharedPreferences(name, Context.MODE_PRIVATE).all.mapNotNull { (key, value) ->
            val stored = when (value) {
                is String -> StoredValue("s", text = value)
                is Boolean -> StoredValue("b", text = value.toString())
                is Int -> StoredValue("i", text = value.toString())
                is Long -> StoredValue("l", text = value.toString())
                is Float -> StoredValue("f", text = value.toString())
                is Set<*> -> StoredValue("set", set = value.map { it.toString() })
                else -> null
            }
            stored?.let { key to it }
        }.toMap()

    suspend fun save(context: Context, target: Uri) = withContext(Dispatchers.IO) {
        MusicStore.init(context)
        val prefs = context.getSharedPreferences(MusicStore.PREFS_NAME, Context.MODE_PRIVATE)
        val music = prefs.all.mapNotNull { (key, value) ->
            val stored = when (value) {
                is String -> StoredValue("s", text = value)
                is Boolean -> StoredValue("b", text = value.toString())
                is Int -> StoredValue("i", text = value.toString())
                is Long -> StoredValue("l", text = value.toString())
                is Float -> StoredValue("f", text = value.toString())
                is Set<*> -> StoredValue("set", set = value.map { it.toString() })
                else -> null
            }
            stored?.let { key to it }
        }.toMap()

        val songPaths = MusicLibrary.loadSongs(context, forceRefresh = true)
            .filter { it.filePath.isNotBlank() }
            .associate { it.id.toString() to it.filePath }
            .filterKeys { id -> referencedSongIds(music).contains(id) }

        val backup = BadbodaBackup(
            settings = dump(context, com.melaik.badboda.settings.AppSettings.PREFS),
            music = music,
            songPaths = songPaths,
        )
        context.contentResolver.openOutputStream(target, "wt")!!.use {
            it.write(json.encodeToString(BadbodaBackup.serializer(), backup).toByteArray())
        }
    }

    /** Returns null when the file isn't a Badboda backup. */
    suspend fun restore(context: Context, source: Uri): RestoreResult? = withContext(Dispatchers.IO) {
        val text = runCatching {
            context.contentResolver.openInputStream(source)!!.use { it.readBytes().decodeToString() }
        }.getOrNull() ?: return@withContext null
        val backup = runCatching { json.decodeFromString(BadbodaBackup.serializer(), text) }.getOrNull()
            ?.takeIf { it.app == "badboda" } ?: return@withContext null

        // songs on this phone, matched by full path first, then by file name
        val songs = MusicLibrary.loadSongs(context, forceRefresh = true)
        val byPath = songs.filter { it.filePath.isNotBlank() }.associateBy({ it.filePath }, { it.id })
        val byName = songs.filter { it.filePath.isNotBlank() }
            .groupBy { it.filePath.substringAfterLast('/') }
            .mapValues { it.value.first().id }
        fun mapId(oldId: String): String {
            val path = backup.songPaths[oldId] ?: return oldId
            val id = byPath[path] ?: byName[path.substringAfterLast('/')] ?: return oldId
            return id.toString()
        }

        val editor = context.getSharedPreferences(MusicStore.PREFS_NAME, Context.MODE_PRIVATE).edit()
        var favorites = 0
        var musicPlaylists = 0
        backup.music.forEach { (key, value) ->
            when {
                key == "favorites" && value.set != null -> {
                    val ids = value.set.map(::mapId).toSet()
                    favorites = ids.size
                    editor.putStringSet(key, ids)
                }
                key == "playlists" && value.text != null -> {
                    val lists = runCatching {
                        json.decodeFromString<List<MusicPlaylist>>(value.text)
                    }.getOrDefault(emptyList()).map { list ->
                        list.copy(songIds = list.songIds.map { mapId(it.toString()).toLong() })
                    }
                    musicPlaylists = lists.size
                    editor.putString(key, json.encodeToString(lists))
                }
                key == "book_bookmarks" && value.text != null -> {
                    val map = runCatching {
                        json.decodeFromString<Map<String, List<BookBookmark>>>(value.text)
                    }.getOrDefault(emptyMap()).mapValues { (_, marks) ->
                        marks.map { it.copy(songId = mapId(it.songId.toString()).toLong()) }
                    }
                    editor.putString(key, json.encodeToString(map))
                }
                (key == "play_counts" || key == "last_played") && value.text != null -> {
                    val map = runCatching {
                        json.decodeFromString<Map<String, Long>>(value.text)
                    }.getOrDefault(emptyMap()).mapKeys { mapId(it.key) }
                    editor.putString(key, json.encodeToString(map))
                }
                key.startsWith("book_progress_") && value.text != null -> {
                    val id = value.text.substringBefore(':')
                    editor.putString(key, mapId(id) + ":" + value.text.substringAfter(':', "0"))
                }
                else -> when (value.type) {
                    "s" -> editor.putString(key, value.text)
                    "b" -> editor.putBoolean(key, value.text.toBoolean())
                    "i" -> value.text?.toIntOrNull()?.let { editor.putInt(key, it) }
                    "l" -> value.text?.toLongOrNull()?.let { editor.putLong(key, it) }
                    "f" -> value.text?.toFloatOrNull()?.let { editor.putFloat(key, it) }
                    "set" -> editor.putStringSet(key, value.set.orEmpty().toSet())
                    else -> Unit
                }
            }
        }
        editor.commit()
        withContext(Dispatchers.Main) { MusicStore.reload(context) }

        // app settings (theme, layout...); the welcome pages are not shown again
        val se = context.getSharedPreferences(com.melaik.badboda.settings.AppSettings.PREFS, Context.MODE_PRIVATE).edit()
        backup.settings.forEach { (key, value) ->
            when (value.type) {
                "s" -> se.putString(key, value.text)
                "b" -> se.putBoolean(key, value.text.toBoolean())
                "i" -> value.text?.toIntOrNull()?.let { se.putInt(key, it) }
                "l" -> value.text?.toLongOrNull()?.let { se.putLong(key, it) }
                "f" -> value.text?.toFloatOrNull()?.let { se.putFloat(key, it) }
                "set" -> se.putStringSet(key, value.set.orEmpty().toSet())
                else -> Unit
            }
        }
        se.putBoolean("onboarding_done", true).commit()
        withContext(Dispatchers.Main) { com.melaik.badboda.settings.AppSettings.reload() }
        RestoreResult(playlists = musicPlaylists, favorites = favorites)
    }

    private fun referencedSongIds(music: Map<String, StoredValue>): Set<String> = buildSet {
        music["favorites"]?.set?.let(::addAll)
        music["playlists"]?.text?.let { raw ->
            runCatching { json.decodeFromString<List<MusicPlaylist>>(raw) }.getOrNull()
                ?.forEach { list -> list.songIds.forEach { add(it.toString()) } }
        }
        music["book_bookmarks"]?.text?.let { raw ->
            runCatching { json.decodeFromString<Map<String, List<BookBookmark>>>(raw) }.getOrNull()
                ?.values?.flatten()?.forEach { add(it.songId.toString()) }
        }
        listOf("play_counts", "last_played").forEach { k ->
            music[k]?.text?.let { raw ->
                runCatching { json.decodeFromString<Map<String, Long>>(raw) }.getOrNull()?.keys?.let(::addAll)
            }
        }
        music.filterKeys { it.startsWith("book_progress_") }.values.forEach { v ->
            v.text?.substringBefore(':')?.let(::add)
        }
    }





    // ---- weekly automatic backup ----
    private const val AUTO_PREFS = "badboda_auto_backup"
    private const val WEEK_MS = 7L * 24 * 60 * 60 * 1000

    fun autoFolder(context: Context): Uri? =
        context.getSharedPreferences(AUTO_PREFS, Context.MODE_PRIVATE).getString("tree", null)?.let(Uri::parse)

    fun lastAutoBackup(context: Context): Long =
        context.getSharedPreferences(AUTO_PREFS, Context.MODE_PRIVATE).getLong("last", 0L)

    fun setAutoFolder(context: Context, tree: Uri?) {
        val prefs = context.getSharedPreferences(AUTO_PREFS, Context.MODE_PRIVATE)
        autoFolder(context)?.let { old ->
            if (old != tree) {
                runCatching {
                    context.contentResolver.releasePersistableUriPermission(
                        old,
                        android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or
                            android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                    )
                }
            }
        }
        if (tree != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    tree,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or
                        android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
            }
            prefs.edit().putString("tree", tree.toString()).putLong("last", 0L).apply()
        } else {
            prefs.edit().remove("tree").apply()
        }
    }

    /** Saves a backup into the chosen folder if the last one is a week old. */
    suspend fun autoBackupIfDue(context: Context, force: Boolean = false): Boolean {
        val tree = autoFolder(context) ?: return false
        if (!force && System.currentTimeMillis() - lastAutoBackup(context) < WEEK_MS) return false
        return withContext(Dispatchers.IO) {
            runCatching {
                val parent = android.provider.DocumentsContract.buildDocumentUriUsingTree(
                    tree,
                    android.provider.DocumentsContract.getTreeDocumentId(tree),
                )
                val stamp = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
                val doc = android.provider.DocumentsContract.createDocument(
                    context.contentResolver,
                    parent,
                    "application/json",
                    "badboda-backup-$stamp.json",
                ) ?: error("cannot create file")
                save(context, doc)
                context.getSharedPreferences(AUTO_PREFS, Context.MODE_PRIVATE).edit()
                    .putLong("last", System.currentTimeMillis()).apply()
                true
            }.getOrDefault(false)
        }
    }


}

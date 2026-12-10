package com.melaik.badboda.feature.music

import android.content.Context
import android.content.SharedPreferences
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class BookBookmark(
    val songId: Long,
    val positionMs: Long,
    val label: String = "",
    val createdAt: Long = System.currentTimeMillis(),
)

@Serializable
data class MusicPlaylist(
    val id: String,
    val name: String,
    val songIds: List<Long> = emptyList(),
)

/** Favorites and user playlists for the Music tab, saved on the device. */
object MusicStore {
    private const val PREFS = "badboda_music"
    private const val KEY_FAVORITES = "favorites"
    private const val KEY_PLAYLISTS = "playlists"
    private const val KEY_EXCLUDED = "excluded_folders"
    private const val KEY_AUDIOBOOKS = "audiobook_folders"
    private const val KEY_BOOK_PROGRESS = "book_progress_"

    private val json = Json { ignoreUnknownKeys = true }
    private var prefs: SharedPreferences? = null

    private val favoritesState = MutableStateFlow<Set<Long>>(emptySet())
    val favorites: StateFlow<Set<Long>> = favoritesState.asStateFlow()

    private val playlistsState = MutableStateFlow<List<MusicPlaylist>>(emptyList())
    val playlists: StateFlow<List<MusicPlaylist>> = playlistsState.asStateFlow()

    private val excludedState = MutableStateFlow<Set<String>>(emptySet())

    /** Folders whose songs are hidden from the Music tab. */
    val excludedFolders: StateFlow<Set<String>> = excludedState.asStateFlow()

    fun isExcluded(folderPath: String): Boolean =
        com.melaik.badboda.core.common.StorageNames.excludedBy(excludedState.value, folderPath)

    fun setFolderExcluded(folderPath: String, excluded: Boolean) {
        val updated = excludedState.value.toMutableSet().apply {
            if (excluded) add(folderPath) else remove(folderPath)
        }
        excludedState.value = updated
        prefs?.edit()?.putStringSet(KEY_EXCLUDED, updated)?.apply()
    }

    private val audiobookState = MutableStateFlow<Set<String>>(emptySet())

    /** Folders treated as audiobooks: shown under Audiobooks, hidden from songs. */
    val audiobookFolders: StateFlow<Set<String>> = audiobookState.asStateFlow()

    fun isAudiobookFolder(folderPath: String): Boolean =
        com.melaik.badboda.core.common.StorageNames.excludedBy(audiobookState.value, folderPath)

    fun setAudiobookFolder(folderPath: String, isBook: Boolean) {
        val updated = audiobookState.value.toMutableSet().apply {
            if (isBook) add(folderPath) else remove(folderPath)
        }
        audiobookState.value = updated
        prefs?.edit()?.putStringSet(KEY_AUDIOBOOKS, updated)?.apply()
    }

    /** Where the listener stopped in a book: (songId, positionMs). */
    fun bookProgress(folderPath: String): Pair<Long, Long>? {
        val raw = prefs?.getString(KEY_BOOK_PROGRESS + folderPath, null) ?: return null
        val parts = raw.split(':')
        val id = parts.getOrNull(0)?.toLongOrNull() ?: return null
        val pos = parts.getOrNull(1)?.toLongOrNull() ?: 0L
        return id to pos
    }

    fun saveBookProgress(folderPath: String, songId: Long, positionMs: Long) {
        prefs?.edit()?.putString(KEY_BOOK_PROGRESS + folderPath, "$songId:$positionMs")?.apply()
    }

    private val visualizerState = MutableStateFlow(VisualizerStyle.BARS)

    /** Look of the visualizer around the cover in Now Playing. */
    val visualizerStyle: StateFlow<VisualizerStyle> = visualizerState.asStateFlow()

    fun setVisualizerStyle(style: VisualizerStyle) {
        visualizerState.value = style
        prefs?.edit()?.putString("visualizer_style", style.name)?.apply()
    }

    fun nextVisualizerStyle() {
        val all = VisualizerStyle.entries
        setVisualizerStyle(all[(visualizerState.value.ordinal + 1) % all.size])
    }

    // ---- playback speed ----
    private val speedState = MutableStateFlow(1f)
    val playbackSpeed: StateFlow<Float> = speedState.asStateFlow()

    fun setPlaybackSpeed(speed: Float) {
        speedState.value = speed
        prefs?.edit()?.putFloat("playback_speed", speed)?.apply()
    }

    // ---- equalizer ----
    private val eqEnabledState = MutableStateFlow(true)
    val eqEnabled: StateFlow<Boolean> = eqEnabledState.asStateFlow()
    private val eqPresetState = MutableStateFlow(EqPreset.FLAT)
    val eqPreset: StateFlow<EqPreset> = eqPresetState.asStateFlow()
    private val eqCustomState = MutableStateFlow(FloatArray(5))
    val eqCustom: StateFlow<FloatArray> = eqCustomState.asStateFlow()

    fun setEqEnabled(enabled: Boolean) {
        eqEnabledState.value = enabled
        prefs?.edit()?.putBoolean("eq_enabled", enabled)?.apply()
    }

    fun setEqPreset(preset: EqPreset) {
        eqPresetState.value = preset
        if (preset != EqPreset.CUSTOM) eqCustomState.value = preset.gainsDb.copyOf()
        prefs?.edit()?.putString("eq_preset", preset.name)?.apply()
        saveCustom()
    }

    fun setEqBand(index: Int, db: Float) {
        eqCustomState.value = eqCustomState.value.copyOf().also { it[index] = db }
        eqPresetState.value = EqPreset.CUSTOM
        prefs?.edit()?.putString("eq_preset", EqPreset.CUSTOM.name)?.apply()
        saveCustom()
    }

    private fun saveCustom() {
        prefs?.edit()?.putString("eq_custom", eqCustomState.value.joinToString(","))?.apply()
    }

    // ---- audiobook bookmarks ----
    private val bookmarksState = MutableStateFlow<Map<String, List<BookBookmark>>>(emptyMap())
    val bookmarks: StateFlow<Map<String, List<BookBookmark>>> = bookmarksState.asStateFlow()

    fun addBookmark(folder: String, bookmark: BookBookmark) {
        val updated = bookmarksState.value.toMutableMap()
        updated[folder] = (updated[folder].orEmpty() + bookmark)
        saveBookmarks(updated)
    }

    fun removeBookmark(folder: String, bookmark: BookBookmark) {
        val updated = bookmarksState.value.toMutableMap()
        updated[folder] = updated[folder].orEmpty() - bookmark
        saveBookmarks(updated)
    }

    private fun saveBookmarks(map: Map<String, List<BookBookmark>>) {
        bookmarksState.value = map
        prefs?.edit()?.putString("book_bookmarks", json.encodeToString(map))?.apply()
    }

    /** Whether we already asked for the microphone permission (for the visualizer). */
    var micPermissionAsked: Boolean
        get() = prefs?.getBoolean("mic_asked", false) ?: false
        set(value) {
            prefs?.edit()?.putBoolean("mic_asked", value)?.apply()
        }

    /** Name of the file where music data is kept (used by backup). */
    const val PREFS_NAME = PREFS

    /** Reads everything again from disk, e.g. after restoring a backup. */
    fun reload(context: Context) {
        prefs = null
        init(context)
    }

    fun init(context: Context) {
        if (prefs != null) return
        val p = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs = p
        favoritesState.value = p.getStringSet(KEY_FAVORITES, emptySet())
            .orEmpty()
            .mapNotNull { it.toLongOrNull() }
            .toSet()
        excludedState.value = p.getStringSet(KEY_EXCLUDED, emptySet()).orEmpty().toSet()
        audiobookState.value = p.getStringSet(KEY_AUDIOBOOKS, emptySet()).orEmpty().toSet()
        speedState.value = p.getFloat("playback_speed", 1f)
        eqEnabledState.value = p.getBoolean("eq_enabled", true)
        eqPresetState.value = runCatching {
            EqPreset.valueOf(p.getString("eq_preset", null) ?: "FLAT")
        }.getOrDefault(EqPreset.FLAT)
        eqCustomState.value = p.getString("eq_custom", null)
            ?.split(',')?.mapNotNull { it.toFloatOrNull() }
            ?.takeIf { it.size == 5 }?.toFloatArray() ?: FloatArray(5)
        bookmarksState.value = runCatching {
            json.decodeFromString<Map<String, List<BookBookmark>>>(p.getString("book_bookmarks", null) ?: "{}")
        }.getOrDefault(emptyMap())
        visualizerState.value = runCatching {
            VisualizerStyle.valueOf(p.getString("visualizer_style", null) ?: "BARS")
        }.getOrDefault(VisualizerStyle.BARS)
        playCountsState.value = runCatching {
            json.decodeFromString<Map<String, Int>>(p.getString("play_counts", null) ?: "{}")
                .mapNotNull { (k, v) -> k.toLongOrNull()?.let { it to v } }.toMap()
        }.getOrDefault(emptyMap())
        lastPlayedState.value = runCatching {
            json.decodeFromString<Map<String, Long>>(p.getString("last_played", null) ?: "{}")
                .mapNotNull { (k, v) -> k.toLongOrNull()?.let { it to v } }.toMap()
        }.getOrDefault(emptyMap())
        crossfadeState.value = p.getInt("crossfade_seconds", 0)
        radioFavoritesState.value = runCatching {
            json.decodeFromString<List<RadioStation>>(p.getString("radio_favorites", null) ?: "[]")
        }.getOrDefault(emptyList())
        playlistsState.value = runCatching {
            json.decodeFromString<List<MusicPlaylist>>(p.getString(KEY_PLAYLISTS, null) ?: "[]")
        }.getOrDefault(emptyList())
    }

    // ---- play history (for smart mixes and stats) ----
    private val playCountsState = MutableStateFlow<Map<Long, Int>>(emptyMap())
    val playCounts: StateFlow<Map<Long, Int>> = playCountsState.asStateFlow()
    private val lastPlayedState = MutableStateFlow<Map<Long, Long>>(emptyMap())
    val lastPlayed: StateFlow<Map<Long, Long>> = lastPlayedState.asStateFlow()

    fun recordPlay(songId: Long) {
        val counts = playCountsState.value.toMutableMap()
        counts[songId] = (counts[songId] ?: 0) + 1
        playCountsState.value = counts
        val last = lastPlayedState.value.toMutableMap()
        last[songId] = System.currentTimeMillis()
        lastPlayedState.value = last
        prefs?.edit()
            ?.putString("play_counts", json.encodeToString(counts.mapKeys { it.key.toString() }))
            ?.putString("last_played", json.encodeToString(last.mapKeys { it.key.toString() }))
            ?.apply()
    }

    // ---- crossfade ----
    private val crossfadeState = MutableStateFlow(0)

    /** Seconds of fade between songs (0 = off). */
    val crossfadeSeconds: StateFlow<Int> = crossfadeState.asStateFlow()

    fun setCrossfade(seconds: Int) {
        crossfadeState.value = seconds
        prefs?.edit()?.putInt("crossfade_seconds", seconds)?.apply()
    }

    // ---- radio favorites ----
    private val radioFavoritesState = MutableStateFlow<List<RadioStation>>(emptyList())
    val radioFavorites: StateFlow<List<RadioStation>> = radioFavoritesState.asStateFlow()

    fun isRadioFavorite(station: RadioStation) = radioFavoritesState.value.any { it.id == station.id }

    /** Saves favourites with their latest stream addresses. */
    fun updateRadioFavorites(fresh: List<RadioStation>) {
        if (fresh == radioFavoritesState.value) return
        radioFavoritesState.value = fresh
        prefs?.edit()?.putString("radio_favorites", json.encodeToString(fresh))?.apply()
    }

    fun toggleRadioFavorite(station: RadioStation) {
        val list = radioFavoritesState.value
        val updated = if (list.any { it.id == station.id }) list.filterNot { it.id == station.id } else list + station
        radioFavoritesState.value = updated
        prefs?.edit()?.putString("radio_favorites", json.encodeToString(updated))?.apply()
    }

    fun isFavorite(songId: Long): Boolean = songId in favoritesState.value

    fun toggleFavorite(songId: Long) {
        val updated = favoritesState.value.toMutableSet().apply {
            if (!add(songId)) remove(songId)
        }
        favoritesState.value = updated
        prefs?.edit()?.putStringSet(KEY_FAVORITES, updated.map { it.toString() }.toSet())?.apply()
    }

    fun createPlaylist(name: String, firstSongId: Long? = null): MusicPlaylist {
        val playlist = MusicPlaylist(
            id = UUID.randomUUID().toString(),
            name = name.trim().ifBlank { "Playlist" },
            songIds = listOfNotNull(firstSongId),
        )
        savePlaylists(playlistsState.value + playlist)
        return playlist
    }

    fun addToPlaylist(playlistId: String, songId: Long) = updatePlaylist(playlistId) {
        if (songId in it.songIds) it else it.copy(songIds = it.songIds + songId)
    }

    fun removeFromPlaylist(playlistId: String, songId: Long) = updatePlaylist(playlistId) {
        it.copy(songIds = it.songIds - songId)
    }

    fun renamePlaylist(playlistId: String, name: String) = updatePlaylist(playlistId) {
        it.copy(name = name.trim().ifBlank { it.name })
    }

    fun deletePlaylist(playlistId: String) {
        savePlaylists(playlistsState.value.filterNot { it.id == playlistId })
    }

    fun playlist(id: String): MusicPlaylist? = playlistsState.value.firstOrNull { it.id == id }

    private fun updatePlaylist(id: String, transform: (MusicPlaylist) -> MusicPlaylist) {
        savePlaylists(playlistsState.value.map { if (it.id == id) transform(it) else it })
    }

    private fun savePlaylists(list: List<MusicPlaylist>) {
        playlistsState.value = list
        prefs?.edit()?.putString(KEY_PLAYLISTS, json.encodeToString(list))?.apply()
    }
}

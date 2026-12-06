package com.melaik.badboda.settings

import android.content.Context
import android.content.SharedPreferences
import com.melaik.badboda.core.model.BadbodaThemeStyle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class VideoLayout { LIST, GRID, CARDS }

/** FLAT: every folder with videos in one list. TREE: browse folders inside folders. */
enum class FolderView { FLAT, TREE }

enum class FolderLayout { GRID, LIST }

fun Settings.isExcluded(folder: String): Boolean =
    com.melaik.badboda.core.common.StorageNames.excludedBy(excludedFolders, folder)

data class Settings(
    val themeStyle: BadbodaThemeStyle = BadbodaThemeStyle.CINEMA,
    val onboardingDone: Boolean = false,
    val videoLayout: VideoLayout = VideoLayout.LIST,
    val autoPip: Boolean = true,
    val resumePlayback: Boolean = true,
    val folderView: FolderView = FolderView.FLAT,
    val folderLayout: FolderLayout = FolderLayout.LIST,
    /** Folders the library skips (with everything inside them). */
    val excludedFolders: List<String> = emptyList(),
)

/** App settings kept in one small preferences file, observable from the UI. */
object AppSettings {
    const val PREFS = "badboda_settings"
    private var prefs: SharedPreferences? = null
    private val state = MutableStateFlow(Settings())
    val flow: StateFlow<Settings> = state.asStateFlow()
    val current: Settings get() = state.value

    fun init(context: Context) {
        if (prefs != null) return
        val p = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs = p
        reload()
    }

    /** Reads everything again (after restoring a backup). */
    fun reload() {
        val p = prefs ?: return
        state.value = Settings(
            themeStyle = runCatching { BadbodaThemeStyle.valueOf(p.getString("theme", null)!!) }
                .getOrDefault(BadbodaThemeStyle.CINEMA),
            onboardingDone = p.getBoolean("onboarding_done", false),
            videoLayout = runCatching { VideoLayout.valueOf(p.getString("video_layout", null)!!) }
                .getOrDefault(VideoLayout.LIST),
            autoPip = p.getBoolean("auto_pip", true),
            resumePlayback = p.getBoolean("resume", true),
            folderView = runCatching { FolderView.valueOf(p.getString("folder_view", null)!!) }
                .getOrDefault(FolderView.FLAT),
            folderLayout = runCatching { FolderLayout.valueOf(p.getString("folder_layout", null)!!) }
                .getOrDefault(FolderLayout.LIST),
            excludedFolders = p.getString("excluded", "").orEmpty().split('\n').filter { it.isNotBlank() },
        )
    }

    fun update(change: (Settings) -> Settings) {
        val new = change(state.value)
        state.value = new
        prefs?.edit()
            ?.putString("theme", new.themeStyle.name)
            ?.putBoolean("onboarding_done", new.onboardingDone)
            ?.putString("video_layout", new.videoLayout.name)
            ?.putBoolean("auto_pip", new.autoPip)
            ?.putBoolean("resume", new.resumePlayback)
            ?.putString("folder_view", new.folderView.name)
            ?.putString("folder_layout", new.folderLayout.name)
            ?.putString("excluded", new.excludedFolders.joinToString("\n"))
            ?.apply()
    }
}

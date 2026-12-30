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

/** What to do when a video that was watched before is opened again. */
enum class ResumeMode { ASK, RESUME, START }

/** HARDWARE: the phone's decoders only. HYBRID: phone first, FFmpeg when it can't (AC3, DTS…). SOFTWARE: software first. */
enum class DecoderMode { HYBRID, HARDWARE, SOFTWARE }

/** How videos (and folders) are ordered. */
enum class VideoSort { NAME, DATE, PLAYED, DURATION, TYPE, SIZE }

enum class SubtitleFont { DEFAULT, SANS, SERIF, MONO, BOLD }

enum class SubtitleBackground { NONE, OUTLINE, SHADOW, BOX }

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
    /** Folders kept at the top of the list. */
    val pinnedFolders: List<String> = emptyList(),
    val resumeMode: ResumeMode = ResumeMode.ASK,
    /** After the folder's last video: start the folder again (true) or stop. */
    val folderRepeat: Boolean = false,
    /** After a playlist's last video: start it again (true) or stop. */
    val playlistRepeat: Boolean = false,
    val decoderMode: DecoderMode = DecoderMode.HYBRID,
    /** Jump to the nearest key frame when seeking: instant, a second or two off. */
    val fastSeek: Boolean = true,
    /** Also list videos in hidden folders (names starting with a dot) or folders with .nomedia. */
    val showHidden: Boolean = false,
    /** "" = follow the phone's language. */
    val language: String = "",
    /** Subtitles: preferred language code ("" = none), look and the text encoding of subtitle files. */
    val subLanguage: String = "",
    val subFont: SubtitleFont = SubtitleFont.DEFAULT,
    val subColor: Int = 0xFFFFFFFF.toInt(),
    val subBackground: SubtitleBackground = SubtitleBackground.OUTLINE,
    val subSize: Float = 1f,
    val subEncoding: String = "auto",
    val sort: VideoSort = VideoSort.NAME,
    val sortAscending: Boolean = true,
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
            pinnedFolders = p.getString("pinned", "").orEmpty().split('\n').filter { it.isNotBlank() },
            resumeMode = runCatching { ResumeMode.valueOf(p.getString("resume_mode", null)!!) }
                .getOrDefault(if (p.getBoolean("resume", true)) ResumeMode.ASK else ResumeMode.START),
            decoderMode = runCatching { DecoderMode.valueOf(p.getString("decoder", null)!!) }.getOrDefault(DecoderMode.HYBRID),
            fastSeek = p.getBoolean("fast_seek", true),
            folderRepeat = p.getBoolean("folder_repeat", false),
            playlistRepeat = p.getBoolean("playlist_repeat", false),
            showHidden = p.getBoolean("show_hidden", false),
            language = p.getString("language", "").orEmpty(),
            subLanguage = p.getString("sub_lang", "").orEmpty(),
            subFont = runCatching { SubtitleFont.valueOf(p.getString("sub_font", null)!!) }.getOrDefault(SubtitleFont.DEFAULT),
            subColor = p.getInt("sub_color", 0xFFFFFFFF.toInt()),
            subBackground = runCatching { SubtitleBackground.valueOf(p.getString("sub_bg", null)!!) }
                .getOrDefault(SubtitleBackground.OUTLINE),
            subSize = p.getFloat("sub_size", 1f),
            subEncoding = p.getString("sub_encoding", "auto") ?: "auto",
            sort = runCatching { VideoSort.valueOf(p.getString("sort", null)!!) }.getOrDefault(VideoSort.NAME),
            sortAscending = p.getBoolean("sort_asc", true),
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
            ?.putString("pinned", new.pinnedFolders.joinToString("\n"))
            ?.putString("resume_mode", new.resumeMode.name)
            ?.putString("decoder", new.decoderMode.name)
            ?.putBoolean("fast_seek", new.fastSeek)
            ?.putBoolean("folder_repeat", new.folderRepeat)
            ?.putBoolean("playlist_repeat", new.playlistRepeat)
            ?.putBoolean("show_hidden", new.showHidden)
            ?.putString("language", new.language)
            ?.putString("sub_lang", new.subLanguage)
            ?.putString("sub_font", new.subFont.name)
            ?.putInt("sub_color", new.subColor)
            ?.putString("sub_bg", new.subBackground.name)
            ?.putFloat("sub_size", new.subSize)
            ?.putString("sub_encoding", new.subEncoding)
            ?.putString("sort", new.sort.name)
            ?.putBoolean("sort_asc", new.sortAscending)
            ?.apply()
    }
}

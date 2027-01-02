package com.melaik.badboda.feature.music.stage

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Typeface
import android.net.Uri
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import com.melaik.badboda.R
import java.io.File
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** One effect on the picture, from 0 to 1. */
@Serializable
data class EffectChoice(val id: String, val amount: Float = 0.75f)

/** The drawing that moves with the sound: which one, where, how big and in which colours. */
@Serializable
data class VizChoice(
    val id: String = "",
    val x: Float = 0.5f,
    val y: Float = 0.36f,
    val size: Float = 1f,
    val colors: String = "CREAM",
) {
    val kind: Viz? get() = Viz.entries.firstOrNull { it.name == id }
    val palette: VizColors get() = VizColors.entries.firstOrNull { it.name == colors } ?: VizColors.CREAM
}

/** How the lyrics are written; the same for every song. */
@Serializable
data class StageStyle(
    val font: String = "ruqaa",
    val size: Float = 1f,
    val color: Long = 0xFFFFF4E4,
    /** Where the lyrics sit, as a fraction of the screen height. */
    val y: Float = 0.8f,
    /** How far to the right (or left, below zero) of the middle, as a fraction of the width. */
    val x: Float = 0f,
    /** How dark the picture gets behind the lyrics. */
    val dim: Float = 0.55f,
    /** Background for songs that don't have their own; null = the song's cover. */
    val background: String? = null,
    /** The small text at the foot of the page; empty = none. */
    val watermark: String = "Melaik art  -  fb.com/melaik",
    val viz: VizChoice = VizChoice(),
    /** How words appear and how the line leaves. */
    val motionIn: LyricIn = LyricIn.RISE,
    val motionOut: LyricOut = LyricOut.FADE,
    /** Effects for songs that don't have their own. */
    val effects: List<EffectChoice> = emptyList(),
)

/** What one song changes. */
@Serializable
data class SongStage(
    /** A file name in the stage folder, [StageStore.COVER] to force the cover, or null for the default. */
    val background: String? = null,
    /** Positive = the lyrics come later. */
    val offsetMs: Long = 0,
    /** null = the effects chosen for every song. */
    val effects: List<EffectChoice>? = null,
    /** Plays only the part between [partFrom] and [partTo]. */
    val partOn: Boolean = false,
    val partFrom: Long = 0,
    val partTo: Long = 0,
    /** At the end of the part: true = play it again, false = go on to the next song. */
    val partLoop: Boolean = true,
) {
    val hasPart: Boolean get() = partOn && partTo > partFrom
}

enum class StageFont(val id: String, val label: String, val res: Int, val scale: Float = 1f) {
    RUQAA("ruqaa", "رقعة", R.font.stage_ruqaa),
    AMIRI("amiri", "نسخ", R.font.stage_amiri),
    REEM("reem", "كوفي", R.font.stage_reem_kufi),
    MESSIRI("messiri", "المسيري", R.font.stage_el_messiri),
    NASTALIQ("nastaliq", "نستعليق", R.font.stage_nastaliq, scale = 0.74f),
    MARHEY("marhey", "مرح", R.font.stage_marhey),
    RAKKAS("rakkas", "رقّاص", R.font.stage_rakkas),
    LALEZAR("lalezar", "عريض", R.font.stage_lalezar),
}

/** Saved choices of the lyrics page, plus the pictures, videos and font the user picked. */
object StageStore {
    const val COVER = "cover"
    private const val CUSTOM_FONT = "custom_font"

    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }
    private var prefs: SharedPreferences? = null

    private val styleState = MutableStateFlow(StageStyle())
    val style: StateFlow<StageStyle> = styleState.asStateFlow()

    private val songsState = MutableStateFlow<Map<String, SongStage>>(emptyMap())
    val songs: StateFlow<Map<String, SongStage>> = songsState.asStateFlow()

    /** Set while the lyrics are being timed: that needs the whole song. */
    @Volatile
    var partSuspended = false

    /** The part of this song to play, or null for all of it. */
    fun partOf(mediaId: String?): SongStage? =
        if (partSuspended) null else mediaId?.let { songsState.value[it] }?.takeIf { it.hasPart }

    private val customFontState = MutableStateFlow<FontFamily?>(null)

    /** The font the user added from the phone, if any. */
    val customFont: StateFlow<FontFamily?> = customFontState.asStateFlow()

    fun init(context: Context) {
        if (prefs != null) return
        val p = context.applicationContext.getSharedPreferences("lyrics_stage", Context.MODE_PRIVATE)
        prefs = p
        p.getString("style", null)?.let { s ->
            runCatching { json.decodeFromString<StageStyle>(s) }.onSuccess { styleState.value = it }
        }
        p.getString("songs", null)?.let { s ->
            runCatching { json.decodeFromString<Map<String, SongStage>>(s) }.onSuccess { songsState.value = it }
        }
        customFontState.value = loadFont(File(dir(context), CUSTOM_FONT))
    }

    fun updateStyle(change: (StageStyle) -> StageStyle) {
        styleState.value = change(styleState.value)
        prefs?.edit()?.putString("style", json.encodeToString(styleState.value))?.apply()
    }

    fun updateSong(id: String, change: (SongStage) -> SongStage) {
        songsState.value = songsState.value + (id to change(songsState.value[id] ?: SongStage()))
        prefs?.edit()?.putString("songs", json.encodeToString(songsState.value))?.apply()
    }

    private fun dir(context: Context) = File(context.filesDir, "stage").apply { mkdirs() }

    /** The picture or video file to show, or null for the song's cover. */
    fun backgroundFile(context: Context, song: SongStage?, style: StageStyle): File? {
        val name = song?.background ?: style.background ?: return null
        if (name == COVER) return null
        return File(dir(context), name).takeIf { it.exists() }
    }

    fun isVideo(file: File) = file.name.startsWith("v_")

    /** Copies a picked picture or video into the app, so it stays even if the original is deleted. */
    suspend fun importMedia(context: Context, uri: Uri): String? = withContext(Dispatchers.IO) {
        val video = context.contentResolver.getType(uri)?.startsWith("video") == true
        val name = (if (video) "v_" else "i_") + UUID.randomUUID()
        val file = File(dir(context), name)
        runCatching {
            context.contentResolver.openInputStream(uri)!!.use { input -> file.outputStream().use { input.copyTo(it) } }
            name
        }.getOrElse {
            file.delete()
            null
        }
    }

    /** Deletes pictures and videos that no song uses any more. */
    suspend fun cleanUp(context: Context) = withContext(Dispatchers.IO) {
        val used = songsState.value.values.mapNotNull { it.background }.toSet() + setOfNotNull(styleState.value.background)
        dir(context).listFiles()?.forEach { f ->
            if (f.name != CUSTOM_FONT && f.name !in used) f.delete()
        }
    }

    suspend fun importFont(context: Context, uri: Uri): Boolean = withContext(Dispatchers.IO) {
        val temp = File(context.cacheDir, "font_${System.currentTimeMillis()}")
        val ok = runCatching {
            context.contentResolver.openInputStream(uri)!!.use { input -> temp.outputStream().use { input.copyTo(it) } }
            isFontFile(temp) && loadFont(temp) != null
        }.getOrDefault(false)
        if (ok) {
            val target = File(dir(context), CUSTOM_FONT)
            temp.copyTo(target, overwrite = true)
            customFontState.value = loadFont(target)
        }
        temp.delete()
        ok
    }

    /** TrueType, OpenType or a font collection, by its first bytes. */
    private fun isFontFile(file: File): Boolean {
        val head = ByteArray(4)
        file.inputStream().use { if (it.read(head) < 4) return false }
        val tag = String(head, Charsets.ISO_8859_1)
        return tag == "OTTO" || tag == "true" || tag == "ttcf" || head.contentEquals(byteArrayOf(0, 1, 0, 0))
    }

    private fun loadFont(file: File): FontFamily? = runCatching {
        if (file.exists()) FontFamily(Typeface.createFromFile(file)) else null
    }.getOrNull()

    fun family(id: String, custom: FontFamily?): FontFamily {
        if (id == "custom" && custom != null) return custom
        val font = StageFont.entries.firstOrNull { it.id == id } ?: StageFont.RUQAA
        return families.getOrPut(font) { FontFamily(Font(font.res)) }
    }

    private val families = HashMap<StageFont, FontFamily>()
}

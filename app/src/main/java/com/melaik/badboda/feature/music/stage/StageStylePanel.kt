package com.melaik.badboda.feature.music.stage

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melaik.badboda.R
import com.melaik.badboda.core.ui.designsystem.AppIcons
import kotlinx.coroutines.launch

internal val PanelColor = Color(0xF2151A18)
private val inkColors = listOf(0xFFFFF4E4, 0xFFFFFFFF, 0xFFFFD166, 0xFFFFB3C6, 0xFFA8E6CF, 0xFF9AD1FF, 0xFFFF7B6B)

/** Background, font, colour, size and place of the lyrics; every change shows at once behind the panel. */
@Composable
fun StageStylePanel(mediaId: String?, onMotion: () -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val style by StageStore.style.collectAsState()
    val songs by StageStore.songs.collectAsState()
    val customFont by StageStore.customFont.collectAsState()
    val song = mediaId?.let { songs[it] } ?: SongStage()
    var forAll by rememberSaveable { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }

    fun setBackground(name: String?) {
        if (forAll || mediaId == null) {
            StageStore.updateStyle { it.copy(background = name) }
            // this song follows the shared choice too
            mediaId?.let { id -> StageStore.updateSong(id) { it.copy(background = null) } }
        } else {
            StageStore.updateSong(mediaId) { it.copy(background = name ?: StageStore.COVER) }
        }
        scope.launch { StageStore.cleanUp(context) }
    }

    val pickMedia = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            scope.launch {
                busy = true
                val name = StageStore.importMedia(context, uri)
                busy = false
                if (name != null) setBackground(name) else Toast.makeText(context, R.string.stage_import_failed, Toast.LENGTH_LONG).show()
            }
        }
    }
    val pickFont = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                if (StageStore.importFont(context, uri)) {
                    StageStore.updateStyle { it.copy(font = "custom") }
                } else {
                    Toast.makeText(context, R.string.stage_font_failed, Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    Column(
        Modifier
            // the whole panel rises above the keyboard
            .imePadding()
            .widthIn(max = 640.dp)
            .fillMaxWidth()
            .fillMaxHeight(0.56f)
            .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
            .background(PanelColor)
            // taps on the panel itself don't close it
            .clickable(remember { MutableInteractionSource() }, indication = null) { }
            .navigationBarsPadding(),
    ) {
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.stage_style),
                color = Color.White,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            StageButton(AppIcons.Close, R.string.stage_close, onClick = onClose)
        }
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Heading(R.string.stage_background)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Choice(stringResource(R.string.stage_this_song), selected = !forAll) { forAll = false }
                Choice(stringResource(R.string.stage_all_songs), selected = forAll) { forAll = true }
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                val shown = if (forAll) style.background else (song.background ?: style.background)
                val cover = shown == null || shown == StageStore.COVER
                Choice(stringResource(R.string.stage_cover), selected = cover) { setBackground(null) }
                Choice(stringResource(R.string.stage_pick_image), selected = !cover && shown?.startsWith("i_") == true) {
                    if (!busy) pickMedia.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }
                Choice(stringResource(R.string.stage_pick_video), selected = !cover && shown?.startsWith("v_") == true) {
                    if (!busy) pickMedia.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                }
                if (busy) CircularProgressIndicator(Modifier.size(24.dp), color = Color.White, strokeWidth = 2.dp)
            }

            Heading(R.string.stage_motion_in)
            val arabic = LocalConfiguration.current.locales[0].language == "ar"
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LyricIn.entries.forEach { m ->
                    Choice(if (arabic) m.arabic else m.english, selected = style.motionIn == m) {
                        StageStore.updateStyle { it.copy(motionIn = m) }
                        onMotion()
                    }
                }
            }
            Heading(R.string.stage_motion_out)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LyricOut.entries.forEach { m ->
                    Choice(if (arabic) m.arabic else m.english, selected = style.motionOut == m) {
                        StageStore.updateStyle { it.copy(motionOut = m) }
                        onMotion()
                    }
                }
            }

            Heading(R.string.stage_font)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StageFont.entries.forEach { font ->
                    Choice(font.label, selected = style.font == font.id, family = StageStore.family(font.id, null)) {
                        StageStore.updateStyle { it.copy(font = font.id) }
                    }
                }
                customFont?.let { family ->
                    Choice(stringResource(R.string.stage_my_font), selected = style.font == "custom", family = family) {
                        StageStore.updateStyle { it.copy(font = "custom") }
                    }
                }
                Choice(stringResource(R.string.stage_add_font), selected = false) { pickFont.launch(arrayOf("*/*")) }
            }

            Heading(R.string.stage_color)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                inkColors.forEach { ink ->
                    Box(
                        Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .border(2.dp, if (style.color == ink) Color.White else Color.Transparent, CircleShape)
                            .padding(6.dp)
                            .clip(CircleShape)
                            .background(Color(ink))
                            .clickable { StageStore.updateStyle { it.copy(color = ink) } },
                    )
                }
            }

            Adjust(R.string.stage_size, style.size, 0.6f..1.7f) { v -> StageStore.updateStyle { it.copy(size = v) } }
            Adjust(R.string.stage_place, style.y, 0.2f..0.9f) { v -> StageStore.updateStyle { it.copy(y = v) } }
            Adjust(R.string.stage_dim, style.dim, 0f..0.9f) { v -> StageStore.updateStyle { it.copy(dim = v) } }

            Heading(R.string.stage_watermark)
            var mark by remember { mutableStateOf(style.watermark) }
            OutlinedTextField(
                value = mark,
                onValueChange = { typed ->
                    mark = typed.take(80)
                    StageStore.updateStyle { it.copy(watermark = mark) }
                },
                placeholder = { Text(stringResource(R.string.stage_watermark_hint), color = Color.White.copy(alpha = 0.6f)) },
                singleLine = true,
                textStyle = TextStyle(fontSize = 16.sp, textDirection = TextDirection.Content),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    cursorColor = Color.White,
                    focusedBorderColor = Color.White,
                    unfocusedBorderColor = Color.White.copy(alpha = 0.4f),
                ),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
internal fun Heading(label: Int) {
    Text(stringResource(label), color = Color.White.copy(alpha = 0.75f), fontSize = 14.sp)
}

@Composable
internal fun Choice(label: String, selected: Boolean, family: FontFamily? = null, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(CircleShape)
            .background(if (selected) Color.White else Color.White.copy(alpha = 0.12f))
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp)
            .height(48.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            color = if (selected) Color.Black else Color.White,
            fontFamily = family,
            fontSize = if (family != null) 20.sp else 15.sp,
            maxLines = 1,
        )
    }
}

@Composable
private fun Adjust(label: Int, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit) {
    Column {
        Heading(label)
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = Color.White,
                activeTrackColor = Color.White,
                inactiveTrackColor = Color.White.copy(alpha = 0.25f),
            ),
        )
    }
}

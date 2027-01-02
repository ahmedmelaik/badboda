package com.melaik.badboda.feature.music.stage

import android.content.Context
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.melaik.badboda.R
import com.melaik.badboda.core.ui.designsystem.AppIcons
import com.melaik.badboda.feature.music.AlbumArtLoader
import com.melaik.badboda.feature.music.MusicPlayerState
import java.io.File

class StageEffect(val id: String, val category: String, val arabic: String, val english: String, val code: String)

/** The effects, written as small GPU programs in assets/effects.agsl. */
object StageEffects {
    /** Android runs such programs on a page's picture from version 13. */
    val supported = Build.VERSION.SDK_INT >= 33

    /** More than this at once is too much work for a phone. */
    const val MAX = 3

    private var loaded: List<StageEffect>? = null

    fun all(context: Context): List<StageEffect> = loaded ?: runCatching {
        val parts = context.assets.open("effects.agsl").bufferedReader().use { it.readText() }.split("//@ ")
        val shared = parts.first()
        parts.drop(1).map { part ->
            val (id, category, arabic, english) = part.substringBefore('\n').split('|').map { it.trim() }
            val body = part.substringAfter('\n')
            StageEffect(
                id, category, arabic, english,
                shared + "float3 fx(float2 p,float2 uv,float2 q){\n" + body + "}\n" +
                    "half4 main(float2 p){float3 c=fx(p,p/size,p/size.y);return half4(half3(clamp(c,0.0,1.0)),1.0);}",
            )
        }
    }.getOrDefault(emptyList()).also { loaded = it }

    @RequiresApi(33)
    fun compile(context: Context, id: String): RuntimeShader? =
        all(context).firstOrNull { it.id == id }?.let { runCatching { RuntimeShader(it.code) }.getOrNull() }
}

@RequiresApi(33)
private fun render(shaders: List<Pair<RuntimeShader, Float>>, width: Float, height: Float, time: Float): RenderEffect? =
    shaders.fold(null as RenderEffect?) { before, (shader, amount) ->
        shader.setFloatUniform("size", width, height)
        shader.setFloatUniform("T", time)
        shader.setFloatUniform("a", amount)
        val effect = RenderEffect.createRuntimeShaderEffect(shader, "content")
        if (before == null) effect else RenderEffect.createChainEffect(effect, before)
    }

/** Draws the effects over whatever is inside, one after the other. */
fun Modifier.stageEffects(effects: List<EffectChoice>, clock: () -> Float): Modifier {
    if (effects.isEmpty() || Build.VERSION.SDK_INT < 33) return this
    return composed {
        val context = LocalContext.current
        val ids = effects.map { it.id }
        val shaders = remember(ids) { ids.map { StageEffects.compile(context, it) } }
        val ready = shaders.zip(effects).mapNotNull { (shader, choice) -> shader?.let { it to choice.amount } }
        graphicsLayer {
            clip = true
            if (size.width > 0 && size.height > 0) {
                renderEffect = render(ready, size.width, size.height, clock())?.asComposeRenderEffect()
            }
        }
    }
}

private val categories = listOf(
    "all" to R.string.stage_cat_all,
    "weather" to R.string.stage_cat_weather,
    "light" to R.string.stage_cat_light,
    "particles" to R.string.stage_cat_particles,
    "water" to R.string.stage_cat_water,
    "film" to R.string.stage_cat_film,
    "art" to R.string.stage_cat_art,
    "fantasy" to R.string.stage_cat_fantasy,
)

/** Every effect, shown on this song's own picture; tap to add or remove. */
@Composable
fun StageEffectsPanel(state: MusicPlayerState, file: File?, onClose: () -> Unit) {
    val context = LocalContext.current
    val mediaId = state.mediaId
    val style by StageStore.style.collectAsState()
    val songs by StageStore.songs.collectAsState()
    val arabic = LocalConfiguration.current.locales[0].language == "ar"
    var forAll by rememberSaveable { mutableStateOf(false) }
    var category by rememberSaveable { mutableStateOf("all") }
    var focused by rememberSaveable { mutableStateOf<String?>(null) }
    val chosen = (if (forAll) null else mediaId?.let { songs[it]?.effects }) ?: style.effects
    val effects = remember { StageEffects.all(context) }

    fun set(list: List<EffectChoice>) {
        if (forAll || mediaId == null) {
            StageStore.updateStyle { it.copy(effects = list) }
            // this song follows the shared choice too
            mediaId?.let { id -> StageStore.updateSong(id) { it.copy(effects = null) } }
        } else {
            StageStore.updateSong(mediaId) { it.copy(effects = list) }
        }
    }

    val cover by produceState<ImageBitmap?>(null, mediaId) {
        value = state.currentSong?.let { AlbumArtLoader.load(context, it) }
    }
    val still = file?.takeUnless { StageStore.isVideo(it) }

    Column(
        Modifier
            .widthIn(max = 640.dp)
            .fillMaxWidth()
            .fillMaxHeight(0.62f)
            .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
            .background(PanelColor)
            .clickable(remember { MutableInteractionSource() }, indication = null) { }
            .navigationBarsPadding(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.stage_effects),
                color = Color.White,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            StageButton(AppIcons.Close, R.string.stage_close, onClick = onClose)
        }
        if (!StageEffects.supported) {
            Text(stringResource(R.string.stage_effects_old), color = Color.White, fontSize = 16.sp, modifier = Modifier.padding(20.dp))
            return@Column
        }
        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Choice(stringResource(R.string.stage_no_effects), selected = chosen.isEmpty()) { set(emptyList()) }
            Choice(stringResource(R.string.stage_this_song), selected = !forAll) { forAll = false }
            Choice(stringResource(R.string.stage_all_songs), selected = forAll) { forAll = true }
        }
        // the strength of one effect: the last one added, or the one picked here
        val current = chosen.firstOrNull { it.id == focused } ?: chosen.lastOrNull()
        if (current != null) {
            fun name(id: String) = effects.firstOrNull { it.id == id }?.let { if (arabic) it.arabic else it.english }.orEmpty()
            if (chosen.size > 1) {
                Row(
                    Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    chosen.forEach { c -> Choice(name(c.id), selected = c.id == current.id) { focused = c.id } }
                }
            }
            Row(Modifier.padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    stringResource(R.string.stage_strength, name(current.id)),
                    color = Color.White,
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(0.42f),
                )
                Slider(
                    value = current.amount,
                    onValueChange = { v -> set(chosen.map { if (it.id == current.id) it.copy(amount = v) else it }) },
                    valueRange = 0.1f..1f,
                    colors = SliderDefaults.colors(
                        thumbColor = Color.White,
                        activeTrackColor = Color.White,
                        inactiveTrackColor = Color.White.copy(alpha = 0.25f),
                    ),
                    modifier = Modifier.weight(0.58f),
                )
            }
        }
        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            categories.forEach { (id, label) -> Choice(stringResource(label), selected = category == id) { category = id } }
        }
        LazyVerticalGrid(
            columns = GridCells.Adaptive(78.dp),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f),
        ) {
            items(effects.filter { category == "all" || it.category == category }, key = { it.id }) { effect ->
                val on = chosen.any { it.id == effect.id }
                EffectTile(effect, if (arabic) effect.arabic else effect.english, on, cover, still) {
                    when {
                        on -> set(chosen.filterNot { it.id == effect.id })
                        chosen.size >= StageEffects.MAX ->
                            android.widget.Toast.makeText(context, R.string.stage_effects_full, android.widget.Toast.LENGTH_SHORT).show()
                        else -> {
                            focused = effect.id
                            set(chosen + EffectChoice(effect.id))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EffectTile(effect: StageEffect, name: String, on: Boolean, cover: ImageBitmap?, still: File?, onClick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    val sample = remember(effect.id) { listOf(EffectChoice(effect.id, 0.85f)) }
    Column(
        Modifier.clip(shape).clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(0.78f)
                .clip(shape)
                .border(3.dp, if (on) Color(0xFFFFD166) else Color.Transparent, shape)
                .padding(if (on) 3.dp else 0.dp)
                .clip(shape),
        ) {
            // one frozen moment, so eighty tiles cost nothing while they stand still
            Box(Modifier.fillMaxSize().stageEffects(sample) { 4.5f }) {
                when {
                    still != null -> AsyncImage(still, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    cover != null -> Image(cover, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    else -> Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFF4C7A68), Color(0xFF10201B)))))
                }
            }
        }
        Text(
            name,
            color = if (on) Color(0xFFFFD166) else Color.White,
            fontSize = 13.sp,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

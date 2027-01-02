package com.melaik.badboda.feature.music.stage

import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melaik.badboda.R
import com.melaik.badboda.core.ui.designsystem.AppIcons
import com.melaik.badboda.feature.music.MusicPlayerState
import kotlin.math.roundToInt

/** True when this drawing shows the picture behind it through frosted glass. */
val VizChoice.isGlass: Boolean get() = kind?.frame in listOf(VizFrame.CARD, VizFrame.PILL, VizFrame.TALL)

/** The moving drawing at [at], given as fractions of the page. */
@Composable
fun StageVisualizer(
    choice: VizChoice,
    state: MusicPlayerState,
    cover: ImageBitmap?,
    at: () -> Offset,
    clock: () -> Float,
    backdrop: GraphicsLayer?,
    onBounds: (Rect) -> Unit,
) {
    val kind = choice.kind ?: return
    val spectrum = remember { Spectrum() }
    val frame = remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) withFrameNanos {
            spectrum.update()
            frame.intValue++
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val page = minOf(maxWidth, 460.dp) * choice.size
        val width = when (kind.frame) {
            VizFrame.WIDE -> page * 0.88f
            VizFrame.ROUND -> page * 0.74f
            VizFrame.CARD -> page * 0.90f
            VizFrame.PILL -> page * 0.84f
            VizFrame.TALL -> page * 0.64f
        }
        val colors = choice.palette
        Box(
            Modifier
                .layout { measurable, limits ->
                    val child = measurable.measure(Constraints(maxWidth = limits.maxWidth * 2, maxHeight = limits.maxHeight * 2))
                    layout(limits.maxWidth, limits.maxHeight) {
                        val middle = at()
                        child.place(
                            (middle.x * limits.maxWidth - child.width / 2f).roundToInt(),
                            (middle.y * limits.maxHeight - child.height / 2f).roundToInt(),
                        )
                    }
                }
                .onGloballyPositioned { onBounds(Rect(it.positionInRoot(), Size(it.size.width.toFloat(), it.size.height.toFloat()))) },
        ) {
            when (kind.frame) {
                VizFrame.WIDE, VizFrame.ROUND -> Canvas(
                    Modifier.width(width).aspectRatio(if (kind.frame == VizFrame.WIDE) 2.9f else 1f),
                ) {
                    frame.intValue
                    drawViz(kind, spectrum, clock(), colors, cover)
                }
                else -> GlassCard(kind, width, state, cover, backdrop, { frame.intValue }) { count -> vizBars(spectrum, colors, count) }
            }
        }
    }
}

/** Frosted glass: the picture behind, blurred, with light on its edge. */
@Composable
private fun Modifier.glass(radius: Dp, backdrop: GraphicsLayer?, tick: () -> Int): Modifier {
    val shape = RoundedCornerShape(radius)
    val blurred = rememberGraphicsLayer()
    var corner by remember { mutableStateOf(Offset.Zero) }
    return this
        .onGloballyPositioned { corner = it.positionInRoot() }
        .clip(shape)
        .drawBehind {
            tick()
            if (backdrop != null && Build.VERSION.SDK_INT >= 31) {
                val soft = 26.dp.toPx()
                blurred.renderEffect = BlurEffect(soft, soft, TileMode.Clamp)
                blurred.record { translate(-corner.x, -corner.y) { drawLayer(backdrop) } }
                drawLayer(blurred)
                drawRect(Color.White.copy(alpha = 0.10f))
            } else {
                drawRect(Color(0x66303A38))
            }
            drawRect(
                Brush.linearGradient(
                    0f to Color.White.copy(alpha = 0.34f),
                    0.35f to Color.White.copy(alpha = 0.08f),
                    1f to Color.White.copy(alpha = 0.16f),
                ),
            )
        }
        .border(
            1.2.dp,
            Brush.linearGradient(listOf(Color.White.copy(alpha = 0.85f), Color.White.copy(alpha = 0.12f), Color.White.copy(alpha = 0.45f))),
            shape,
        )
}

@Composable
private fun Cover(cover: ImageBitmap?, modifier: Modifier) {
    if (cover != null) {
        Image(cover, contentDescription = null, contentScale = ContentScale.Crop, modifier = modifier)
    } else {
        Box(modifier.background(Brush.linearGradient(listOf(Color(0xFF4C7A68), Color(0xFF10201B)))))
    }
}

@Composable
private fun Names(state: MusicPlayerState, unit: Dp, align: TextAlign) {
    Text(
        state.title,
        color = Color.White,
        fontWeight = FontWeight.Bold,
        fontSize = (unit.value * 0.058f).sp,
        lineHeight = (unit.value * 0.08f).sp,
        textAlign = align,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.fillMaxWidth(),
    )
    Text(
        state.artist,
        color = Color.White.copy(alpha = 0.82f),
        fontSize = (unit.value * 0.043f).sp,
        lineHeight = (unit.value * 0.06f).sp,
        textAlign = align,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.fillMaxWidth(),
    )
}

/** How far the song has come. */
@Composable
private fun Progress(state: MusicPlayerState, tick: () -> Int, modifier: Modifier) {
    Canvas(modifier) {
        tick()
        val t = (state.positionMs.toFloat() / state.durationMs.coerceAtLeast(1)).coerceIn(0f, 1f)
        val round = CornerRadius(size.height / 2)
        drawRoundRect(Color.White.copy(alpha = 0.28f), cornerRadius = round)
        drawRoundRect(Color.White, size = Size((size.width * t).coerceAtLeast(size.height), size.height), cornerRadius = round)
    }
}

@Composable
private fun GlassCard(
    kind: Viz,
    width: Dp,
    state: MusicPlayerState,
    cover: ImageBitmap?,
    backdrop: GraphicsLayer?,
    tick: () -> Int,
    bars: DrawScope.(Int) -> Unit,
) {
    val gap = width * 0.045f
    when (kind.frame) {
        VizFrame.CARD -> Row(
            Modifier.width(width).glass(width * 0.08f, backdrop, tick).padding(gap),
            horizontalArrangement = Arrangement.spacedBy(gap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Cover(cover, Modifier.size(width * 0.30f).clip(RoundedCornerShape(width * 0.055f)))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(width * 0.012f)) {
                Names(state, width, TextAlign.Start)
                Canvas(Modifier.fillMaxWidth().height(width * 0.105f)) {
                    tick()
                    bars(26)
                }
                Progress(state, tick, Modifier.padding(top = width * 0.012f).fillMaxWidth().height(3.dp))
            }
        }
        VizFrame.PILL -> Row(
            Modifier.width(width).glass(width * 0.5f, backdrop, tick).padding(width * 0.022f),
            horizontalArrangement = Arrangement.spacedBy(width * 0.03f),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Cover(cover, Modifier.size(width * 0.165f).clip(CircleShape))
            Column(Modifier.weight(1f)) { Names(state, width * 0.92f, TextAlign.Start) }
            Canvas(Modifier.padding(end = width * 0.045f).width(width * 0.22f).height(width * 0.10f)) {
                tick()
                bars(11)
            }
        }
        else -> Column(
            Modifier.width(width).glass(width * 0.10f, backdrop, tick).padding(width * 0.06f),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(width * 0.03f),
        ) {
            Cover(cover, Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(width * 0.07f)))
            Names(state, width * 1.25f, TextAlign.Center)
            Canvas(Modifier.fillMaxWidth().height(width * 0.17f)) {
                tick()
                bars(30)
            }
            Progress(state, tick, Modifier.fillMaxWidth().height(3.dp))
        }
    }
}

/** A small drawing of a glass card, for its tile. */
private fun DrawScope.glassIcon(kind: Viz, cover: ImageBitmap?, colors: VizColors) {
    val w = size.width
    val cardH = when (kind.frame) {
        VizFrame.CARD -> w * 0.42f
        VizFrame.PILL -> w * 0.25f
        else -> size.height * 0.92f
    }
    val cardW = if (kind.frame == VizFrame.TALL) w * 0.66f else w * 0.94f
    val at = Offset((w - cardW) / 2, (size.height - cardH) / 2)
    val round = CornerRadius(if (kind.frame == VizFrame.PILL) cardH / 2 else w * 0.07f)
    drawRoundRect(Color.White.copy(alpha = 0.24f), at, Size(cardW, cardH), round)
    drawRoundRect(Color.White.copy(alpha = 0.7f), at, Size(cardW, cardH), round, style = androidx.compose.ui.graphics.drawscope.Stroke(w * 0.012f))
    val pad = w * 0.045f
    val art = if (kind.frame == VizFrame.TALL) cardW - pad * 2 else cardH - pad * 2
    if (cover != null) {
        drawImage(cover, dstOffset = IntOffset((at.x + pad).toInt(), (at.y + pad).toInt()), dstSize = androidx.compose.ui.unit.IntSize(art.toInt(), art.toInt()))
    } else {
        drawRoundRect(Color(0xFF4C7A68), at + Offset(pad, pad), Size(art, art), CornerRadius(w * 0.03f))
    }
    val x = if (kind.frame == VizFrame.TALL) at.x + pad else at.x + art + pad * 2
    val room = at.x + cardW - pad - x
    val y = if (kind.frame == VizFrame.TALL) at.y + art + pad * 2 else at.y + pad
    drawRoundRect(Color.White, Offset(x, y), Size(room * 0.8f, w * 0.035f), CornerRadius(w * 0.02f))
    drawRoundRect(Color.White.copy(alpha = 0.6f), Offset(x, y + w * 0.06f), Size(room * 0.5f, w * 0.025f), CornerRadius(w * 0.02f))
    if (kind.frame != VizFrame.PILL) translate(x, at.y + cardH - pad - w * 0.13f) {
        for (i in 0 until 9) {
            val v = Spectrum.sample.bands[i * 4] * w * 0.13f
            drawRoundRect(colors.at(i / 8f), Offset(room * i / 9f, w * 0.13f - v), Size(room / 15f, v), CornerRadius(w * 0.01f))
        }
    }
}

/** Every moving drawing, its colours and its size. */
@Composable
fun StageVizPanel(cover: ImageBitmap?, onClose: () -> Unit) {
    val style by StageStore.style.collectAsState()
    val viz = style.viz
    val arabic = LocalConfiguration.current.locales[0].language == "ar"
    fun set(change: (VizChoice) -> VizChoice) = StageStore.updateStyle { it.copy(viz = change(it.viz)) }

    Column(
        Modifier
            .widthIn(max = 640.dp)
            .fillMaxWidth()
            .fillMaxHeight(0.58f)
            .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
            .background(PanelColor)
            .clickable(remember { MutableInteractionSource() }, indication = null) { }
            .navigationBarsPadding(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.stage_viz_title),
                color = Color.White,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            StageButton(AppIcons.Close, R.string.stage_close, onClick = onClose)
        }
        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Choice(stringResource(R.string.stage_no_effects), selected = viz.kind == null) { set { it.copy(id = "") } }
            VizColors.entries.forEach { c ->
                Box(
                    Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .border(2.dp, if (viz.palette == c) Color.White else Color.Transparent, CircleShape)
                        .padding(6.dp)
                        .clip(CircleShape)
                        .background(Brush.linearGradient(List(5) { c.at(it / 4f * 0.95f) }))
                        .clickable { set { it.copy(colors = c.name) } },
                )
            }
        }
        if (viz.kind != null) {
            Row(Modifier.padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.stage_size), color = Color.White, fontSize = 14.sp)
                Slider(
                    value = viz.size,
                    onValueChange = { v -> set { it.copy(size = v) } },
                    valueRange = 0.4f..1.35f,
                    colors = SliderDefaults.colors(
                        thumbColor = Color.White,
                        activeTrackColor = Color.White,
                        inactiveTrackColor = Color.White.copy(alpha = 0.25f),
                    ),
                    modifier = Modifier.weight(1f),
                )
            }
            Text(
                stringResource(R.string.stage_viz_drag),
                color = Color.White.copy(alpha = 0.75f),
                fontSize = 14.sp,
                modifier = Modifier.padding(horizontal = 20.dp),
            )
        }
        LazyVerticalGrid(
            columns = GridCells.Adaptive(104.dp),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f),
        ) {
            items(Viz.entries, key = { it.name }) { kind ->
                val on = viz.kind == kind
                val shape = RoundedCornerShape(16.dp)
                Column(
                    Modifier.clip(shape).clickable { set { it.copy(id = if (on) "" else kind.name) } },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .aspectRatio(1.15f)
                            .clip(shape)
                            .background(Brush.linearGradient(listOf(Color(0xFF2C4A55), Color(0xFF1B2030))))
                            .border(3.dp, if (on) Color(0xFFFFD166) else Color.Transparent, shape)
                            .padding(10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        when (kind.frame) {
                            VizFrame.WIDE -> Canvas(Modifier.fillMaxWidth().aspectRatio(1.9f)) { drawViz(kind, Spectrum.sample, 1.3f, viz.palette, cover) }
                            VizFrame.ROUND -> Canvas(Modifier.fillMaxHeight().aspectRatio(1f)) { drawViz(kind, Spectrum.sample, 1.3f, viz.palette, cover) }
                            else -> Canvas(Modifier.fillMaxSize()) { glassIcon(kind, cover, viz.palette) }
                        }
                    }
                    Text(
                        if (arabic) kind.arabic else kind.english,
                        color = if (on) Color(0xFFFFD166) else Color.White,
                        fontSize = 13.sp,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

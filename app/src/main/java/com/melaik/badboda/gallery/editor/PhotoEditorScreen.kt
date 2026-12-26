package com.melaik.badboda.gallery.editor

import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.fillMaxHeight
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.RectF
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.text.Layout
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FormatAlignLeft
import androidx.compose.material.icons.automirrored.rounded.FormatAlignRight
import androidx.compose.material.icons.automirrored.rounded.RotateLeft
import androidx.compose.material.icons.automirrored.rounded.RotateRight
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.FormatAlignCenter
import androidx.compose.material.icons.rounded.Rotate90DegreesCw
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import com.melaik.badboda.R
import com.melaik.badboda.core.ui.components.LocalTopLevelBottomBarVisibleSetter
import com.melaik.badboda.gallery.PhotoLibrary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

private enum class Tool(val icon: ImageVector, val label: Int) {
    CROP(Icons.Rounded.Crop, R.string.editor_crop),
    ROTATE(Icons.Rounded.Rotate90DegreesCw, R.string.editor_rotate),
    FILTER(Icons.Rounded.AutoAwesome, R.string.editor_filters),
    ADJUST(Icons.Rounded.Tune, R.string.editor_adjust),
    TEXT(Icons.Rounded.TextFields, R.string.editor_text),
    DRAW(Icons.Rounded.Brush, R.string.editor_draw),
}

private suspend fun loadBitmap(context: Context, uri: Uri, maxSize: Int): Bitmap? = runCatching {
    val r = context.imageLoader.execute(ImageRequest.Builder(context).data(uri).size(maxSize).allowHardware(false).build())
    r.image?.toBitmap()?.copy(Bitmap.Config.ARGB_8888, true)
}.getOrNull()

/** Photo editor: crop, rotate, filters, light, text and drawing. Saves a new copy. */
@Composable
fun PhotoEditorScreen(uri: Uri, name: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val setBar = LocalTopLevelBottomBarVisibleSetter.current
    DisposableEffect(Unit) {
        setBar(false)
        onDispose { setBar(true) }
    }

    var src by remember { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(uri) { src = withContext(Dispatchers.IO) { loadBitmap(context, uri, 1600) } }
    var state by remember { mutableStateOf(EditState()) }
    val history = remember { mutableStateListOf<EditState>() }
    fun commit(new: EditState) {
        if (new != state) {
            history += state
            if (history.size > 40) history.removeAt(0)
        }
        state = new
    }
    var tool by remember { mutableStateOf(Tool.CROP) }
    var aspect by remember { mutableStateOf<Float?>(null) }
    var selectedText by remember { mutableStateOf<Long?>(null) }
    var editingText by remember { mutableStateOf<TextItem?>(null) }
    var colorFor by remember { mutableStateOf<String?>(null) } // "text", "textbg", "draw"
    var drawColor by remember { mutableStateOf(android.graphics.Color.RED) }
    var drawWidth by remember { mutableStateOf(0.012f) }
    var saving by remember { mutableStateOf(false) }
    var confirmLeave by remember { mutableStateOf(false) }
    val changed = state != EditState()
    BackHandler { if (changed) confirmLeave = true else onBack() }

    val fonts = rememberTypefaces(state.texts.map { it.font } + "")

    // previews, worked out in the background: the finished picture and (for cropping) the uncropped one
    var preview by remember { mutableStateOf<Bitmap?>(null) }
    var uncropped by remember { mutableStateOf<Bitmap?>(null) }
    val geoKey = listOf(state.quarterTurns, state.flipH, state.flipV, state.straighten, state.filter, state.adjust)
    LaunchedEffect(src, geoKey, state.crop, tool) {
        val s = src ?: return@LaunchedEffect
        val st = state
        withContext(Dispatchers.Default) {
            if (tool == Tool.CROP) {
                uncropped = EditEngine.color(EditEngine.geometry(s, st, crop = false), st)
            } else {
                preview = EditEngine.color(EditEngine.geometry(s, st, crop = true), st)
            }
        }
    }
    val filterThumb = remember(src) { src?.let { Bitmap.createScaledBitmap(it, 160, max(1, 160 * it.height / it.width), true) } }

    val savedText = stringResource(R.string.editor_saved)
    val failedText = stringResource(R.string.edit_failed)
    fun save() {
        saving = true
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val full = loadBitmap(context, uri, 4096) ?: error("load")
                    val out = EditEngine.export(full, state, fonts)
                    saveToGallery(context, out, name)
                    true
                }.getOrDefault(false)
            }
            saving = false
            Toast.makeText(context, if (ok) savedText else failedText, Toast.LENGTH_SHORT).show()
            if (ok) {
                PhotoLibrary.changed()
                onBack()
            }
        }
    }

    Column(Modifier.fillMaxSize().background(Color(0xFF0E0E10))) {
        // top bar
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { if (changed) confirmLeave = true else onBack() }) { Icon(Icons.Rounded.Close, null, tint = Color.White) }
            Text(stringResource(R.string.editor_title), color = Color.White, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            IconButton(onClick = { if (history.isNotEmpty()) state = history.removeAt(history.lastIndex) }, enabled = history.isNotEmpty()) {
                Icon(Icons.AutoMirrored.Rounded.Undo, stringResource(R.string.editor_undo), tint = if (history.isNotEmpty()) Color.White else Color.Gray)
            }
            Button(onClick = { save() }, enabled = !saving && src != null, modifier = Modifier.padding(end = 6.dp)) {
                Icon(Icons.Rounded.Check, null)
                Text(stringResource(R.string.editor_save), modifier = Modifier.padding(start = 4.dp))
            }
        }

        val pictureArea: @Composable (Modifier) -> Unit = { mod ->
        // the picture
        Box(mod.padding(10.dp), contentAlignment = Alignment.Center) {
            val bmp = if (tool == Tool.CROP) uncropped else preview
            if (bmp == null) {
                CircularProgressIndicator()
            } else if (tool == Tool.CROP) {
                CropView(bmp, state.crop, aspect) { r, done -> if (done) commit(state.copy(crop = r)) else state = state.copy(crop = r) }
            } else {
                PictureView(
                    bmp = bmp,
                    state = state,
                    fonts = fonts,
                    tool = tool,
                    selectedText = selectedText,
                    drawColor = drawColor,
                    drawWidth = drawWidth,
                    onSelectText = { selectedText = it },
                    onMoveText = { id, x, y, done ->
                        val new = state.copy(texts = state.texts.map { if (it.id == id) it.copy(x = x, y = y) else it })
                        if (done) commit(new) else state = new
                    },
                    onStroke = { commit(state.copy(strokes = state.strokes + it)) },
                )
            }
            if (saving) {
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.5f)), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            }
        }

        }
        val optionsArea: @Composable (Modifier) -> Unit = { mod ->
        // tool options
        Column(
            mod.background(Color(0xFF1A1A1E)).padding(horizontal = 12.dp, vertical = 8.dp).heightIn(min = 110.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            when (tool) {
                Tool.CROP -> CropPanel(src, state, aspect, onAspect = { a ->
                    aspect = a
                    val s = src ?: return@CropPanel
                    val (tw, th) = EditEngine.turnedSize(s.width, s.height, state)
                    commit(state.copy(crop = if (a == null) RectF(0f, 0f, 1f, 1f) else fitAspect(a, tw, th)))
                })
                Tool.ROTATE -> RotatePanel(state, onChange = { commit(it) }, onLive = { state = it })
                Tool.FILTER -> FilterPanel(filterThumb, state.filter) { commit(state.copy(filter = it)) }
                Tool.ADJUST -> AdjustPanel(state.adjust, onLive = { state = state.copy(adjust = it) }, onDone = { before -> history += state.copy(adjust = before) })
                Tool.TEXT -> TextPanel(
                    item = state.texts.firstOrNull { it.id == selectedText },
                    fonts = fonts,
                    onAdd = { editingText = TextItem(id = System.nanoTime(), text = "") },
                    onEdit = { editingText = it },
                    onChange = { t -> commit(state.copy(texts = state.texts.map { if (it.id == t.id) t else it })) },
                    onLive = { t -> state = state.copy(texts = state.texts.map { if (it.id == t.id) t else it }) },
                    onDelete = { t ->
                        commit(state.copy(texts = state.texts.filterNot { it.id == t.id }))
                        selectedText = null
                    },
                    onColor = { colorFor = it },
                )
                Tool.DRAW -> DrawPanel(
                    color = drawColor,
                    width = drawWidth,
                    onColor = { drawColor = it },
                    onMoreColors = { colorFor = "draw" },
                    onWidth = { drawWidth = it },
                    onUndoStroke = { if (state.strokes.isNotEmpty()) commit(state.copy(strokes = state.strokes.dropLast(1))) },
                    onClear = { commit(state.copy(strokes = emptyList())) },
                )
            }
        }
        }
        val toolsArea: @Composable (Modifier) -> Unit = { mod ->
        // tools
        Row(
            mod.background(Color(0xFF1A1A1E)).navigationBarsPadding().horizontalScroll(rememberScrollState())
                .padding(horizontal = 6.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            Tool.entries.forEach { t ->
                val on = t == tool
                Column(
                    Modifier.clip(RoundedCornerShape(14.dp)).clickable { tool = t }.padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(t.icon, null, tint = if (on) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.7f))
                    Text(
                        stringResource(t.label),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (on) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.7f),
                    )
                }
            }
        }
        }
        val config = androidx.compose.ui.platform.LocalConfiguration.current
        if (config.screenWidthDp > config.screenHeightDp && config.screenWidthDp >= 560) {
            // landscape: picture on the left, the tool's options and the tools on the right
            Row(Modifier.weight(1f).fillMaxWidth()) {
                pictureArea(Modifier.weight(0.6f).fillMaxHeight())
                Column(Modifier.weight(0.4f).fillMaxHeight().background(Color(0xFF1A1A1E))) {
                    optionsArea(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()))
                    toolsArea(Modifier.fillMaxWidth())
                }
            }
        } else {
            pictureArea(Modifier.weight(1f).fillMaxWidth())
            optionsArea(Modifier.fillMaxWidth())
            toolsArea(Modifier.fillMaxWidth())
        }
    }

    editingText?.let { t ->
        var value by remember(t.id) { mutableStateOf(t.text) }
        AlertDialog(
            onDismissRequest = { editingText = null },
            title = { Text(stringResource(R.string.editor_text)) },
            text = { OutlinedTextField(value = value, onValueChange = { value = it }, minLines = 2) },
            confirmButton = {
                TextButton(onClick = {
                    editingText = null
                    if (value.isNotBlank()) {
                        val exists = state.texts.any { it.id == t.id }
                        commit(
                            if (exists) state.copy(texts = state.texts.map { if (it.id == t.id) it.copy(text = value) else it })
                            else state.copy(texts = state.texts + t.copy(text = value)),
                        )
                        selectedText = t.id
                    }
                }) { Text(stringResource(R.string.lib_ok)) }
            },
            dismissButton = { TextButton(onClick = { editingText = null }) { Text(stringResource(R.string.lib_cancel)) } },
        )
    }
    colorFor?.let { which ->
        val current = state.texts.firstOrNull { it.id == selectedText }
        ColorPickerDialog(
            initial = when (which) {
                "text" -> current?.color ?: android.graphics.Color.WHITE
                "textbg" -> current?.backgroundColor ?: android.graphics.Color.BLACK
                else -> drawColor
            },
            onDismiss = { colorFor = null },
        ) { c ->
            colorFor = null
            when (which) {
                "draw" -> drawColor = c
                "text" -> current?.let { t -> commit(state.copy(texts = state.texts.map { if (it.id == t.id) it.copy(color = c) else it })) }
                "textbg" -> current?.let { t -> commit(state.copy(texts = state.texts.map { if (it.id == t.id) it.copy(backgroundColor = c) else it })) }
            }
        }
    }
    if (confirmLeave) {
        AlertDialog(
            onDismissRequest = { confirmLeave = false },
            text = { Text(stringResource(R.string.editor_discard)) },
            confirmButton = { TextButton(onClick = { confirmLeave = false; onBack() }) { Text(stringResource(R.string.editor_discard_yes)) } },
            dismissButton = { TextButton(onClick = { confirmLeave = false }) { Text(stringResource(R.string.lib_cancel)) } },
        )
    }
}

/** Biggest centered crop with this width/height ratio, as fractions of the picture. */
private fun fitAspect(ratio: Float, w: Int, h: Int): RectF {
    val pictureRatio = w.toFloat() / h
    return if (ratio > pictureRatio) {
        val hn = pictureRatio / ratio
        RectF(0f, (1 - hn) / 2, 1f, (1 + hn) / 2)
    } else {
        val wn = ratio / pictureRatio
        RectF((1 - wn) / 2, 0f, (1 + wn) / 2, 1f)
    }
}

private fun fitRect(bw: Int, bh: Int, box: IntSize): Rect {
    if (box.width == 0 || box.height == 0) return Rect.Zero
    val scale = min(box.width.toFloat() / bw, box.height.toFloat() / bh)
    val w = bw * scale
    val h = bh * scale
    val l = (box.width - w) / 2
    val t = (box.height - h) / 2
    return Rect(l, t, l + w, t + h)
}

@Composable
private fun PictureView(
    bmp: Bitmap,
    state: EditState,
    fonts: Map<String, android.graphics.Typeface>,
    tool: Tool,
    selectedText: Long?,
    drawColor: Int,
    drawWidth: Float,
    onSelectText: (Long?) -> Unit,
    onMoveText: (Long, Float, Float, Boolean) -> Unit,
    onStroke: (InkStroke) -> Unit,
) {
    var box by remember { mutableStateOf(IntSize.Zero) }
    val image = remember(bmp) { bmp.asImageBitmap() }
    var boxes by remember { mutableStateOf<Map<Long, RectF>>(emptyMap()) }
    var live by remember { mutableStateOf<InkStroke?>(null) }
    val dst = fitRect(bmp.width, bmp.height, box)
    fun norm(o: Offset) = ((o.x - dst.left) / dst.width).coerceIn(0f, 1f) to ((o.y - dst.top) / dst.height).coerceIn(0f, 1f)
    fun textAt(o: Offset): Long? {
        val px = (o.x - dst.left) / dst.width * bmp.width
        val py = (o.y - dst.top) / dst.height * bmp.height
        return boxes.entries.lastOrNull { it.value.contains(px, py) }?.key
    }
    val toolInput = when (tool) {
        Tool.DRAW -> Modifier.pointerInput(drawColor, drawWidth, dst) {
            detectDragGestures(
                onDragStart = { live = InkStroke(listOf(norm(it)), drawColor, drawWidth) },
                onDrag = { change, _ -> live = live?.let { it.copy(points = it.points + norm(change.position)) } },
                onDragEnd = { live?.let(onStroke); live = null },
                onDragCancel = { live = null },
            )
        }
        Tool.TEXT -> Modifier
            .pointerInput(boxes, dst) { detectTapGestures { onSelectText(textAt(it)) } }
            .pointerInput(boxes, dst, selectedText) {
                var dragging: Long? = null
                var start = Offset.Zero
                var startPos = 0f to 0f
                var lastPos = 0f to 0f
                detectDragGestures(
                    onDragStart = { o ->
                        dragging = textAt(o) ?: selectedText
                        dragging?.let { id ->
                            onSelectText(id)
                            start = o
                            val t = state.texts.first { it.id == id }
                            startPos = t.x to t.y
                            lastPos = startPos
                        }
                    },
                    onDrag = { change, _ ->
                        val id = dragging ?: return@detectDragGestures
                        val d = change.position - start
                        lastPos = (startPos.first + d.x / dst.width).coerceIn(0f, 1f) to (startPos.second + d.y / dst.height).coerceIn(0f, 1f)
                        onMoveText(id, lastPos.first, lastPos.second, false)
                    },
                    onDragEnd = {
                        val id = dragging ?: return@detectDragGestures
                        onMoveText(id, lastPos.first, lastPos.second, true)
                        dragging = null
                    },
                )
            }
        else -> Modifier
    }
    Canvas(Modifier.fillMaxSize().onSizeChanged { box = it }.then(toolInput)) {
        if (dst == Rect.Zero) return@Canvas
        drawImage(
            image,
            dstOffset = androidx.compose.ui.unit.IntOffset(dst.left.toInt(), dst.top.toInt()),
            dstSize = IntSize(dst.width.toInt(), dst.height.toInt()),
            filterQuality = androidx.compose.ui.graphics.FilterQuality.High,
        )
        drawIntoCanvas { c ->
            val nc = c.nativeCanvas
            nc.save()
            nc.translate(dst.left, dst.top)
            val k = dst.width / bmp.width
            nc.scale(k, k)
            boxes = EditEngine.overlays(nc, bmp.width, bmp.height, state, fonts, live)
            nc.restore()
        }
        if (tool == Tool.TEXT) {
            boxes[selectedText]?.let { r ->
                val k = dst.width / bmp.width
                drawRect(
                    Color.White,
                    topLeft = Offset(dst.left + r.left * k, dst.top + r.top * k),
                    size = Size(r.width() * k, r.height() * k),
                    style = Stroke(1.5.dp.toPx(), pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(12f, 8f))),
                )
            }
        }
    }
}

/** The picture with a frame you can drag by its corners, sides or middle. */
@Composable
private fun CropView(bmp: Bitmap, crop: RectF, aspect: Float?, onChange: (RectF, Boolean) -> Unit) {
    var box by remember { mutableStateOf(IntSize.Zero) }
    val image = remember(bmp) { bmp.asImageBitmap() }
    val dst = fitRect(bmp.width, bmp.height, box)
    val handle = with(LocalDensity.current) { 30.dp.toPx() }
    val latest = androidx.compose.runtime.rememberUpdatedState(crop)
    Canvas(
        Modifier.fillMaxSize().onSizeChanged { box = it }.pointerInput(dst, aspect) {
            awaitEachGesture {
                val down = awaitFirstDown()
                val c0 = RectF(latest.value)
                val r = Rect(dst.left + c0.left * dst.width, dst.top + c0.top * dst.height, dst.left + c0.right * dst.width, dst.top + c0.bottom * dst.height)
                val p = down.position
                val left = abs(p.x - r.left) < handle
                val right = abs(p.x - r.right) < handle
                val top = abs(p.y - r.top) < handle
                val bottom = abs(p.y - r.bottom) < handle
                val inside = r.contains(p)
                if (!(left || right || top || bottom || inside)) return@awaitEachGesture
                val move = inside && !(left || right || top || bottom)
                val minN = 0.06f
                var current = RectF(c0)
                while (true) {
                    val e = awaitPointerEvent()
                    val ch = e.changes.firstOrNull { it.id == down.id } ?: break
                    if (!ch.pressed) break
                    ch.consume()
                    val dx = (ch.position.x - p.x) / dst.width
                    val dy = (ch.position.y - p.y) / dst.height
                    val n = RectF(c0)
                    if (move) {
                        val w = c0.width()
                        val h = c0.height()
                        n.left = (c0.left + dx).coerceIn(0f, 1f - w)
                        n.top = (c0.top + dy).coerceIn(0f, 1f - h)
                        n.right = n.left + w
                        n.bottom = n.top + h
                    } else {
                        if (left) n.left = (c0.left + dx).coerceIn(0f, n.right - minN)
                        if (right) n.right = (c0.right + dx).coerceIn(n.left + minN, 1f)
                        if (top) n.top = (c0.top + dy).coerceIn(0f, n.bottom - minN)
                        if (bottom) n.bottom = (c0.bottom + dy).coerceIn(n.top + minN, 1f)
                        if (aspect != null) {
                            // keep the chosen shape: height follows width
                            val hn = n.width() * bmp.width / (bmp.height * aspect)
                            if (top && !bottom) n.top = (n.bottom - hn).coerceAtLeast(0f) else n.bottom = (n.top + hn).coerceAtMost(1f)
                            val wn = n.height() * bmp.height * aspect / bmp.width
                            if (left && !right) n.left = n.right - wn else n.right = n.left + wn
                        }
                    }
                    current = n
                    onChange(n, false)
                }
                onChange(current, true)
            }
        },
    ) {
        if (dst == Rect.Zero) return@Canvas
        drawImage(
            image,
            dstOffset = androidx.compose.ui.unit.IntOffset(dst.left.toInt(), dst.top.toInt()),
            dstSize = IntSize(dst.width.toInt(), dst.height.toInt()),
        )
        val r = Rect(dst.left + crop.left * dst.width, dst.top + crop.top * dst.height, dst.left + crop.right * dst.width, dst.top + crop.bottom * dst.height)
        val shade = Color.Black.copy(alpha = 0.55f)
        drawRect(shade, Offset(dst.left, dst.top), Size(dst.width, r.top - dst.top))
        drawRect(shade, Offset(dst.left, r.bottom), Size(dst.width, dst.bottom - r.bottom))
        drawRect(shade, Offset(dst.left, r.top), Size(r.left - dst.left, r.height))
        drawRect(shade, Offset(r.right, r.top), Size(dst.right - r.right, r.height))
        drawRect(Color.White, r.topLeft, r.size, style = Stroke(2.dp.toPx()))
        for (i in 1..2) {
            drawLine(Color.White.copy(alpha = 0.4f), Offset(r.left + r.width * i / 3, r.top), Offset(r.left + r.width * i / 3, r.bottom), 1.dp.toPx())
            drawLine(Color.White.copy(alpha = 0.4f), Offset(r.left, r.top + r.height * i / 3), Offset(r.right, r.top + r.height * i / 3), 1.dp.toPx())
        }
        val l = 18.dp.toPx()
        val w = 4.dp.toPx()
        listOf(r.topLeft to Offset(1f, 1f), r.topRight to Offset(-1f, 1f), r.bottomLeft to Offset(1f, -1f), r.bottomRight to Offset(-1f, -1f)).forEach { (pt, d) ->
            drawLine(Color.White, pt, Offset(pt.x + l * d.x, pt.y), w)
            drawLine(Color.White, pt, Offset(pt.x, pt.y + l * d.y), w)
        }
    }
}

@Composable
private fun Chip(label: String, on: Boolean, onClick: () -> Unit) {
    Text(
        label,
        style = MaterialTheme.typography.labelLarge,
        color = if (on) MaterialTheme.colorScheme.onPrimary else Color.White,
        modifier = Modifier.clip(RoundedCornerShape(50))
            .background(if (on) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.1f))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 7.dp),
    )
}

@Composable
private fun CropPanel(src: Bitmap?, state: EditState, aspect: Float?, onAspect: (Float?) -> Unit) {
    val (tw, th) = src?.let { EditEngine.turnedSize(it.width, it.height, state) } ?: (1 to 1)
    val options = listOf(
        stringResource(R.string.editor_free) to null,
        stringResource(R.string.editor_original) to tw.toFloat() / th,
        "1:1" to 1f, "4:5" to 4f / 5, "3:4" to 3f / 4, "2:3" to 2f / 3, "9:16" to 9f / 16,
        "16:9" to 16f / 9, "3:2" to 3f / 2, "4:3" to 4f / 3,
    )
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(options) { (label, a) -> Chip(label, a == aspect) { onAspect(a) } }
    }
    Text(stringResource(R.string.editor_crop_hint), color = Color.White.copy(alpha = 0.6f), style = MaterialTheme.typography.bodySmall)
}

@Composable
private fun RotatePanel(state: EditState, onChange: (EditState) -> Unit, onLive: (EditState) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        fun turn(by: Int) = state.copy(quarterTurns = (state.quarterTurns + by + 4) % 4, crop = RectF(0f, 0f, 1f, 1f))
        RoundIcon(Icons.AutoMirrored.Rounded.RotateLeft, stringResource(R.string.editor_rotate_left)) { onChange(turn(-1)) }
        RoundIcon(Icons.AutoMirrored.Rounded.RotateRight, stringResource(R.string.editor_rotate_right)) { onChange(turn(1)) }
        RoundIcon(Icons.Rounded.Flip, stringResource(R.string.editor_flip_h)) { onChange(state.copy(flipH = !state.flipH)) }
        RoundIcon(Icons.Rounded.Flip, stringResource(R.string.editor_flip_v), rotate = 90f) { onChange(state.copy(flipV = !state.flipV)) }
    }
    var before by remember { mutableStateOf<EditState?>(null) }
    Text(stringResource(R.string.editor_straighten) + "  " + state.straighten.toInt() + "°", color = Color.White, style = MaterialTheme.typography.bodySmall)
    Slider(
        value = state.straighten,
        onValueChange = {
            if (before == null) before = state
            onLive(state.copy(straighten = it.toInt().toFloat()))
        },
        onValueChangeFinished = {
            val b = before
            before = null
            if (b != null) {
                val now = state
                onLive(b)
                onChange(now)
            }
        },
        valueRange = -45f..45f,
    )
}

@Composable
private fun RoundIcon(icon: ImageVector, label: String, rotate: Float = 0f, onClick: () -> Unit) {
    Column(
        Modifier.clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick).padding(horizontal = 10.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, label, tint = Color.White, modifier = Modifier.size(26.dp).then(if (rotate != 0f) Modifier.rotate(rotate) else Modifier))
        Text(label, color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.labelSmall)
    }
}


@Composable
private fun FilterPanel(thumb: Bitmap?, selected: Int, onPick: (Int) -> Unit) {
    val image = remember(thumb) { thumb?.asImageBitmap() }
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(EditEngine.filters.size) { i ->
            val f = EditEngine.filters[i]
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable { onPick(i) }) {
                Box(
                    Modifier.size(64.dp).clip(RoundedCornerShape(10.dp))
                        .then(if (i == selected) Modifier.border(3.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(10.dp)) else Modifier),
                ) {
                    if (image != null) {
                        Image(
                            image,
                            null,
                            contentScale = ContentScale.Crop,
                            colorFilter = ColorFilter.colorMatrix(ColorMatrix(f.matrix)),
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
                Text(f.name, color = if (i == selected) MaterialTheme.colorScheme.primary else Color.White, style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@Composable
private fun AdjustPanel(adjust: Adjust, onLive: (Adjust) -> Unit, onDone: (Adjust) -> Unit) {
    var which by remember { mutableStateOf(0) }
    val names = listOf(
        R.string.editor_brightness, R.string.editor_contrast, R.string.editor_exposure, R.string.editor_saturation,
        R.string.editor_shadows, R.string.editor_highlights, R.string.editor_warmth, R.string.editor_vignette,
    )
    fun get(a: Adjust, i: Int) = when (i) {
        0 -> a.brightness; 1 -> a.contrast; 2 -> a.exposure; 3 -> a.saturation
        4 -> a.shadows; 5 -> a.highlights; 6 -> a.warmth; else -> a.vignette
    }
    fun set(a: Adjust, i: Int, v: Float) = when (i) {
        0 -> a.copy(brightness = v); 1 -> a.copy(contrast = v); 2 -> a.copy(exposure = v); 3 -> a.copy(saturation = v)
        4 -> a.copy(shadows = v); 5 -> a.copy(highlights = v); 6 -> a.copy(warmth = v); else -> a.copy(vignette = v)
    }
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(names.size) { i ->
            val v = get(adjust, i)
            Chip(stringResource(names[i]) + if (v != 0f) " " + (v * 100).toInt() else "", i == which) { which = i }
        }
    }
    var before by remember { mutableStateOf<Adjust?>(null) }
    Slider(
        value = get(adjust, which),
        onValueChange = {
            if (before == null) before = adjust
            onLive(set(adjust, which, (it * 100).toInt() / 100f))
        },
        onValueChangeFinished = {
            before?.let(onDone)
            before = null
        },
        valueRange = -1f..1f,
    )
}

@Composable
private fun TextPanel(
    item: TextItem?,
    fonts: Map<String, android.graphics.Typeface>,
    onAdd: () -> Unit,
    onEdit: (TextItem) -> Unit,
    onChange: (TextItem) -> Unit,
    onLive: (TextItem) -> Unit,
    onDelete: (TextItem) -> Unit,
    onColor: (String) -> Unit,
) {
    if (item == null) {
        Button(onClick = onAdd) {
            Icon(Icons.Rounded.Add, null)
            Text(stringResource(R.string.editor_add_text), modifier = Modifier.padding(start = 6.dp))
        }
        Text(stringResource(R.string.editor_text_hint), color = Color.White.copy(alpha = 0.6f), style = MaterialTheme.typography.bodySmall)
        return
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        IconButton(onClick = onAdd) { Icon(Icons.Rounded.Add, stringResource(R.string.editor_add_text), tint = Color.White) }
        IconButton(onClick = { onEdit(item) }) { Icon(Icons.Rounded.Edit, stringResource(R.string.lib_edit), tint = Color.White) }
        IconButton(onClick = { onDelete(item) }) { Icon(Icons.Rounded.Delete, stringResource(R.string.lib_delete), tint = Color.White) }
        IconButton(onClick = { onChange(item.copy(align = Layout.Alignment.ALIGN_NORMAL)) }) {
            Icon(Icons.AutoMirrored.Rounded.FormatAlignLeft, null, tint = if (item.align == Layout.Alignment.ALIGN_NORMAL) MaterialTheme.colorScheme.primary else Color.White)
        }
        IconButton(onClick = { onChange(item.copy(align = Layout.Alignment.ALIGN_CENTER)) }) {
            Icon(Icons.Rounded.FormatAlignCenter, null, tint = if (item.align == Layout.Alignment.ALIGN_CENTER) MaterialTheme.colorScheme.primary else Color.White)
        }
        IconButton(onClick = { onChange(item.copy(align = Layout.Alignment.ALIGN_OPPOSITE)) }) {
            Icon(Icons.AutoMirrored.Rounded.FormatAlignRight, null, tint = if (item.align == Layout.Alignment.ALIGN_OPPOSITE) MaterialTheme.colorScheme.primary else Color.White)
        }
    }
    // fonts, each name written in its own font
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(EditorFonts.names) { name ->
            val on = name == item.font
            Text(
                if (name.isBlank()) stringResource(R.string.sub_font_default) else "$name  أب",
                style = TextStyle(fontFamily = EditorFonts.family(name), fontSize = 15.sp),
                color = if (on) MaterialTheme.colorScheme.onPrimary else Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.clip(RoundedCornerShape(12.dp))
                    .background(if (on) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.1f))
                    .clickable { onChange(item.copy(font = name)) }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            )
        }
    }
    Row(Modifier.horizontalScroll(rememberScrollState())) { ColorRow(item.color, { onChange(item.copy(color = it)) }, { onColor("text") }) }
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        item { Chip(stringResource(R.string.editor_bold), item.bold) { onChange(item.copy(bold = !item.bold)) } }
        item { Chip(stringResource(R.string.editor_italic), item.italic) { onChange(item.copy(italic = !item.italic)) } }
        item { Chip(stringResource(R.string.editor_outline), item.outline) { onChange(item.copy(outline = !item.outline)) } }
        item { Chip(stringResource(R.string.editor_shadow), item.shadow) { onChange(item.copy(shadow = !item.shadow)) } }
        item { Chip(stringResource(R.string.sub_bg_box), item.background == TextBackground.BOX) { onChange(item.copy(background = if (item.background == TextBackground.BOX) TextBackground.NONE else TextBackground.BOX)) } }
        item { Chip(stringResource(R.string.editor_semi_box), item.background == TextBackground.SEMI) { onChange(item.copy(background = if (item.background == TextBackground.SEMI) TextBackground.NONE else TextBackground.SEMI)) } }
        if (item.background != TextBackground.NONE) item { Chip(stringResource(R.string.editor_box_color), false) { onColor("textbg") } }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.sub_size), color = Color.White, style = MaterialTheme.typography.bodySmall, modifier = Modifier.width(56.dp))
        Slider(value = item.size, onValueChange = { onLive(item.copy(size = it)) }, onValueChangeFinished = { onChange(item) }, valueRange = 0.02f..0.3f, modifier = Modifier.weight(1f))
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.editor_rotate), color = Color.White, style = MaterialTheme.typography.bodySmall, modifier = Modifier.width(56.dp))
        Slider(value = item.rotation, onValueChange = { onLive(item.copy(rotation = it.toInt().toFloat())) }, onValueChangeFinished = { onChange(item) }, valueRange = -180f..180f, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun DrawPanel(
    color: Int,
    width: Float,
    onColor: (Int) -> Unit,
    onMoreColors: () -> Unit,
    onWidth: (Float) -> Unit,
    onUndoStroke: () -> Unit,
    onClear: () -> Unit,
) {
    Row(Modifier.horizontalScroll(rememberScrollState())) { ColorRow(color, onColor, onMoreColors) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.editor_pen_size), color = Color.White, style = MaterialTheme.typography.bodySmall, modifier = Modifier.width(56.dp))
        Slider(value = width, onValueChange = onWidth, valueRange = 0.003f..0.06f, modifier = Modifier.weight(1f))
        Box(Modifier.padding(start = 8.dp).size((6 + width * 400).dp.coerceAtMost(30.dp)).clip(androidx.compose.foundation.shape.CircleShape).background(Color(color)))
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Chip(stringResource(R.string.editor_undo_line), false, onUndoStroke)
        Chip(stringResource(R.string.editor_clear_drawing), false, onClear)
    }
}

/** Saves the picture as a new photo in Pictures/Badboda. */
@Suppress("DEPRECATION")
private fun saveToGallery(context: Context, bmp: Bitmap, original: String) {
    val base = original.substringBeforeLast('.').ifBlank { "photo" }
    val name = "${base}_edit_${System.currentTimeMillis() % 1_000_000}.jpg"
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
            put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Badboda")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val col = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val target = context.contentResolver.insert(col, values) ?: error("insert")
        context.contentResolver.openOutputStream(target)!!.use { bmp.compress(Bitmap.CompressFormat.JPEG, 95, it) }
        values.clear()
        values.put(MediaStore.MediaColumns.IS_PENDING, 0)
        context.contentResolver.update(target, values, null, null)
    } else {
        val dir = java.io.File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "Badboda").apply { mkdirs() }
        val f = java.io.File(dir, name)
        f.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 95, it) }
        android.media.MediaScannerConnection.scanFile(context, arrayOf(f.absolutePath), arrayOf("image/jpeg"), null)
    }
}

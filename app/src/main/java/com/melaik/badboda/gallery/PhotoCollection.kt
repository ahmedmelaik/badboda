package com.melaik.badboda.gallery

import com.melaik.badboda.core.common.tvFocusItem
import androidx.compose.material.icons.rounded.Check
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.ViewQuilt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.melaik.badboda.R
import com.melaik.badboda.core.ui.components.LocalTopLevelBottomBarVisibleSetter
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class PhotoLayout { GRID, MASONRY, METRO }

/** The photo grid's look and how many pictures fit in a row (changed by pinching). */
object GalleryPrefs {
    var layout by mutableStateOf(PhotoLayout.GRID)
    var columns by mutableIntStateOf(4)
    private var loaded = false

    fun load(context: Context) {
        if (loaded) return
        loaded = true
        val p = context.getSharedPreferences("gallery", Context.MODE_PRIVATE)
        layout = runCatching { PhotoLayout.valueOf(p.getString("layout", null)!!) }.getOrDefault(PhotoLayout.GRID)
        columns = p.getInt("columns", 4)
    }

    fun save(context: Context) {
        context.getSharedPreferences("gallery", Context.MODE_PRIVATE).edit()
            .putString("layout", layout.name).putInt("columns", columns).apply()
    }
}

/**
 * Photos by month in grid, masonry or metro style.
 * Long-press a photo to select it; keep the finger down and slide to select the ones next to it
 * (sliding down selects whole rows up to where you are). Pinch to show more or fewer per row.
 */
@Composable
fun PhotoCollection(
    title: String?,
    photos: List<Photo>,
    albums: List<String>,
    onBack: (() -> Unit)?,
    bottomPadding: Dp,
    header: (@Composable () -> Unit)?,
    onOpen: (Photo) -> Unit,
    onChanged: () -> Unit,
) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { GalleryPrefs.load(context) }
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    var selected by remember { mutableStateOf(setOf<Long>()) }
    val selecting = selected.isNotEmpty()
    BackHandler(enabled = selecting) { selected = emptySet() }
    val setBar = LocalTopLevelBottomBarVisibleSetter.current
    LaunchedEffect(selecting) { setBar(!selecting) }
    DisposableEffect(Unit) { onDispose { setBar(true) } }

    val months = remember(photos) {
        val f = SimpleDateFormat("MMMM yyyy", Locale.getDefault())
        photos.groupBy { f.format(Date(it.dateTaken)) }.toList()
    }
    val indexOf = remember(photos) { photos.withIndex().associate { (i, p) -> p.id to i } }

    // where each visible photo is on screen, to know which one is under the finger
    val bounds = remember { HashMap<Long, Rect>() }
    var origin by remember { mutableStateOf(Offset.Zero) }
    fun idAt(rootPos: Offset): Long? = bounds.entries.firstOrNull { it.value.contains(rootPos) }?.key

    // drag-select state
    var anchor by remember { mutableIntStateOf(-1) }
    var base by remember { mutableStateOf(setOf<Long>()) }
    var adding by remember { mutableStateOf(true) }
    var lastPointer by remember { mutableStateOf<Offset?>(null) }
    var autoScroll by remember { mutableFloatStateOf(0f) }
    fun selectTo(index: Int) {
        if (anchor < 0) return
        val range = photos.subList(minOf(anchor, index), maxOf(anchor, index) + 1).map { it.id }
        selected = if (adding) base + range else base - range.toSet()
    }

    // each album (and the all-photos list) keeps its scroll spot per layout
    val spot = "photos:" + (title ?: "all")
    val gridState = com.melaik.badboda.core.common.rememberGridSpot("$spot:grid")
    val staggeredState = com.melaik.badboda.core.common.rememberStaggeredSpot("$spot:masonry")
    val listState = com.melaik.badboda.core.common.rememberListSpot("$spot:metro")
    val scrollable: ScrollableState = when (GalleryPrefs.layout) {
        PhotoLayout.GRID -> gridState
        PhotoLayout.MASONRY -> staggeredState
        PhotoLayout.METRO -> listState
    }
    LaunchedEffect(autoScroll) {
        while (autoScroll != 0f) {
            scrollable.scrollBy(autoScroll)
            lastPointer?.let { p -> idAt(p)?.let { id -> indexOf[id]?.let(::selectTo) } }
            delay(16)
        }
    }

    // ---- actions ----
    var dialog by remember { mutableStateOf<String?>(null) } // "move" or "copy"
    var confirmDelete by remember { mutableStateOf(false) }
    var pending by remember { mutableStateOf<(() -> Unit)?>(null) }
    val consent = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { res ->
        if (res.resultCode == Activity.RESULT_OK) pending?.invoke()
        pending = null
    }
    val chosen = photos.filter { it.id in selected }
    val failed = stringResource(R.string.lib_failed)
    val movedText = stringResource(R.string.lib_done_moved)
    val copiedText = stringResource(R.string.lib_done_copied)
    val deletedText = stringResource(R.string.lib_done_deleted)
    fun toast(t: String) = Toast.makeText(context, t, Toast.LENGTH_SHORT).show()
    fun done() {
        selected = emptySet()
        com.melaik.badboda.core.common.MediaChanges.images.set(true)
        onChanged()
    }

    val firstId = photos.firstOrNull()?.id
    val itemModifier: (Photo) -> Modifier = { p ->
        Modifier
            .tvFocusItem("photos:" + (title ?: "all"), p.id.toString(), first = title != null && p.id == firstId)
            .clickable {
                if (selecting) {
                    selected = if (p.id in selected) selected - p.id else selected + p.id
                } else {
                    onOpen(p)
                }
            }
    }

    Column(Modifier.fillMaxSize()) {
        // top: the header stays the same height while selecting (the selection bar is drawn over it),
        // so the photos don't jump away from under the finger
        Box(Modifier.fillMaxWidth().padding(horizontal = 10.dp)) {
            Box(Modifier.fillMaxWidth().graphicsLayer { alpha = if (selecting) 0f else 1f }) {
            Column {
                if (header != null) header()
                if (title != null) {
                    Row(Modifier.statusBarsPadding().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (onBack != null) IconButton(onClick = onBack, enabled = !selecting) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, null) }
                        Column(Modifier.weight(1f)) {
                            Text(title, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                stringResource(R.string.photos_count, photos.size),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        LayoutPicker(enabled = !selecting)
                    }
                }
            }
            // the layout choice is one button with a menu, so it doesn't take a row of its own
            if (title == null) {
                Box(Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(top = 4.dp)) {
                    LayoutPicker(enabled = !selecting)
                }
            }
            }
            if (selecting) {
                Row(
                    Modifier.matchParentSize().statusBarsPadding().background(MaterialTheme.colorScheme.background.copy(alpha = 0f)),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = { selected = emptySet() }) { Icon(Icons.Rounded.Close, null) }
                    Text(stringResource(R.string.lib_selected, selected.size), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                    IconButton(onClick = { selected = photos.map { it.id }.toSet() }) {
                        Icon(Icons.Rounded.SelectAll, stringResource(R.string.lib_select_all))
                    }
                }
            }
        }

        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .onGloballyPositioned { origin = it.positionInRoot() }
                // pinch: fewer / more photos per row
                .pointerInput(Unit) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        var zoom = 1f
                        do {
                            val e = awaitPointerEvent(PointerEventPass.Initial)
                            if (e.changes.count { it.pressed } >= 2) {
                                zoom *= e.calculateZoom()
                                e.changes.forEach { it.consume() }
                                if (zoom > 1.3f) {
                                    GalleryPrefs.columns = (GalleryPrefs.columns - 1).coerceAtLeast(2)
                                    GalleryPrefs.save(context)
                                    zoom = 1f
                                } else if (zoom < 0.77f) {
                                    GalleryPrefs.columns = (GalleryPrefs.columns + 1).coerceAtMost(8)
                                    GalleryPrefs.save(context)
                                    zoom = 1f
                                }
                            }
                        } while (e.changes.any { it.pressed })
                    }
                }
                // long-press, then slide to select
                .pointerInput(photos) {
                    detectDragGesturesAfterLongPress(
                        onDragStart = { local ->
                            val id = idAt(local + origin) ?: return@detectDragGesturesAfterLongPress
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            anchor = indexOf[id] ?: -1
                            base = selected
                            adding = id !in selected
                            selectTo(anchor)
                        },
                        onDrag = { change, _ ->
                            change.consume()
                            val p = change.position + origin
                            lastPointer = p
                            idAt(p)?.let { id -> indexOf[id]?.let(::selectTo) }
                            val edge = 90f
                            autoScroll = when {
                                change.position.y > size.height - edge -> 14f
                                change.position.y < edge -> -14f
                                else -> 0f
                            }
                        },
                        onDragEnd = {
                            autoScroll = 0f
                            anchor = -1
                        },
                        onDragCancel = {
                            autoScroll = 0f
                            anchor = -1
                        },
                    )
                },
        ) {
            val cols = GalleryPrefs.columns
            val pad = PaddingValues(start = 6.dp, end = 6.dp, bottom = if (selecting) 90.dp else bottomPadding + 24.dp)
            when (GalleryPrefs.layout) {
                PhotoLayout.GRID -> LazyVerticalGrid(
                    columns = GridCells.Fixed(cols),
                    state = gridState,
                    contentPadding = pad,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    if (photos.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) { Empty() }
                    months.forEach { (month, list) ->
                        item(span = { GridItemSpan(maxLineSpan) }, key = "m:$month") { MonthTitle(month) }
                        items(list.size, key = { list[it].id }) { i ->
                            val p = list[i]
                            SelectableThumb(p, selecting, p.id in selected, itemModifier(p).aspectRatio(1f), RoundedCornerShape(4.dp), bounds)
                        }
                    }
                }
                PhotoLayout.MASONRY -> LazyVerticalStaggeredGrid(
                    columns = StaggeredGridCells.Fixed(cols.coerceAtMost(5)),
                    state = staggeredState,
                    contentPadding = pad,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalItemSpacing = 4.dp,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    if (photos.isEmpty()) item(span = StaggeredGridItemSpan.FullLine) { Empty() }
                    months.forEach { (month, list) ->
                        item(span = StaggeredGridItemSpan.FullLine, key = "m:$month") { MonthTitle(month) }
                        items(list.size, key = { list[it].id }) { i ->
                            val p = list[i]
                            val ratio = if (p.width > 0 && p.height > 0) (p.width.toFloat() / p.height).coerceIn(0.5f, 1.8f) else 1f
                            SelectableThumb(p, selecting, p.id in selected, itemModifier(p).aspectRatio(ratio), RoundedCornerShape(10.dp), bounds)
                        }
                    }
                }
                PhotoLayout.METRO -> LazyColumn(
                    state = listState,
                    contentPadding = pad,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    if (photos.isEmpty()) item { Empty() }
                    months.forEach { (month, list) ->
                        item(key = "m:$month") { MonthTitle(month) }
                        val rows = list.chunked(3)
                        items(rows.size, key = { "r:" + rows[it].first().id }) { r ->
                            MetroRow(rows[r], r % 4, selecting, selected, itemModifier, bounds)
                        }
                    }
                }
            }
        }
    }

    // bottom actions while selecting
    if (selecting) {
        Box(Modifier.fillMaxSize()) {
            Row(
                Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(12.dp)
                    .clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.surfaceContainerHighest)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Action(Icons.AutoMirrored.Rounded.DriveFileMove, stringResource(R.string.photo_move)) { dialog = "move" }
                Action(Icons.Rounded.ContentCopy, stringResource(R.string.lib_copy)) { dialog = "copy" }
                Action(Icons.Rounded.Share, stringResource(R.string.lib_share)) {
                    val send = Intent(Intent.ACTION_SEND_MULTIPLE).setType("image/*")
                        .putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(chosen.map { it.uri }))
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    context.startActivity(Intent.createChooser(send, null))
                }
                Action(Icons.Rounded.Delete, stringResource(R.string.lib_delete)) {
                    val req = PhotoFileOps.deleteRequest(context, chosen)
                    if (req != null) {
                        pending = {
                            PhotoLibrary.forget(chosen.map { it.id }.toSet())
                            toast(deletedText)
                            done()
                        }
                        consent.launch(IntentSenderRequest.Builder(req.intentSender).build())
                    } else {
                        confirmDelete = true
                    }
                }
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            text = { Text(stringResource(R.string.photos_delete_confirm, chosen.size)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    val items = chosen
                    scope.launch {
                        PhotoFileOps.deleteDirect(context, items)
                        toast(deletedText)
                        done()
                    }
                }) { Text(stringResource(R.string.lib_delete)) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.lib_cancel)) } },
        )
    }
    dialog?.let { kind ->
        AlbumPicker(
            title = stringResource(if (kind == "move") R.string.lib_move_to else R.string.lib_copy_to),
            albums = PhotoFileOps.destinations(albums),
            onDismiss = { dialog = null },
        ) { folder ->
            dialog = null
            val items = chosen
            if (kind == "copy") {
                scope.launch {
                    val n = PhotoFileOps.copy(context, items, folder)
                    toast(if (n == 0) failed else copiedText.format(n))
                    done()
                }
            } else {
                val run = {
                    scope.launch {
                        val n = PhotoFileOps.move(context, items, folder)
                        toast(if (n == 0) failed else movedText.format(n))
                        done()
                    }
                    Unit
                }
                val req = PhotoFileOps.writeRequest(context, items)
                if (req == null) run() else {
                    pending = run
                    consent.launch(IntentSenderRequest.Builder(req.intentSender).build())
                }
            }
        }
    }
}

@Composable
private fun LayoutPicker(enabled: Boolean = true) {
    val context = LocalContext.current
    var open by remember { mutableStateOf(false) }
    val options = listOf(
        Triple(PhotoLayout.GRID, Icons.Rounded.GridView, R.string.photos_layout_grid),
        Triple(PhotoLayout.MASONRY, Icons.Rounded.Dashboard, R.string.photos_layout_masonry),
        Triple(PhotoLayout.METRO, Icons.Rounded.ViewQuilt, R.string.photos_layout_metro),
    )
    val current = options.first { it.first == GalleryPrefs.layout }
    Box {
        androidx.compose.material3.FilledTonalIconButton(onClick = { open = true }, enabled = enabled) {
            Icon(current.second, stringResource(R.string.photos_layout))
        }
        androidx.compose.material3.DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { (layout, icon, label) ->
                val on = layout == GalleryPrefs.layout
                androidx.compose.material3.DropdownMenuItem(
                    text = {
                        Text(
                            stringResource(label),
                            color = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        )
                    },
                    leadingIcon = {
                        Icon(icon, null, tint = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                    },
                    trailingIcon = if (on) {
                        { Icon(Icons.Rounded.Check, null, tint = MaterialTheme.colorScheme.primary) }
                    } else {
                        null
                    },
                    onClick = {
                        open = false
                        GalleryPrefs.layout = layout
                        GalleryPrefs.save(context)
                    },
                )
            }
        }
    }
}

@Composable
private fun MonthTitle(month: String) {
    Text(
        month,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 6.dp, top = 12.dp, bottom = 4.dp),
    )
}

@Composable
private fun Empty() {
    Text(stringResource(R.string.photos_empty), color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(24.dp))
}

/** Metro style: a big tile with two small ones beside it, then a row of three small ones. */
@Composable
private fun MetroRow(
    row: List<Photo>,
    kind: Int,
    selecting: Boolean,
    selected: Set<Long>,
    itemModifier: (Photo) -> Modifier,
    registry: HashMap<Long, Rect>,
) {
    val gap = 4.dp
    val shape = RoundedCornerShape(8.dp)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val unit = (maxWidth - gap * 2) / 3
        val big = kind == 0 || kind == 2
        if (big && row.size == 3) {
            val bigTile: @Composable () -> Unit = {
                SelectableThumb(row[0], selecting, row[0].id in selected, itemModifier(row[0]).size(unit * 2 + gap), shape, registry)
            }
            val smalls: @Composable () -> Unit = {
                Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                    row.drop(1).forEach { p -> SelectableThumb(p, selecting, p.id in selected, itemModifier(p).size(unit), shape, registry) }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                if (kind == 0) {
                    bigTile()
                    smalls()
                } else {
                    smalls()
                    bigTile()
                }
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                row.forEach { p -> SelectableThumb(p, selecting, p.id in selected, itemModifier(p).size(unit), shape, registry) }
            }
        }
    }
}

@Composable
private fun SelectableThumb(
    photo: Photo,
    selecting: Boolean,
    checked: Boolean,
    modifier: Modifier,
    shape: RoundedCornerShape,
    registry: HashMap<Long, Rect>,
) {
    val scale by animateFloatAsState(if (checked) 0.86f else 1f, label = "sel")
    val colors = MaterialTheme.colorScheme
    DisposableEffect(photo.id) { onDispose { registry.remove(photo.id) } }
    Box(modifier.onGloballyPositioned { registry[photo.id] = it.boundsInRoot() }) {
        Thumb(
            photo,
            Modifier.fillMaxSize().graphicsLayer { scaleX = scale; scaleY = scale }.clip(shape)
                .then(if (checked) Modifier.border(3.dp, colors.primary, shape) else Modifier),
        )
        if (selecting) {
            Icon(
                if (checked) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                null,
                tint = if (checked) colors.primary else Color.White,
                modifier = Modifier.align(Alignment.TopStart).padding(5.dp).size(22.dp)
                    .clip(CircleShape).background(if (checked) Color.White else Color.Black.copy(alpha = 0.3f)),
            )
        }
    }
}

@Composable
private fun Action(icon: ImageVector, label: String, onClick: () -> Unit) {
    Column(
        Modifier.clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
        Text(label, style = MaterialTheme.typography.labelSmall)
    }
}

/** Pick an album to move or copy into, or make a new one. */
@Composable
private fun AlbumPicker(title: String, albums: List<String>, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    var naming by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    if (naming) {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(stringResource(R.string.photos_new_album)) },
            text = { OutlinedTextField(value = name, onValueChange = { name = it }, singleLine = true) },
            confirmButton = {
                TextButton(onClick = { if (name.isNotBlank()) onPick(PhotoFileOps.newAlbum(name)) }) { Text(stringResource(R.string.lib_ok)) }
            },
            dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.lib_cancel)) } },
        )
        return
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.lib_cancel)) } },
        text = {
            LazyColumn(Modifier.heightIn(max = 420.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                item {
                    PickRow(Icons.Rounded.Add, stringResource(R.string.photos_new_album), null) { naming = true }
                }
                items(albums.size) { i ->
                    val a = albums[i]
                    PickRow(Icons.Rounded.Folder, com.melaik.badboda.core.common.StorageNames.label(a), com.melaik.badboda.library.VideoFileOps.shortPath(a)) { onPick(a) }
                }
            }
        },
    )
}

@Composable
private fun PickRow(icon: ImageVector, title: String, sub: String?, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(onClick = onClick).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
        Column(Modifier.padding(start = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (sub != null) {
                Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

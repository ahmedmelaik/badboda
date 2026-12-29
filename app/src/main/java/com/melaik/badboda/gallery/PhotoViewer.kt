package com.melaik.badboda.gallery

import kotlinx.coroutines.launch
import androidx.compose.foundation.focusable
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.onKeyEvent
import android.app.Activity
import android.content.Intent
import android.os.Build
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.melaik.badboda.R
import com.melaik.badboda.core.ui.components.LocalTopLevelBottomBarVisibleSetter
import com.melaik.badboda.library.formatSize
import java.text.DateFormat
import java.util.Date

/** Full-screen photos: swipe between them, pinch or double-tap to zoom. */
@Composable
fun PhotoViewer(album: String?, startId: Long, onBack: () -> Unit, onEdit: (Photo) -> Unit = {}) {
    val context = LocalContext.current
    val setBar = LocalTopLevelBottomBarVisibleSetter.current
    DisposableEffect(Unit) {
        setBar(false)
        onDispose { setBar(true) }
    }
    var photos by remember {
        mutableStateOf(PhotoLibrary.cached.let { all -> if (album == null) all else all.filter { it.folderPath == album } })
    }
    if (photos.isEmpty()) {
        androidx.compose.runtime.LaunchedEffect(Unit) { onBack() }
        return
    }
    val start = photos.indexOfFirst { it.id == startId }.coerceAtLeast(0)
    val pager = rememberPagerState(initialPage = start) { photos.size }
    var bars by remember { mutableStateOf(true) }
    var zoomed by remember { mutableStateOf(false) }
    var info by remember { mutableStateOf<Photo?>(null) }
    val current = photos.getOrNull(pager.currentPage)
    val deletedText = stringResource(R.string.photo_deleted)

    fun removeCurrent(p: Photo) {
        PhotoLibrary.forget(setOf(p.id))
        photos = photos - p
        Toast.makeText(context, deletedText, Toast.LENGTH_SHORT).show()
    }
    var pendingDelete by remember { mutableStateOf<Photo?>(null) }
    val consent = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { res ->
        val p = pendingDelete
        if (res.resultCode == Activity.RESULT_OK && p != null) removeCurrent(p)
        pendingDelete = null
    }
    var confirmDelete by remember { mutableStateOf<Photo?>(null) }

    // TV remote: left/right go to the previous/next photo, OK shows or hides the bars
    val tv = com.melaik.badboda.core.common.Tv.isTv
    val pagerFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    val keyScope = androidx.compose.runtime.rememberCoroutineScope()
    if (tv) {
        androidx.compose.runtime.LaunchedEffect(Unit) {
            kotlinx.coroutines.delay(150)
            runCatching { pagerFocus.requestFocus() }
        }
    }
    val tvKeys = if (!tv) Modifier else Modifier
        .onKeyEvent { e ->
            val n = e.nativeKeyEvent
            if (n.action != android.view.KeyEvent.ACTION_DOWN) return@onKeyEvent false
            when (n.keyCode) {
                android.view.KeyEvent.KEYCODE_DPAD_RIGHT -> {
                    if (pager.currentPage < photos.size - 1) keyScope.launch { pager.animateScrollToPage(pager.currentPage + 1) }
                    true
                }
                android.view.KeyEvent.KEYCODE_DPAD_LEFT -> {
                    if (pager.currentPage > 0) keyScope.launch { pager.animateScrollToPage(pager.currentPage - 1) }
                    true
                }
                android.view.KeyEvent.KEYCODE_DPAD_CENTER, android.view.KeyEvent.KEYCODE_ENTER -> {
                    bars = !bars
                    true
                }
                else -> false
            }
        }
        .focusRequester(pagerFocus)
        .focusable()

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        HorizontalPager(
            state = pager,
            userScrollEnabled = !zoomed,
            beyondViewportPageCount = 1,
            key = { photos[it].id },
            modifier = Modifier.fillMaxSize().then(tvKeys),
        ) { page ->
            ZoomableImage(
                photo = photos[page],
                onTap = { bars = !bars },
                onZoomChanged = { if (page == pager.currentPage) zoomed = it },
            )
        }

        AnimatedVisibility(visible = bars, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.align(Alignment.TopCenter)) {
            Row(
                Modifier.fillMaxWidth().background(Color.Black.copy(alpha = 0.45f)).statusBarsPadding().padding(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, null, tint = Color.White) }
                Column(Modifier.weight(1f)) {
                    Text(current?.name.orEmpty(), color = Color.White, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        current?.let { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(it.dateTaken)) }.orEmpty(),
                        color = Color.White.copy(alpha = 0.7f),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Text("${pager.currentPage + 1}/${photos.size}", color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(end = 12.dp))
            }
        }
        AnimatedVisibility(visible = bars, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.align(Alignment.BottomCenter)) {
            Row(
                Modifier.fillMaxWidth().background(Color.Black.copy(alpha = 0.45f)).navigationBarsPadding().padding(vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                val p = current
                BarButton(Icons.Rounded.Share, stringResource(R.string.lib_share)) {
                    if (p != null) {
                        context.startActivity(
                            Intent.createChooser(
                                Intent(Intent.ACTION_SEND).setType(p.mime.ifBlank { "image/*" })
                                    .putExtra(Intent.EXTRA_STREAM, p.uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
                                null,
                            ),
                        )
                    }
                }
                BarButton(Icons.Rounded.Edit, stringResource(R.string.lib_edit)) { if (p != null) onEdit(p) }
                BarButton(Icons.Rounded.Wallpaper, stringResource(R.string.photo_set_as)) {
                    if (p != null) {
                        runCatching {
                            context.startActivity(
                                Intent.createChooser(
                                    Intent(Intent.ACTION_ATTACH_DATA).setDataAndType(p.uri, p.mime.ifBlank { "image/*" })
                                        .putExtra("mimeType", p.mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
                                    null,
                                ),
                            )
                        }
                    }
                }
                BarButton(Icons.Rounded.Info, stringResource(R.string.lib_info)) { info = p }
                BarButton(Icons.Rounded.Delete, stringResource(R.string.lib_delete)) {
                    if (p != null) {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                            pendingDelete = p
                            val req = MediaStore.createDeleteRequest(context.contentResolver, listOf(p.uri))
                            consent.launch(IntentSenderRequest.Builder(req.intentSender).build())
                        } else {
                            confirmDelete = p
                        }
                    }
                }
            }
        }
    }

    confirmDelete?.let { p ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            text = { Text(stringResource(R.string.photo_delete_confirm)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = null
                    runCatching {
                        java.io.File(p.path).delete()
                        context.contentResolver.delete(p.uri, null, null)
                    }
                    removeCurrent(p)
                }) { Text(stringResource(R.string.lib_delete)) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text(stringResource(R.string.lib_cancel)) } },
        )
    }
    info?.let { p ->
        AlertDialog(
            onDismissRequest = { info = null },
            title = { Text(stringResource(R.string.photo_info)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    InfoRow(stringResource(R.string.info_name), p.name)
                    InfoRow(stringResource(R.string.info_location), p.folderPath)
                    InfoRow(stringResource(R.string.info_size), formatSize(p.sizeBytes))
                    if (p.width > 0) InfoRow(stringResource(R.string.info_resolution), "${p.width} × ${p.height}")
                    InfoRow(stringResource(R.string.photo_taken), DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(p.dateTaken)))
                    InfoRow(stringResource(R.string.photo_type), p.mime)
                }
            },
            confirmButton = { TextButton(onClick = { info = null }) { Text(stringResource(R.string.lib_ok)) } },
        )
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(96.dp))
        Text(value, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun BarButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    IconButton(onClick = onClick) { Icon(icon, label, tint = Color.White) }
}

/** One photo that can be pinched, panned and double-tapped to zoom. */
@Composable
private fun ZoomableImage(photo: Photo, onTap: () -> Unit, onZoomChanged: (Boolean) -> Unit) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var size by remember { mutableStateOf(IntSize.Zero) }
    fun clamp(o: Offset, s: Float): Offset {
        val maxX = size.width * (s - 1f) / 2f
        val maxY = size.height * (s - 1f) / 2f
        return Offset(o.x.coerceIn(-maxX, maxX), o.y.coerceIn(-maxY, maxY))
    }
    fun set(s: Float, o: Offset) {
        val was = scale > 1.01f
        scale = s
        offset = clamp(o, s)
        val now = scale > 1.01f
        if (was != now) onZoomChanged(now)
    }
    Box(
        Modifier
            .fillMaxSize()
            .onSizeChanged { size = it }
            .pointerInput(photo.id) {
                detectTapGestures(
                    onTap = { onTap() },
                    onDoubleTap = { at ->
                        if (scale > 1.01f) {
                            set(1f, Offset.Zero)
                        } else {
                            val s = 2.5f
                            val center = Offset(size.width / 2f, size.height / 2f)
                            set(s, (center - at) * (s - 1f))
                        }
                    },
                )
            }
            .pointerInput(photo.id) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        val fingers = event.changes.count { it.pressed }
                        if (fingers > 1 || scale > 1.01f) {
                            val zoom = event.calculateZoom()
                            val pan = event.calculatePan()
                            val s = (scale * zoom).coerceIn(1f, 6f)
                            set(s, if (s <= 1.01f) Offset.Zero else offset + pan)
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        }
                    } while (event.changes.any { it.pressed })
                }
            },
    ) {
        AsyncImage(
            model = photo.uri,
            contentDescription = photo.name,
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize().graphicsLayer {
                scaleX = scale
                scaleY = scale
                translationX = offset.x
                translationY = offset.y
            },
        )
    }
}

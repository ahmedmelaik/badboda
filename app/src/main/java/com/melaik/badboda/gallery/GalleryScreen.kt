package com.melaik.badboda.gallery

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Gif
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.melaik.badboda.R
import com.melaik.badboda.core.ui.components.LocalNavigationBottomPadding
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Photos tab: all pictures by month, or albums (one per folder). */
@Composable
fun GalleryScreen(onOpen: (album: String?, photoId: Long) -> Unit) {
    val context = LocalContext.current
    val permission = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_IMAGES else Manifest.permission.READ_EXTERNAL_STORAGE
    var granted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED)
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    LaunchedEffect(Unit) { if (!granted) ask.launch(permission) }
    if (!granted) {
        Column(
            Modifier.fillMaxSize().padding(32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(Icons.Rounded.PhotoLibrary, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(72.dp))
            Text(stringResource(R.string.photos_permission), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(16.dp))
            Button(onClick = { ask.launch(permission) }) { Text(stringResource(R.string.allow)) }
        }
        return
    }

    var photos by remember { mutableStateOf<List<Photo>?>(null) }
    var reload by remember { mutableStateOf(0) }
    LifecycleResumeEffect(Unit) {
        reload++
        onPauseOrDispose { }
    }
    LaunchedEffect(reload) { photos = PhotoLibrary.load(context) }
    var albumsTab by rememberSaveable { mutableStateOf(false) }
    var openAlbum by rememberSaveable { mutableStateOf<String?>(null) }
    BackHandler(enabled = openAlbum != null) { openAlbum = null }

    val all = photos
    if (all == null) {
        Box(Modifier.fillMaxSize()) { CircularProgressIndicator(Modifier.align(Alignment.Center)) }
        return
    }
    val bottom = LocalNavigationBottomPadding.current
    val album = openAlbum
    if (album != null) {
        val list = remember(all, album) { all.filter { it.folderPath == album } }
        PhotoGrid(
            title = com.melaik.badboda.core.common.StorageNames.label(album),
            photos = list,
            onBack = { openAlbum = null },
            bottomPadding = bottom,
            header = null,
            onOpen = { onOpen(album, it.id) },
        )
        return
    }
    if (albumsTab) {
        val albums = remember(all) { PhotoLibrary.albums(all) }
        LazyVerticalGrid(
            columns = GridCells.Adaptive(160.dp),
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = bottom + 24.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) { GalleryHeader(albumsTab) { albumsTab = it } }
            items(albums, key = { it.path }) { a ->
                Column(Modifier.clip(RoundedCornerShape(18.dp)).clickable { openAlbum = a.path }) {
                    Thumb(a.photos.first(), Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(18.dp)), 400)
                    Text(a.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp, start = 4.dp))
                    Text(
                        stringResource(R.string.photos_count, a.photos.size),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 4.dp, bottom = 4.dp),
                    )
                }
            }
        }
    } else {
        PhotoGrid(
            title = null,
            photos = all,
            onBack = null,
            bottomPadding = bottom,
            header = { GalleryHeader(albumsTab) { albumsTab = it } },
            onOpen = { onOpen(null, it.id) },
        )
    }
}

@Composable
private fun GalleryHeader(albums: Boolean, onAlbums: (Boolean) -> Unit) {
    Column(Modifier.statusBarsPadding().padding(top = 8.dp, bottom = 4.dp)) {
        Text(stringResource(R.string.photos), style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(start = 4.dp))
        Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(false to R.string.photos_all, true to R.string.photos_albums).forEach { (value, label) ->
                val on = value == albums
                Text(
                    stringResource(label),
                    style = MaterialTheme.typography.labelLarge,
                    color = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.clip(RoundedCornerShape(50))
                        .background(if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh)
                        .clickable { onAlbums(value) }
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
        }
    }
}

@Composable
fun Thumb(photo: Photo, modifier: Modifier, sizePx: Int = 300) {
    val context = LocalContext.current
    Box(modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh)) {
        AsyncImage(
            model = ImageRequest.Builder(context).data(photo.uri).size(sizePx).crossfade(true).build(),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        if (photo.mime == "image/gif") {
            Icon(
                Icons.Rounded.Gif,
                null,
                tint = Color.White,
                modifier = Modifier.align(Alignment.BottomEnd).padding(4.dp)
                    .clip(RoundedCornerShape(6.dp)).background(Color.Black.copy(alpha = 0.5f)),
            )
        }
    }
}

/** A grid of pictures with a month title above each month. */
@Composable
private fun PhotoGrid(
    title: String?,
    photos: List<Photo>,
    onBack: (() -> Unit)?,
    bottomPadding: androidx.compose.ui.unit.Dp,
    header: (@Composable () -> Unit)?,
    onOpen: (Photo) -> Unit,
) {
    val months = remember(photos) {
        val f = SimpleDateFormat("MMMM yyyy", Locale.getDefault())
        photos.groupBy { f.format(Date(it.dateTaken)) }.toList()
    }
    LazyVerticalGrid(
        columns = GridCells.Adaptive(100.dp),
        contentPadding = PaddingValues(start = 10.dp, end = 10.dp, bottom = bottomPadding + 24.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        if (header != null) item(span = { GridItemSpan(maxLineSpan) }) { header() }
        if (title != null) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Row(Modifier.statusBarsPadding().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (onBack != null) IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, null) }
                    Column {
                        Text(title, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            stringResource(R.string.photos_count, photos.size),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        if (photos.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Text(stringResource(R.string.photos_empty), color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(24.dp))
            }
        }
        months.forEach { (month, list) ->
            item(span = { GridItemSpan(maxLineSpan) }, key = "m:$month") {
                Text(
                    month,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 4.dp, top = 12.dp, bottom = 4.dp),
                )
            }
            items(list, key = { it.id }) { p ->
                Thumb(p, Modifier.aspectRatio(1f).clip(RoundedCornerShape(6.dp)).clickable { onOpen(p) })
            }
        }
    }
}

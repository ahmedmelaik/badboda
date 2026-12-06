package com.melaik.badboda.feature.videopicker.composables

import android.content.ContentUris
import android.content.Context
import android.provider.MediaStore
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.video.videoFramePercent
import com.melaik.badboda.core.ui.theme.LocalBadbodaStyle
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val MAX_PREVIEWS = 3
private val folderPreviewCache = ConcurrentHashMap<String, List<String>>()

/** Forget the folder pictures (after videos were copied, moved or deleted). */
fun clearFolderPreviewCache() = folderPreviewCache.clear()


/**
 * Windows-style folder icon: a glossy yellow folder with frames from the videos
 * inside it sticking out of the top, like photos tucked into a folder.
 */
@Composable
fun BadbodaFolderThumb(
    folderPath: String,
    showPreviews: Boolean,
    modifier: Modifier = Modifier,
    overlay: @Composable BoxScope.() -> Unit = {},
) {
    val previews = rememberFolderPreviewUris(folderPath = folderPath, enabled = showPreviews)
    val context = LocalContext.current
    val styleSpec = LocalBadbodaStyle.current
    val folderBackTop = styleSpec.folderBackTop
    val folderBackBottom = styleSpec.folderBackBottom
    val folderFrontTop = styleSpec.folderFrontTop
    val folderFrontBottom = styleSpec.folderFrontBottom

    Box(modifier = modifier) {
        // back of the folder (with tab)
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val r = w * 0.06f
            val tabW = w * 0.40f
            val tabH = h * 0.12f
            val back = Path().apply {
                moveTo(0f, r)
                quadraticTo(0f, 0f, r, 0f)
                lineTo(tabW, 0f)
                quadraticTo(tabW + r, 0f, tabW + r * 1.5f, tabH)
                lineTo(w - r, tabH)
                quadraticTo(w, tabH, w, tabH + r)
                lineTo(w, h - r)
                quadraticTo(w, h, w - r, h)
                lineTo(r, h)
                quadraticTo(0f, h, 0f, h - r)
                close()
            }
            drawPath(
                path = back,
                color = folderBackBottom,
            )
        }

        // video frames peeking out
        val frames = previews.take(MAX_PREVIEWS)
        frames.forEachIndexed { index, uri ->
            val rotation = when (frames.size) {
                1 -> 0f
                2 -> if (index == 0) -7f else 5f
                else -> listOf(-9f, 7f, -1f)[index]
            }
            val xShift = when (frames.size) {
                1 -> 0.dp
                2 -> if (index == 0) (-8).dp else 8.dp
                else -> listOf((-10).dp, 10.dp, 0.dp)[index]
            }
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .offset(x = xShift, y = 10.dp + (index * 2).dp)
                    .fillMaxWidth(fraction = 0.78f)
                    .fillMaxHeight(fraction = 0.62f)
                    .rotate(rotation)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color.White)
                    .border(2.dp, Color.White, RoundedCornerShape(6.dp)),
            ) {
                AsyncImage(
                    model = ImageRequest.Builder(context = context)
                        .data(uri)
                        .videoFramePercent(com.melaik.badboda.library.thumbFramePercent(uri))
                        .crossfade(enable = true)
                        .build(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        // front flap: flat front flap
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(fraction = 0.62f)
                .align(Alignment.BottomCenter),
        ) {
            val w = size.width
            val h = size.height
            val r = w * 0.06f
            val inset = w * 0.03f
            val front = Path().apply {
                moveTo(inset + r, 0f)
                lineTo(w - inset - r, 0f)
                quadraticTo(w - inset, 0f, w - inset * 0.6f, r)
                lineTo(w, h - r)
                quadraticTo(w, h, w - r, h)
                lineTo(r, h)
                quadraticTo(0f, h, 0f, h - r)
                lineTo(inset * 0.6f, r)
                quadraticTo(inset, 0f, inset + r, 0f)
                close()
            }
            drawPath(
                path = front,
                color = folderFrontTop,
            )
        }

        overlay()
    }
}

@Composable
private fun rememberFolderPreviewUris(folderPath: String, enabled: Boolean): List<String> {
    val context = LocalContext.current.applicationContext
    val previews by produceState(
        initialValue = if (enabled) folderPreviewCache[folderPath].orEmpty() else emptyList(),
        folderPath,
        enabled,
    ) {
        if (!enabled) {
            value = emptyList()
            return@produceState
        }
        folderPreviewCache[folderPath]?.let {
            value = it
            return@produceState
        }
        val result = withContext(Dispatchers.IO) { queryFolderPreviews(context, folderPath) }
        folderPreviewCache[folderPath] = result
        value = result
    }
    return previews
}

@Suppress("DEPRECATION")
private fun queryFolderPreviews(context: Context, folderPath: String): List<String> = runCatching {
    val collection = MediaStore.Video.Media.EXTERNAL_CONTENT_URI
    val escaped = folderPath.trimEnd('/')
        .replace("\\", "\\\\")
        .replace("%", "\\%")
        .replace("_", "\\_")
    context.contentResolver.query(
        collection,
        arrayOf(MediaStore.Video.Media._ID),
        "${MediaStore.Video.Media.DATA} LIKE ? ESCAPE '\\'",
        arrayOf("$escaped/%"),
        "${MediaStore.Video.Media.DATE_MODIFIED} DESC",
    )?.use { cursor ->
        val idColumn = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
        buildList {
            while (size < MAX_PREVIEWS && cursor.moveToNext()) {
                add(ContentUris.withAppendedId(collection, cursor.getLong(idColumn)).toString())
            }
        }
    }.orEmpty()
}.getOrDefault(emptyList())

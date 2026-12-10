package com.melaik.badboda.gallery.ai

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.ZoomOutMap
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.melaik.badboda.R
import com.melaik.badboda.gallery.Photo
import com.melaik.badboda.gallery.PhotoLibrary
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Pick Denoise or Upscale ×4 for [photo], run it on the phone, and save a new copy. */
@Composable
fun AiEnhanceDialog(photo: Photo, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var running by remember { mutableStateOf<AiTool?>(null) }
    var progress by remember { mutableFloatStateOf(0f) }
    var job by remember { mutableStateOf<Job?>(null) }
    DisposableEffect(Unit) { onDispose { job?.cancel() } }

    fun start(tool: AiTool) {
        running = tool
        progress = 0f
        job = scope.launch {
            try {
                val bmp = AiEnhancer.enhance(context, tool, photo.uri) { p -> progress = p }
                AiEnhancer.save(context, bmp, photo.name, tool)
                bmp.recycle()
                PhotoLibrary.changed()
                Toast.makeText(context, context.getString(R.string.ai_saved), Toast.LENGTH_LONG).show()
                onDismiss()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                Toast.makeText(context, context.getString(R.string.ai_failed), Toast.LENGTH_LONG).show()
                running = null
            }
        }
    }

    AlertDialog(
        onDismissRequest = { if (running == null) onDismiss() },
        title = { Text(stringResource(R.string.ai_title)) },
        text = {
            val tool = running
            if (tool == null) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Option(Icons.Rounded.AutoFixHigh, stringResource(R.string.ai_denoise), stringResource(R.string.ai_denoise_desc)) { start(AiTool.DENOISE) }
                    Option(Icons.Rounded.ZoomOutMap, stringResource(R.string.ai_upscale), stringResource(R.string.ai_upscale_desc)) { start(AiTool.UPSCALE) }
                    Text(
                        stringResource(R.string.ai_on_device),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        stringResource(if (tool == AiTool.DENOISE) R.string.ai_denoise else R.string.ai_upscale) +
                            "  ·  ${(progress * 100).toInt()}%",
                    )
                    LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                    Text(
                        stringResource(R.string.ai_wait),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                job?.cancel()
                onDismiss()
            }) { Text(stringResource(android.R.string.cancel)) }
        },
    )
}

@Composable
private fun Option(icon: ImageVector, title: String, desc: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(onClick = onClick).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
        Column(Modifier.padding(start = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(desc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

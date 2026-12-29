package com.melaik.badboda.feature.backup

import com.melaik.badboda.core.common.launchSafely
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavKey
import com.melaik.badboda.R
import com.melaik.badboda.core.ui.designsystem.AppIcons
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

@Serializable
object BackupRoute : NavKey

/** Save everything to one file, or bring it back on a new phone. */
@Composable
fun BackupScreen(onNavigateUp: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var working by remember { mutableStateOf(false) }

    val saveLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        working = true
        scope.launch {
            val ok = runCatching { BackupManager.save(context, uri) }.isSuccess
            working = false
            Toast.makeText(
                context,
                if (ok) R.string.badboda_backup_saved else R.string.badboda_backup_failed,
                Toast.LENGTH_SHORT,
            ).show()
        }
    }
    val restoreLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        working = true
        scope.launch {
            val result = runCatching { BackupManager.restore(context, uri) }.getOrNull()
            working = false
            val message = result?.let {
                context.getString(R.string.badboda_backup_restored, it.playlists, it.favorites)
            } ?: context.getString(R.string.badboda_backup_failed)
            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
        }
    }

    var autoTick by remember { mutableStateOf(0) }
    val folderLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree(),
    ) { tree ->
        if (tree == null) return@rememberLauncherForActivityResult
        BackupManager.setAutoFolder(context, tree)
        autoTick++
        scope.launch {
            BackupManager.autoBackupIfDue(context, force = true)
            autoTick++
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            FilledTonalIconButton(onClick = onNavigateUp) {
                Icon(AppIcons.ArrowBack, contentDescription = null)
            }
            Text(
                text = stringResource(R.string.badboda_backup),
                style = MaterialTheme.typography.titleLarge,
            )
        }
        Text(
            text = stringResource(R.string.badboda_backup_intro),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        BackupAction(
            icon = AppIcons.Backup,
            title = stringResource(R.string.badboda_backup_save),
            description = stringResource(R.string.badboda_backup_save_desc),
            enabled = !working,
            onClick = {
                val stamp = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                saveLauncher.launchSafely(context, "badboda-backup-$stamp.json")
            },
        )
        BackupAction(
            icon = AppIcons.FileOpen,
            title = stringResource(R.string.badboda_backup_restore),
            description = stringResource(R.string.badboda_backup_restore_desc),
            enabled = !working,
            onClick = { restoreLauncher.launchSafely(context, arrayOf("application/json", "application/octet-stream", "text/plain", "*/*")) },
        )
        val autoFolder = remember(autoTick) { BackupManager.autoFolder(context) }
        val lastAuto = remember(autoTick) { BackupManager.lastAutoBackup(context) }
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            stringResource(R.string.badboda_backup_auto),
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            stringResource(R.string.badboda_backup_auto_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    androidx.compose.material3.Switch(
                        checked = autoFolder != null,
                        onCheckedChange = { on ->
                            if (on) {
                                folderLauncher.launchSafely(context, null)
                            } else {
                                BackupManager.setAutoFolder(context, null)
                                autoTick++
                            }
                        },
                    )
                }
                if (autoFolder != null) {
                    Text(
                        text = android.net.Uri.decode(autoFolder.lastPathSegment.orEmpty()).substringAfter(':'),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    if (lastAuto > 0) {
                        Text(
                            stringResource(
                                R.string.badboda_backup_auto_last,
                                SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date(lastAuto)),
                            ),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        }
        if (working) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 3.dp)
                Text(stringResource(R.string.badboda_backup_working))
            }
        }
    }
}

@Composable
private fun BackupAction(
    icon: ImageVector,
    title: String,
    description: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        modifier = Modifier.fillMaxWidth().clickable(enabled = enabled, onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(32.dp),
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                )
            }
        }
    }
}

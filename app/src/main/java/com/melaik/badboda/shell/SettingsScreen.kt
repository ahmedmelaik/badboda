package com.melaik.badboda.shell

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.background
import com.melaik.badboda.R
import com.melaik.badboda.core.model.BadbodaThemeStyle
import com.melaik.badboda.core.ui.designsystem.AppIcons
import com.melaik.badboda.feature.onboarding.ThemeCard
import com.melaik.badboda.settings.AppSettings

@Composable
fun SettingsScreen(
    onNavigateUp: () -> Unit,
    onMusicSettings: () -> Unit,
    onBackup: () -> Unit,
    onStats: () -> Unit,
) {
    val settings by AppSettings.flow.collectAsState()
    val musicExcluded by com.melaik.badboda.feature.music.MusicStore.excludedFolders.collectAsState()
    val audiobookFolders by com.melaik.badboda.feature.music.MusicStore.audiobookFolders.collectAsState()
    val context = LocalContext.current
    val version = remember(context) {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull().orEmpty()
    }
    val full: androidx.compose.foundation.lazy.grid.LazyGridItemSpanScope.() -> GridItemSpan = { GridItemSpan(maxLineSpan) }
    LazyVerticalGrid(
        columns = GridCells.Adaptive(150.dp),
        modifier = Modifier.fillMaxSize().navigationBarsPadding(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(span = full) {
            Row(
                Modifier.statusBarsPadding().padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onNavigateUp) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, null) }
                Text(stringResource(R.string.settings), style = MaterialTheme.typography.headlineSmall)
            }
        }
        item(span = full) { Section(stringResource(R.string.shell_player)) }
        item(span = full) {
            Toggle(stringResource(R.string.shell_resume), settings.resumePlayback) { on ->
                AppSettings.update { it.copy(resumePlayback = on) }
            }
        }
        item(span = full) {
            Toggle(stringResource(R.string.shell_auto_pip), settings.autoPip) { on ->
                AppSettings.update { it.copy(autoPip = on) }
            }
        }
        folderList(
            title = R.string.settings_video_excluded,
            empty = R.string.settings_excluded_empty,
            folders = settings.excludedFolders,
            action = R.string.settings_include,
            onAction = { folder -> AppSettings.update { it.copy(excludedFolders = it.excludedFolders - folder) } },
        )
        folderList(
            title = R.string.settings_music_excluded,
            empty = R.string.settings_music_excluded_empty,
            folders = musicExcluded.sorted(),
            action = R.string.settings_include,
            onAction = { folder -> com.melaik.badboda.feature.music.MusicStore.setFolderExcluded(folder, false) },
        )
        folderList(
            title = R.string.settings_audiobooks,
            empty = R.string.settings_audiobooks_empty,
            folders = audiobookFolders.sorted(),
            action = R.string.music_swipe_back_to_music,
            onAction = { folder -> com.melaik.badboda.feature.music.MusicStore.setAudiobookFolder(folder, false) },
        )
        item(span = full) { Section(stringResource(R.string.music)) }
        item(span = full) { Link(AppIcons.Music, stringResource(R.string.badboda_music_settings), onMusicSettings) }
        item(span = full) { Link(AppIcons.Backup, stringResource(R.string.badboda_backup), onBackup) }
        item(span = full) { Link(AppIcons.DashBoard, stringResource(R.string.badboda_stats), onStats) }
        item(span = full) {
            Column {
                Section(stringResource(R.string.shell_theme))
                Text(
                    stringResource(R.string.shell_theme_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 4.dp, bottom = 4.dp),
                )
            }
        }
        items(BadbodaThemeStyle.entries) { style ->
            ThemeCard(style = style, selected = style == settings.themeStyle) {
                AppSettings.update { it.copy(themeStyle = style) }
            }
        }
        item(span = full) { Section(stringResource(R.string.shell_about)) }
        item(span = full) {
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(18.dp),
            ) {
                Text(stringResource(R.string.app_name), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.shell_about_desc), style = MaterialTheme.typography.bodyMedium)
                Text(
                    stringResource(R.string.shell_ffmpeg_notice),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 6.dp),
                )
                Text(
                    stringResource(R.string.shell_version, version),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun Section(title: String) {
    Text(
        title,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 4.dp, top = 12.dp),
    )
}

@Composable
private fun Toggle(title: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable { onChange(!checked) }.padding(horizontal = 18.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun Link(icon: ImageVector, title: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(onClick = onClick).padding(18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
        androidx.compose.foundation.layout.Spacer(Modifier.width(14.dp))
        Text(title, style = MaterialTheme.typography.bodyLarge)
    }
}

/** A titled list of folders, each with one button (show again, back to music…). */
private fun androidx.compose.foundation.lazy.grid.LazyGridScope.folderList(
    title: Int,
    empty: Int,
    folders: List<String>,
    action: Int,
    onAction: (String) -> Unit,
) {
    item(span = { GridItemSpan(maxLineSpan) }, key = "h$title") { Section(stringResource(title)) }
    if (folders.isEmpty()) {
        item(span = { GridItemSpan(maxLineSpan) }, key = "e$title") {
            Text(
                stringResource(empty),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp),
            )
        }
    }
    items(folders, key = { "$title:$it" }, span = { GridItemSpan(maxLineSpan) }) { folder ->
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .padding(start = 18.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(com.melaik.badboda.core.common.StorageNames.label(folder), style = MaterialTheme.typography.bodyLarge)
                Text(
                    com.melaik.badboda.library.VideoFileOps.shortPath(folder),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            androidx.compose.material3.TextButton(onClick = { onAction(folder) }) { Text(stringResource(action)) }
        }
    }
}

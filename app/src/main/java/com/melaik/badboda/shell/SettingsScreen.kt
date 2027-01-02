package com.melaik.badboda.shell

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.border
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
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
    val context = LocalContext.current
    val version = remember(context) {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull().orEmpty()
    }
    // each group of settings has its own page
    var page by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf<String?>(null) }
    androidx.activity.compose.BackHandler(enabled = page != null) { page = null }
    val pageTitle = when (page) {
        "music" -> stringResource(R.string.music)
        "theme" -> stringResource(R.string.shell_theme)
        "lang" -> stringResource(R.string.settings_language)
        "about" -> stringResource(R.string.shell_about)
        else -> stringResource(R.string.settings)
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
                IconButton(onClick = { if (page == null) onNavigateUp() else page = null }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, null) }
                Text(pageTitle, style = MaterialTheme.typography.headlineSmall)
            }
        }
        when (page) {
            null -> {
                item(span = full) { Link(Icons.Rounded.MusicNote, stringResource(R.string.music)) { page = "music" } }
                item(span = full) { Link(Icons.Rounded.Palette, stringResource(R.string.shell_theme)) { page = "theme" } }
                item(span = full) { Link(Icons.Rounded.Language, stringResource(R.string.settings_language)) { page = "lang" } }
                item(span = full) { Link(AppIcons.Backup, stringResource(R.string.badboda_backup), onBackup) }
                item(span = full) { Link(AppIcons.DashBoard, stringResource(R.string.badboda_stats), onStats) }
                item(span = full) { Link(Icons.Rounded.Info, stringResource(R.string.shell_about)) { page = "about" } }
            }
            "music" -> {
            item(span = full) { Link(AppIcons.Music, stringResource(R.string.badboda_music_settings), onMusicSettings) }
            folderList(
                title = R.string.settings_music_excluded,
                empty = R.string.settings_music_excluded_empty,
                folders = musicExcluded.sorted(),
                action = R.string.settings_include,
                onAction = { folder -> com.melaik.badboda.feature.music.MusicStore.setFolderExcluded(folder, false) },
            )
            }
            "theme" -> {
                item(span = full) {
                    Choices(
                        title = stringResource(R.string.tv_mode),
                        options = listOf(
                            com.melaik.badboda.core.common.Tv.Mode.AUTO to stringResource(R.string.tv_mode_auto),
                            com.melaik.badboda.core.common.Tv.Mode.ON to stringResource(R.string.tv_mode_on),
                            com.melaik.badboda.core.common.Tv.Mode.OFF to stringResource(R.string.tv_mode_off),
                        ),
                        selected = com.melaik.badboda.core.common.Tv.mode,
                        hint = stringResource(R.string.tv_mode_hint),
                    ) { m ->
                        val before = com.melaik.badboda.core.common.Tv.isTv
                        com.melaik.badboda.core.common.Tv.setMode(context, m)
                        // sizes change with TV mode: rebuild the screen
                        if (before != com.melaik.badboda.core.common.Tv.isTv) (context as? android.app.Activity)?.recreate()
                    }
                }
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
            }
            "lang" -> {
            item(span = full) {
                val activity = context as? android.app.Activity
                Choices(
                    title = stringResource(R.string.settings_language),
                    options = listOf(
                        "" to stringResource(R.string.settings_language_system),
                        "ar" to "العربية",
                        "en" to "English",
                    ),
                    selected = settings.language,
                ) { l ->
                    if (l != settings.language) {
                        AppSettings.update { it.copy(language = l) }
                        com.melaik.badboda.core.common.AppLanguage.applySystem(context, l)
                        activity?.recreate()
                    }
                }
            }
            }
            "about" -> {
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
                    Credits()
                    Text(
                        stringResource(R.string.shell_version, version),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            }
            else -> {}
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
                    folder.substringAfter("/storage/emulated/0/", folder),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            androidx.compose.material3.TextButton(onClick = { onAction(folder) }) { Text(stringResource(action)) }
        }
    }
}

/** A title with a row of choices that wrap onto more lines when needed. */
@Composable
private fun <T> Choices(
    title: String,
    options: List<Pair<T, String>>,
    selected: T,
    hint: String? = null,
    onPick: (T) -> Unit,
) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(16.dp),
    ) {
        Text(title, style = MaterialTheme.typography.bodyLarge)
        if (hint != null) {
            Text(
                hint,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
        androidx.compose.foundation.layout.FlowRow(
            Modifier.padding(top = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            options.forEach { (value, label) ->
                val on = value == selected
                Text(
                    label,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.clip(RoundedCornerShape(50))
                        .background(if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest)
                        .clickable { onPick(value) }
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                )
            }
        }
    }
}

/** Third-party models and libraries, with their licenses and where they come from. */
private val CREDITS = listOf(
    Triple("FFmpeg", "LGPL v2.1+ · audio decoders", "https://ffmpeg.org"),
    Triple("AndroidX Media3, Jetpack Compose", "Apache License 2.0", "https://developer.android.com/jetpack/androidx"),
    Triple("Coil", "Apache License 2.0", "https://github.com/coil-kt/coil"),
    Triple("jaudiotagger", "LGPL v2.1", "https://bitbucket.org/ijabz/jaudiotagger"),
    Triple("Google Fonts", "SIL Open Font License / Apache 2.0", "https://fonts.google.com"),
)

@androidx.compose.runtime.Composable
private fun Credits() {
    val uri = androidx.compose.ui.platform.LocalUriHandler.current
    Text(
        stringResource(R.string.about_credits),
        style = MaterialTheme.typography.titleSmall,
        modifier = Modifier.padding(top = 8.dp, bottom = 4.dp),
    )
    CREDITS.forEach { (name, license, url) ->
        androidx.compose.foundation.layout.Column(
            Modifier.fillMaxWidth()
                .clip(androidx.compose.foundation.shape.RoundedCornerShape(10.dp))
                .clickable { runCatching { uri.openUri(url) } }
                .padding(vertical = 5.dp),
        ) {
            Text(name, style = MaterialTheme.typography.bodySmall)
            Text(
                license,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
    Text(
        stringResource(R.string.about_credits_note),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(vertical = 6.dp),
    )
}

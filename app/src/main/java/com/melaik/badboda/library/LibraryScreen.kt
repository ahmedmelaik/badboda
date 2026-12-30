package com.melaik.badboda.library

import com.melaik.badboda.core.common.tvFocusItem
import android.app.Activity
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.animation.core.animateFloat
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.outlined.PushPin as OutlinedPushPin
import androidx.compose.material.icons.rounded.PushPin
import com.melaik.badboda.settings.VideoSort
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.video.videoFramePercent
import com.melaik.badboda.R
import com.melaik.badboda.core.ui.components.BindTopLevelFab
import com.melaik.badboda.core.ui.components.LocalNavigationBottomPadding
import com.melaik.badboda.core.ui.components.LocalTopLevelBottomBarVisibleSetter
import com.melaik.badboda.core.ui.components.TopLevelFabKey
import com.melaik.badboda.core.ui.designsystem.AppIcons
import com.melaik.badboda.feature.videopicker.composables.BadbodaFolderThumb
import com.melaik.badboda.feature.videopicker.composables.clearFolderPreviewCache
import com.melaik.badboda.player.PlaybackMemory
import com.melaik.badboda.settings.AppSettings
import com.melaik.badboda.settings.FolderView
import com.melaik.badboda.settings.VideoLayout
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

@Composable
fun PermissionScreen(onAllow: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(Icons.Rounded.VideoLibrary, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(72.dp))
        Text(
            stringResource(R.string.grant_access),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(top = 20.dp),
        )
        Text(
            stringResource(R.string.grant_access_desc),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp, bottom = 24.dp),
        )
        Button(onClick = onAllow) { Text(stringResource(R.string.allow)) }
    }
}

/** One folder on screen: where it is, its name and how many videos are inside (and below it). */
private data class FolderEntry(
    val path: String,
    val name: String,
    val count: Int,
    val size: Long = 0,
    val latest: Long = 0,
    val durationMs: Long = 0,
    val keys: List<String> = emptyList(),
)

private fun entryOf(path: String, videos: List<Video>) = FolderEntry(
    path = path,
    name = com.melaik.badboda.core.common.StorageNames.label(path),
    count = videos.size,
    size = videos.sumOf { it.sizeBytes },
    latest = videos.maxOfOrNull { it.dateAdded } ?: 0,
    durationMs = videos.sumOf { it.durationMs },
    keys = videos.map { it.uri.toString() },
)

/** Orders videos by the chosen sort. */
internal fun sortVideos(context: android.content.Context, list: List<Video>, by: VideoSort, asc: Boolean): List<Video> {
    val sorted = when (by) {
        VideoSort.NAME -> list.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.title })
        VideoSort.DATE -> list.sortedBy { it.dateAdded }
        VideoSort.PLAYED -> list.sortedBy { PlaybackMemory.lastPlayedAt(context, it.uri.toString()) }
        VideoSort.DURATION -> list.sortedBy { it.durationMs }
        VideoSort.TYPE -> list.sortedWith(compareBy<Video> { it.extension }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.title })
        VideoSort.SIZE -> list.sortedBy { it.sizeBytes }
    }
    return if (asc) sorted else sorted.reversed()
}

private fun sortFolders(context: android.content.Context, list: List<FolderEntry>, by: VideoSort, asc: Boolean): List<FolderEntry> {
    val sorted = when (by) {
        VideoSort.DATE -> list.sortedBy { it.latest }
        VideoSort.PLAYED -> list.sortedBy { f -> f.keys.maxOfOrNull { PlaybackMemory.lastPlayedAt(context, it) } ?: 0L }
        VideoSort.DURATION -> list.sortedBy { it.durationMs }
        VideoSort.SIZE -> list.sortedBy { it.size }
        else -> list.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name })
    }
    return if (asc) sorted else sorted.reversed()
}

/** The video library: folders, then videos, in the layout the user picked. */
/** The folder that was open in the Videos tab, kept while the app runs. */
private var openFolder: String? = null

@Composable
fun LibraryScreen(
    onPlay: (List<Video>, Int) -> Unit,
    onSearch: () -> Unit,
    onContinue: (() -> Unit)?,
    onPickFile: () -> Unit,
    onEdit: (Video) -> Unit,
    header: @Composable () -> Unit = {},
) {
    val context = LocalContext.current
    val settings by AppSettings.flow.collectAsState()
    var reload by remember { mutableIntStateOf(0) }
    var videos by remember { mutableStateOf(VideoLibrary.cached()) }
    var refreshing by remember { mutableStateOf(false) }
    LaunchedEffect(reload) {
        videos = VideoLibrary.load(context)
        refreshing = false
    }
    // the open folder survives a trip to another tab, like the scroll spot does
    var path by rememberSaveable { mutableStateOf(openFolder) }
    LaunchedEffect(path) { openFolder = path }
    var showView by remember { mutableStateOf(false) }

    val all = videos.orEmpty()
    val byFolder = remember(all) { all.groupBy { it.folderPath } }
    val tree = settings.folderView == FolderView.TREE
    val roots = remember(all) { storageRoots(byFolder.keys) }
    val home = if (tree && roots.size == 1) roots.first() else null

    // what's on screen right now
    val dir = path ?: home
    val playChanges by PlaybackMemory.changes.collectAsState()
    val folders: List<FolderEntry> = remember(all, dir, tree, settings.sort, settings.sortAscending, playChanges, settings.pinnedFolders) {
        val raw = when {
            !tree && dir == null -> byFolder.map { (p, v) -> entryOf(p, v) }
            !tree -> emptyList()
            dir == null -> roots.map { r -> entryOf(r, all.filter { it.folderPath.startsWith(r) }) }
            else -> childFolders(dir, byFolder)
        }
        val sorted = sortFolders(context, raw, settings.sort, settings.sortAscending)
        // pinned folders first, in the order they were pinned
        val pins = settings.pinnedFolders
        sorted.filter { it.path in pins }.sortedBy { pins.indexOf(it.path) } + sorted.filter { it.path !in pins }
    }
    val shown: List<Video> = remember(all, dir, settings.sort, settings.sortAscending, playChanges) {
        if (dir == null) emptyList() else sortVideos(context, byFolder[dir].orEmpty(), settings.sort, settings.sortAscending)
    }
    // opening a folder: its videos are no longer "new"
    LaunchedEffect(dir, all) { if (dir != null && all.isNotEmpty()) FolderSeen.markSeen(context, dir) }
    val seenChanges by FolderSeen.changes.collectAsState()
    // one pass over all videos, instead of one pass per folder
    val newCounts = remember(all, seenChanges) { FolderSeen.newCounts(context, all) }
    var showSort by remember { mutableStateOf(false) }
    val atTop = path == null || (tree && path == home)

    BackHandler(enabled = !atTop) { path = parentOf(dir, tree, home, roots) }

    // ---- selection and actions ----
    var selected by remember { mutableStateOf(setOf<Long>()) }
    val selecting = selected.isNotEmpty()
    // a video whose swipe actions were used, acted on alone
    var actOn by remember { mutableStateOf<List<Video>?>(null) }
    val chosen = actOn ?: shown.filter { it.id in selected }
    LaunchedEffect(dir) { selected = emptySet() }
    BackHandler(enabled = selecting) { selected = emptySet() }
    val setBar = LocalTopLevelBottomBarVisibleSetter.current
    LaunchedEffect(selecting) { setBar(!selecting) }
    DisposableEffect(Unit) { onDispose { setBar(true) } }

    val scope = rememberCoroutineScope()
    var pending by remember { mutableStateOf<(() -> Unit)?>(null) }
    var pendingCancel by remember { mutableStateOf<(() -> Unit)?>(null) }
    val consent = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { res ->
        if (res.resultCode == Activity.RESULT_OK) pending?.invoke() else pendingCancel?.invoke()
        pending = null
        pendingCancel = null
    }
    fun refresh() {
        VideoLibrary.invalidate()
        clearFolderPreviewCache()
        selected = emptySet()
        reload++
    }
    fun toast(text: String) = Toast.makeText(context, text, Toast.LENGTH_SHORT).show()

    val failed = stringResource(R.string.lib_failed)
    // ---- Locker and exclude ----
    var swiped by remember { mutableStateOf<String?>(null) }
    var hiding by remember { mutableStateOf<Float?>(null) }
    var pinThen by remember { mutableStateOf<(() -> Unit)?>(null) }
    var explainThen by remember { mutableStateOf<(() -> Unit)?>(null) }
    val hiddenText = stringResource(R.string.locker_hidden)
    val excludedText = stringResource(R.string.lib_excluded)
    fun hideInLocker(items: List<Video>) {
        if (items.isEmpty()) return
        if (!Locker.hasPin(context)) {
            pinThen = { hideInLocker(items) }
            return
        }
        hiding = 0f
        scope.launch {
            val copied = Locker.hide(context, items) { p -> hiding = p }
            hiding = null
            if (copied.isEmpty()) {
                toast(failed)
                return@launch
            }
            val request = VideoFileOps.deleteRequest(context, copied)
            if (request == null) {
                VideoFileOps.deleteDirect(context, copied)
                toast(hiddenText)
                refresh()
            } else {
                pending = {
                    scope.launch {
                        VideoFileOps.deleteDirect(context, copied.filterNot(VideoFileOps::isMediaStore))
                        toast(hiddenText)
                        refresh()
                    }
                }
                pendingCancel = { scope.launch { Locker.undo(context, copied) } }
                // explain first, so the system's "delete" question doesn't look like a mistake
                explainThen = { consent.launch(IntentSenderRequest.Builder(request.intentSender).build()) }
            }
        }
    }
    fun videosUnder(folder: String) = all.filter { it.folderPath == folder || it.folderPath.startsWith("$folder/") }

    /** Runs [action] now, or after the user agrees in the system dialog (Android 11+). */
    fun withWriteConsent(items: List<Video>, action: () -> Unit) {
        val request = VideoFileOps.writeRequest(context, items)
        if (request == null) action() else {
            pending = action
            consent.launch(IntentSenderRequest.Builder(request.intentSender).build())
        }
    }

    var dialog by remember { mutableStateOf<LibraryDialog?>(null) }
    LaunchedEffect(dialog) { if (dialog == null) actOn = null }
    var folderMenu by remember { mutableStateOf<String?>(null) }
    var folderInfo by remember { mutableStateOf<String?>(null) }
    val folderPaths = remember(all) { byFolder.keys.toList() }
    val copiedText = stringResource(R.string.lib_done_copied)
    val movedText = stringResource(R.string.lib_done_moved)
    val deletedText = stringResource(R.string.lib_done_deleted)
    val renamedText = stringResource(R.string.lib_done_renamed)
    val addedText = stringResource(R.string.lib_added_playlist)

    // ---- the round play button: last video of this folder ----
    val changes by PlaybackMemory.changes.collectAsState()
    val lastKey = remember(dir, changes) { dir?.let { PlaybackMemory.lastInFolder(context, it) } }
    // the folder holding the last video played gets its own colour
    val lastFolder = remember(all, changes) {
        PlaybackMemory.lastUri(context)?.let { u -> all.firstOrNull { it.uri.toString() == u }?.folderPath }
    }
    BindTopLevelFab(
        key = TopLevelFabKey.VIDEO,
        icon = AppIcons.Play,
        onClick = {
            if (shown.isNotEmpty()) {
                val i = shown.indexOfFirst { it.uri.toString() == lastKey }.coerceAtLeast(0)
                onPlay(shown, i)
            } else {
                onContinue?.invoke() ?: onPickFile()
            }
        },
    )

    Box(Modifier.fillMaxSize()) {
        if (videos == null) {
            LibrarySkeleton()
            return@Box
        }
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val width = maxWidth
            val folderList = settings.folderLayout == com.melaik.badboda.settings.FolderLayout.LIST
            // rows go two-up once there's room (landscape, tablets); a phone held upright keeps one
            val folderCols = if (folderList) (width.value / 270).toInt().coerceIn(1, 3) else (width.value / 170).toInt().coerceIn(2, 6)
            val videoCols = when (settings.videoLayout) {
                VideoLayout.GRID -> (width.value / 115).toInt().coerceIn(3, 8)
                VideoLayout.CARDS -> (width.value / 300).toInt().coerceIn(1, 4)
                VideoLayout.LIST -> (width.value / 270).toInt().coerceIn(1, 3)
            }
            val bottom = LocalNavigationBottomPadding.current
            // pull down to look for new videos
            androidx.compose.material3.pulltorefresh.PullToRefreshBox(
                isRefreshing = refreshing,
                onRefresh = {
                    refreshing = true
                    refresh()
                },
                modifier = Modifier.fillMaxSize(),
            ) {
            LazyColumn(
                // each folder remembers where it was scrolled to (back from a folder or another tab)
                state = com.melaik.badboda.core.common.rememberListSpot("videos:" + (dir ?: "/")),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = if (selecting) 170.dp else bottom + 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize().navigationBarsPadding(),
            ) {
                item(key = "header") {
                    run {
                        val title = when {
                            atTop -> stringResource(R.string.app_name)
                            else -> dir?.let { com.melaik.badboda.core.common.StorageNames.label(it) }.orEmpty()
                        }
                        Header(
                            title = title,
                            subtitle = if (atTop) stringResource(R.string.tagline) else VideoFileOps.shortPath(dir.orEmpty()),
                            onBack = if (atTop) null else {
                                { path = parentOf(dir, tree, home, roots) }
                            },
                            onSearch = onSearch,
                            onView = { showView = true },
                            onSort = { showSort = true },
                        )
                    }
                }
                if (atTop) item(key = "home") { header() }
                if (all.isEmpty()) {
                    item(key = "empty") {
                        Text(
                            stringResource(R.string.no_videos),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(24.dp),
                        )
                    }
                }
                if (folders.isNotEmpty()) {
                    if (shown.isNotEmpty()) item(key = "fh") { SectionTitle(stringResource(R.string.lib_folders_section)) }
                    items(folders.chunked(folderCols), key = { "f:" + it.first().path }) { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(if (folderList) 12.dp else 10.dp)) {
                            row.forEach { f ->
                                FolderCard(
                                    folder = f,
                                    asRow = folderList,
                                    modifier = Modifier.weight(1f).tvFocusItem(
                                        "videos:$path", "f:" + f.path, first = path != null && f.path == folders.first().path,
                                    ),
                                    isLast = lastFolder == f.path,
                                    newCount = FolderSeen.countIn(newCounts, f.path, exact = !tree),
                                    onClick = { if (swiped != null) swiped = null else path = f.path },
                                    onInfo = { folderInfo = f.path; swiped = null },
                                    onMenu = { folderMenu = f.path; swiped = null },
                                    pinned = f.path in settings.pinnedFolders,
                                    onPin = {
                                        swiped = null
                                        val p = f.path
                                        AppSettings.update { s ->
                                            s.copy(pinnedFolders = if (p in s.pinnedFolders) s.pinnedFolders - p else s.pinnedFolders + p)
                                        }
                                    },
                                    revealed = swiped == f.path,
                                    onReveal = { open -> swiped = if (open) f.path else null },
                                    onExclude = {
                                        swiped = null
                                        AppSettings.update { it.copy(excludedFolders = (it.excludedFolders + f.path).distinct()) }
                                        toast(excludedText)
                                        refresh()
                                    },
                                    onLocker = {
                                        swiped = null
                                        hideInLocker(videosUnder(f.path))
                                    },
                                )
                            }
                            repeat(folderCols - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
                if (shown.isNotEmpty()) {
                    if (folders.isNotEmpty()) item(key = "vh") { SectionTitle(stringResource(R.string.lib_videos_section)) }
                    items(shown.chunked(videoCols), key = { "v:" + it.first().id }) { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(if (settings.videoLayout == VideoLayout.GRID) 8.dp else 14.dp)) {
                            row.forEach { v ->
                                val i = shown.indexOf(v)
                                val swipeKey = "v:" + v.id
                                SwipeReveal(
                                    revealed = swiped == swipeKey && !selecting,
                                    onReveal = { open -> swiped = if (open && !selecting) swipeKey else null },
                                    vertical = settings.videoLayout != VideoLayout.LIST,
                                    actions = listOf(
                                        Triple(Icons.Rounded.Delete, stringResource(R.string.lib_delete)) {
                                            swiped = null
                                            actOn = listOf(v)
                                            dialog = LibraryDialog.Delete
                                        },
                                        Triple(Icons.Rounded.Lock, stringResource(R.string.locker)) {
                                            swiped = null
                                            hideInLocker(listOf(v))
                                        },
                                        Triple(Icons.AutoMirrored.Rounded.PlaylistAdd, stringResource(R.string.lib_add_playlist)) {
                                            swiped = null
                                            actOn = listOf(v)
                                            dialog = LibraryDialog.Playlist
                                        },
                                    ),
                                    modifier = Modifier.weight(1f),
                                ) {
                                VideoItem(
                                    video = v,
                                    layout = settings.videoLayout,
                                    changes = changes,
                                    isLast = v.uri.toString() == lastKey,
                                    selecting = selecting,
                                    checked = v.id in selected,
                                    modifier = Modifier.fillMaxWidth().tvFocusItem(
                                        "videos:$path", "v:" + v.id, first = path != null && folders.isEmpty() && i == 0,
                                    ),
                                    onClick = {
                                        if (swiped != null) {
                                            swiped = null
                                        } else if (selecting) {
                                            selected = if (v.id in selected) selected - v.id else selected + v.id
                                        } else {
                                            onPlay(shown, i)
                                        }
                                    },
                                    onLongClick = { selected = selected + v.id },
                                )
                                }
                            }
                            repeat(videoCols - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
            }
        }
        // actions for the selected videos, at the bottom so they're always in reach
        androidx.compose.animation.AnimatedVisibility(
            visible = selecting,
            enter = androidx.compose.animation.slideInVertically { it } + androidx.compose.animation.fadeIn(),
            exit = androidx.compose.animation.slideOutVertically { it } + androidx.compose.animation.fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            SelectionBar(
                count = selected.size,
                onClose = { selected = emptySet() },
                onSelectAll = { selected = shown.map { it.id }.toSet() },
                single = chosen.size == 1,
                onCopy = { dialog = LibraryDialog.CopyTo },
                onCut = { dialog = LibraryDialog.MoveTo },
                onDelete = { dialog = LibraryDialog.Delete },
                onRename = { dialog = LibraryDialog.Rename },
                onEdit = {
                    chosen.firstOrNull()?.let(onEdit)
                    selected = emptySet()
                },
                onInfo = { dialog = LibraryDialog.Info },
                onPlaylist = { dialog = LibraryDialog.Playlist },
                onLocker = { hideInLocker(chosen) },
                onShare = {
                    val send = Intent(Intent.ACTION_SEND_MULTIPLE)
                        .setType("video/*")
                        .putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(chosen.map { it.uri }))
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    context.startActivity(Intent.createChooser(send, null))
                },
            )
        }
    }

    if (showSort) {
        SortDialog(
            sort = settings.sort,
            ascending = settings.sortAscending,
            onSort = { v -> AppSettings.update { it.copy(sort = v) } },
            onAscending = { a -> AppSettings.update { it.copy(sortAscending = a) } },
            onDismiss = { showSort = false },
        )
    }

    if (showView) {
        ViewOptionsDialog(
            layout = settings.videoLayout,
            folderView = settings.folderView,
            onLayout = { l -> AppSettings.update { it.copy(videoLayout = l) } },
            onFolderView = { f ->
                AppSettings.update { it.copy(folderView = f) }
                path = null
            },
            folderLayout = settings.folderLayout,
            onFolderLayout = { l -> AppSettings.update { it.copy(folderLayout = l) } },
            onDismiss = { showView = false },
        )
    }
    folderMenu?.let { p ->
        val inside = videosUnder(p)
        val pinnedNow = p in settings.pinnedFolders
        FolderMenu(
            title = com.melaik.badboda.core.common.StorageNames.label(p),
            pinned = pinnedNow,
            onDismiss = { folderMenu = null },
            onPin = {
                AppSettings.update { s -> s.copy(pinnedFolders = if (pinnedNow) s.pinnedFolders - p else s.pinnedFolders + p) }
            },
            onMove = { actOn = inside; dialog = LibraryDialog.MoveTo },
            onPlaylist = { actOn = inside; dialog = LibraryDialog.Playlist },
            onHide = {
                AppSettings.update { it.copy(excludedFolders = (it.excludedFolders + p).distinct()) }
                toast(excludedText)
                refresh()
            },
            onLocker = { hideInLocker(inside) },
            onDelete = { actOn = inside; dialog = LibraryDialog.Delete },
            onInfo = { folderInfo = p },
        )
    }

    folderInfo?.let { p ->
        FolderInfoDialog(
            path = p,
            videos = all.filter { it.folderPath == p || it.folderPath.startsWith("$p/") },
            onDismiss = { folderInfo = null },
        )
    }

    pinThen?.let { next ->
        PinSetupDialog(onDismiss = { pinThen = null }, onDone = {
            pinThen = null
            next()
        })
    }
    explainThen?.let { next ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = {},
            icon = { Icon(Icons.Rounded.Lock, null) },
            title = { Text(stringResource(R.string.locker_explain_title)) },
            text = { Text(stringResource(R.string.locker_explain)) },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = {
                    explainThen = null
                    next()
                }) { Text(stringResource(R.string.locker_continue)) }
            },
        )
    }
    hiding?.let { p ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = {},
            confirmButton = {},
            title = { Text(stringResource(R.string.locker)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    androidx.compose.material3.LinearProgressIndicator(progress = { p }, modifier = Modifier.fillMaxWidth())
                    Text(stringResource(R.string.locker_hiding, (p * 100).toInt()))
                }
            },
        )
    }
    when (val d = dialog) {
        null -> Unit
        LibraryDialog.CopyTo, LibraryDialog.MoveTo -> FolderPickerDialog(
            title = stringResource(if (d == LibraryDialog.CopyTo) R.string.lib_copy_to else R.string.lib_move_to),
            folders = VideoFileOps.destinations(folderPaths).filter { it != dir },
            onDismiss = { dialog = null },
            onPick = { target ->
                dialog = null
                val items = chosen
                if (d == LibraryDialog.CopyTo) {
                    scope.launch {
                        val n = VideoFileOps.copy(context, items, target)
                        toast(if (n == 0) failed else copiedText.format(n))
                        refresh()
                    }
                } else {
                    withWriteConsent(items) {
                        scope.launch {
                            val n = VideoFileOps.move(context, items, target)
                            toast(if (n == 0) failed else movedText.format(n))
                            refresh()
                        }
                    }
                }
            },
        )
        LibraryDialog.Delete -> {
            val items = chosen
            val request = VideoFileOps.deleteRequest(context, items)
            if (request != null) {
                // Android 11+: the system asks the user itself
                LaunchedEffect(Unit) {
                    dialog = null
                    pending = {
                        scope.launch {
                            // the system dialog covered the media-index files; the rest are deleted here
                            VideoFileOps.deleteDirect(context, items.filterNot(VideoFileOps::isMediaStore))
                            toast(deletedText)
                            refresh()
                        }
                    }
                    consent.launch(IntentSenderRequest.Builder(request.intentSender).build())
                }
            } else {
                ConfirmDialog(
                    text = stringResource(R.string.lib_delete_confirm, items.size),
                    onDismiss = { dialog = null },
                    onConfirm = {
                        dialog = null
                        scope.launch {
                            VideoFileOps.deleteDirect(context, items)
                            toast(deletedText)
                            refresh()
                        }
                    },
                )
            }
        }
        LibraryDialog.Rename -> chosen.firstOrNull()?.let { v ->
            TextInputDialog(
                title = stringResource(R.string.lib_rename),
                initial = v.title,
                onDismiss = { dialog = null },
                onDone = { name ->
                    dialog = null
                    if (name.isNotBlank() && name != v.title) {
                        withWriteConsent(listOf(v)) {
                            scope.launch {
                                toast(if (VideoFileOps.rename(context, v, name)) renamedText else failed)
                                refresh()
                            }
                        }
                    }
                },
            )
        } ?: run { dialog = null }
        LibraryDialog.Info -> chosen.firstOrNull()?.let { v ->
            VideoInfoDialog(video = v, onDismiss = { dialog = null })
        } ?: run { dialog = null }
        LibraryDialog.Playlist -> PlaylistPickerDialog(
            onDismiss = { dialog = null },
            onPick = { name ->
                dialog = null
                VideoPlaylists.add(context, name, chosen.map { it.uri })
                toast(addedText.format(name))
                selected = emptySet()
            },
        )
    }
}

private enum class LibraryDialog { CopyTo, MoveTo, Delete, Rename, Info, Playlist }

/** The top folders of each storage (phone storage, SD card). */
private fun storageRoots(folders: Set<String>): List<String> = folders.map { p ->
    val parts = p.trim('/').split('/')
    when {
        parts.size >= 3 && parts[0] == "storage" && parts[1] == "emulated" -> "/" + parts.take(3).joinToString("/")
        parts.size >= 2 && parts[0] == "storage" -> "/" + parts.take(2).joinToString("/")
        parts.size >= 2 -> "/" + parts.take(2).joinToString("/")
        else -> p
    }
}.distinct().sorted()

/** The folders directly inside [dir] that have videos somewhere in them. */
private fun childFolders(dir: String, byFolder: Map<String, List<Video>>): List<FolderEntry> {
    val prefix = dir.trimEnd('/') + "/"
    val under = linkedMapOf<String, MutableList<Video>>()
    for ((p, v) in byFolder) {
        if (!p.startsWith(prefix)) continue
        val child = prefix + p.removePrefix(prefix).substringBefore('/')
        under.getOrPut(child) { mutableListOf() } += v
    }
    return under.map { (p, v) -> entryOf(p, v) }
}

private fun parentOf(dir: String?, tree: Boolean, home: String?, roots: List<String>): String? {
    if (!tree || dir == null || dir == home || dir in roots) return null
    val parent = dir.substringBeforeLast('/')
    return if (home != null && parent == home) null else parent
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 4.dp, top = 4.dp),
    )
}

@Composable
private fun Header(
    title: String,
    subtitle: String?,
    onBack: (() -> Unit)?,
    onSearch: () -> Unit,
    onView: () -> Unit,
    onSort: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().statusBarsPadding().padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, null) }
        }
        Column(modifier = Modifier.weight(1f).padding(horizontal = 8.dp)) {
            Text(title, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (!subtitle.isNullOrBlank()) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        IconButton(onClick = onSearch) { Icon(Icons.Rounded.Search, stringResource(R.string.lib_search)) }
        IconButton(onClick = onSort) { Icon(Icons.AutoMirrored.Rounded.Sort, stringResource(R.string.sort_title)) }
        IconButton(onClick = onView) { Icon(Icons.Rounded.GridView, stringResource(R.string.lib_view)) }
    }
}

@Composable
private fun SelectionBar(
    count: Int,
    single: Boolean,
    onClose: () -> Unit,
    onSelectAll: () -> Unit,
    onCopy: () -> Unit,
    onCut: () -> Unit,
    onDelete: () -> Unit,
    onRename: () -> Unit,
    onEdit: () -> Unit,
    onInfo: () -> Unit,
    onPlaylist: () -> Unit,
    onLocker: () -> Unit,
    onShare: () -> Unit,
) {
    val actions: @Composable () -> Unit = {
        BarAction(Icons.Rounded.ContentCopy, stringResource(R.string.lib_copy), onCopy)
        BarAction(Icons.AutoMirrored.Rounded.DriveFileMove, stringResource(R.string.lib_cut), onCut)
        BarAction(Icons.Rounded.Delete, stringResource(R.string.lib_delete), onDelete)
        if (single) BarAction(Icons.Rounded.DriveFileRenameOutline, stringResource(R.string.lib_rename), onRename)
        if (single) BarAction(Icons.Rounded.Edit, stringResource(R.string.lib_edit), onEdit)
        if (single) BarAction(Icons.Rounded.Info, stringResource(R.string.lib_info), onInfo)
        BarAction(Icons.AutoMirrored.Rounded.PlaylistAdd, stringResource(R.string.lib_add_playlist), onPlaylist)
        BarAction(Icons.Rounded.Lock, stringResource(R.string.locker), onLocker)
        BarAction(Icons.Rounded.Share, stringResource(R.string.lib_share), onShare)
    }
    val config = androidx.compose.ui.platform.LocalConfiguration.current
    val wide = config.screenWidthDp > config.screenHeightDp && config.screenWidthDp >= 600
    val bar = Modifier.fillMaxWidth().navigationBarsPadding().padding(10.dp)
        .clip(RoundedCornerShape(26.dp)).background(MaterialTheme.colorScheme.surfaceContainerHighest)
        .padding(vertical = 6.dp)
    if (wide) {
        // landscape: count, actions and select-all on one line, so the list keeps its height
        Row(bar.padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, null) }
            Text(stringResource(R.string.lib_selected, count), style = MaterialTheme.typography.titleSmall, maxLines = 1)
            Row(
                Modifier.weight(1f).horizontalScroll(rememberScrollState()).padding(horizontal = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterHorizontally),
            ) { actions() }
            IconButton(onClick = onSelectAll) { Icon(Icons.Rounded.SelectAll, stringResource(R.string.lib_select_all)) }
        }
        return
    }
    Column(bar) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 4.dp)) {
            IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, null) }
            Text(
                stringResource(R.string.lib_selected, count),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = onSelectAll) { Icon(Icons.Rounded.SelectAll, stringResource(R.string.lib_select_all)) }
        }
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) { actions() }
    }
}

@Composable
private fun BarAction(icon: ImageVector, label: String, onClick: () -> Unit) {
    Column(
        Modifier.clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick).padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
        Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1)
    }
}

/** Sort by name, date, last played, length, type or size, in either direction. */
@Composable
private fun SortDialog(
    sort: VideoSort,
    ascending: Boolean,
    onSort: (VideoSort) -> Unit,
    onAscending: (Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val options = listOf(
        VideoSort.NAME to R.string.sort_name, VideoSort.DATE to R.string.sort_date, VideoSort.PLAYED to R.string.sort_played,
        VideoSort.DURATION to R.string.sort_duration, VideoSort.TYPE to R.string.sort_type, VideoSort.SIZE to R.string.sort_size,
    )
    val directions = when (sort) {
        VideoSort.NAME, VideoSort.TYPE -> R.string.sort_az to R.string.sort_za
        VideoSort.DATE -> R.string.sort_oldest to R.string.sort_newest
        VideoSort.PLAYED -> R.string.sort_played_long_ago to R.string.sort_played_recently
        VideoSort.DURATION -> R.string.sort_shortest to R.string.sort_longest
        VideoSort.SIZE -> R.string.sort_smallest to R.string.sort_largest
    }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { androidx.compose.material3.TextButton(onClick = onDismiss) { Text(stringResource(R.string.lib_ok)) } },
        title = { Text(stringResource(R.string.sort_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                androidx.compose.foundation.layout.FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    options.forEach { (value, label) -> SortChip(stringResource(label), value == sort) { onSort(value) } }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SortChip("↑ " + stringResource(directions.first), ascending) { onAscending(true) }
                    SortChip("↓ " + stringResource(directions.second), !ascending) { onAscending(false) }
                }
            }
        },
    )
}

@Composable
private fun SortChip(label: String, on: Boolean, onClick: () -> Unit) {
    Text(
        label,
        style = MaterialTheme.typography.labelLarge,
        color = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.clip(RoundedCornerShape(50))
            .background(if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
    )
}

@Composable
private fun ActionChip(icon: ImageVector, label: String, onClick: () -> Unit) {
    Row(
        Modifier.clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
        Text(label, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(start = 6.dp))
    }
}

@Composable
private fun FolderCard(
    folder: FolderEntry,
    asRow: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
    onInfo: () -> Unit,
    revealed: Boolean,
    onReveal: (Boolean) -> Unit,
    onExclude: () -> Unit,
    onLocker: () -> Unit,
    newCount: Int = 0,
    isLast: Boolean = false,
    onMenu: () -> Unit = onInfo,
    pinned: Boolean = false,
    onPin: () -> Unit = {},
) {
    SwipeReveal(
        revealed = revealed,
        onReveal = onReveal,
        vertical = !asRow,
        actions = listOf(
            Triple(
                if (pinned) Icons.Rounded.PushPin else Icons.Outlined.OutlinedPushPin,
                stringResource(if (pinned) R.string.lib_unpin else R.string.lib_pin),
                onPin,
            ),
            Triple(Icons.Rounded.VisibilityOff, stringResource(R.string.lib_exclude), onExclude),
            Triple(Icons.Rounded.Lock, stringResource(R.string.locker), onLocker),
            Triple(Icons.Rounded.Info, stringResource(R.string.lib_info), onInfo),
        ),
        modifier = modifier,
    ) {
        FolderCardFace(folder, asRow, onClick, onMenu, newCount, isLast, pinned)
    }
}

@Composable
private fun FolderCardFace(
    folder: FolderEntry,
    asRow: Boolean,
    onClick: () -> Unit,
    onInfo: () -> Unit,
    newCount: Int = 0,
    isLast: Boolean = false,
    pinned: Boolean = false,
) {
    val modifier = Modifier.fillMaxWidth()
    val press = Modifier.pressAndStretch(onClick = onClick, onLongClick = {}, onLongRelease = onInfo)
    val colors = MaterialTheme.colorScheme
    if (asRow) {
        Row(
            modifier.then(press).clip(RoundedCornerShape(16.dp))
                .background(if (isLast) colors.primary.copy(alpha = 0.18f) else colors.surfaceContainer.copy(alpha = 0.6f))
                .then(if (isLast) Modifier.border(1.5.dp, colors.primary.copy(alpha = 0.7f), RoundedCornerShape(16.dp)) else Modifier)
                .padding(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BadbodaFolderThumb(
                folderPath = folder.path,
                showPreviews = true,
                modifier = Modifier.width(64.dp).aspectRatio(1.2f),
            ) {
                if (newCount > 0) NewBadge(newCount, Modifier.align(Alignment.TopEnd).padding(3.dp))
            }
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        folder.name,
                        style = MaterialTheme.typography.titleSmall,
                        color = if (isLast) colors.primary else androidx.compose.ui.graphics.Color.Unspecified,
                        fontWeight = if (isLast) FontWeight.Bold else null,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (pinned) Icon(Icons.Rounded.PushPin, null, tint = colors.primary, modifier = Modifier.padding(start = 6.dp).size(16.dp))
                }
                Text(
                    stringResource(R.string.videos_count, folder.count) + "  ·  " + formatSize(folder.size),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                )
                Text(
                    VideoFileOps.shortPath(folder.path) +
                        if (folder.latest > 0) "  ·  " + DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(folder.latest * 1000)) else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        return
    }
    Column(
        modifier.then(press).clip(RoundedCornerShape(16.dp))
            .then(if (isLast) Modifier.background(colors.primary.copy(alpha = 0.18f)).border(1.5.dp, colors.primary.copy(alpha = 0.7f), RoundedCornerShape(16.dp)).padding(4.dp) else Modifier),
    ) {
        BadbodaFolderThumb(
            folderPath = folder.path,
            showPreviews = true,
            modifier = Modifier.fillMaxWidth().aspectRatio(1.2f),
        ) {
            Text(
                folder.count.toString(),
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                modifier = Modifier.align(Alignment.BottomStart).padding(7.dp)
                    .clip(RoundedCornerShape(50)).background(Color.Black.copy(alpha = 0.5f))
                    .padding(horizontal = 7.dp, vertical = 2.dp),
            )
            if (newCount > 0) NewBadge(newCount, Modifier.align(Alignment.TopEnd).padding(7.dp))
            if (pinned) {
                Icon(
                    Icons.Rounded.PushPin, null, tint = Color.White,
                    modifier = Modifier.align(Alignment.TopStart).padding(7.dp).size(22.dp)
                        .clip(RoundedCornerShape(50)).background(Color.Black.copy(alpha = 0.5f)).padding(4.dp),
                )
            }
        }
        Text(
            folder.name,
            style = MaterialTheme.typography.labelLarge,
            color = if (isLast) colors.primary else androidx.compose.ui.graphics.Color.Unspecified,
            fontWeight = if (isLast) FontWeight.Bold else null,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 2.dp, top = 5.dp, bottom = 2.dp),
        )
    }
}

@Composable
fun VideoThumb(video: Video, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val key = video.uri.toString()
    // Android can't make a picture of some formats (WMV, RMVB, ProRes MOV…): those show a
    // tile with the format's name instead of an empty grey box
    var failed by remember(key) { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    Box(
        modifier.background(
            if (failed) {
                androidx.compose.ui.graphics.Brush.linearGradient(listOf(colors.primary.copy(alpha = 0.55f), colors.tertiary.copy(alpha = 0.35f)))
            } else {
                androidx.compose.ui.graphics.SolidColor(colors.surfaceVariant)
            },
        ),
        contentAlignment = Alignment.Center,
    ) {
        if (failed) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Rounded.Movie, null, tint = Color.White.copy(alpha = 0.9f), modifier = Modifier.size(28.dp))
                Text(
                    video.extension.uppercase(),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                )
            }
        }
        AsyncImage(
            model = ImageRequest.Builder(context)
                .data(video.uri)
                .videoFramePercent(thumbFramePercent(key))
                .crossfade(true)
                .build(),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            onError = { failed = true },
            onSuccess = { failed = false },
            modifier = Modifier.matchParentSize(),
        )
    }
}

/** NEW / WATCHED label and the progress line drawn over a thumbnail. */
@Composable
private fun androidx.compose.foundation.layout.BoxScope.ThumbOverlay(
    video: Video,
    changes: Int,
    isLast: Boolean,
    compact: Boolean,
) {
    val context = LocalContext.current
    val key = video.uri.toString()
    val status = remember(key, changes) { PlaybackMemory.status(context, key) }
    val progress = remember(key, changes) { PlaybackMemory.progress(context, key, video.durationMs) }
    val colors = MaterialTheme.colorScheme
    val label = when {
        isLast -> stringResource(R.string.lib_last_played)
        status == PlaybackMemory.Status.NEW -> stringResource(R.string.lib_new)
        status == PlaybackMemory.Status.WATCHED -> stringResource(R.string.lib_watched)
        else -> null
    }
    if (label != null) {
        val strong = isLast || status == PlaybackMemory.Status.NEW
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = if (strong) colors.onPrimary else Color.White,
            maxLines = 1,
            modifier = Modifier.align(Alignment.TopStart).padding(if (compact) 4.dp else 8.dp)
                .clip(RoundedCornerShape(50))
                .background(if (strong) colors.primary else Color.Black.copy(alpha = 0.6f))
                .padding(horizontal = 7.dp, vertical = 2.dp),
        )
    }
    val showBar = progress > 0.01f && status != PlaybackMemory.Status.WATCHED
    val pad = if (compact) 4.dp else 8.dp
    Text(
        formatDuration(video.durationMs),
        style = MaterialTheme.typography.labelSmall,
        color = Color.White,
        modifier = Modifier.align(Alignment.BottomEnd)
            .padding(start = pad, end = pad, top = pad, bottom = if (showBar) pad + 10.dp else pad)
            .clip(RoundedCornerShape(50)).background(Color.Black.copy(alpha = 0.6f))
            .padding(horizontal = 7.dp, vertical = 2.dp),
    )
    if (showBar) {
        Box(
            Modifier.align(Alignment.BottomStart).padding(horizontal = pad + 4.dp, vertical = pad)
                .fillMaxWidth().height(5.dp).clip(RoundedCornerShape(50))
                .background(Color.White.copy(alpha = 0.35f)),
        ) {
            Box(
                Modifier.fillMaxWidth(progress.coerceIn(0.04f, 1f)).height(5.dp)
                    .clip(RoundedCornerShape(50)).background(colors.primary),
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun VideoItem(
    video: Video,
    layout: VideoLayout,
    changes: Int,
    isLast: Boolean,
    selecting: Boolean,
    checked: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(if (layout == VideoLayout.GRID) 14.dp else 20.dp)
    val context = LocalContext.current
    val status = remember(video.uri, changes) { PlaybackMemory.status(context, video.uri.toString()) }
    // where you are at a glance: last played, half-watched, finished
    val titleColor = when {
        isLast -> colors.primary
        status == PlaybackMemory.Status.IN_PROGRESS -> colors.tertiary
        status == PlaybackMemory.Status.WATCHED -> colors.onSurface.copy(alpha = 0.45f)
        else -> colors.onSurface
    }
    val border = if (checked) Modifier.border(3.dp, colors.primary, shape) else Modifier
    val click = Modifier.pressAndStretch(onClick = onClick, onLongClick = onLongClick).clip(shape)

    @Composable
    fun Check(box: androidx.compose.foundation.layout.BoxScope) = with(box) {
        if (selecting) {
            Icon(
                if (checked) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                null,
                tint = if (checked) colors.primary else Color.White,
                modifier = Modifier.align(Alignment.TopEnd).padding(6.dp).size(24.dp)
                    .clip(CircleShape).background(Color.Black.copy(alpha = 0.35f)),
            )
        }
    }

    when (layout) {
        VideoLayout.CARDS -> Column(modifier.then(click)) {
            Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(shape).then(border)) {
                VideoThumb(video, Modifier.fillMaxSize())
                if (!selecting) {
                    Box(
                        Modifier.align(Alignment.Center).size(42.dp).clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.45f)),
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Rounded.PlayArrow, null, tint = Color.White, modifier = Modifier.size(26.dp)) }
                }
                ThumbOverlay(video, changes, isLast, compact = false)
                Check(this)
            }
            Text(
                video.title,
                style = MaterialTheme.typography.titleSmall,
                color = titleColor,
                fontWeight = if (isLast) FontWeight.Bold else null,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 6.dp, end = 6.dp, top = 8.dp, bottom = 4.dp),
            )
        }
        VideoLayout.GRID -> Column(modifier.then(click)) {
            Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(shape).then(border)) {
                VideoThumb(video, Modifier.fillMaxSize())
                ThumbOverlay(video, changes, isLast, compact = true)
                Check(this)
            }
            Text(
                video.title,
                style = MaterialTheme.typography.bodySmall,
                color = titleColor,
                fontWeight = if (isLast) FontWeight.Bold else null,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 2.dp, vertical = 4.dp),
            )
        }
        VideoLayout.LIST -> Row(
            modifier.then(click).then(border).padding(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.width(112.dp).aspectRatio(16f / 10f).clip(RoundedCornerShape(12.dp))) {
                VideoThumb(video, Modifier.fillMaxSize())
                ThumbOverlay(video, changes, isLast, compact = true)
                Check(this)
            }
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text(
                    video.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = titleColor,
                    fontWeight = if (isLast) FontWeight.Bold else null,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    videoDetails(video),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 4.dp),
                )
                Text(
                    DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(video.dateAdded * 1000)),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
        }
    }
}

fun videoDetails(video: Video): String = listOf(
    resolutionLabel(video.width, video.height),
    video.extension,
    formatSize(video.sizeBytes),
).filter { it.isNotBlank() }.joinToString("  ·  ")

/** A compact row used by search results and playlists. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun VideoRow(video: Video, onClick: () -> Unit, trailing: @Composable () -> Unit = {}) {
    val changes by PlaybackMemory.changes.collectAsState()
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).clickable(onClick = onClick).padding(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(120.dp).aspectRatio(16f / 10f).clip(RoundedCornerShape(12.dp))) {
            VideoThumb(video, Modifier.fillMaxSize())
            ThumbOverlay(video, changes, isLast = false, compact = true)
        }
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text(video.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                VideoFileOps.shortPath(video.folderPath),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                videoDetails(video),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
        trailing()
    }
}

/** Notification dot with the number of videos added since the folder was last opened. */
@Composable
private fun NewBadge(count: Int, modifier: Modifier = Modifier) {
    Box(
        modifier.defaultMinSize(minWidth = 22.dp, minHeight = 22.dp)
            .clip(RoundedCornerShape(50))
            .background(androidx.compose.ui.graphics.Color(0xFFE53935))
            .border(1.5.dp, androidx.compose.ui.graphics.Color.White, RoundedCornerShape(50))
            .padding(horizontal = 5.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            if (count > 99) "99+" else count.toString(),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = androidx.compose.ui.graphics.Color.White,
            maxLines = 1,
        )
    }
}

/** Long-press menu of a folder: everything that can be done to all of its videos at once. */
@Composable
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
private fun FolderMenu(
    title: String,
    pinned: Boolean,
    onDismiss: () -> Unit,
    onPin: () -> Unit,
    onMove: () -> Unit,
    onPlaylist: () -> Unit,
    onHide: () -> Unit,
    onLocker: () -> Unit,
    onDelete: () -> Unit,
    onInfo: () -> Unit,
) {
    val items = listOf(
        Triple(if (pinned) Icons.Rounded.PushPin else Icons.Outlined.OutlinedPushPin, stringResource(if (pinned) R.string.lib_unpin else R.string.lib_pin), onPin),
        Triple(Icons.AutoMirrored.Rounded.DriveFileMove, stringResource(R.string.lib_move), onMove),
        Triple(Icons.AutoMirrored.Rounded.PlaylistAdd, stringResource(R.string.lib_add_playlist), onPlaylist),
        Triple(Icons.Rounded.VisibilityOff, stringResource(R.string.lib_hide_folder), onHide),
        Triple(Icons.Rounded.Lock, stringResource(R.string.locker), onLocker),
        Triple(Icons.Rounded.Delete, stringResource(R.string.lib_delete), onDelete),
        Triple(Icons.Rounded.Info, stringResource(R.string.lib_info), onInfo),
    )
    androidx.compose.material3.ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 12.dp)) {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
            )
            items.forEach { (icon, label, action) ->
                val danger = icon == Icons.Rounded.Delete
                Row(
                    Modifier.fillMaxWidth().clickable {
                        onDismiss()
                        action()
                    }.padding(horizontal = 24.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(icon, null, tint = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
                    Text(
                        label,
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(start = 18.dp),
                    )
                }
            }
        }
    }
}

/** Grey placeholder rows shaped like folders, shown while the first list loads. */
@Composable
private fun LibrarySkeleton() {
    val transition = androidx.compose.animation.core.rememberInfiniteTransition(label = "skeleton")
    val alpha by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.7f,
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
            androidx.compose.animation.core.tween(800),
            androidx.compose.animation.core.RepeatMode.Reverse,
        ),
        label = "alpha",
    )
    val shade = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = alpha)
    Column(
        Modifier.fillMaxSize().statusBarsPadding().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(Modifier.fillMaxWidth(0.5f).height(28.dp).clip(RoundedCornerShape(8.dp)).background(shade))
        Spacer(Modifier.height(8.dp))
        repeat(7) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.width(64.dp).height(54.dp).clip(RoundedCornerShape(12.dp)).background(shade))
                Column(Modifier.padding(start = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.fillMaxWidth(0.6f).height(14.dp).clip(RoundedCornerShape(6.dp)).background(shade))
                    Box(Modifier.fillMaxWidth(0.35f).height(10.dp).clip(RoundedCornerShape(6.dp)).background(shade))
                }
            }
        }
    }
}

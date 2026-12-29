package com.melaik.badboda.feature.music

import com.melaik.badboda.core.common.tvLeaveWithArrows
import android.Manifest
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items as lazyItems
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import com.google.accompanist.permissions.isGranted
import com.google.accompanist.permissions.rememberPermissionState
import com.melaik.badboda.R
import com.melaik.badboda.R as CoreR
import com.melaik.badboda.core.ui.components.GlossyIcon
import com.melaik.badboda.core.ui.components.LocalNavigationBottomPadding
import com.melaik.badboda.core.ui.components.badbodaGlossyColorFor
import com.melaik.badboda.core.ui.designsystem.AppIcons
import com.melaik.badboda.core.ui.theme.themedArtShape
import kotlin.math.absoluteValue
import kotlinx.coroutines.delay

private enum class MusicTab { SONGS, FAVORITES, PLAYLISTS, AUDIOBOOKS, FOLDERS, ALBUMS, ARTISTS }

@OptIn(ExperimentalPermissionsApi::class)
@Composable
fun MusicScreen(
    onOpenNowPlaying: () -> Unit,
    onOpenCollection: (kind: String, key: String, title: String) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenRadio: () -> Unit = {},
    onOpenStats: () -> Unit = {},
) {
    val permission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }
    val permissionState = rememberPermissionState(permission)
    val playerState = rememberMusicPlayerState()
    val bottomPadding = LocalNavigationBottomPadding.current

    Box(modifier = Modifier.fillMaxSize()) {
        if (!permissionState.status.isGranted) {
            PermissionCard(
                onAllow = { permissionState.launchPermissionRequest() },
                modifier = Modifier.align(Alignment.Center),
            )
        } else {
            MusicLibraryContent(
                playerState = playerState,
                bottomPadding = bottomPadding,
                onOpenCollection = onOpenCollection,
                onOpenSettings = onOpenSettings,
                onOpenRadio = onOpenRadio,
                onOpenStats = onOpenStats,
            )
        }
        MiniPlayer(
            state = playerState,
            onOpen = onOpenNowPlaying,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 12.dp)
                .padding(bottom = bottomPadding + 8.dp),
        )
    }
}

@Composable
private fun MusicLibraryContent(
    playerState: MusicPlayerState,
    bottomPadding: androidx.compose.ui.unit.Dp,
    onOpenCollection: (kind: String, key: String, title: String) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenRadio: () -> Unit,
    onOpenStats: () -> Unit,
) {
    val context = LocalContext.current
    var allSongs by remember { mutableStateOf(MusicLibrary.allCachedSongs()) }
    var loaded by remember { mutableStateOf(allSongs.isNotEmpty()) }
    var tab by rememberSaveable { mutableStateOf(MusicTab.SONGS) }
    var query by rememberSaveable { mutableStateOf("") }
    var showNewPlaylist by remember { mutableStateOf(false) }
    MusicStore.init(context)
    val favoriteIds by MusicStore.favorites.collectAsState()
    val playlists by MusicStore.playlists.collectAsState()
    var swipedFolder by remember { mutableStateOf<String?>(null) }
    val excludedToast = stringResource(R.string.music_swipe_excluded)
    val bookToast = stringResource(R.string.music_swipe_book)
    val unbookToast = stringResource(R.string.music_swipe_unbook)
    val excludedFolders by MusicStore.excludedFolders.collectAsState()
    val audiobookFolders by MusicStore.audiobookFolders.collectAsState()
    val songs = remember(allSongs, excludedFolders, audiobookFolders) { MusicLibrary.visible(allSongs) }
    val audiobooks = remember(allSongs, excludedFolders, audiobookFolders) {
        MusicLibrary.audiobooks(allSongs)
    }

    LaunchedEffect(Unit) {
        allSongs = MusicLibrary.loadSongs(context, forceRefresh = com.melaik.badboda.core.common.MediaChanges.audio.getAndSet(false))
        loaded = true
    }
    // the round play button next to the tab bar plays the songs list
    com.melaik.badboda.core.ui.components.BindTopLevelFab(
        key = com.melaik.badboda.core.ui.components.TopLevelFabKey.MUSIC,
        icon = if (playerState.isPlaying) AppIcons.MusicPause else AppIcons.Play,
        onClick = {
            when {
                playerState.isPlaying -> playerState.togglePlay()
                playerState.hasMedia -> playerState.togglePlay()
                songs.isNotEmpty() -> BadbodaMusic.playSongs(context, songs)
            }
        },
    )
    val albums = remember(songs) { MusicLibrary.albums(songs) }
    val artists = remember(songs) { MusicLibrary.artists(songs) }
    val folders = remember(songs) { MusicLibrary.folders(songs) }
    val favoriteSongs = remember(songs, favoriteIds) { songs.filter { it.id in favoriteIds } }
    var searchCat by rememberSaveable { mutableStateOf(SearchCat.ALL) }
    // search waits until typing pauses (250 ms) and runs off the main thread
    var q by remember { mutableStateOf(query.trim()) }
    LaunchedEffect(query) {
        if (query.isNotBlank()) kotlinx.coroutines.delay(250)
        q = query.trim()
    }
    var searchResults by remember { mutableStateOf(emptyList<Song>()) }
    var albumHits by remember { mutableStateOf(emptyList<SongGroup>()) }
    var artistHits by remember { mutableStateOf(emptyList<SongGroup>()) }
    var folderHits by remember { mutableStateOf(emptyList<SongGroup>()) }
    LaunchedEffect(songs, q) {
        if (q.isEmpty()) {
            searchResults = emptyList(); albumHits = emptyList(); artistHits = emptyList(); folderHits = emptyList()
            return@LaunchedEffect
        }
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            val s1 = songs.filter { it.title.contains(q, true) || it.artist.contains(q, true) }
            val s2 = albums.filter { it.title.contains(q, true) || it.subtitle.contains(q, true) }
            val s3 = artists.filter { it.title.contains(q, true) }
            val s4 = folders.filter { it.title.contains(q, true) }
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                searchResults = s1; albumHits = s2; artistHits = s3; folderHits = s4
            }
        }
    }
    val searching = query.isNotBlank()
    val heroSongs = remember(songs.size) { songs.shuffled().take(6) }
    val topAlbums = remember(albums) { albums.sortedByDescending { it.songs.size }.take(12) }

    LazyVerticalGrid(
        // back from another tab or page: the same spot in the same list
        state = com.melaik.badboda.core.common.rememberGridSpot(if (searching) "music:search" else "music:" + tab.name),
        // two columns on a phone, more when there's room (landscape, tablets)
        columns = GridCells.Adaptive(minSize = 160.dp),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            bottom = bottomPadding + 110.dp,
        ),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Spacer(modifier = Modifier.statusBarsPadding().height(8.dp))
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.music_hi),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onOpenSettings) {
                    Icon(
                        AppIcons.Settings,
                        contentDescription = stringResource(
                            com.melaik.badboda.R.string.badboda_music_settings,
                        ),
                    )
                }
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            MusicSearchField(query = query, onQueryChange = { query = it })
        }
        if (!searching && heroSongs.isNotEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                HeroCarousel(
                    heroSongs = heroSongs,
                    songCount = songs.size,
                    favoriteIds = favoriteIds,
                    onPlay = { song ->
                        BadbodaMusic.playSongs(context, songs, startIndex = songs.indexOf(song))
                    },
                    onShuffle = { BadbodaMusic.playSongs(context, songs, shuffle = true) },
                )
            }
        }
        if (!searching) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                SmartMixesRow(songs = songs, onOpenRadio = onOpenRadio, onOpenStats = onOpenStats)
            }
        }
        if (!searching && topAlbums.isNotEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                TopAlbumsRow(
                    albums = topAlbums,
                    onOpen = { onOpenCollection("album", it.key, it.title) },
                )
            }
        }
        if (!searching) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                TabChips(selected = tab, onSelect = { tab = it })
            }
        }

        if (loaded && songs.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    text = stringResource(R.string.music_empty),
                    style = MaterialTheme.typography.titleMedium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(32.dp),
                )
            }
        }

        if (searching) {
            // results split by kind, with chips to show just one kind
            item(span = { GridItemSpan(maxLineSpan) }) {
                SearchCats(
                    selected = searchCat,
                    counts = mapOf(
                        SearchCat.SONGS to searchResults.size,
                        SearchCat.ALBUMS to albumHits.size,
                        SearchCat.ARTISTS to artistHits.size,
                        SearchCat.FOLDERS to folderHits.size,
                    ),
                    onSelect = { searchCat = it },
                )
            }
            // only once the search for what's typed has finished (no flash while typing)
            if (q == query.trim() && searchResults.isEmpty() && albumHits.isEmpty() && artistHits.isEmpty() && folderHits.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    EmptyHint(text = stringResource(R.string.music_no_results))
                }
            }
            val all = searchCat == SearchCat.ALL
            fun header(cat: SearchCat, label: Int, count: Int) {
                if (all && count > 0) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "sh_" + cat.name) {
                        Text(
                            stringResource(label) + "  ·  " + count,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.fillMaxWidth().clickable { searchCat = cat }.padding(top = 10.dp, bottom = 2.dp),
                        )
                    }
                }
            }
            if (all || searchCat == SearchCat.SONGS) {
                header(SearchCat.SONGS, R.string.music_songs, searchResults.size)
                val shownSongs = if (all) searchResults.take(6) else searchResults
                items(items = shownSongs, key = { "search_" + it.id }, span = { GridItemSpan(maxLineSpan) }) { song ->
                    SongRow(
                        song = song,
                        isCurrent = playerState.mediaId == song.id.toString(),
                        onClick = {
                            BadbodaMusic.playSongs(context, searchResults, startIndex = searchResults.indexOf(song))
                        },
                    )
                }
            }
            if (all || searchCat == SearchCat.ALBUMS) {
                header(SearchCat.ALBUMS, R.string.music_albums, albumHits.size)
                items(items = if (all) albumHits.take(4) else albumHits, key = { "salbum_" + it.key }) { album ->
                    AlbumCard(
                        group = album,
                        onClick = { onOpenCollection("album", album.key, album.title) },
                        onPlay = { BadbodaMusic.playSongs(context, album.songs) },
                    )
                }
            }
            if (all || searchCat == SearchCat.ARTISTS) {
                header(SearchCat.ARTISTS, R.string.music_artists, artistHits.size)
                items(items = if (all) artistHits.take(4) else artistHits, key = { "sartist_" + it.key }, span = { GridItemSpan(maxLineSpan) }) { artist ->
                    ArtistRow(group = artist, onClick = { onOpenCollection("artist", artist.key, artist.title) })
                }
            }
            if (all || searchCat == SearchCat.FOLDERS) {
                header(SearchCat.FOLDERS, R.string.music_folders, folderHits.size)
                items(items = if (all) folderHits.take(4) else folderHits, key = { "sfolder_" + it.key }, span = { GridItemSpan(maxLineSpan) }) { folder ->
                    MusicGroupRow(
                        title = folder.title,
                        subtitle = stringResource(R.string.music_song_count_short, folder.songs.size),
                        icon = AppIcons.Folder,
                        onClick = { onOpenCollection("folder", folder.key, folder.title) },
                    )
                }
            }
        } else {
            when (tab) {
                MusicTab.SONGS -> items(
                    items = songs,
                    key = { it.id },
                    span = { GridItemSpan(maxLineSpan) },
                ) { song ->
                    SongRow(
                        song = song,
                        isCurrent = playerState.mediaId == song.id.toString(),
                        onClick = {
                            BadbodaMusic.playSongs(context, songs, startIndex = songs.indexOf(song))
                        },
                    )
                }

                MusicTab.FAVORITES -> {
                    if (favoriteSongs.isEmpty()) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            EmptyHint(text = stringResource(R.string.music_no_favorites))
                        }
                    } else {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            PlayAllRow(
                                onPlay = { BadbodaMusic.playSongs(context, favoriteSongs) },
                                onShuffle = {
                                    BadbodaMusic.playSongs(context, favoriteSongs, shuffle = true)
                                },
                            )
                        }
                    }
                    items(
                        items = favoriteSongs,
                        key = { "fav_" + it.id },
                        span = { GridItemSpan(maxLineSpan) },
                    ) { song ->
                        SongRow(
                            song = song,
                            isCurrent = playerState.mediaId == song.id.toString(),
                            onClick = {
                                BadbodaMusic.playSongs(
                                    context,
                                    favoriteSongs,
                                    startIndex = favoriteSongs.indexOf(song),
                                )
                            },
                        )
                    }
                }

                MusicTab.PLAYLISTS -> {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        MusicGroupRow(
                            title = stringResource(R.string.music_new_playlist),
                            subtitle = stringResource(R.string.music_playlist_name),
                            icon = AppIcons.Add,
                            onClick = { showNewPlaylist = true },
                        )
                    }
                    if (playlists.isEmpty()) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            EmptyHint(text = stringResource(R.string.music_no_playlists))
                        }
                    }
                    items(
                        items = playlists,
                        key = { "pl_" + it.id },
                        span = { GridItemSpan(maxLineSpan) },
                    ) { playlist ->
                        MusicGroupRow(
                            title = playlist.name,
                            subtitle = stringResource(
                                R.string.music_song_count_short,
                                playlist.songIds.size,
                            ),
                            icon = AppIcons.MusicQueue,
                            onClick = { onOpenCollection("playlist", playlist.id, playlist.name) },
                        )
                    }
                }

                MusicTab.AUDIOBOOKS -> {
                    if (audiobooks.isEmpty()) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            EmptyHint(text = stringResource(R.string.music_no_audiobooks))
                        }
                    }
                    items(
                        items = audiobooks,
                        key = { "book_" + it.key },
                        span = { GridItemSpan(maxLineSpan) },
                    ) { book ->
                        val progress = remember(book.key, playerState.mediaId) {
                            MusicStore.bookProgress(book.key)
                        }
                        val chapterIndex = progress?.let { (id, _) -> book.songs.indexOfFirst { it.id == id } }
                            ?.takeIf { it >= 0 }
                        com.melaik.badboda.library.SwipeReveal(
                            revealed = swipedFolder == "book:" + book.key,
                            onReveal = { open -> swipedFolder = if (open) "book:" + book.key else null },
                            vertical = false,
                            actions = listOf(
                                Triple(AppIcons.Music, stringResource(R.string.music_swipe_back_to_music)) {
                                    swipedFolder = null
                                    MusicStore.setAudiobookFolder(book.key, false)
                                    android.widget.Toast.makeText(context, unbookToast, android.widget.Toast.LENGTH_SHORT).show()
                                },
                            ),
                        ) {
                        MusicGroupRow(
                            title = book.title,
                            subtitle = if (chapterIndex != null && progress != null) {
                                stringResource(
                                    CoreR.string.badboda_chapter_at,
                                    chapterIndex + 1,
                                    formatMusicTime(progress.second),
                                )
                            } else {
                                stringResource(R.string.music_song_count_short, book.songs.size)
                            },
                            icon = AppIcons.Audiobook,
                            onClick = {
                                if (swipedFolder != null) swipedFolder = null
                                else onOpenCollection("audiobook", book.key, book.title)
                            },
                        )
                        }
                    }
                }

                MusicTab.FOLDERS -> items(
                    items = folders,
                    key = { "folder_" + it.key },
                    span = { GridItemSpan(maxLineSpan) },
                ) { folder ->
                    // pull to the right: exclude, or treat as an audiobook
                    com.melaik.badboda.library.SwipeReveal(
                        revealed = swipedFolder == folder.key,
                        onReveal = { open -> swipedFolder = if (open) folder.key else null },
                        vertical = false,
                        actions = listOf(
                            Triple(androidx.compose.material.icons.Icons.Rounded.VisibilityOff, stringResource(CoreR.string.lib_exclude)) {
                                swipedFolder = null
                                MusicStore.setFolderExcluded(folder.key, true)
                                android.widget.Toast.makeText(context, excludedToast, android.widget.Toast.LENGTH_SHORT).show()
                            },
                            Triple(AppIcons.Audiobook, stringResource(CoreR.string.badboda_audiobooks)) {
                                swipedFolder = null
                                MusicStore.setAudiobookFolder(folder.key, true)
                                android.widget.Toast.makeText(context, bookToast, android.widget.Toast.LENGTH_SHORT).show()
                            },
                        ),
                    ) {
                        MusicGroupRow(
                            title = folder.title,
                            subtitle = stringResource(R.string.music_song_count_short, folder.songs.size) +
                                " • " + folder.subtitle,
                            icon = AppIcons.Folder,
                            onClick = {
                                if (swipedFolder != null) swipedFolder = null
                                else onOpenCollection("folder", folder.key, folder.title)
                            },
                        )
                    }
                }

                MusicTab.ALBUMS -> items(items = albums, key = { "album_" + it.key }) { album ->
                    AlbumCard(
                        group = album,
                        onClick = { onOpenCollection("album", album.key, album.title) },
                        onPlay = { BadbodaMusic.playSongs(context, album.songs) },
                    )
                }

                MusicTab.ARTISTS -> items(
                    items = artists,
                    key = { "artist_" + it.key },
                    span = { GridItemSpan(maxLineSpan) },
                ) { artist ->
                    ArtistRow(
                        group = artist,
                        onClick = { onOpenCollection("artist", artist.key, artist.title) },
                    )
                }
            }
        }
    }

    if (showNewPlaylist) {
        PlaylistNameDialog(
            title = stringResource(R.string.music_new_playlist),
            onConfirm = {
                MusicStore.createPlaylist(it)
                showNewPlaylist = false
            },
            onDismiss = { showNewPlaylist = false },
        )
    }
}

/**
 * Carousel of big song posters (game-store style): the centered card is full size,
 * the neighbours peek in smaller and dimmer. Slides by itself every few seconds.
 */
@Composable
private fun HeroCarousel(
    heroSongs: List<Song>,
    songCount: Int,
    favoriteIds: Set<Long>,
    onPlay: (Song) -> Unit,
    onShuffle: () -> Unit,
) {
    val pagerState = rememberPagerState(pageCount = { heroSongs.size })
    LaunchedEffect(pagerState, heroSongs.size) {
        while (heroSongs.size > 1) {
            delay(5000)
            if (!pagerState.isScrollInProgress) {
                pagerState.animateScrollToPage((pagerState.currentPage + 1) % heroSongs.size)
            }
        }
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        HorizontalPager(
            state = pagerState,
            // big card in the middle, neighbours peek in on both sides; landscape shows three
            contentPadding = PaddingValues(horizontal = if (heroWide()) 160.dp else 64.dp),
            pageSpacing = 12.dp,
            modifier = Modifier.fillMaxWidth(),
        ) { page ->
            val offset = ((pagerState.currentPage - page) + pagerState.currentPageOffsetFraction)
                .absoluteValue.coerceIn(0f, 1f)
            val song = heroSongs[page]
            Box(
                modifier = Modifier.graphicsLayer {
                    // side cards are a bit narrower and clearly shorter, like a cover flow
                    scaleX = 1f - 0.08f * offset
                    scaleY = 1f - 0.2f * offset
                    alpha = 1f - 0.2f * offset
                },
            ) {
                HeroPoster(
                    song = song,
                    songCount = songCount,
                    favoriteCount = favoriteIds.size,
                    isFavorite = song.id in favoriteIds,
                    onPlay = { onPlay(song) },
                    onShuffle = onShuffle,
                    onFavorite = { MusicStore.toggleFavorite(song.id) },
                )
            }
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(top = 10.dp),
        ) {
            repeat(heroSongs.size) { index ->
                val selected = index == pagerState.currentPage
                Box(
                    modifier = Modifier
                        .height(6.dp)
                        .width(if (selected) 20.dp else 6.dp)
                        .clip(CircleShape)
                        .background(
                            if (selected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.25f)
                            },
                        ),
                )
            }
        }
    }
}

/**
 * Big poster for a random song from the library (music-dashboard style):
 * artwork fills the card, with title, stats and Play now on top.
 */
@Composable
private fun HeroPoster(
    song: Song,
    songCount: Int,
    favoriteCount: Int,
    isFavorite: Boolean,
    onPlay: () -> Unit,
    onShuffle: () -> Unit,
    onFavorite: () -> Unit,
) {
    val heroShape = themedArtShape() ?: RoundedCornerShape(28.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            // shorter in landscape so it doesn't fill the whole screen height
            .height(if (heroWide()) 220.dp else 310.dp)
            .shadow(elevation = 12.dp, shape = heroShape)
            .clip(heroShape),
    ) {
        AlbumArt(
            song = song,
            modifier = Modifier.fillMaxSize(),
            shape = RoundedCornerShape(28.dp),
            iconSize = 110.dp,
        )
        // dark only at the bottom so the cover stays clear
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to Color.Transparent,
                        0.45f to Color.Transparent,
                        1f to Color.Black.copy(alpha = 0.88f),
                    ),
                ),
        )
        // favourite in the top corner
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(12.dp)
                .size(36.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Color.Black.copy(alpha = 0.35f))
                .clickable(onClick = onFavorite),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                if (isFavorite) AppIcons.MusicFavorite else AppIcons.MusicFavoriteOutline,
                contentDescription = null,
                tint = if (isFavorite) Color(0xFFFF4D6D) else Color.White,
                modifier = Modifier.size(20.dp),
            )
        }
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = song.title,
                style = MaterialTheme.typography.titleLarge,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = song.artist,
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.8f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(top = 8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Color.White)
                        .clickable(onClick = onPlay)
                        .padding(horizontal = 18.dp, vertical = 9.dp),
                ) {
                    Text(
                        text = stringResource(R.string.music_play_now),
                        style = MaterialTheme.typography.labelLarge,
                        color = Color(0xFF15151C),
                    )
                }
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                        .clickable(onClick = onPlay),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        AppIcons.Play,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(20.dp),
                    )
                }
                CircleIconButton(icon = AppIcons.MusicShuffle, tint = Color.White, onClick = onShuffle)
            }
        }
    }
}

@Composable
private fun CircleIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(42.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.16f))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
    }
}

/** Horizontal row of album covers under the poster. */
@Composable
private fun TopAlbumsRow(albums: List<SongGroup>, onOpen: (SongGroup) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 6.dp)) {
        Text(
            text = stringResource(R.string.music_top_albums),
            style = MaterialTheme.typography.titleMedium,
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            lazyItems(albums, key = { it.key }) { album ->
                Column(
                    modifier = Modifier
                        .width(128.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .clickable { onOpen(album) },
                ) {
                    AlbumArt(
                        song = album.cover,
                        modifier = Modifier.size(128.dp),
                        shape = RoundedCornerShape(22.dp),
                        iconSize = 40.dp,
                    )
                    Text(
                        text = album.title,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 6.dp, start = 2.dp),
                    )
                    Text(
                        text = album.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(start = 2.dp),
                    )
                }
            }
        }
    }
}

/** Category chips, like the black pills in the movie design. */
@Composable
private fun TabChips(selected: MusicTab, onSelect: (MusicTab) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        listOf(
            Triple(MusicTab.SONGS, AppIcons.MusicNote, R.string.music_songs),
            Triple(MusicTab.FAVORITES, AppIcons.MusicFavorite, R.string.music_favorites),
            Triple(MusicTab.PLAYLISTS, AppIcons.MusicQueue, R.string.music_playlists),
            Triple(MusicTab.AUDIOBOOKS, AppIcons.Audiobook, CoreR.string.badboda_audiobooks),
            Triple(MusicTab.FOLDERS, AppIcons.Folder, R.string.music_folders),
            Triple(MusicTab.ALBUMS, AppIcons.MusicAlbum, R.string.music_albums),
            Triple(MusicTab.ARTISTS, AppIcons.MusicArtist, R.string.music_artists),
        ).forEach { (tab, icon, label) ->
            val isSelected = tab == selected
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(
                        if (isSelected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                    )
                    .clickable { onSelect(tab) }
                    .padding(horizontal = 14.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                val tint = if (isSelected) {
                    MaterialTheme.colorScheme.onPrimary
                } else {
                    MaterialTheme.colorScheme.onSurface
                }
                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
                Text(text = stringResource(label), color = tint, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

/** Rounded search box for songs, artists, albums and folders. */
@Composable
private fun MusicSearchField(query: String, onQueryChange: (String) -> Unit) {
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = Modifier.fillMaxWidth().padding(top = 6.dp).then(Modifier.tvLeaveWithArrows()),
        singleLine = true,
        placeholder = { Text(stringResource(R.string.music_search_hint)) },
        leadingIcon = { Icon(AppIcons.Search, contentDescription = null) },
        trailingIcon = {
            if (query.isNotEmpty()) {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(AppIcons.Close, contentDescription = null)
                }
            }
        },
        shape = RoundedCornerShape(50),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
            focusedBorderColor = MaterialTheme.colorScheme.primary,
            unfocusedBorderColor = Color.Transparent,
        ),
    )
}

@Composable
private fun EmptyHint(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(28.dp),
    )
}

@Composable
private fun PlayAllRow(onPlay: () -> Unit, onShuffle: () -> Unit) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(vertical = 4.dp),
    ) {
        GlossyControlButton(icon = AppIcons.Play, onClick = onPlay, size = 46.dp)
        GlossyControlButton(
            icon = AppIcons.MusicShuffle,
            onClick = onShuffle,
            size = 46.dp,
            color = MaterialTheme.colorScheme.surfaceContainerHighest,
            iconTint = MaterialTheme.colorScheme.onSurface,
        )
        Text(text = stringResource(R.string.music_play_all), style = MaterialTheme.typography.titleSmall)
    }
}

/** Big rounded album card (store / gaming card style). */
@Composable
private fun AlbumCard(group: SongGroup, onClick: () -> Unit, onPlay: () -> Unit) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(26.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.92f))
            .clickable(onClick = onClick)
            .padding(8.dp),
    ) {
        Box {
            AlbumArt(
                song = group.cover,
                modifier = Modifier.fillMaxWidth().aspectRatio(1f),
                shape = RoundedCornerShape(22.dp),
                iconSize = 48.dp,
            )
            GlossyControlButton(
                icon = AppIcons.Play,
                onClick = onPlay,
                size = 40.dp,
                modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp),
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = group.title,
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
        Text(
            text = group.subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
        )
    }
}

@Composable
private fun ArtistRow(group: SongGroup, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.9f))
            .clickable(onClick = onClick)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            GlossyIcon(
                imageVector = AppIcons.MusicArtist,
                color = badbodaGlossyColorFor(group.title),
                size = 48.dp,
                iconSize = 0.dp,
            )
            Text(
                text = group.title.take(1).uppercase(),
                style = MaterialTheme.typography.titleLarge,
                color = badbodaGlossyColorFor(group.title),
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = group.title,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = stringResource(R.string.music_song_count_short, group.songs.size),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun PermissionCard(onAllow: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .padding(24.dp)
            .clip(RoundedCornerShape(32.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        GlossyIcon(
            imageVector = AppIcons.Music,
            color = badbodaGlossyColorFor("music"),
            size = 96.dp,
            iconSize = 48.dp,
        )
        Text(
            text = stringResource(R.string.music_permission_title),
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center,
        )
        Text(
            text = stringResource(R.string.music_permission_desc),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Button(onClick = onAllow, shape = CircleShape) {
            Text(text = stringResource(R.string.music_permission_button))
        }
    }
}

private enum class SearchCat { ALL, SONGS, ALBUMS, ARTISTS, FOLDERS }

@Composable
private fun SearchCats(selected: SearchCat, counts: Map<SearchCat, Int>, onSelect: (SearchCat) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        listOf(
            SearchCat.ALL to R.string.music_search_all,
            SearchCat.SONGS to R.string.music_songs,
            SearchCat.ALBUMS to R.string.music_albums,
            SearchCat.ARTISTS to R.string.music_artists,
            SearchCat.FOLDERS to R.string.music_folders,
        ).forEach { (cat, label) ->
            val on = cat == selected
            val count = counts[cat]
            Text(
                stringResource(label) + if (count != null) " $count" else "",
                style = MaterialTheme.typography.labelLarge,
                color = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.clip(RoundedCornerShape(50))
                    .background(if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh)
                    .clickable { onSelect(cat) }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            )
        }
    }
}

@Composable
private fun heroWide(): Boolean {
    val c = androidx.compose.ui.platform.LocalConfiguration.current
    return c.screenWidthDp > c.screenHeightDp && c.screenWidthDp >= 560
}

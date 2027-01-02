package com.melaik.badboda.feature.music

import androidx.compose.runtime.CompositionLocalProvider
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

@Serializable
object MusicRoute : NavKey

@Serializable
object MusicNowPlayingRoute : NavKey

/** The classic Now Playing page with the queue, equalizer and sleep timer. */
@Serializable
object MusicQueueRoute : NavKey

@Serializable
object MusicSettingsRoute : NavKey

@Serializable
object MusicRadioRoute : NavKey

@Serializable
data class MusicTagEditorRoute(val songId: Long) : NavKey

@Serializable
data class MusicCollectionRoute(
    val kind: String,
    val key: String,
    val title: String,
) : NavKey

fun EntryProviderScope<NavKey>.musicNavGraph(backStack: NavBackStack<NavKey>) {
    val openNowPlaying: () -> Unit = {
        if (backStack.lastOrNull() != MusicNowPlayingRoute) backStack.add(MusicNowPlayingRoute)
    }
    val navigateUp: () -> Unit = {
        if (backStack.size > 1) backStack.removeAt(backStack.lastIndex)
    }
    val openTagEditor: (Long) -> Unit = { id -> backStack.add(MusicTagEditorRoute(songId = id)) }

    entry<MusicRoute> {
        CompositionLocalProvider(LocalOpenTagEditor provides openTagEditor) {
            MusicScreen(
                onOpenNowPlaying = openNowPlaying,
                onOpenCollection = { kind, key, title ->
                    backStack.add(MusicCollectionRoute(kind = kind, key = key, title = title))
                },
                onOpenSettings = { backStack.add(MusicSettingsRoute) },
                onOpenRadio = { backStack.add(MusicRadioRoute) },
                onOpenStats = { backStack.add(com.melaik.badboda.feature.stats.StatsRoute) },
            )
        }
    }

    entry<MusicRadioRoute> {
        RadioScreen(onNavigateUp = navigateUp, onOpenNowPlaying = openNowPlaying)
    }

    entry<com.melaik.badboda.feature.stats.StatsRoute> {
        com.melaik.badboda.feature.stats.StatsScreen(onNavigateUp = navigateUp)
    }

    entry<MusicTagEditorRoute> { route ->
        TagEditorScreen(songId = route.songId, onNavigateUp = navigateUp)
    }

    entry<MusicCollectionRoute> { route ->
        CompositionLocalProvider(LocalOpenTagEditor provides openTagEditor) {
            MusicCollectionScreen(
                kind = route.kind,
                key = route.key,
                title = route.title,
                onNavigateUp = navigateUp,
                onOpenNowPlaying = openNowPlaying,
            )
        }
    }

    entry<MusicNowPlayingRoute> {
        com.melaik.badboda.feature.music.stage.StageScreen(
            onNavigateUp = navigateUp,
            onOpenQueue = { backStack.add(MusicQueueRoute) },
        )
    }

    entry<MusicQueueRoute> {
        CompositionLocalProvider(LocalOpenTagEditor provides openTagEditor) {
            NowPlayingScreen(onNavigateUp = navigateUp)
        }
    }
}

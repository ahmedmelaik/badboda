package com.melaik.badboda.core.ui.components

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.unit.dp

/** Height taken by the bottom navigation bar, so lists can leave room for it. */
val LocalNavigationBottomPadding = compositionLocalOf { 0.dp }

/** Lets a screen hide the bottom navigation bar (e.g. full-screen Now Playing). */
val LocalTopLevelBottomBarVisibleSetter = compositionLocalOf<(Boolean) -> Unit> { {} }

enum class TopLevelFabKey { VIDEO, MUSIC }

data class TopLevelFab(val icon: androidx.compose.ui.graphics.vector.ImageVector, val onClick: () -> Unit)

/** The round button next to the tab bar; each tab tells it what to do. */
object TopLevelFabs {
    val states = androidx.compose.runtime.mutableStateMapOf<TopLevelFabKey, TopLevelFab>()
}

@androidx.compose.runtime.Composable
fun BindTopLevelFab(
    key: TopLevelFabKey,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
) {
    val latest = androidx.compose.runtime.rememberUpdatedState(onClick)
    val fab = androidx.compose.runtime.remember(key, icon) { TopLevelFab(icon) { latest.value() } }
    androidx.compose.runtime.SideEffect {
        if (TopLevelFabs.states[key] !== fab) TopLevelFabs.states[key] = fab
    }
    androidx.compose.runtime.DisposableEffect(key) {
        onDispose { TopLevelFabs.states.remove(key) }
    }
}

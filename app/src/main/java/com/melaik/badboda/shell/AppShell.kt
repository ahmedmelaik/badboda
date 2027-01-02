package com.melaik.badboda.shell

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import com.melaik.badboda.core.ui.components.LocalNavigationBottomPadding
import com.melaik.badboda.core.ui.components.LocalTopLevelBottomBarVisibleSetter
import com.melaik.badboda.feature.backup.BackupRoute
import com.melaik.badboda.feature.backup.BackupScreen
import com.melaik.badboda.feature.music.MusicRoute
import com.melaik.badboda.feature.music.MusicSettingsRoute
import com.melaik.badboda.feature.music.MusicSettingsScreen
import com.melaik.badboda.feature.music.musicNavGraph
import com.melaik.badboda.feature.stats.StatsRoute
import kotlinx.serialization.Serializable

@Serializable
object SettingsRoute : NavKey

/** The whole app: the songs, and the pages opened from them. */
@Composable
fun AppShell() {
    val backStack = rememberNavBackStack(MusicRoute)
    val navigateUp: () -> Unit = { if (backStack.size > 1) backStack.removeAt(backStack.lastIndex) }

    CompositionLocalProvider(
        LocalNavigationBottomPadding provides WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding(),
        LocalTopLevelBottomBarVisibleSetter provides { },
    ) {
        NavDisplay(
            backStack = backStack,
            onBack = navigateUp,
            modifier = Modifier.fillMaxSize(),
            // short fade when opening a page; going back is instant (no animation to wait for)
            transitionSpec = { fadeIn(tween(150)) togetherWith ExitTransition.None },
            popTransitionSpec = { EnterTransition.None togetherWith ExitTransition.None },
            predictivePopTransitionSpec = { EnterTransition.None togetherWith ExitTransition.None },
            entryProvider = entryProvider {
                musicNavGraph(backStack)
                entry<BackupRoute> { BackupScreen(onNavigateUp = navigateUp) }
                entry<MusicSettingsRoute> { MusicSettingsScreen(onNavigateUp = navigateUp) }
                entry<SettingsRoute> {
                    SettingsScreen(
                        onNavigateUp = navigateUp,
                        onMusicSettings = { backStack.add(MusicSettingsRoute) },
                        onBackup = { backStack.add(BackupRoute) },
                        onStats = { backStack.add(StatsRoute) },
                    )
                }
            },
        )
    }
}

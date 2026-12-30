package com.melaik.badboda

import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.padding
import com.melaik.badboda.core.common.launchSafely
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.WindowCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import com.melaik.badboda.core.model.BadbodaThemeStyle
import com.melaik.badboda.core.ui.theme.BadbodaPlayerTheme
import com.melaik.badboda.core.ui.theme.isDark
import com.melaik.badboda.feature.backup.BackupManager
import com.melaik.badboda.feature.music.widget.MusicWidget
import com.melaik.badboda.feature.onboarding.OnboardingScreen
import com.melaik.badboda.library.Video
import com.melaik.badboda.player.PlayerActivity
import com.melaik.badboda.settings.AppSettings
import com.melaik.badboda.shell.AppShell
import com.melaik.badboda.ui.SplashMotion
import kotlinx.coroutines.launch

class MainActivity : FragmentActivity() {

    private var iconStyle: BadbodaThemeStyle? = null

    override fun attachBaseContext(newBase: android.content.Context) {
        super.attachBaseContext(com.melaik.badboda.core.common.AppLanguage.wrap(newBase))
        com.melaik.badboda.core.common.Tv.sizeOverride(newBase)?.let { applyOverrideConfiguration(it) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        AppSettings.init(this)
        // "adb shell am start ... --es tv_mode on|off|auto" (also used by the TV test)
        intent?.getStringExtra("tv_mode")?.let { m ->
            val before = com.melaik.badboda.core.common.Tv.isTv
            runCatching { com.melaik.badboda.core.common.Tv.setMode(this, com.melaik.badboda.core.common.Tv.Mode.valueOf(m.uppercase())) }
            intent.removeExtra("tv_mode")
            if (before != com.melaik.badboda.core.common.Tv.isTv) recreate()
        }
        lifecycleScope.launch { runCatching { BackupManager.autoBackupIfDue(this@MainActivity) } }
        val coldStart = savedInstanceState == null
        setContent {
            val settings by AppSettings.flow.collectAsState()
            // the welcome pages always use the Cinema Night look
            val style = if (settings.onboardingDone) settings.themeStyle else BadbodaThemeStyle.CINEMA
            val dark = style.isDark(true)
            LaunchedEffect(dark) {
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = !dark
                    isAppearanceLightNavigationBars = !dark
                }
            }
            LaunchedEffect(style) { iconStyle = style }
            var showSplash by rememberSaveable { mutableStateOf(coldStart) }
            val pickFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                uri?.let { playUri(it) }
            }
            Box(Modifier.fillMaxSize()) {
            BadbodaPlayerTheme(style = style, spaceBackground = true) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = Color.Transparent,
                    contentColor = MaterialTheme.colorScheme.onBackground,
                ) {
                    val colors = MaterialTheme.colorScheme
                    LaunchedEffect(colors.surfaceContainerHigh, colors.primary) {
                        MusicWidget.saveTheme(
                            context = this@MainActivity,
                            background = colors.surfaceContainerHigh.toArgb(),
                            content = colors.onSurface.toArgb(),
                            accent = colors.primary.toArgb(),
                            onAccent = colors.onPrimary.toArgb(),
                        )
                    }
                    // TV: keep clear of the screen edges, which many TVs cut off (overscan)
                    val tvEdge = if (com.melaik.badboda.core.common.Tv.isTv) {
                        Modifier.padding(horizontal = 32.dp, vertical = 12.dp)
                    } else {
                        Modifier
                    }
                    Box(Modifier.fillMaxSize().then(tvEdge)) {
                        if (!settings.onboardingDone) {
                            OnboardingScreen(
                                selectedStyle = settings.themeStyle,
                                onSelectStyle = { s -> AppSettings.update { it.copy(themeStyle = s) } },
                                onFinish = { AppSettings.update { it.copy(onboardingDone = true) } },
                                onSkip = {
                                    AppSettings.update {
                                        it.copy(onboardingDone = true, themeStyle = BadbodaThemeStyle.CINEMA)
                                    }
                                },
                            )
                        } else {
                            AppShell(
                                onPlayVideos = ::play,
                                onPlayUri = ::playUri,
                                onPickFile = { pickFile.launchSafely(this@MainActivity, arrayOf("video/*")) },
                            )
                        }
                    }
                }
            }
            if (showSplash) {
                BadbodaPlayerTheme(style = BadbodaThemeStyle.CINEMA) {
                    SplashMotion(onFinished = { showSplash = false })
                }
            }
            }
        }
    }

    override fun onStop() {
        super.onStop()
        // change the launcher icon when leaving the app, so the switch doesn't close it
        iconStyle?.let { ThemeIcon.apply(this, it) }
    }

    private fun play(list: List<Video>, index: Int) {
        startActivity(PlayerActivity.intent(this, list, index).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    private fun playUri(uri: Uri) {
        // a video from the library (e.g. "continue watching"): play it with the rest of its
        // folder, in the folder's order, so the next one follows when it ends
        val all = com.melaik.badboda.library.VideoLibrary.cached()
        val video = all?.firstOrNull { it.uri == uri }
        if (all != null && video != null) {
            val s = AppSettings.current
            val folder = com.melaik.badboda.library.sortVideos(
                this, all.filter { it.folderPath == video.folderPath }, s.sort, s.sortAscending,
            )
            val index = folder.indexOfFirst { it.uri == uri }
            if (index >= 0) {
                play(folder, index)
                return
            }
        }
        startActivity(
            Intent(this, PlayerActivity::class.java)
                .setAction(Intent.ACTION_VIEW)
                .setData(uri)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
        )
    }
}

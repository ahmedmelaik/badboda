package com.melaik.badboda

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.melaik.badboda.library.LibraryScreen
import com.melaik.badboda.library.PermissionScreen
import com.melaik.badboda.library.Video
import com.melaik.badboda.player.PlayerActivity
import com.melaik.badboda.ui.BadbodaTheme
import com.melaik.badboda.ui.SplashMotion

class MainActivity : ComponentActivity() {

    private val videoPermission =
        if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_VIDEO else Manifest.permission.READ_EXTERNAL_STORAGE

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val coldStart = savedInstanceState == null
        setContent {
            BadbodaTheme {
                var granted by remember {
                    mutableStateOf(
                        ContextCompat.checkSelfPermission(this, videoPermission) == PackageManager.PERMISSION_GRANTED,
                    )
                }
                val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
                var showSplash by rememberSaveable { mutableStateOf(coldStart) }
                LaunchedEffect(Unit) { if (!granted) ask.launch(videoPermission) }
                Box(Modifier.fillMaxSize()) {
                    if (granted) {
                        LibraryScreen(onPlay = ::play)
                    } else {
                        PermissionScreen(onAllow = { ask.launch(videoPermission) })
                    }
                    if (showSplash) SplashMotion(onFinished = { showSplash = false })
                }
            }
        }
    }

    private fun play(list: List<Video>, index: Int) {
        startActivity(PlayerActivity.intent(this, list, index).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

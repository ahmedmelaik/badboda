package com.melaik.badboda.core.common

import android.app.UiModeManager
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * TV / remote-control mode. On a TV (or a box with no touch screen) the app is driven by the
 * D-pad: things show a clear focus ring, the player answers the remote's keys, and touch-only
 * buttons (lock, rotate, picture-in-picture) are hidden. Can be forced on or off in Settings,
 * since many cheap TV boxes report themselves as tablets.
 */
object Tv {
    enum class Mode { AUTO, ON, OFF }

    var mode by mutableStateOf(Mode.AUTO)
        private set
    private var device by mutableStateOf(false)

    /** Reading this in a composable recomposes it when the mode changes. */
    val isTv: Boolean get() = when (mode) {
        Mode.ON -> true
        Mode.OFF -> false
        Mode.AUTO -> device
    }

    fun init(context: Context) {
        device = detect(context)
        mode = runCatching {
            Mode.valueOf(context.getSharedPreferences("tv", Context.MODE_PRIVATE).getString("mode", null)!!)
        }.getOrDefault(Mode.AUTO)
    }

    fun setMode(context: Context, m: Mode) {
        mode = m
        context.getSharedPreferences("tv", Context.MODE_PRIVATE).edit().putString("mode", m.name).apply()
    }

    fun detect(context: Context): Boolean {
        val pm = context.packageManager
        val ui = (context.getSystemService(Context.UI_MODE_SERVICE) as? UiModeManager)?.currentModeType ==
            Configuration.UI_MODE_TYPE_TELEVISION
        return ui || pm.hasSystemFeature(PackageManager.FEATURE_LEANBACK) ||
            !pm.hasSystemFeature(PackageManager.FEATURE_TOUCHSCREEN)
    }
}

/**
 * Opens a system picker (files, folders). Some TVs have no file picker at all; then a short
 * message is shown instead of the app closing.
 */
fun <I> androidx.activity.result.ActivityResultLauncher<I>.launchSafely(context: Context, input: I) {
    try {
        launch(input)
    } catch (_: android.content.ActivityNotFoundException) {
        android.widget.Toast.makeText(
            context,
            context.getString(com.melaik.badboda.R.string.tv_no_picker),
            android.widget.Toast.LENGTH_LONG,
        ).show()
    }
}

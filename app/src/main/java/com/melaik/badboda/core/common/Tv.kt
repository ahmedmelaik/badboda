package com.melaik.badboda.core.common

import android.app.UiModeManager
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.composed
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.onPreviewKeyEvent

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

    /** Everything a bit bigger on a TV, which is read from the couch (like "display size"). */
    const val SCALE = 1.2f

    /** For attachBaseContext: the same screen with bigger dp, or null when not a TV. */
    fun sizeOverride(base: Context): Configuration? {
        if (!isTv) return null
        val now = base.resources.configuration
        if (now.densityDpi <= 0 || now.screenWidthDp <= 0) return null
        return Configuration().apply {
            densityDpi = (now.densityDpi * SCALE).toInt()
            screenWidthDp = (now.screenWidthDp / SCALE).toInt()
            screenHeightDp = (now.screenHeightDp / SCALE).toInt()
            smallestScreenWidthDp = (now.smallestScreenWidthDp / SCALE).toInt()
        }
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

/** Remembers, per screen, which item had the remote's focus, to give it back on return. */
object TvFocus {
    internal val last = mutableMapOf<String, String>()
}

/**
 * TV only: when a screen opens, its [first] item gets the focus; when you come back to it,
 * the item you left from gets it again (like a TV launcher). Nothing changes with touch.
 */
fun androidx.compose.ui.Modifier.tvFocusItem(screen: String, key: String, first: Boolean = false): androidx.compose.ui.Modifier =
    composed {
        if (!Tv.isTv) return@composed this
        val requester = androidx.compose.runtime.remember { androidx.compose.ui.focus.FocusRequester() }
        androidx.compose.runtime.LaunchedEffect(screen, key) {
            val want = TvFocus.last[screen]
            if (want == key || (want == null && first)) {
                kotlinx.coroutines.delay(120)
                runCatching { requester.requestFocus() }
            }
        }
        this
            .then(androidx.compose.ui.Modifier.focusRequester(requester))
            .then(androidx.compose.ui.Modifier.onFocusChanged { if (it.hasFocus) TvFocus.last[screen] = key })
    }

/**
 * TV only, for text fields: up/down leave the field (otherwise the remote is stuck in it,
 * since the field keeps the arrow keys for the cursor).
 */
fun androidx.compose.ui.Modifier.tvLeaveWithArrows(): androidx.compose.ui.Modifier = composed {
    if (!Tv.isTv) return@composed this
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    this.then(
        androidx.compose.ui.Modifier.onPreviewKeyEvent { e ->
            if (e.nativeKeyEvent.action != android.view.KeyEvent.ACTION_DOWN) return@onPreviewKeyEvent false
            when (e.nativeKeyEvent.keyCode) {
                android.view.KeyEvent.KEYCODE_DPAD_DOWN -> focus.moveFocus(androidx.compose.ui.focus.FocusDirection.Down)
                android.view.KeyEvent.KEYCODE_DPAD_UP -> focus.moveFocus(androidx.compose.ui.focus.FocusDirection.Up)
                else -> false
            }
        },
    )
}

package com.melaik.badboda.core.ui.cast

import android.content.Context
import android.net.Uri
import android.view.ContextThemeWrapper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.mediarouter.app.MediaRouteButton
import com.google.android.gms.cast.CastMediaControlIntent
import com.google.android.gms.cast.MediaInfo
import com.google.android.gms.cast.MediaLoadRequestData
import com.google.android.gms.cast.MediaMetadata
import com.google.android.gms.cast.framework.CastButtonFactory
import com.google.android.gms.cast.framework.CastContext
import com.google.android.gms.cast.framework.CastOptions
import com.google.android.gms.cast.framework.CastSession
import com.google.android.gms.cast.framework.OptionsProvider
import com.google.android.gms.cast.framework.SessionManagerListener
import com.google.android.gms.cast.framework.SessionProvider
import com.google.android.gms.cast.framework.media.CastMediaOptions
import com.google.android.gms.cast.framework.media.NotificationOptions
import com.google.android.gms.common.images.WebImage

/** Chromecast setup: Google's default media receiver, with a TV-control notification. */
class BadbodaCastOptionsProvider : OptionsProvider {
    override fun getCastOptions(context: Context): CastOptions = CastOptions.Builder()
        .setReceiverApplicationId(CastMediaControlIntent.DEFAULT_MEDIA_RECEIVER_APPLICATION_ID)
        .setCastMediaOptions(
            CastMediaOptions.Builder()
                .setNotificationOptions(NotificationOptions.Builder().build())
                .build(),
        )
        .build()

    override fun getAdditionalSessionProviders(context: Context): List<SessionProvider>? = null
}

/** Set by a screen that can cast what it is playing; shows the cast button. */
val LocalOnCastConnected = staticCompositionLocalOf<(() -> Unit)?> { null }

/** Small helpers so the video player and the music player can cast. */
object BadbodaCast {

    /**
     * Listens for a TV connecting (new or resumed session) for as long as the caller
     * wants, independent of whether the cast button is on screen. Returns a function
     * that stops listening.
     */
    fun listen(context: Context, onConnected: () -> Unit, onDisconnected: () -> Unit = {}): () -> Unit {
        val manager = castContext(context)?.sessionManager ?: return {}
        val listener = object : SessionManagerListener<CastSession> {
            override fun onSessionStarted(session: CastSession, sessionId: String) = onConnected()
            override fun onSessionResumed(session: CastSession, wasSuspended: Boolean) = onConnected()
            override fun onSessionEnded(session: CastSession, error: Int) {
                LocalMediaServer.stop()
                onDisconnected()
            }
            override fun onSessionStarting(session: CastSession) = Unit
            override fun onSessionStartFailed(session: CastSession, error: Int) = Unit
            override fun onSessionEnding(session: CastSession) = Unit
            override fun onSessionResuming(session: CastSession, sessionId: String) = Unit
            override fun onSessionResumeFailed(session: CastSession, error: Int) = Unit
            override fun onSessionSuspended(session: CastSession, reason: Int) = Unit
        }
        manager.addSessionManagerListener(listener, CastSession::class.java)
        return { runCatching { manager.removeSessionManagerListener(listener, CastSession::class.java) } }
    }

    private fun castContext(context: Context): CastContext? =
        runCatching { CastContext.getSharedInstance(context.applicationContext) }.getOrNull()

    fun isConnected(context: Context): Boolean =
        castContext(context)?.sessionManager?.currentCastSession?.isConnected == true

    /**
     * Sends a local file to the connected TV. Returns false when there is no TV
     * session or the phone is not on Wi-Fi.
     */
    fun castMedia(
        context: Context,
        uri: Uri,
        mime: String?,
        title: String,
        subtitle: String? = null,
        positionMs: Long = 0L,
        isAudio: Boolean = false,
        artwork: ByteArray? = null,
        onLoadFailed: () -> Unit = {},
    ): Boolean {
        val session = castContext(context)?.sessionManager?.currentCastSession ?: return false
        val client = session.remoteMediaClient ?: return false
        val detected = mime ?: runCatching { context.contentResolver.getType(uri) }.getOrNull()
            ?: if (isAudio) "audio/mpeg" else "video/mp4"
        // the TV's player rejects some container types by name even when it can decode the
        // streams inside (e.g. MKV with H.264); announce those as MP4 so it tries anyway
        val type = when {
            detected.contains("matroska") || detected.contains("x-msvideo") || detected == "video/avi" ||
                detected.contains("quicktime") || detected.contains("3gpp") -> "video/mp4"
            detected.contains("x-flac") -> "audio/flac"
            else -> detected
        }
        // online streams go straight to the TV; local files are served from the phone
        val url = if (uri.scheme == "http" || uri.scheme == "https") {
            uri.toString()
        } else {
            LocalMediaServer.publish(context, uri, type) ?: return false
        }
        val metadata = MediaMetadata(
            if (isAudio) MediaMetadata.MEDIA_TYPE_MUSIC_TRACK else MediaMetadata.MEDIA_TYPE_MOVIE,
        ).apply {
            putString(MediaMetadata.KEY_TITLE, title)
            subtitle?.let {
                putString(if (isAudio) MediaMetadata.KEY_ARTIST else MediaMetadata.KEY_SUBTITLE, it)
            }
            artwork?.let { bytes ->
                LocalMediaServer.publishBytes(context, bytes, "image/jpeg")?.let { addImage(WebImage(Uri.parse(it))) }
            }
        }
        val info = MediaInfo.Builder(url)
            .setStreamType(MediaInfo.STREAM_TYPE_BUFFERED)
            .setContentType(type)
            .setMetadata(metadata)
            .build()
        client.load(
            MediaLoadRequestData.Builder()
                .setMediaInfo(info)
                .setAutoplay(true)
                .setCurrentTime(positionMs.coerceAtLeast(0L))
                .build(),
        ).setResultCallback { result ->
            if (!result.status.isSuccess) onLoadFailed()
        }
        return true
    }
}

/**
 * Cast button (opens the "choose a TV" list). [onConnected] runs when a TV
 * session starts or resumes, so the screen can send what's playing.
 */
@Composable
fun CastButton(
    modifier: Modifier = Modifier,
    onConnected: () -> Unit,
    onDisconnected: () -> Unit = {},
) {
    val context = LocalContext.current
    val connected = rememberUpdatedState(onConnected)
    val disconnected = rememberUpdatedState(onDisconnected)
    val castContext = remember(context) {
        runCatching { CastContext.getSharedInstance(context.applicationContext) }.getOrNull()
    } ?: return

    DisposableEffect(castContext) {
        val listener = object : SessionManagerListener<CastSession> {
            override fun onSessionStarted(session: CastSession, sessionId: String) = connected.value()
            override fun onSessionResumed(session: CastSession, wasSuspended: Boolean) = Unit
            override fun onSessionEnded(session: CastSession, error: Int) {
                LocalMediaServer.stop()
                disconnected.value()
            }
            override fun onSessionStarting(session: CastSession) = Unit
            override fun onSessionStartFailed(session: CastSession, error: Int) = Unit
            override fun onSessionEnding(session: CastSession) = Unit
            override fun onSessionResuming(session: CastSession, sessionId: String) = Unit
            override fun onSessionResumeFailed(session: CastSession, error: Int) = Unit
            override fun onSessionSuspended(session: CastSession, reason: Int) = Unit
        }
        castContext.sessionManager.addSessionManagerListener(listener, CastSession::class.java)
        onDispose {
            castContext.sessionManager.removeSessionManagerListener(listener, CastSession::class.java)
        }
    }

    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            // opaque AppCompat colours: MediaRouter refuses transparent ones (crashed the video player)
            runCatching {
                MediaRouteButton(ContextThemeWrapper(ctx, com.melaik.badboda.R.style.BadbodaCastTheme)).also {
                    CastButtonFactory.setUpMediaRouteButton(ctx.applicationContext, it)
                    // the "choose a TV" dialogs also need the opaque theme, not the activity's
                    it.dialogFactory = BadbodaCastDialogFactory()
                }
            }.getOrElse { android.view.View(ctx) }
        },
    )
}


private fun themed(context: Context) =
    ContextThemeWrapper(context, com.melaik.badboda.R.style.BadbodaCastTheme)

class BadbodaCastDialogFactory : androidx.mediarouter.app.MediaRouteDialogFactory() {
    override fun onCreateChooserDialogFragment() = BadbodaCastChooserFragment()
    override fun onCreateControllerDialogFragment() = BadbodaCastControllerFragment()
}

class BadbodaCastChooserFragment : androidx.mediarouter.app.MediaRouteChooserDialogFragment() {
    override fun onCreateChooserDialog(
        context: Context,
        savedInstanceState: android.os.Bundle?,
    ) = androidx.mediarouter.app.MediaRouteChooserDialog(themed(context))
}

class BadbodaCastControllerFragment : androidx.mediarouter.app.MediaRouteControllerDialogFragment() {
    override fun onCreateControllerDialog(
        context: Context,
        savedInstanceState: android.os.Bundle?,
    ) = androidx.mediarouter.app.MediaRouteControllerDialog(themed(context))
}

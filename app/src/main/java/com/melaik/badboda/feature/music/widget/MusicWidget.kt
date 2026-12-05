package com.melaik.badboda.feature.music.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.widget.RemoteViews
import com.melaik.badboda.R
import com.melaik.badboda.feature.music.BadbodaMusic
import com.melaik.badboda.feature.music.MusicLibrary
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** What the widget shows. Kept in memory and refreshed by the music service. */
data class WidgetNowPlaying(
    val title: String? = null,
    val artist: String? = null,
    val isPlaying: Boolean = false,
    val art: Bitmap? = null,
)

/** Home-screen music widget: cover, song name and play controls in the app theme's colors. */
object MusicWidget {
    private const val PREFS = "badboda_widget"
    const val ACTION_PLAY_PAUSE = "com.melaik.badboda.widget.PLAY_PAUSE"
    const val ACTION_NEXT = "com.melaik.badboda.widget.NEXT"
    const val ACTION_PREV = "com.melaik.badboda.widget.PREV"

    @Volatile
    var nowPlaying = WidgetNowPlaying()
        private set

    /** Remembers the current theme colors so the widget matches the app. */
    fun saveTheme(context: Context, background: Int, content: Int, accent: Int, onAccent: Int) {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (p.getInt("bg", 0) == background && p.getInt("accent", 0) == accent && p.getInt("content", 0) == content) return
        p.edit()
            .putInt("bg", background)
            .putInt("content", content)
            .putInt("accent", accent)
            .putInt("on_accent", onAccent)
            .apply()
        refresh(context)
    }

    fun update(context: Context, state: WidgetNowPlaying) {
        nowPlaying = state
        refresh(context)
    }

    fun refresh(context: Context) {
        val manager = AppWidgetManager.getInstance(context)
        val ids = manager.getAppWidgetIds(ComponentName(context, MusicWidgetProvider::class.java))
        if (ids.isEmpty()) return
        val views = build(context)
        ids.forEach { runCatching { manager.updateAppWidget(it, views) } }
    }

    fun build(context: Context): RemoteViews {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val bg = p.getInt("bg", 0xFF3447C9.toInt())
        val content = p.getInt("content", 0xFFFFFFFF.toInt())
        val accent = p.getInt("accent", 0xFFFFC21A.toInt())
        val onAccent = p.getInt("on_accent", 0xFF2A1E00.toInt())
        val state = nowPlaying

        return RemoteViews(context.packageName, R.layout.widget_music).apply {
            setInt(R.id.widget_bg, "setColorFilter", bg)
            setTextViewText(R.id.widget_title, state.title ?: context.getString(R.string.music_widget_idle))
            setTextViewText(R.id.widget_artist, state.artist ?: context.getString(R.string.music))
            setTextColor(R.id.widget_title, content)
            setTextColor(R.id.widget_artist, (content and 0x00FFFFFF) or 0xAA000000.toInt())
            setInt(R.id.widget_prev, "setColorFilter", content)
            setInt(R.id.widget_next, "setColorFilter", content)
            setInt(R.id.widget_play_bg, "setColorFilter", accent)
            setInt(R.id.widget_play, "setColorFilter", onAccent)
            setImageViewResource(
                R.id.widget_play,
                if (state.isPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play,
            )
            if (state.art != null) {
                setImageViewBitmap(R.id.widget_art, state.art)
                setInt(R.id.widget_art, "setColorFilter", 0)
            } else {
                setImageViewResource(R.id.widget_art, R.drawable.ic_widget_note)
                setInt(R.id.widget_art, "setColorFilter", content)
            }
            setInt(R.id.widget_art_bg, "setColorFilter", accent)

            setOnClickPendingIntent(R.id.widget_play, actionIntent(context, ACTION_PLAY_PAUSE, 1))
            setOnClickPendingIntent(R.id.widget_next, actionIntent(context, ACTION_NEXT, 2))
            setOnClickPendingIntent(R.id.widget_prev, actionIntent(context, ACTION_PREV, 3))
            context.packageManager.getLaunchIntentForPackage(context.packageName)?.let { launch ->
                val open = PendingIntent.getActivity(
                    context,
                    4,
                    launch,
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                )
                setOnClickPendingIntent(R.id.widget_art, open)
                setOnClickPendingIntent(R.id.widget_title, open)
            }
        }
    }

    private fun actionIntent(context: Context, action: String, code: Int): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            code,
            Intent(context, MusicWidgetProvider::class.java).setAction(action),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
}

class MusicWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val views = MusicWidget.build(context)
        ids.forEach { manager.updateAppWidget(it, views) }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val action = intent.action ?: return
        if (action !in setOf(MusicWidget.ACTION_PLAY_PAUSE, MusicWidget.ACTION_NEXT, MusicWidget.ACTION_PREV)) return
        val pending = goAsync()
        val app = context.applicationContext
        com.melaik.badboda.feature.music.MusicStore.init(app)
        scope.launch {
            try {
                when (action) {
                    MusicWidget.ACTION_PLAY_PAUSE -> BadbodaMusic.control(app) { c ->
                        when {
                            c.mediaItemCount == 0 -> launch {
                                // nothing loaded yet: shuffle the whole library
                                val songs = MusicLibrary.visible(MusicLibrary.loadSongs(app))
                                BadbodaMusic.playSongs(app, songs, shuffle = true)
                            }

                            c.isPlaying -> c.pause()
                            else -> {
                                c.prepare()
                                c.play()
                            }
                        }
                    }

                    MusicWidget.ACTION_NEXT -> BadbodaMusic.control(app) { it.seekToNextMediaItem() }
                    MusicWidget.ACTION_PREV -> BadbodaMusic.control(app) { it.seekToPreviousMediaItem() }
                }
            } finally {
                pending.finish()
            }
        }
    }

    private companion object {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    }
}

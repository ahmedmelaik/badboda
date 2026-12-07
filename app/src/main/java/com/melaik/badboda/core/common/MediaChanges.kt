package com.melaik.badboda.core.common

import android.content.Context
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Remembers whether videos, songs or photos changed on the phone since they were last read,
 * so pages can show what's already loaded at once instead of reading everything again.
 */
object MediaChanges {
    val videos = AtomicBoolean(true)
    val audio = AtomicBoolean(true)
    val images = AtomicBoolean(true)

    fun watch(context: Context) {
        val handler = Handler(Looper.getMainLooper())
        fun observe(uri: android.net.Uri, flag: AtomicBoolean) {
            runCatching {
                context.contentResolver.registerContentObserver(
                    uri,
                    true,
                    object : ContentObserver(handler) {
                        override fun onChange(selfChange: Boolean) {
                            flag.set(true)
                        }
                    },
                )
            }
        }
        observe(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, videos)
        observe(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, audio)
        observe(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, images)
    }
}

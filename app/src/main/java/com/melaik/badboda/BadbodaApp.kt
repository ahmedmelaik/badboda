package com.melaik.badboda

import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.video.VideoFrameDecoder

class BadbodaApp : Application(), SingletonImageLoader.Factory {
    override fun attachBaseContext(base: android.content.Context) {
        super.attachBaseContext(com.melaik.badboda.core.common.AppLanguage.wrap(base))
    }

    override fun onCreate() {
        super.onCreate()
        com.melaik.badboda.settings.AppSettings.init(this)
        com.melaik.badboda.core.common.Tv.init(this)
        com.melaik.badboda.core.common.StorageNames.init(this)
        com.melaik.badboda.core.common.MediaChanges.watch(this)
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            .components {
                add(com.melaik.badboda.core.common.VideoThumbCache(this@BadbodaApp))
                add(VideoFrameDecoder.Factory())
            }
            .build()
}

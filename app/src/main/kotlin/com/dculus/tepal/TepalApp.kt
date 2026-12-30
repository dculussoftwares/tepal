package com.dculus.tepal

import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.memory.MemoryCache
import com.dculus.tepal.core.media.changes.startFileRecovery
import com.dculus.tepal.core.stats.ConsentController
import com.dculus.tepal.core.ui.ThumbnailFetcher
import com.dculus.tepal.core.ui.ThumbnailKeyer
import com.dculus.tepal.feature.video.clearVideoLeftovers
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class TepalApp :
    Application(),
    SingletonImageLoader.Factory {
    @Inject lateinit var consent: ConsentController

    override fun onCreate() {
        super.onCreate()
        // First, so that a crash in anything below is reported if the person agreed to that.
        consent.start()
        startFileRecovery(this)
        clearVideoLeftovers(cacheDir)
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            .memoryCache { MemoryCache.Builder().maxSizePercent(context, MEMORY_SHARE).build() }
            // Android keeps thumbnails on disk itself, and originals are already there.
            .diskCache(null)
            .components {
                add(ThumbnailKeyer())
                add(ThumbnailFetcher.Factory(contentResolver))
            }
            .build()

    private companion object {
        const val MEMORY_SHARE = 0.25
    }
}

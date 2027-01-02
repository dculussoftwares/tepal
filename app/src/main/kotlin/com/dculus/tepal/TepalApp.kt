package com.dculus.tepal

import android.app.Application
import android.util.Log
import androidx.work.Configuration
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.memory.MemoryCache
import com.dculus.tepal.core.describe.DescribeStarter
import com.dculus.tepal.core.faces.FaceStarter
import com.dculus.tepal.core.media.changes.startFileRecovery
import com.dculus.tepal.core.stats.ConsentController
import com.dculus.tepal.core.ui.FaceFetcher
import com.dculus.tepal.core.ui.FaceKeyer
import com.dculus.tepal.core.ui.ThumbnailFetcher
import com.dculus.tepal.core.ui.ThumbnailKeyer
import com.dculus.tepal.feature.recap.clearRecapShares
import com.dculus.tepal.feature.privateshare.clearOldShares
import com.dculus.tepal.feature.memories.widget.WidgetKeeper
import com.dculus.tepal.feature.video.clearVideoLeftovers
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class TepalApp :
    Application(),
    SingletonImageLoader.Factory,
    Configuration.Provider {
    @Inject lateinit var consent: ConsentController

    @Inject lateinit var faces: FaceStarter

    @Inject lateinit var widgets: WidgetKeeper

    @Inject lateinit var describe: DescribeStarter

    /** WorkManager is started by its first use, not with the app: only the features that work in the background need it. */
    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setMinimumLoggingLevel(Log.ERROR).build()

    override fun onCreate() {
        super.onCreate()
        // First, so that a crash in anything below is reported if the person agreed to that.
        consent.start()
        startFileRecovery(this)
        clearVideoLeftovers(cacheDir)
        clearRecapShares(cacheDir)
        clearOldShares(cacheDir)
        faces.start()
        widgets.start()
        describe.start()
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            .memoryCache { MemoryCache.Builder().maxSizePercent(context, MEMORY_SHARE).build() }
            // Android keeps thumbnails on disk itself, and originals are already there.
            .diskCache(null)
            .components {
                add(ThumbnailKeyer())
                add(ThumbnailFetcher.Factory(contentResolver))
                add(FaceKeyer())
                add(FaceFetcher.Factory(contentResolver))
            }
            .build()

    private companion object {
        const val MEMORY_SHARE = 0.25
    }
}

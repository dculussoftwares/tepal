package com.dculus.tepal.feature.privateshare

import android.app.ActivityManager
import android.content.Context
import com.dculus.tepal.core.faces.FaceFinder
import com.dculus.tepal.core.faces.openFaceFinder
import com.dculus.tepal.core.media.maxOutputPixels
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.components.ViewModelComponent
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File

/** What the page needs from the phone, apart from the library. */
class ShareTools(
    val pictures: SharePictures,
    /** Throws when faces cannot be looked for on this phone. */
    val openFinder: () -> FaceFinder,
    val cacheDir: File,
)

@Module
@InstallIn(ViewModelComponent::class)
object PrivateShareModule {
    @Provides
    fun tools(@ApplicationContext context: Context): ShareTools {
        val memory = context.getSystemService(ActivityManager::class.java)
        return ShareTools(
            pictures = PhotoCleaner(context) {
                val info = ActivityManager.MemoryInfo().also(memory::getMemoryInfo)
                maxOutputPixels(info.availMem, info.threshold, info.totalMem)
            },
            openFinder = { openFaceFinder(context) },
            cacheDir = context.cacheDir,
        )
    }
}

package com.dculus.tepal.feature.video

import android.content.Context
import android.os.StatFs
import android.os.storage.StorageManager
import android.provider.MediaStore
import com.dculus.tepal.core.media.MediaChanges
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers

@Module
@InstallIn(SingletonComponent::class)
object VideoModule {
    @Provides
    @Singleton
    fun saver(@ApplicationContext context: Context, changes: MediaChanges) = VideoSaver(
        context.cacheDir,
        AndroidVideoProbe(context),
        TransformerExporter(context),
        changes,
        AndroidFreeSpace(context),
        Dispatchers.IO,
    )

    @Provides
    @Singleton
    fun frameSaver(@ApplicationContext context: Context, changes: MediaChanges) =
        FrameSaver(context, AndroidVideoProbe(context), TransformerExporter(context), changes, Dispatchers.IO)

    @Provides
    fun frames(@ApplicationContext context: Context): VideoFrames = AndroidVideoFrames(context, Dispatchers.IO)
}

private class AndroidFreeSpace(private val context: Context) : FreeSpace {
    override fun cache(): Long = StatFs(context.cacheDir.path).availableBytes

    override fun volume(name: String): Long? {
        val storage = context.getSystemService(StorageManager::class.java)
        val directory = storage.storageVolumes.firstOrNull { it.mediaStoreVolumeName == name }?.directory
        return directory?.let { StatFs(it.path).availableBytes }
    }

    override fun sameStorage(volume: String) = volume == MediaStore.VOLUME_EXTERNAL_PRIMARY
}

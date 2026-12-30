package com.dculus.tepal.feature.editor

import android.app.ActivityManager
import android.content.Context
import android.provider.MediaStore
import com.dculus.tepal.core.media.MediaChanges
import com.dculus.tepal.core.media.MediaRepository
import com.dculus.tepal.feature.editor.edit.EditSaver
import com.dculus.tepal.feature.editor.edit.EditorImages
import com.dculus.tepal.feature.editor.edit.ItemBytes
import com.dculus.tepal.feature.editor.edit.maxOutputPixels
import dagger.BindsOptionalOf
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.io.FileNotFoundException
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers

@Module
@InstallIn(SingletonComponent::class)
object EditorModule {
    @Provides
    @Singleton
    fun images(@ApplicationContext context: Context, changes: MediaChanges): EditorImages {
        val resolver = context.contentResolver
        val bytes = ItemBytes { uri, original ->
            val target = if (original) MediaStore.setRequireOriginal(uri) else uri
            resolver.openInputStream(target) ?: throw FileNotFoundException("no stream")
        }
        val memory = context.getSystemService(ActivityManager::class.java)
        val pixels = {
            val info = ActivityManager.MemoryInfo().also(memory::getMemoryInfo)
            maxOutputPixels(info.availMem, info.threshold, info.totalMem)
        }
        return EditSaver(context.cacheDir, bytes, changes, pixels, Dispatchers.IO)
    }
}

/** Lets the editor be built before the library screen provides the repository. */
@Module
@InstallIn(SingletonComponent::class)
interface EditorRepositoryModule {
    @BindsOptionalOf
    fun repository(): MediaRepository
}

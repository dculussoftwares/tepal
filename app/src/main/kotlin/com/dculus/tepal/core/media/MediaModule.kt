package com.dculus.tepal.core.media

import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import com.dculus.tepal.core.data.EmptyAlbumDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

@Module
@InstallIn(SingletonComponent::class)
internal object MediaModule {
    @Provides
    @Singleton
    fun mediaRepository(@ApplicationContext context: Context, emptyAlbums: EmptyAlbumDao): MediaRepository {
        val reader = MediaStoreReader(context.contentResolver)
        val repository = MediaStoreRepository(
            read = reader::read,
            readAccess = {
                PhotoPermissions.accessFor(Build.VERSION.SDK_INT) {
                    context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED
                }
            },
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
            io = Dispatchers.IO,
            emptyAlbums = emptyAlbums.albums(),
            forgetEmptyAlbum = { emptyAlbums.remove(it.volume, it.relativePath) },
        )
        // Lives as long as the process, like the repository, so it is never unregistered.
        context.contentResolver.registerContentObserver(
            MediaStore.AUTHORITY_URI,
            true,
            object : ContentObserver(Handler(Looper.getMainLooper())) {
                override fun onChange(selfChange: Boolean) = repository.onMediaChanged()
            },
        )
        return repository
    }
}

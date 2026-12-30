package com.dculus.tepal.core.media

import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.MediaStore
import com.dculus.tepal.core.data.EmptyAlbumDao
import com.dculus.tepal.core.data.PhotoDateDao
import com.dculus.tepal.core.data.PhotoSpotDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.time.ZoneId
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

@Module
@InstallIn(SingletonComponent::class)
internal object MediaModule {
    @Provides
    @Singleton
    fun mediaRepository(
        @ApplicationContext context: Context,
        emptyAlbums: EmptyAlbumDao,
        photoDates: PhotoDateDao,
        visibility: AppVisibility,
        photoSpots: PhotoSpotDao,
        location: LocationPermission,
    ): MediaRepository {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val reader = MediaStoreReader(context.contentResolver)
        val repository = MediaStoreRepository(
            read = reader::read,
            readAccess = {
                PhotoPermissions.accessFor(Build.VERSION.SDK_INT) {
                    context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED
                }
            },
            scope = scope,
            io = Dispatchers.IO,
            emptyAlbums = emptyAlbums.albums(),
            forgetEmptyAlbum = { emptyAlbums.remove(it.volume, it.relativePath) },
            photoDates = photoDates.dates(),
        )
        val dates = DateFiller(
            library = repository.asRead,
            visible = visibility.visible,
            known = photoDates::all,
            save = photoDates::save,
            read = { readExifDate(context.contentResolver, it.uri, ZoneId.systemDefault(), System.currentTimeMillis()) },
            io = Dispatchers.IO,
            now = SystemClock::elapsedRealtime,
        )
        scope.launch { dates.run() }
        val spots = SpotFiller(
            library = repository.library,
            visible = visibility.visible,
            allowed = location.granted,
            known = photoSpots::all,
            save = photoSpots::save,
            forget = photoSpots::remove,
            read = { readSpot(context, it) },
            io = Dispatchers.IO,
            now = SystemClock::elapsedRealtime,
        )
        scope.launch { spots.run() }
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

package com.dculus.tepal.core.faces

import android.content.ContentResolver
import android.content.Context
import android.os.Bundle
import android.os.PowerManager
import android.os.Process
import android.os.SystemClock
import android.provider.MediaStore
import com.dculus.tepal.core.data.SettingsStore
import com.dculus.tepal.core.data.TepalDatabase
import com.dculus.tepal.core.media.AppVisibility
import com.dculus.tepal.core.media.MediaRepository
import dagger.Binds
import dagger.Lazy
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.util.concurrent.Executors
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@Module
@InstallIn(SingletonComponent::class)
internal interface FacesModule {
    @Binds
    fun faces(faces: DefaultFaceRepository): FaceRepository

    companion object {
        @Provides
        @Singleton
        fun repository(
            @ApplicationContext context: Context,
            settings: SettingsStore,
            media: MediaRepository,
            visibility: AppVisibility,
            database: TepalDatabase,
        ): DefaultFaceRepository {
            val power = context.getSystemService(PowerManager::class.java)
            return DefaultFaceRepository(
                settings = settings,
                media = media,
                visible = visibility.visible,
                dao = database.faces(),
                store = FaceStore(database, io = Dispatchers.IO),
                models = PlayFaceModels(context),
                work = WorkManagerFaceWork(context),
                storage = MediaStoreFaceStorage(context),
                open = { LiteRtFaceReader(context.contentResolver, it, threads()) },
                cool = { if (power.currentThermalStatus >= PowerManager.THERMAL_STATUS_MODERATE) delay(COOLING_MILLIS) },
                scope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
                compute = Dispatchers.Default,
                scan = scanThread(),
                now = SystemClock::elapsedRealtime,
            )
        }

        private const val COOLING_MILLIS = 5_000L
    }
}

/** Half the phone's cores, and not more than the models can use. */
private fun threads() = (Runtime.getRuntime().availableProcessors() / 2).coerceIn(2, 4)

/**
 * One thread that gives way to everything on screen. The threads LiteRT starts from it are the same. It stays just
 * above Android's background level, where a phone may use only its slowest cores.
 */
private fun scanThread() = Executors.newSingleThreadExecutor { task ->
    Thread({
        Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND + Process.THREAD_PRIORITY_MORE_FAVORABLE)
        task.run()
    }, "faces")
}.asCoroutineDispatcher()

/** Goes on with face groups when the app starts, if they are on. Otherwise nothing about them is even made. */
@Singleton
class FaceStarter @Inject constructor(
    private val settings: SettingsStore,
    private val faces: Lazy<FaceRepository>,
) {
    fun start() {
        CoroutineScope(Dispatchers.Default).launch {
            val saved = settings.settings.filterNotNull().first()
            if (saved.faceGroups || saved.facesToClear) faces.get()
        }
    }
}

private class MediaStoreFaceStorage(private val context: Context) : FaceStorage {
    override fun mounted(): Set<String> = try {
        MediaStore.getExternalVolumeNames(context)
    } catch (_: Exception) {
        emptySet()
    }

    override fun stillThere(ids: List<Long>): Set<Long>? = try {
        val found = HashSet<Long>()
        for (part in ids.chunked(AT_ONCE)) {
            val args = Bundle().apply {
                // Only numbers, so nothing needs escaping.
                putString(ContentResolver.QUERY_ARG_SQL_SELECTION, "${MediaStore.MediaColumns._ID} IN (${part.joinToString()})")
                putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_INCLUDE)
                putInt(MediaStore.QUERY_ARG_MATCH_PENDING, MediaStore.MATCH_INCLUDE)
            }
            context.contentResolver.query(
                MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL),
                arrayOf(MediaStore.MediaColumns._ID),
                args,
                null,
            ).use { rows ->
                checkNotNull(rows)
                while (rows.moveToNext()) found += rows.getLong(0)
            }
        }
        found
    } catch (_: Exception) {
        null
    }

    private companion object {
        const val AT_ONCE = 500
    }
}

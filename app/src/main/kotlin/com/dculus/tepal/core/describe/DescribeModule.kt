package com.dculus.tepal.core.describe

import android.content.Context
import android.os.PowerManager
import android.os.SystemClock
import com.dculus.tepal.core.data.SettingsStore
import com.dculus.tepal.core.data.TepalDatabase
import com.dculus.tepal.core.data.scrub
import com.dculus.tepal.core.faces.MediaStoreFaceStorage
import com.dculus.tepal.core.faces.powerState
import com.dculus.tepal.core.faces.scanThread
import com.dculus.tepal.core.media.AppVisibility
import com.dculus.tepal.core.media.MediaRepository
import com.dculus.tepal.core.models.PlayModelPack
import com.dculus.tepal.core.models.ScanTurn
import dagger.Binds
import dagger.Lazy
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Module
@InstallIn(SingletonComponent::class)
internal interface DescribeModule {
    @Binds
    fun describe(describe: DefaultDescribeRepository): DescribeRepository

    companion object {
        @Provides
        @Singleton
        fun repository(
            @ApplicationContext context: Context,
            settings: SettingsStore,
            media: MediaRepository,
            visibility: AppVisibility,
            database: TepalDatabase,
            turn: ScanTurn,
        ): DefaultDescribeRepository {
            val power = context.getSystemService(PowerManager::class.java)
            val pack = PlayModelPack(context, PACK, listOf(SEE, READ, PIECES, LIMITS))
            return DefaultDescribeRepository(
                settings = settings,
                media = media,
                visible = visibility.visible,
                dao = database.photoMeanings(),
                scrub = { withContext(Dispatchers.IO) { database.scrub() } },
                pack = pack,
                work = WorkManagerDescribeWork(context),
                storage = MediaStoreFaceStorage(context),
                power = powerState(context),
                openPhotos = { photoReader(context.contentResolver, pack) },
                openWords = { wordReader(pack) },
                cool = { if (power.currentThermalStatus >= PowerManager.THERMAL_STATUS_MODERATE) delay(COOLING_MILLIS) },
                scope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
                compute = Dispatchers.Default,
                scan = scanThread("describe"),
                now = SystemClock::elapsedRealtime,
                turn = turn,
            )
        }

        private const val PACK = "describemodel"
        private const val COOLING_MILLIS = 5_000L
    }
}

/** Goes on when the app starts, if this is on. Otherwise nothing about it is even made. */
@Singleton
class DescribeStarter @Inject constructor(
    private val settings: SettingsStore,
    private val describe: Lazy<DescribeRepository>,
) {
    fun start() {
        CoroutineScope(Dispatchers.Default).launch {
            val saved = settings.settings.filterNotNull().first()
            if (saved.describe || saved.describeToClear) describe.get()
        }
    }
}

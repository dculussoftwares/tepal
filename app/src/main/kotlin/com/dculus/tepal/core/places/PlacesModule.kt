package com.dculus.tepal.core.places

import android.content.Context
import android.telephony.TelephonyManager
import com.dculus.tepal.core.data.PhotoSpotDao
import com.dculus.tepal.core.media.LocationPermission
import com.dculus.tepal.core.media.MediaRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.util.Locale
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

private const val LIST = "places.bin"

@Module
@InstallIn(SingletonComponent::class)
internal object PlacesModule {
    @Provides
    @Singleton
    fun places(
        @ApplicationContext context: Context,
        repository: MediaRepository,
        spots: PhotoSpotDao,
        permission: LocationPermission,
    ): PlaceRepository = DefaultPlaceRepository(
        library = repository.library,
        spots = spots.spots(),
        allowed = permission.granted,
        load = { context.assets.open(LIST).use(PlaceLookup::read) },
        home = { context.homeCountries() },
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
        dispatcher = Dispatchers.Default,
    )

    /** The language setting's region, and the SIM's country: many phones in India are set to US English. */
    private fun Context.homeCountries(): Set<String> {
        val sim = getSystemService(TelephonyManager::class.java)?.simCountryIso
        return setOfNotNull(Locale.getDefault().country, sim?.uppercase(Locale.ROOT)).filterTo(HashSet()) { it.isNotEmpty() }
    }
}

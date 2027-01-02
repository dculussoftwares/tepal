package com.dculus.tepal.core.memories

import com.dculus.tepal.core.data.SettingsStore
import com.dculus.tepal.core.faces.FaceRepository
import com.dculus.tepal.core.media.MediaRepository
import com.dculus.tepal.core.places.PlaceRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map

@Module
@InstallIn(SingletonComponent::class)
internal object MemoriesModule {
    @Provides
    @Singleton
    fun memories(
        media: MediaRepository,
        hidden: HiddenStore,
        settings: SettingsStore,
        places: PlaceRepository,
        faces: FaceRepository,
    ) = MemoriesRepository(
        media = media,
        hidden = hidden,
        whatsApp = settings.settings.filterNotNull().map { it.whatsAppInPhotos }.distinctUntilChanged(),
        places = places,
        faces = faces,
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
        dispatcher = Dispatchers.Default,
    )
}

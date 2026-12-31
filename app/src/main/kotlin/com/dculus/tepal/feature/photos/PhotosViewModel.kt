package com.dculus.tepal.feature.photos

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dculus.tepal.core.data.SettingsStore
import com.dculus.tepal.core.data.ThemeChoice
import com.dculus.tepal.core.media.MediaRepository
import com.dculus.tepal.core.media.MediaState
import com.dculus.tepal.core.media.PhotoAccess
import com.dculus.tepal.core.media.withoutWhatsApp
import com.dculus.tepal.core.places.PlaceName
import com.dculus.tepal.core.places.PlaceRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.ZoneId
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

sealed interface PhotosUiState {
    data object Loading : PhotosUiState

    data object NoAccess : PhotosUiState

    data object Failed : PhotosUiState

    /** [shared] is above zero when there are photos, but all are ones the person left out of Photos. */
    data class Empty(val partial: Boolean, val shared: Int = 0) : PhotosUiState

    /** [shared] counts everything Tepal may see, including what Photos leaves out. */
    data class Content(val timeline: Timeline, val partial: Boolean, val shared: Int = timeline.count) : PhotosUiState
}

@HiltViewModel
class PhotosViewModel(
    private val repository: MediaRepository,
    dispatcher: CoroutineDispatcher,
    showWhatsApp: Flow<Boolean> = flowOf(true),
    places: PlaceRepository? = null,
    theme: Flow<ThemeChoice> = flowOf(ThemeChoice.System),
    private val saveTheme: (ThemeChoice) -> Unit = {},
) : ViewModel() {
    @Inject constructor(repository: MediaRepository, settings: SettingsStore, places: PlaceRepository) : this(
        repository,
        Dispatchers.Default,
        settings.settings.filterNotNull().map { it.whatsAppInPhotos }.distinctUntilChanged(),
        places,
        settings.settings.filterNotNull().map { it.theme }.distinctUntilChanged(),
        settings::setTheme,
    )

    /** For the theme button and its list. */
    val theme: StateFlow<ThemeChoice> = theme.stateIn(viewModelScope, SharingStarted.Eagerly, ThemeChoice.System)

    fun setTheme(theme: ThemeChoice) = saveTheme(theme)

    /** For the day headers. Apart from [state], so that names arriving do not rebuild the timeline. */
    val placeNames: StateFlow<Map<Long, PlaceName>> =
        (places?.index?.map { it.names } ?: flowOf(emptyMap()))
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    private val zone = MutableStateFlow(ZoneId.systemDefault())

    private val timeline = combine(repository.library, zone, showWhatsApp) { library, zone, showWhatsApp ->
        when (library) {
            is MediaState.Ready -> {
                val shown = if (showWhatsApp) library.items else library.items.withoutWhatsApp()
                Loaded.Items(Timeline.of(shown, zone), library.items.size)
            }
            MediaState.Loading -> Loaded.Not(PhotosUiState.Loading)
            MediaState.Failed -> Loaded.Not(PhotosUiState.Failed)
        }
    }

    val state: StateFlow<PhotosUiState> =
        combine(repository.access, timeline) { access, loaded ->
            val partial = access == PhotoAccess.Partial
            when {
                access == PhotoAccess.None -> PhotosUiState.NoAccess
                loaded is Loaded.Not -> loaded.state
                else -> with(loaded as Loaded.Items) {
                    if (timeline.count == 0) {
                        PhotosUiState.Empty(partial, total)
                    } else {
                        PhotosUiState.Content(timeline, partial, total)
                    }
                }
            }
        }
            .distinctUntilChanged()
            .flowOn(dispatcher)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(KEEP_MILLIS), PhotosUiState.Loading)

    /** The person may have flown somewhere while the app was away. */
    fun onReturn() {
        zone.value = ZoneId.systemDefault()
    }

    fun onAccessMayHaveChanged() = repository.onAccessMayHaveChanged()

    fun retry() = repository.refresh()

    private sealed interface Loaded {
        data class Items(val timeline: Timeline, val total: Int) : Loaded

        data class Not(val state: PhotosUiState) : Loaded
    }

    private companion object {
        /** Long enough to survive a rotation or a quick look at another tab. */
        const val KEEP_MILLIS = 5_000L
    }
}

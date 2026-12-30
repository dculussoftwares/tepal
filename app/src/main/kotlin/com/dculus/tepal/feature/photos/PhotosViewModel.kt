package com.dculus.tepal.feature.photos

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dculus.tepal.core.media.MediaRepository
import com.dculus.tepal.core.media.MediaState
import com.dculus.tepal.core.media.PhotoAccess
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.ZoneId
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

sealed interface PhotosUiState {
    data object Loading : PhotosUiState

    data object NoAccess : PhotosUiState

    data object Failed : PhotosUiState

    data class Empty(val partial: Boolean) : PhotosUiState

    data class Content(val timeline: Timeline, val partial: Boolean) : PhotosUiState
}

@HiltViewModel
class PhotosViewModel(
    private val repository: MediaRepository,
    dispatcher: CoroutineDispatcher,
) : ViewModel() {
    @Inject constructor(repository: MediaRepository) : this(repository, Dispatchers.Default)

    private val zone = MutableStateFlow(ZoneId.systemDefault())

    private val timeline = combine(repository.library, zone) { library, zone ->
        when (library) {
            is MediaState.Ready -> Loaded.Items(Timeline.of(library.items, zone))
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
                else -> (loaded as Loaded.Items).timeline.let {
                    if (it.count == 0) PhotosUiState.Empty(partial) else PhotosUiState.Content(it, partial)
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
        data class Items(val timeline: Timeline) : Loaded

        data class Not(val state: PhotosUiState) : Loaded
    }

    private companion object {
        /** Long enough to survive a rotation or a quick look at another tab. */
        const val KEEP_MILLIS = 5_000L
    }
}

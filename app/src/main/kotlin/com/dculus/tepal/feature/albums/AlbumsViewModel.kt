package com.dculus.tepal.feature.albums

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dculus.tepal.core.media.AlbumOrigin
import com.dculus.tepal.core.media.MediaRepository
import com.dculus.tepal.core.media.MediaState
import com.dculus.tepal.core.media.PhotoAccess
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn

sealed interface AlbumsUiState {
    data object Loading : AlbumsUiState

    data object NoAccess : AlbumsUiState

    data object Failed : AlbumsUiState

    /** [albums] is every album, newest first; [favourites] is null when there are none. */
    data class Content(val favourites: AlbumEntry?, val albums: List<AlbumEntry>) : AlbumsUiState {
        /** The albums the person made. The Albums tab shows these: Favourites has its own tile there. */
        val own get() = albums.filter { it.origin == AlbumOrigin.Mine }
        val mine get() = listOfNotNull(favourites) + own
        val fromApps get() = albums.filter { it.origin == AlbumOrigin.FromApp }
        val all get() = listOfNotNull(favourites) + albums
    }
}

@HiltViewModel
class AlbumsViewModel(
    private val repository: MediaRepository,
    dispatcher: CoroutineDispatcher,
) : ViewModel() {
    @Inject constructor(repository: MediaRepository) : this(repository, Dispatchers.Default)

    val state: StateFlow<AlbumsUiState> = combine(
        repository.access,
        repository.library,
        // Nothing comes from it until the library has been read.
        repository.albums.onStart { emit(emptyList()) },
    ) { access, library, albums ->
        when {
            access == PhotoAccess.None -> AlbumsUiState.NoAccess
            library == MediaState.Loading -> AlbumsUiState.Loading
            library == MediaState.Failed -> AlbumsUiState.Failed
            else -> AlbumsUiState.Content(
                favouritesEntry((library as MediaState.Ready).items),
                entriesOf(albums),
            )
        }
    }
        .distinctUntilChanged()
        .flowOn(dispatcher)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AlbumsUiState.Loading)

    fun retry() = repository.refresh()
}

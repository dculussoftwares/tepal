package com.dculus.tepal.feature.albums

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dculus.tepal.core.media.AlbumKey
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.media.MediaRepository
import com.dculus.tepal.core.media.MediaState
import com.dculus.tepal.core.media.PhotoAccess
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn

sealed interface AlbumUiState {
    data object Loading : AlbumUiState

    /** [items] newest first; empty for a new album, or one that lost everything while open. */
    data class Content(
        val name: String?,
        val items: List<MediaItem>,
        val from: YearMonth?,
        val to: YearMonth?,
    ) : AlbumUiState

    /** No access, or MediaStore could not be read. The Albums tab explains. */
    data object Unavailable : AlbumUiState
}

/** A null [AlbumKey] means Favourites. */
@HiltViewModel(assistedFactory = AlbumViewModel.Factory::class)
class AlbumViewModel @AssistedInject constructor(
    @Assisted val key: AlbumKey?,
    repository: MediaRepository,
) : ViewModel() {
    @AssistedFactory
    interface Factory {
        fun create(key: AlbumKey?): AlbumViewModel
    }

    val state: StateFlow<AlbumUiState> = combine(repository.access, repository.library) { access, library ->
        when {
            access == PhotoAccess.None || library == MediaState.Failed -> AlbumUiState.Unavailable
            library !is MediaState.Ready -> AlbumUiState.Loading
            else -> contentOf(library.items)
        }
    }
        .distinctUntilChanged()
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AlbumUiState.Loading)

    private fun contentOf(library: List<MediaItem>): AlbumUiState.Content {
        val items = library.filter { if (key == null) it.isFavourite else it.album.isSameFolder(key) }
        val zone = ZoneId.systemDefault()
        fun month(item: MediaItem?) = item?.takeIf { it.takenAtMillis > 0 }
            ?.let { YearMonth.from(Instant.ofEpochMilli(it.takenAtMillis).atZone(zone)) }
        return AlbumUiState.Content(
            name = key?.let { items.firstOrNull()?.albumName ?: it.relativePath.trimEnd('/').substringAfterLast('/') },
            items = items,
            // Newest first, and undated items sort last.
            from = month(items.lastOrNull { it.takenAtMillis > 0 }),
            to = month(items.firstOrNull()),
        )
    }
}

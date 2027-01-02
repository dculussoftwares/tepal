package com.dculus.tepal.feature.albums

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.dculus.tepal.R
import com.dculus.tepal.core.media.AlbumKey
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.media.MediaRepository
import com.dculus.tepal.core.media.MediaState
import com.dculus.tepal.core.media.changes.isAllowedFolder
import com.dculus.tepal.core.ui.ChooseGrid
import com.dculus.tepal.core.ui.LibraryFailedPage
import com.dculus.tepal.core.ui.LoadingPage
import com.dculus.tepal.core.ui.PillButton
import com.dculus.tepal.core.ui.SubPageHeader
import com.dculus.tepal.core.ui.TepalSizes
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/** What can be added to [album]: everything not already in it that Android lets into its folder. */
internal fun addable(library: List<MediaItem>, album: AlbumKey): List<MediaItem> = library.filter {
    !it.album.isSameFolder(album) && isAllowedFolder(album.relativePath, it.isVideo)
}

@HiltViewModel(assistedFactory = AddPhotosViewModel.Factory::class)
class AddPhotosViewModel @AssistedInject constructor(
    @Assisted val album: AlbumKey,
    repository: MediaRepository,
    private val saved: SavedStateHandle,
) : ViewModel() {
    @AssistedFactory
    interface Factory {
        fun create(album: AlbumKey): AddPhotosViewModel
    }

    /** Null while the library is being read. */
    val items: StateFlow<List<MediaItem>?> = repository.library
        .map { (it as? MediaState.Ready)?.let { ready -> addable(ready.items, album) } }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val failed: StateFlow<Boolean> = repository.library
        .map { it == MediaState.Failed }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    val chosen: StateFlow<LongArray> = saved.getStateFlow(CHOSEN, LongArray(0))

    fun toggle(id: Long) {
        val now = chosen.value
        saved[CHOSEN] = if (id in now) now.filter { it != id }.toLongArray() else now + id
    }

    private companion object {
        const val CHOSEN = "chosen"
    }
}

@Composable
fun AddPhotosScreen(
    viewModel: AddPhotosViewModel,
    onBack: () -> Unit,
    onAdd: (List<MediaItem>) -> Unit,
    modifier: Modifier = Modifier,
) {
    val items by viewModel.items.collectAsStateWithLifecycle()
    val failed by viewModel.failed.collectAsStateWithLifecycle()
    val chosen by viewModel.chosen.collectAsStateWithLifecycle()
    val ids = remember(chosen) { chosen.toHashSet() }
    // Only what still exists counts.
    val selected = remember(items, ids) { items.orEmpty().filter { it.id in ids } }
    Column(modifier.fillMaxSize()) {
        SubPageHeader(
            title = stringResource(R.string.add_title),
            subtitle = stringResource(R.string.add_to, viewModel.album.relativePath.trimEnd('/').substringAfterLast('/')),
            onBack = onBack,
        )
        Box(Modifier.weight(1f)) {
            val library = items
            when {
                failed -> LibraryFailedPage()
                library == null -> LoadingPage()
                library.isEmpty() -> Text(
                    stringResource(R.string.add_nothing),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(TepalSizes.ScreenPadding),
                )
                else -> ChooseGrid(library, ids, viewModel::toggle)
            }
        }
        PillButton(
            text = if (selected.isEmpty()) {
                stringResource(R.string.add_choose)
            } else {
                pluralStringResource(R.plurals.add_button, selected.size, selected.size)
            },
            onClick = { if (selected.isNotEmpty()) onAdd(selected) },
            enabled = selected.isNotEmpty(),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = TepalSizes.ScreenPadding, vertical = TepalSizes.Space8),
        )
    }
}

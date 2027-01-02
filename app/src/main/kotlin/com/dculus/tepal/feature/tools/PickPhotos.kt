package com.dculus.tepal.feature.tools

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.dculus.tepal.R
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.media.MediaRepository
import com.dculus.tepal.core.media.MediaState
import com.dculus.tepal.core.ui.ChooseGrid
import com.dculus.tepal.core.ui.LibraryFailedPage
import com.dculus.tepal.core.ui.LoadingPage
import com.dculus.tepal.core.ui.PillButton
import com.dculus.tepal.core.ui.SubPageHeader
import com.dculus.tepal.core.ui.TepalSizes
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

@HiltViewModel
class PickPhotosViewModel @Inject constructor(
    repository: MediaRepository,
    private val saved: SavedStateHandle,
) : ViewModel() {
    /** Photos only, newest first. Null while the library is being read. */
    val photos: StateFlow<List<MediaItem>?> = repository.library
        .map { (it as? MediaState.Ready)?.items?.filterNot(MediaItem::isVideo) }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val failed: StateFlow<Boolean> = repository.library
        .map { it == MediaState.Failed }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    /** In the order they were chosen. */
    val chosen: StateFlow<LongArray> = saved.getStateFlow(CHOSEN, LongArray(0))

    fun toggle(id: Long, most: Int) {
        val now = chosen.value
        saved[CHOSEN] = when {
            id in now -> now.filter { it != id }.toLongArray()
            now.size < most -> now + id
            else -> now
        }
    }

    private companion object {
        const val CHOSEN = "chosen"
    }
}

@Composable
internal fun PickPhotosScreen(
    most: Int,
    onBack: () -> Unit,
    onPicked: (List<MediaItem>) -> Unit,
    viewModel: PickPhotosViewModel = hiltViewModel(),
) {
    val photos by viewModel.photos.collectAsStateWithLifecycle()
    val failed by viewModel.failed.collectAsStateWithLifecycle()
    val chosen by viewModel.chosen.collectAsStateWithLifecycle()
    // Only what still exists counts.
    val selected = remember(photos, chosen) {
        val byId = photos.orEmpty().associateBy { it.id }
        chosen.toList().mapNotNull(byId::get)
    }
    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        SubPageHeader(
            title = stringResource(if (most == 1) R.string.tools_pick_one else R.string.tools_pick_many),
            subtitle = if (most == 1) null else stringResource(R.string.tools_pick_most, most),
            onBack = onBack,
        )
        Box(Modifier.weight(1f)) {
            val library = photos
            when {
                failed -> LibraryFailedPage()
                library == null -> LoadingPage()
                library.isEmpty() -> Text(
                    stringResource(R.string.tools_pick_none),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(TepalSizes.ScreenPadding),
                )
                else -> ChooseGrid(library, remember(selected) { selected.mapTo(HashSet()) { it.id } }) { id ->
                    if (most == 1) {
                        library.firstOrNull { it.id == id }?.let { onPicked(listOf(it)) }
                    } else {
                        viewModel.toggle(id, most)
                    }
                }
            }
        }
        if (most > 1) {
            PillButton(
                text = if (selected.isEmpty()) {
                    stringResource(R.string.tools_pick_many)
                } else {
                    pluralStringResource(R.plurals.tools_pick_use, selected.size, selected.size)
                },
                onClick = { if (selected.isNotEmpty()) onPicked(selected) },
                enabled = selected.isNotEmpty(),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = TepalSizes.ScreenPadding, vertical = TepalSizes.Space8),
            )
        }
    }
}

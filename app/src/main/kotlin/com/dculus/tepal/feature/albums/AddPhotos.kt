package com.dculus.tepal.feature.albums

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
import com.dculus.tepal.core.ui.DateLabels
import com.dculus.tepal.core.ui.FastScroller
import com.dculus.tepal.core.ui.LibraryFailedPage
import com.dculus.tepal.core.ui.LoadingPage
import com.dculus.tepal.core.ui.MediaThumbnail
import com.dculus.tepal.core.ui.PillButton
import com.dculus.tepal.core.ui.SubPageHeader
import com.dculus.tepal.core.ui.TepalAlbumSizes
import com.dculus.tepal.core.ui.TepalSizes
import com.dculus.tepal.core.ui.pinchToResizeGrid
import com.dculus.tepal.core.ui.rememberGridColumns
import com.dculus.tepal.core.ui.rememberPinchGridState
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Instant
import java.time.ZoneId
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

@Composable
private fun ChooseGrid(items: List<MediaItem>, chosen: Set<Long>, onToggle: (Long) -> Unit) {
    val state = rememberLazyGridState()
    val locale = LocalConfiguration.current.locales[0]
    val labels = remember(locale) { DateLabels(locale) }
    val zone = remember { ZoneId.systemDefault() }
    val noDate = stringResource(R.string.photos_no_date)
    val pinch = rememberPinchGridState()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val columns = rememberGridColumns(maxWidth)
        LazyVerticalGrid(
            columns = GridCells.Fixed(columns.count),
            state = state,
            contentPadding = PaddingValues(horizontal = TepalSizes.PhotoGridPadding),
            horizontalArrangement = Arrangement.spacedBy(TepalSizes.TileGap),
            verticalArrangement = Arrangement.spacedBy(TepalSizes.TileGap),
            modifier = Modifier
                .fillMaxSize()
                .pinchToResizeGrid(pinch, columns),
        ) {
            items(items, key = { it.id }, contentType = { "tile" }) { item ->
                val date = item.takenAtMillis.takeIf { it > 0 }
                    ?.let { labels.date(Instant.ofEpochMilli(it).atZone(zone).toLocalDate()) } ?: noDate
                ChooseTile(item, date, labels, item.id in chosen) { onToggle(item.id) }
            }
        }
        FastScroller(state, labelAt = { null })
    }
}

@Composable
private fun ChooseTile(item: MediaItem, date: String, labels: DateLabels, chosen: Boolean, onToggle: () -> Unit) {
    val description = if (item.isVideo) {
        stringResource(R.string.photos_video_description, date, labels.length(item.durationMillis))
    } else {
        stringResource(R.string.photos_photo_description, date)
    }
    Box(
        Modifier
            .aspectRatio(1f)
            .clipToBounds()
            .toggleable(chosen, role = Role.Checkbox) { onToggle() }
            .semantics { contentDescription = description },
    ) {
        MediaThumbnail(item, Modifier.matchParentSize())
        if (chosen) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(TepalSizes.BadgeInset)
                    .size(TepalAlbumSizes.RadioSize)
                    .background(MaterialTheme.colorScheme.tertiary, CircleShape),
            ) {
                Icon(painterResource(R.drawable.ic_check), null, tint = MaterialTheme.colorScheme.onTertiary)
            }
        }
    }
}

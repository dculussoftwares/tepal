package com.dculus.tepal.feature.albums

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dculus.tepal.R
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.ui.DateLabels
import com.dculus.tepal.core.ui.FastScroller
import com.dculus.tepal.core.ui.LoadingPage
import com.dculus.tepal.core.ui.MessageCard
import com.dculus.tepal.core.ui.MessagePage
import com.dculus.tepal.core.ui.PhotoTile
import com.dculus.tepal.core.ui.PillButton
import com.dculus.tepal.core.ui.PillButtonColors
import com.dculus.tepal.core.ui.SubPageHeader
import com.dculus.tepal.core.ui.Swap
import com.dculus.tepal.core.ui.TepalSizes
import com.dculus.tepal.core.ui.pinchToResizeGrid
import com.dculus.tepal.core.ui.rememberGridColumns
import com.dculus.tepal.core.ui.rememberPinchGridState
import com.dculus.tepal.core.ui.selection.SelectButton
import com.dculus.tepal.core.ui.selection.SelectionState
import com.dculus.tepal.core.ui.selection.SelectionTopBar
import com.dculus.tepal.core.ui.selection.dragSelect
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId

@Composable
fun AlbumScreen(
    viewModel: AlbumViewModel,
    selection: SelectionState,
    onBack: () -> Unit,
    onOpen: (MediaItem) -> Unit,
    onAddPhotos: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    AlbumContent(
        state = state,
        selection = selection,
        isFavourites = viewModel.key == null,
        // Android lets apps add files only to some folders.
        canAdd = viewModel.key?.let { allows(it, photos = true, videos = false) } == true,
        onBack = onBack,
        onOpen = onOpen,
        onAddPhotos = onAddPhotos,
        modifier = modifier,
    )
}

@Composable
internal fun AlbumContent(
    state: AlbumUiState,
    selection: SelectionState,
    isFavourites: Boolean,
    canAdd: Boolean,
    onBack: () -> Unit,
    onOpen: (MediaItem) -> Unit,
    onAddPhotos: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val content = state as? AlbumUiState.Content
    // A photo that left the album, or is no longer a favourite, must not stay selected out of sight.
    LaunchedEffect(content?.items) {
        val items = content?.items ?: return@LaunchedEffect
        if (items.isEmpty()) selection.stop() else selection.retain(items.mapTo(HashSet()) { it.id })
    }
    val locale = LocalConfiguration.current.locales[0]
    val labels = remember(locale) { DateLabels(locale) }
    Column(modifier.fillMaxSize()) {
        Swap(
            showSecond = selection.active,
            first = {
                SubPageHeader(
                    title = if (isFavourites) stringResource(R.string.albums_favourites) else content?.name.orEmpty(),
                    subtitle = content?.let { subtitle(it, labels) },
                    onBack = onBack,
                ) {
                    if (!content?.items.isNullOrEmpty()) SelectButton(selection::start)
                }
            },
            second = { SelectionTopBar(content?.items.orEmpty(), selection) },
        )
        when {
            state == AlbumUiState.Unavailable -> MessagePage {
                MessageCard(
                    R.drawable.ic_broken,
                    stringResource(R.string.photos_failed_title),
                    stringResource(R.string.photos_failed_body),
                )
            }
            content == null -> LoadingPage()
            content.items.isEmpty() -> MessagePage {
                MessageCard(
                    R.drawable.ic_albums,
                    stringResource(R.string.album_empty_title),
                    stringResource(
                        if (isFavourites) R.string.album_empty_favourites else R.string.album_empty_body,
                    ),
                ) {
                    if (canAdd) {
                        PillButton(
                            stringResource(R.string.album_add_photos),
                            onAddPhotos,
                            Modifier.fillMaxWidth(),
                            icon = R.drawable.ic_add,
                        )
                    }
                }
            }
            else -> Grid(content.items, labels, selection, if (canAdd) onAddPhotos else null, onOpen)
        }
    }
}

@Composable
private fun subtitle(content: AlbumUiState.Content, labels: DateLabels): String {
    val count = pluralStringResource(R.plurals.photos_items, content.items.size, content.items.size)
    val from = content.from
    val to = content.to
    fun name(month: YearMonth) = labels.monthOfDay(month.atDay(1))
    return when {
        from == null || to == null -> count
        from == to -> stringResource(R.string.album_one_month, count, name(to))
        else -> stringResource(R.string.album_months, count, name(from), name(to))
    }
}

@Composable
private fun Grid(
    items: List<MediaItem>,
    labels: DateLabels,
    selection: SelectionState,
    onAddPhotos: (() -> Unit)?,
    onOpen: (MediaItem) -> Unit,
) {
    val state = rememberLazyGridState()
    val zone = remember { ZoneId.systemDefault() }
    val noDate = stringResource(R.string.photos_no_date)
    fun date(item: MediaItem) = item.takenAtMillis.takeIf { it > 0 }
        ?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalDate() }
    val leading = if (onAddPhotos != null) 1 else 0
    val pinch = rememberPinchGridState()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val columns = rememberGridColumns(maxWidth)
        Box(Modifier.fillMaxSize()) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(columns.count),
                state = state,
                contentPadding = PaddingValues(
                    start = TepalSizes.PhotoGridPadding,
                    end = TepalSizes.PhotoGridPadding,
                    bottom = TepalSizes.Space12,
                ),
                horizontalArrangement = Arrangement.spacedBy(TepalSizes.TileGap),
                verticalArrangement = Arrangement.spacedBy(TepalSizes.TileGap),
                modifier = Modifier
                    .fillMaxSize()
                    .dragSelect(state, selection, items, TepalSizes.PhotoGridPadding)
                    .pinchToResizeGrid(pinch, columns),
            ) {
                if (onAddPhotos != null) {
                    item(key = "add", span = { GridItemSpan(maxLineSpan) }) {
                        PillButton(
                            stringResource(R.string.album_add_photos),
                            onAddPhotos,
                            Modifier
                                .fillMaxWidth()
                                .padding(
                                    start = TepalSizes.PhotoGridHeaderInset,
                                    end = TepalSizes.PhotoGridHeaderInset,
                                    bottom = TepalSizes.Space8,
                                ),
                            icon = R.drawable.ic_add,
                            colors = PillButtonColors.of(
                                MaterialTheme.colorScheme.onSurface,
                                container = MaterialTheme.colorScheme.surfaceContainer,
                            ),
                        )
                    }
                }
                items(items, key = { it.id }, contentType = { "tile" }) { item ->
                    PhotoTile(
                        item,
                        date(item)?.let(labels::date) ?: noDate,
                        labels.length(item.durationMillis),
                        selection,
                        onOpen,
                        Modifier.aspectRatio(1f),
                    )
                }
            }
            FastScroller(
                state,
                labelAt = { i -> items.getOrNull(i - leading)?.let(::date)?.let { labels.month(YearMonth.from(it)) } },
            )
        }
    }
}

package com.dculus.tepal.feature.places

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.dculus.tepal.R
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.places.PlaceIndex
import com.dculus.tepal.core.ui.DateLabels
import com.dculus.tepal.core.ui.FastScroller
import com.dculus.tepal.core.ui.LibraryFailedPage
import com.dculus.tepal.core.ui.LoadingPage
import com.dculus.tepal.core.ui.MessageCard
import com.dculus.tepal.core.ui.MessagePage
import com.dculus.tepal.core.ui.PhotoTile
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

/** The photos taken in one town. */
@Composable
internal fun PlaceScreen(
    index: PlaceIndex,
    placeId: Int,
    selection: SelectionState,
    onBack: () -> Unit,
    onOpen: (MediaItem) -> Unit,
) {
    val group = remember(index, placeId) { index.places.firstOrNull { it.name.place.id == placeId } }
    val items = group?.items.orEmpty()
    // A photo that left the place must not stay selected out of sight.
    LaunchedEffect(index.ready, items) {
        if (!index.ready) return@LaunchedEffect
        if (items.isEmpty()) selection.stop() else selection.retain(items.mapTo(HashSet()) { it.id })
    }
    Column(Modifier.fillMaxSize()) {
        Swap(
            showSecond = selection.active,
            first = {
                SubPageHeader(
                    title = group?.name?.label ?: stringResource(R.string.places_title),
                    subtitle = group?.let { pluralStringResource(R.plurals.photos_items, items.size, items.size) },
                    onBack = onBack,
                ) {
                    if (items.isNotEmpty()) SelectButton(selection::start)
                }
            },
            second = { SelectionTopBar(items, selection) },
        )
        when {
            index.failed -> LibraryFailedPage()
            !index.ready -> LoadingPage()
            group == null -> MessagePage {
                MessageCard(
                    R.drawable.ic_viewer_location,
                    stringResource(R.string.places_gone_title),
                    stringResource(R.string.places_gone_body),
                )
            }
            else -> Grid(items, selection, onOpen)
        }
    }
}

@Composable
private fun Grid(items: List<MediaItem>, selection: SelectionState, onOpen: (MediaItem) -> Unit) {
    val state = rememberLazyGridState()
    val locale = LocalConfiguration.current.locales[0]
    val labels = remember(locale) { DateLabels(locale) }
    val zone = remember { ZoneId.systemDefault() }
    val noDate = stringResource(R.string.photos_no_date)
    fun date(item: MediaItem) = item.takenAtMillis.takeIf { it > 0 }
        ?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalDate() }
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
                labelAt = { i -> items.getOrNull(i)?.let(::date)?.let { labels.month(YearMonth.from(it)) } },
            )
        }
    }
}

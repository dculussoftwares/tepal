package com.dculus.tepal.feature.photos

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridItemInfo
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextOverflow
import com.dculus.tepal.core.places.PlaceName
import com.dculus.tepal.core.places.commonPlace
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import com.dculus.tepal.R
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.ui.DateLabels
import com.dculus.tepal.core.ui.FastScroller
import com.dculus.tepal.core.ui.PhotoTile
import com.dculus.tepal.core.ui.TepalSizes
import com.dculus.tepal.core.ui.selection.LARGE_TEXT
import com.dculus.tepal.core.ui.selection.SelectionState
import com.dculus.tepal.core.ui.selection.SelectionTextButton
import com.dculus.tepal.core.ui.selection.dragSelect
import java.time.YearMonth

@Composable
internal fun DaysGrid(
    timeline: Timeline,
    index: DaysIndex,
    columns: Int,
    state: LazyGridState,
    labels: DateLabels,
    banner: (@Composable () -> Unit)?,
    selection: SelectionState,
    onOpen: (MediaItem) -> Unit,
    modifier: Modifier = Modifier,
    gridModifier: Modifier = Modifier,
    placeNames: () -> Map<Long, PlaceName> = { emptyMap() },
    offer: (@Composable () -> Unit)? = null,
    memories: (@Composable () -> Unit)? = null,
) {
    val noDate = stringResource(R.string.photos_no_date)
    val days = timeline.days
    val gap = with(LocalDensity.current) { TepalSizes.TileGap.toPx() }
    val mosaicIdAt = { info: LazyGridItemInfo, at: Offset ->
        if (info.key == MOSAIC_KEY) {
            val tile = mosaicTile(at, info.size.width.toFloat(), gap)
            days.getOrNull(index.mosaicDay)?.items?.getOrNull(tile)?.id
        } else {
            info.key as? Long
        }
    }
    Box(modifier.fillMaxSize()) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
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
                .dragSelect(state, selection, timeline.items, TepalSizes.PhotoGridPadding, mosaicIdAt)
                .then(gridModifier),
        ) {
            if (banner != null) {
                item(key = "banner", span = { GridItemSpan(maxLineSpan) }, contentType = "banner") {
                    Box(Modifier.padding(horizontal = TepalSizes.PhotoGridHeaderInset, vertical = TepalSizes.Space4)) {
                        banner()
                    }
                }
            }
            if (offer != null) {
                item(key = "offer", span = { GridItemSpan(maxLineSpan) }, contentType = "offer") {
                    Box(Modifier.padding(horizontal = TepalSizes.PhotoGridHeaderInset, vertical = TepalSizes.Space4)) {
                        offer()
                    }
                }
            }
            if (memories != null) {
                item(key = "memories", span = { GridItemSpan(maxLineSpan) }, contentType = "memories") { memories() }
            }
            days.forEachIndexed { number, day ->
                // Worded only for what is on screen: a large library has thousands of days.
                val date = { day.date?.let(labels::date) ?: noDate }
                item(key = "day ${day.date}", span = { GridItemSpan(maxLineSpan) }, contentType = "header") {
                    DayHeader(day, labels, selection, placeNames)
                }
                var tiles = day.items
                if (number == index.mosaicDay) {
                    val large = tiles.take(MOSAIC_ITEMS)
                    tiles = tiles.subList(MOSAIC_ITEMS, tiles.size)
                    item(key = MOSAIC_KEY, span = { GridItemSpan(maxLineSpan) }, contentType = "mosaic") {
                        Mosaic {
                            large.forEach { item ->
                                PhotoTile(
                                    item,
                                    date(),
                                    labels.length(item.durationMillis),
                                    selection,
                                    onOpen,
                                )
                            }
                        }
                    }
                }
                items(tiles, key = { it.id }, contentType = { "tile" }) { item ->
                    PhotoTile(item, date(), labels.length(item.durationMillis), selection, onOpen, Modifier.aspectRatio(1f))
                }
            }
        }
        FastScroller(
            state,
            labelAt = { i -> index.dayAt(i)?.date?.let { labels.month(YearMonth.from(it)) } },
        )
    }
}

@Composable
private fun DayHeader(
    day: DayGroup,
    labels: DateLabels,
    selection: SelectionState,
    placeNames: () -> Map<Long, PlaceName>,
) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val date = day.date
    val selectDay: @Composable () -> Unit = {
        SelectDayButton(day, date?.let(labels::date) ?: stringResource(R.string.photos_no_date), selection)
    }
    // With large text the button goes under the date, which would otherwise break mid-word.
    val stacked = selection.active && LocalDensity.current.fontScale >= LARGE_TEXT
    FlowRow(
        maxItemsInEachRow = if (stacked) 1 else Int.MAX_VALUE,
        itemVerticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(TepalSizes.Space12),
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = TepalSizes.PhotoGridHeaderInset,
                end = TepalSizes.PhotoGridHeaderInset,
                top = TepalSizes.Space12,
                bottom = TepalSizes.Space4,
            )
            .heightIn(min = TepalSizes.MinTouchTarget),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(TepalSizes.Space12),
            modifier = Modifier
                .weight(1f)
                .semantics(mergeDescendants = true) { heading() },
        ) {
            if (date != null) {
                Text(labels.dayNumber(date), style = MaterialTheme.typography.displayMedium)
            }
            Column(Modifier.weight(1f)) {
                Text(
                    date?.let(labels::weekday) ?: stringResource(R.string.photos_no_date),
                    style = MaterialTheme.typography.titleMedium,
                )
                if (date != null) UnderWeekday(day, labels.monthOfDay(date), placeNames)
            }
        }
        if (selection.active) {
            selectDay()
        } else {
            Text(
                pluralStringResource(R.plurals.photos_items, day.items.size, day.items.size),
                style = MaterialTheme.typography.bodyMedium,
                color = muted,
            )
        }
    }
}

/**
 * The month, or the day's place once it is known. The month keeps its room either way, so that a name arriving
 * moves nothing.
 */
@Composable
private fun UnderWeekday(day: DayGroup, month: String, placeNames: () -> Map<Long, PlaceName>) {
    val place by remember(day, placeNames) {
        derivedStateOf { commonPlace(day.items.asSequence().map { it.id }, placeNames()) }
    }
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    // As wide as the column, not as the month: a place name is usually longer.
    Box(Modifier.fillMaxWidth()) {
        Text(
            month,
            style = MaterialTheme.typography.bodySmall,
            color = muted,
            modifier = if (place == null) Modifier else Modifier.alpha(0f).clearAndSetSemantics {},
        )
        place?.let {
            Text(
                it,
                style = MaterialTheme.typography.bodySmall,
                color = muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.matchParentSize(),
            )
        }
    }
}

/** Selects the whole day, or clears it when it is all selected. */
@Composable
private fun SelectDayButton(day: DayGroup, date: String, selection: SelectionState) {
    val all by remember(day, selection) { derivedStateOf { day.items.all { it.id in selection.ids } } }
    val label = stringResource(if (all) R.string.select_clear_day else R.string.select_all_of_day, date)
    SelectionTextButton(
        text = stringResource(if (all) R.string.select_day_clear else R.string.select_day),
        onClick = {
            val ids = day.items.map { it.id }
            if (all) selection.remove(ids) else selection.add(ids)
        },
        modifier = Modifier.semantics { contentDescription = label },
    )
}

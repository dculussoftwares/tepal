package com.dculus.tepal.feature.photos

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import com.dculus.tepal.R
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.ui.DateLabels
import com.dculus.tepal.core.ui.FastScroller
import com.dculus.tepal.core.ui.PhotoTile
import com.dculus.tepal.core.ui.TepalRadii
import com.dculus.tepal.core.ui.TepalSizes
import java.time.YearMonth

@Composable
internal fun DaysGrid(
    days: List<DayGroup>,
    index: DaysIndex,
    columns: Int,
    state: LazyGridState,
    labels: DateLabels,
    banner: (@Composable () -> Unit)?,
    onOpen: (MediaItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    val noDate = stringResource(R.string.photos_no_date)
    Box(modifier.fillMaxSize()) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            state = state,
            contentPadding = PaddingValues(
                start = TepalSizes.ScreenPadding,
                end = TepalSizes.ScreenPadding,
                bottom = TepalSizes.Space12,
            ),
            horizontalArrangement = Arrangement.spacedBy(TepalSizes.TileGap),
            verticalArrangement = Arrangement.spacedBy(TepalSizes.TileGap),
            modifier = Modifier.fillMaxSize(),
        ) {
            if (banner != null) {
                item(key = "banner", span = { GridItemSpan(maxLineSpan) }, contentType = "banner") { banner() }
            }
            days.forEachIndexed { number, day ->
                // Worded only for what is on screen: a large library has thousands of days.
                val date = { day.date?.let(labels::date) ?: noDate }
                item(key = "day ${day.date}", span = { GridItemSpan(maxLineSpan) }, contentType = "header") {
                    DayHeader(day, labels)
                }
                var tiles = day.items
                if (number == index.mosaicDay) {
                    val large = tiles.take(MOSAIC_ITEMS)
                    tiles = tiles.subList(MOSAIC_ITEMS, tiles.size)
                    item(key = "mosaic", span = { GridItemSpan(maxLineSpan) }, contentType = "mosaic") {
                        Mosaic {
                            large.forEachIndexed { i, item ->
                                PhotoTile(
                                    item,
                                    date(),
                                    labels.length(item.durationMillis),
                                    onOpen,
                                    radius = if (i == 0) TepalRadii.LargeTile else TepalRadii.PhotoTile,
                                )
                            }
                        }
                    }
                }
                items(tiles, key = { it.id }, contentType = { "tile" }) { item ->
                    PhotoTile(item, date(), labels.length(item.durationMillis), onOpen, Modifier.aspectRatio(1f))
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
private fun DayHeader(day: DayGroup, labels: DateLabels) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(TepalSizes.Space12),
        modifier = Modifier
            .fillMaxWidth()
            // With the grid's own gap above, the design's 14 dp.
            .padding(top = TepalSizes.Space8)
            .semantics(mergeDescendants = true) { heading() },
    ) {
        val date = day.date
        if (date != null) {
            Text(labels.dayNumber(date), style = MaterialTheme.typography.displayMedium)
        }
        Column(Modifier.weight(1f)) {
            Text(
                date?.let(labels::weekday) ?: stringResource(R.string.photos_no_date),
                style = MaterialTheme.typography.titleMedium,
            )
            if (date != null) {
                Text(labels.monthOfDay(date), style = MaterialTheme.typography.bodySmall, color = muted)
            }
        }
        Text(
            pluralStringResource(R.plurals.photos_items, day.items.size, day.items.size),
            style = MaterialTheme.typography.bodyMedium,
            color = muted,
        )
    }
}

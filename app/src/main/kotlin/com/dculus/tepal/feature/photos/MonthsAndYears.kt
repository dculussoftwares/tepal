package com.dculus.tepal.feature.photos

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import com.dculus.tepal.R
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.ui.DateLabels
import com.dculus.tepal.core.ui.MediaThumbnail
import com.dculus.tepal.core.ui.TepalRadii
import com.dculus.tepal.core.ui.TepalSizes

private const val MONTH_COVERS = 4

/** A few pictures from across the month, not only its last afternoon. */
internal fun coversOf(items: List<MediaItem>): List<MediaItem> =
    if (items.size <= MONTH_COVERS) items else List(MONTH_COVERS) { items[it * items.size / MONTH_COVERS] }

@Composable
internal fun MonthsList(
    months: List<MonthGroup>,
    state: LazyListState,
    labels: DateLabels,
    banner: (@Composable () -> Unit)?,
    onMonth: (index: Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val noDate = stringResource(R.string.photos_no_date)
    CardList(state, banner, modifier) {
        itemsIndexed(months, key = { _, it -> "month ${it.month}" }, contentType = { _, _ -> "month" }) { i, month ->
            MonthCard(
                title = month.month?.let(labels::month) ?: noDate,
                items = month.items,
                onClick = { onMonth(i) },
            )
        }
    }
}

@Composable
internal fun YearsList(
    years: List<YearGroup>,
    state: LazyListState,
    labels: DateLabels,
    banner: (@Composable () -> Unit)?,
    onYear: (index: Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val noDate = stringResource(R.string.photos_no_date)
    CardList(state, banner, modifier) {
        itemsIndexed(years, key = { _, it -> "year ${it.year}" }, contentType = { _, _ -> "year" }) { i, year ->
            YearCard(
                title = year.year?.let(labels::year) ?: noDate,
                items = year.items,
                onClick = { onYear(i) },
            )
        }
    }
}

@Composable
private fun CardList(
    state: LazyListState,
    banner: (@Composable () -> Unit)?,
    modifier: Modifier,
    content: LazyListScope.() -> Unit,
) {
    LazyColumn(
        state = state,
        contentPadding = PaddingValues(
            start = TepalSizes.ScreenPadding,
            end = TepalSizes.ScreenPadding,
            top = TepalSizes.Space14,
            bottom = TepalSizes.Space12,
        ),
        verticalArrangement = Arrangement.spacedBy(TepalSizes.Space12),
        modifier = modifier.fillMaxSize(),
    ) {
        if (banner != null) item(key = "banner", contentType = "banner") { banner() }
        content()
    }
}

@Composable
private fun MonthCard(title: String, items: List<MediaItem>, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(TepalRadii.Card),
        color = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column(Modifier.padding(TepalSizes.Space14)) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(TepalSizes.Space8),
                modifier = Modifier.padding(horizontal = TepalSizes.Space4).padding(bottom = TepalSizes.Space10),
            ) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f).alignByBaseline().semantics { heading() },
                )
                Text(
                    pluralStringResource(R.plurals.photos_items, items.size, items.size),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.alignByBaseline(),
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(TepalSizes.MonthTileGap)) {
                val covers = coversOf(items)
                covers.forEach {
                    MediaThumbnail(
                        it,
                        Modifier
                            .weight(1f)
                            .height(TepalSizes.MonthTileHeight)
                            .clip(RoundedCornerShape(TepalRadii.SmallTile)),
                    )
                }
                // Keeps the tiles the same size in a month with only one or two.
                repeat(MONTH_COVERS - covers.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun YearCard(title: String, items: List<MediaItem>, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(TepalRadii.Card),
        color = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(TepalSizes.Space16),
            modifier = Modifier.fillMaxWidth().padding(TepalSizes.Space14),
        ) {
            Column(Modifier.weight(1f).padding(start = TepalSizes.Space8)) {
                Text(
                    title,
                    style = MaterialTheme.typography.displaySmall,
                    modifier = Modifier.semantics { heading() },
                )
                Text(
                    pluralStringResource(R.plurals.photos_items, items.size, items.size),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            val cover = items.firstOrNull { it.isFavourite } ?: items.first()
            MediaThumbnail(
                cover,
                Modifier
                    .size(TepalSizes.YearCoverWidth, TepalSizes.YearCoverHeight)
                    .clip(RoundedCornerShape(TepalRadii.Cover)),
            )
        }
    }
}

package com.dculus.tepal.feature.search

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridItemSpanScope
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import com.dculus.tepal.R
import com.dculus.tepal.core.describe.DescribeState
import com.dculus.tepal.core.describe.Described
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.models.PackState
import com.dculus.tepal.core.places.PlaceGroup
import com.dculus.tepal.core.ui.MediaThumbnail
import com.dculus.tepal.core.ui.PillButton
import com.dculus.tepal.core.ui.TepalColors
import com.dculus.tepal.core.ui.TepalDescribeSizes
import com.dculus.tepal.core.ui.TepalRadii
import com.dculus.tepal.core.ui.TepalSizes

/** Says what search by description is, while it is off. */
@Composable
internal fun DescribeCard(onSee: () -> Unit, onClose: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(TepalRadii.Card),
        color = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(TepalSizes.Space12),
            modifier = Modifier.padding(start = TepalSizes.Space20, bottom = TepalSizes.Space20),
        ) {
            // The close button brings its own space around the cross, so the top and end have none here.
            Row {
                Box(Modifier.weight(1f).padding(top = TepalSizes.Space20)) {
                    CircledIcon(R.drawable.ic_search, TepalSizes.MinTouchTarget)
                }
                IconButton(onClose, Modifier.size(TepalSizes.MinTouchTarget)) {
                    Icon(painterResource(R.drawable.ic_select_close), stringResource(R.string.describe_card_close))
                }
            }
            Column(
                verticalArrangement = Arrangement.spacedBy(TepalSizes.Space4),
                modifier = Modifier.padding(end = TepalSizes.Space20),
            ) {
                Text(
                    stringResource(R.string.describe_card_title),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.semantics { heading() },
                )
                Text(
                    stringResource(R.string.describe_card_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            PillButton(
                stringResource(R.string.describe_card_see),
                onSee,
                Modifier.fillMaxWidth().padding(end = TepalSizes.Space20),
            )
        }
    }
}

/** How far it is, until every photo has been checked. Leads to the page that says more. */
@Composable
internal fun DescribeProgress(state: DescribeState, onOpen: () -> Unit) {
    val (title, hint) = when (state) {
        DescribeState.Unknown, DescribeState.Off -> return
        is DescribeState.Getting ->
            stringResource(
                if (state.pack is PackState.Failed) R.string.describe_row_failed else R.string.describe_row_getting,
            ) to null
        is DescribeState.On -> {
            if (state.activity == DescribeState.On.Activity.Done) return
            pluralStringResource(R.plurals.describe_checked_of, state.total, state.checked, state.total) to
                if (state.checked > 0) stringResource(R.string.describe_row_hint) else null
        }
    }
    Surface(
        onClick = onOpen,
        shape = RoundedCornerShape(TepalRadii.LargeTile),
        color = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.fillMaxWidth().semantics { role = Role.Button },
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(TepalSizes.Space12),
            modifier = Modifier.heightIn(min = TepalDescribeSizes.RowHeight).padding(TepalSizes.Space8),
        ) {
            CircledIcon(R.drawable.ic_describe_clock, TepalSizes.MinTouchTarget)
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                if (hint != null) {
                    Text(
                        hint,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Icon(
                painterResource(R.drawable.ic_chevron),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(end = TepalSizes.Space8).size(TepalSizes.ButtonIcon),
            )
        }
    }
}

/** The places with the most photos, each with its newest one. */
@Composable
internal fun PlaceTiles(places: List<PlaceGroup>, onOpen: (Int) -> Unit) {
    // Large text gets wider tiles, so that names stay whole.
    val large = LocalDensity.current.fontScale >= TepalDescribeSizes.LARGE_TEXT
    val across = TepalDescribeSizes.PLACES_ACROSS - if (large) 1 else 0
    places.take(TepalDescribeSizes.PLACES_ACROSS).chunked(across).forEach { line ->
        Row(horizontalArrangement = Arrangement.spacedBy(TepalSizes.Space8)) {
            line.forEach { PlaceTile(it, onOpen, Modifier.weight(1f)) }
            // Fewer places keep their size.
            repeat(across - line.size) { Box(Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun PlaceTile(group: PlaceGroup, onOpen: (Int) -> Unit, modifier: Modifier) {
    Box(
        modifier
            .height(TepalDescribeSizes.PlaceHeight)
            .clip(RoundedCornerShape(TepalRadii.IconBox))
            .clickable(role = Role.Button) { onOpen(group.name.place.id) },
    ) {
        MediaThumbnail(group.items.first(), Modifier.matchParentSize())
        Text(
            group.name.place.town,
            style = MaterialTheme.typography.labelLarge,
            color = TepalColors.OnDark,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Transparent, TepalColors.PictureShade)))
                .padding(
                    start = TepalSizes.Space12,
                    end = TepalSizes.Space8,
                    top = TepalDescribeSizes.PlaceNameTop,
                    bottom = TepalSizes.Space8,
                ),
        )
    }
}

/** The photos found by description, below the sure results. [tile] draws one, with the corners it is given. */
internal fun LazyGridScope.described(
    found: Described,
    state: DescribeState,
    firstButton: (@Composable () -> Unit)?,
    tile: @Composable (MediaItem, Modifier, large: Boolean) -> Unit,
    small: Modifier,
) {
    if (found.isEmpty) return
    val wide: LazyGridItemSpanScope.() -> GridItemSpan = { GridItemSpan(maxLineSpan) }
    if (found.best.isNotEmpty()) {
        item(key = "best", span = wide) { Header(R.string.describe_best, found.best.size, null, firstButton) }
        if (found.best.size == 1) {
            item(key = found.best[0].id, span = wide, contentType = "large") {
                tile(
                    found.best[0],
                    Modifier
                        .padding(horizontal = TepalSizes.PhotoGridHeaderInset)
                        .fillMaxWidth()
                        .height(TepalDescribeSizes.OnlyMatchHeight),
                    true,
                )
            }
        } else {
            items(found.best, key = { it.id }, contentType = { "tile" }) { tile(it, small, false) }
        }
    }
    if (found.maybe.isNotEmpty()) {
        item(key = "maybe", span = wide) {
            Header(
                R.string.describe_maybe,
                found.maybe.size,
                R.string.describe_maybe_hint,
                firstButton.takeIf { found.best.isEmpty() },
            )
        }
        items(found.maybe, key = { it.id }, contentType = { "tile" }) { tile(it, small, false) }
    }
    if (state is DescribeState.On && state.checked < state.total) {
        item(key = "soFar", span = wide) { SoFar(state, Modifier.padding(TepalSizes.PhotoGridHeaderInset)) }
    }
}

@Composable
internal fun SoFar(state: DescribeState.On, modifier: Modifier = Modifier) {
    Text(
        pluralStringResource(R.plurals.describe_so_far, state.total, state.checked, state.total),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier,
    )
}

@Composable
private fun Header(title: Int, count: Int, hint: Int?, button: (@Composable () -> Unit)?) {
    Column(
        Modifier.padding(
            start = TepalSizes.PhotoGridHeaderInset,
            end = TepalSizes.PhotoGridHeaderInset,
            top = TepalSizes.Space12,
            bottom = TepalSizes.Space10,
        ),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(TepalSizes.Space12),
        ) {
            Text(
                stringResource(title),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f).semantics {
                    heading()
                    liveRegion = LiveRegionMode.Polite
                },
            )
            Text(
                pluralStringResource(R.plurals.describe_photos, count, count),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            button?.invoke()
        }
        if (hint != null) {
            Text(
                stringResource(hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

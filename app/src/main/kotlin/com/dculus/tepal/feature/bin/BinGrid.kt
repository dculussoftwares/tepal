package com.dculus.tepal.feature.bin

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.dculus.tepal.core.ui.LoadingPage
import com.dculus.tepal.core.ui.LocalTepalPalette
import com.dculus.tepal.R
import com.dculus.tepal.core.media.MediaItem
import androidx.compose.ui.unit.dp
import com.dculus.tepal.core.ui.MediaThumbnail
import com.dculus.tepal.core.ui.TepalColors
import com.dculus.tepal.core.ui.TepalSizes
import com.dculus.tepal.core.ui.pinchToResizeGrid
import com.dculus.tepal.core.ui.rememberGridColumns
import com.dculus.tepal.core.ui.rememberPinchGridState
import com.dculus.tepal.core.ui.selection.SelectedCheck
import com.dculus.tepal.core.ui.selection.SelectionState
import com.dculus.tepal.core.ui.selection.dragSelect
import com.dculus.tepal.core.ui.selection.selectionRing
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** An item with this many days or fewer gets a red badge. */
private const val URGENT_DAYS = 2

@Composable
internal fun BinBody(state: BinState, selection: SelectionState, actions: BinActions, modifier: Modifier = Modifier) {
    val items = state.items
    when {
        items == null && state.failed -> Page(modifier) {
            BinMessageCard(
                R.drawable.ic_broken,
                stringResource(R.string.bin_failed_title),
                stringResource(R.string.bin_failed_body),
                stringResource(R.string.bin_try_again),
                actions.onRetry,
            )
        }
        items == null -> LoadingPage(modifier)
        items.isEmpty() -> Page(modifier) {
            if (state.partial) PartialLine()
            BinMessageCard(
                R.drawable.ic_viewer_delete,
                stringResource(R.string.bin_nothing_title),
                stringResource(R.string.bin_nothing_body),
                stringResource(R.string.bin_back_to_albums),
                actions.onBack,
            )
        }
        else -> Grid(items, state, selection, modifier)
    }
}

@Composable
private fun Page(modifier: Modifier, content: @Composable () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(TepalSizes.Space16),
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = TepalSizes.ScreenPadding, vertical = TepalSizes.Space16),
    ) {
        content()
    }
}

@Composable
private fun PartialLine() {
    Text(
        stringResource(R.string.bin_partial),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun Grid(items: List<MediaItem>, state: BinState, selection: SelectionState, modifier: Modifier) {
    val grid = rememberLazyGridState()
    // "Days left" is about today, which may have changed while the app was away.
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    var zone by remember { mutableStateOf(ZoneId.systemDefault()) }
    LifecycleResumeEffect(Unit) {
        now = System.currentTimeMillis()
        zone = ZoneId.systemDefault()
        onPauseOrDispose {}
    }
    val pinch = rememberPinchGridState()
    BoxWithConstraints(modifier.fillMaxSize()) {
        val columns = rememberGridColumns(maxWidth)
        LazyVerticalGrid(
            columns = GridCells.Fixed(columns.count),
            state = grid,
            contentPadding = PaddingValues(
                start = TepalSizes.PhotoGridPadding,
                end = TepalSizes.PhotoGridPadding,
                bottom = TepalSizes.Space12,
            ),
            horizontalArrangement = Arrangement.spacedBy(TepalSizes.TileGap),
            verticalArrangement = Arrangement.spacedBy(TepalSizes.TileGap),
            modifier = Modifier
                .fillMaxSize()
                .dragSelect(grid, selection, items, TepalSizes.PhotoGridPadding)
                .pinchToResizeGrid(pinch, columns),
        ) {
            item(key = "card", span = { GridItemSpan(maxLineSpan) }, contentType = "card") {
                Column(
                    verticalArrangement = Arrangement.spacedBy(TepalSizes.Space8),
                    modifier = Modifier.padding(
                        start = TepalSizes.PhotoGridHeaderInset,
                        end = TepalSizes.PhotoGridHeaderInset,
                        bottom = TepalSizes.Space8,
                    ),
                ) {
                    BinCard(items.size, state.totalBytes, selection)
                    if (state.partial) PartialLine()
                }
            }
            items(items, key = { it.id }, contentType = { "tile" }) { item ->
                BinTile(item, daysLeft(item.binExpiresAtSeconds, now, zone), selection)
            }
        }
    }
}

@Composable
private fun BinTile(item: MediaItem, days: Int?, selection: SelectionState) {
    val selected by remember(item.id, selection) { derivedStateOf { item.id in selection.ids } }
    val date = remember(item.takenAtMillis) {
        java.time.Instant.ofEpochMilli(item.takenAtMillis).atZone(ZoneId.systemDefault()).toLocalDate()
            .format(DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG))
    }
    val kind = stringResource(if (item.isVideo) R.string.bin_video else R.string.bin_photo, date)
    val left = when (days) {
        null -> null
        0 -> stringResource(R.string.bin_last_day)
        else -> pluralStringResource(R.plurals.bin_days_left, days, days)
    }
    val description = listOfNotNull(kind, left).joinToString()
    val palette = LocalTepalPalette.current
    Box(
        Modifier
            .aspectRatio(1f)
            .selectionRing(selected, 0.dp)
            .clipToBounds()
            .clickable { selection.toggle(item.id) }
            .clearAndSetSemantics {
                contentDescription = description
                role = Role.Checkbox
                this.selected = selected
                toggleableState = ToggleableState(selected)
                onClick {
                    selection.toggle(item.id)
                    true
                }
            },
    ) {
        MediaThumbnail(item, Modifier.matchParentSize())
        if (item.isVideo) {
            Icon(
                painterResource(R.drawable.ic_play),
                contentDescription = null,
                tint = palette.onBar,
                modifier = Modifier
                    .padding(TepalSizes.BadgeInset)
                    .background(palette.bar, CircleShape)
                    .padding(TepalSizes.Space4)
                    .size(TepalSizes.BadgeIcon),
            )
        }
        if (days != null) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(TepalSizes.BadgeInset)
                    .background(if (days <= URGENT_DAYS) TepalColors.AlertRed else palette.bar, CircleShape)
                    .heightIn(min = TepalSizes.BadgeHeight)
                    .padding(horizontal = TepalSizes.Space8),
            ) {
                Text(
                    if (days == 0) stringResource(R.string.bin_today) else pluralStringResource(R.plurals.bin_days, days, days),
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.onBar,
                )
            }
        }
        if (selected) SelectedCheck(Modifier.align(Alignment.TopEnd))
    }
}

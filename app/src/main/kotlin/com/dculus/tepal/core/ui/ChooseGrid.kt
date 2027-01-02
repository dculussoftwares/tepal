package com.dculus.tepal.core.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.dculus.tepal.R
import com.dculus.tepal.core.media.MediaItem
import java.time.Instant
import java.time.ZoneId

/** A grid to pick from: a tap chooses or lets go, and nothing opens. */
@Composable
fun ChooseGrid(items: List<MediaItem>, chosen: Set<Long>, onToggle: (Long) -> Unit) {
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

package com.dculus.tepal.feature.viewer

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import coil3.compose.AsyncImage
import com.dculus.tepal.R
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.ui.LocalTepalPalette
import com.dculus.tepal.core.ui.TepalColors
import com.dculus.tepal.core.ui.TepalSizes
import com.dculus.tepal.core.ui.TepalViewerSizes
import com.dculus.tepal.core.ui.thumbnailRequest
import kotlin.math.abs

private const val ANIMATE_WITHIN = 8

/** A lazy row, so only the handful of thumbnails on screen exist however large the library is. */
@Composable
fun FilmStrip(
    items: List<MediaItem>,
    current: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    onInteractingChanged: (Boolean) -> Unit = {},
) {
    val latestInteracting by rememberUpdatedState(onInteractingChanged)
    BoxWithConstraints(modifier.fillMaxWidth().height(TepalViewerSizes.StripHeight)) {
        val state = rememberLazyListState(current.coerceAtLeast(0))
        val scrolling = state.isScrollInProgress
        LaunchedEffect(scrolling) { latestInteracting(scrolling) }
        DisposableEffect(Unit) { onDispose { latestInteracting(false) } }
        // Padding of half the width puts the current item, and also the first and last, in the middle.
        val side = ((maxWidth - TepalViewerSizes.StripCurrentWidth) / 2).coerceAtLeast(TepalViewerSizes.StripGap)
        LaunchedEffect(current, items.size, side) {
            if (current !in items.indices) return@LaunchedEffect
            if (abs(state.firstVisibleItemIndex - current) <= ANIMATE_WITHIN) {
                state.animateScrollToItem(current)
            } else {
                state.scrollToItem(current)
            }
        }
        LazyRow(
            state = state,
            contentPadding = PaddingValues(horizontal = side),
            horizontalArrangement = Arrangement.spacedBy(TepalViewerSizes.StripGap),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxSize(),
        ) {
            itemsIndexed(items, key = { _, item -> item.id }) { index, item ->
                Thumbnail(item, index, items.size, selected = index == current, onSelect)
            }
        }
    }
}

@Composable
private fun Thumbnail(item: MediaItem, index: Int, count: Int, selected: Boolean, onSelect: (Int) -> Unit) {
    val context = LocalContext.current
    val sizePx = with(LocalDensity.current) { TepalViewerSizes.StripCurrentHeight.roundToPx() }
    val shape = RoundedCornerShape(
        if (selected) TepalViewerSizes.StripCurrentRadius else TepalViewerSizes.StripItemRadius,
    )
    val label = stringResource(R.string.viewer_thumbnail_position, index + 1, count)
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            // The picture is narrower than a finger, so the touch area takes the full height of the strip.
            .width(if (selected) TepalViewerSizes.StripCurrentWidth else TepalViewerSizes.StripItemWidth)
            .height(TepalSizes.MinTouchTarget.coerceAtLeast(TepalViewerSizes.StripHeight))
            .clickable(role = Role.Image) { onSelect(index) }
            .semantics {
                contentDescription = label
                this.selected = selected
            },
    ) {
        AsyncImage(
            model = remember(item.uri, item.modifiedAtSeconds, sizePx) {
                thumbnailRequest(context, item, sizePx)
            },
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(
                    if (selected) TepalViewerSizes.StripCurrentWidth else TepalViewerSizes.StripItemWidth,
                    if (selected) TepalViewerSizes.StripCurrentHeight else TepalViewerSizes.StripItemHeight,
                )
                .then(if (selected) Modifier.border(TepalViewerSizes.StripRing, TepalColors.HeroGreen, shape) else Modifier)
                .clip(shape)
                // Visible as a tile even when there is no picture to show.
                .background(LocalTepalPalette.current.bar),
        )
    }
}

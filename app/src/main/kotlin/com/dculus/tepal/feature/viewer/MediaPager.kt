package com.dculus.tepal.feature.viewer

import android.text.format.DateFormat
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.dculus.tepal.R
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.ui.TepalViewerSizes
import java.util.Date
import kotlinx.coroutines.flow.filterNotNull

/**
 * Keeps [pagerState] and [ViewerState.currentId] together. The list can change under the pager at any time, so it
 * only reports the page it really shows, and only once it has moved to where the state says.
 */
@Composable
fun PagerSync(state: ViewerState, pagerState: PagerState, onSettled: (Long) -> Unit) {
    val items = state.items
    val latest by rememberUpdatedState(items)
    var synced by remember { mutableStateOf<List<MediaItem>?>(null) }
    LaunchedEffect(items, state.jumps) {
        val index = items.indexOfFirst { it.id == state.currentId }
        if (index >= 0 && index != pagerState.currentPage) pagerState.scrollToPage(index)
        synced = items
    }
    LaunchedEffect(pagerState) {
        snapshotFlow {
            if (synced !== latest) return@snapshotFlow null
            val settled = pagerState.settledPage
            // The key of the page that is laid out, not the item now at that number.
            pagerState.layoutInfo.visiblePagesInfo.firstOrNull { it.index == settled }?.key as? Long
        }.filterNotNull().collect(onSettled)
    }
}

@Composable
fun MediaPager(
    items: List<MediaItem>,
    pagerState: PagerState,
    controls: Boolean,
    playback: VideoPlayback?,
    location: LocationAccess,
    onTap: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    HorizontalPager(
        state = pagerState,
        key = { items.getOrNull(it)?.id ?: -it.toLong() },
        pageSpacing = TepalViewerSizes.PageSpacing,
        beyondViewportPageCount = 1,
        modifier = modifier,
    ) { page ->
        val item = items.getOrNull(page) ?: return@HorizontalPager
        val date = DateFormat.getLongDateFormat(context).format(Date(item.takenAtMillis))
        val description = stringResource(
            if (item.isVideo) R.string.viewer_video_description else R.string.viewer_photo_description,
            date,
        )
        val settled = pagerState.settledPage == page
        // A zoomed or resizing picture must never spill over the page beside it.
        Box(Modifier.fillMaxSize().clipToBounds()) {
            if (item.isVideo) {
                VideoPage(item, playback?.takeIf { settled && it.id == item.id }, controls, description, onTap)
            } else {
                PhotoPage(item, settled, rounded = controls, description, location, onTap)
            }
        }
    }
}

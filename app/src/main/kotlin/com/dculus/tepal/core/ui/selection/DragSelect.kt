package com.dculus.tepal.core.ui.selection

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.grid.LazyGridItemInfo
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.ui.TepalSelectionSizes

/**
 * Long press starts selecting, dragging on from there selects a range, and the grid scrolls when the finger is near
 * its top or bottom.
 *
 * We have our own gesture because drag-select libraries count one selectable item per grid item, and our grids also
 * have headers and a block of several photos in one item.
 *
 * Put it on the grid itself. By default a grid item is selectable when its key is the id of a [MediaItem];
 * [idIn] finds the one under the finger in a block holding several. [startPadding] is the grid's content padding.
 */
fun Modifier.dragSelect(
    grid: LazyGridState,
    selection: SelectionState,
    items: List<MediaItem>,
    startPadding: Dp,
    idIn: (LazyGridItemInfo, Offset) -> Long? = { info, _ -> info.key as? Long },
): Modifier = composed {
    val density = LocalDensity.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val haptics = LocalHapticFeedback.current
    val currentItems by rememberUpdatedState(items)
    val currentIdIn by rememberUpdatedState(idIn)
    val drag = remember(selection) { DragInProgress() }

    fun idAt(position: Offset, width: Int): Long? {
        val info = grid.layoutInfo
        // Item offsets count from the start of the content, in reading direction.
        val x = (if (rtl) width - position.x else position.x) - with(density) { startPadding.toPx() }
        val y = position.y - info.beforeContentPadding
        val hit = info.visibleItemsInfo.firstOrNull {
            x >= it.offset.x && x < it.offset.x + it.size.width && y >= it.offset.y && y < it.offset.y + it.size.height
        } ?: return null
        return currentIdIn(hit, Offset(x - hit.offset.x, y - hit.offset.y))
    }

    fun moveTo(position: Offset) {
        val id = idAt(position, drag.width) ?: return
        drag.range?.moveTo(id, currentItems)
    }

    LaunchedEffect(drag.speed != 0f) {
        if (drag.speed == 0f) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            grid.scrollBy(drag.speed * (now - last) / 1e9f)
            last = now
            moveTo(drag.position)
        }
    }

    Modifier.pointerInput(grid, selection) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            // A touch that stops a fling is not the start of a selection.
            if (grid.isScrollInProgress) return@awaitEachGesture
            val anchor = idAt(down.position, size.width) ?: return@awaitEachGesture
            val gaveUp = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                while (true) {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    val moved = (change.position - down.position).getDistance() > viewConfiguration.touchSlop
                    // Consumed means the grid started to scroll.
                    if (!change.pressed || change.isConsumed || moved || event.changes.size > 1) break
                }
            }
            if (gaveUp != null) return@awaitEachGesture

            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            selection.start()
            drag.range = DragRange(selection, anchor).also { it.moveTo(anchor, currentItems) }
            drag.width = size.width
            val edge = TepalSelectionSizes.AutoScrollEdge.toPx()
            val top = TepalSelectionSizes.AutoScrollSpeed.toPx()
            try {
                while (true) {
                    // Before the tiles and the grid see it: this finger must neither tap nor scroll any more.
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    event.changes.forEach { it.consume() }
                    val change = event.changes.firstOrNull { it.id == down.id }
                    if (change == null || !change.pressed) break
                    drag.position = change.position
                    drag.speed = scrollSpeed(change.position.y, size.height.toFloat(), edge, top)
                    moveTo(change.position)
                }
            } finally {
                drag.speed = 0f
                drag.range = null
            }
        }
    }
}

/** Pixels per second: negative towards the start, and faster the closer the finger is to the edge. */
internal fun scrollSpeed(y: Float, height: Float, edge: Float, top: Float): Float = when {
    y < edge -> -top * ((edge - y) / edge).coerceAtMost(1f)
    y > height - edge -> top * ((y - (height - edge)) / edge).coerceAtMost(1f)
    else -> 0f
}

private class DragInProgress {
    var range: DragRange? = null
    var position = Offset.Zero
    var width = 0
    var speed by mutableFloatStateOf(0f)
}

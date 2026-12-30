package com.dculus.tepal.core.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

const val FAST_SCROLLER_TAG = "fastScroller"

/**
 * A handle on the right edge of a long grid, shown while it scrolls. Dragging it jumps through the
 * grid and shows [labelAt] for the place reached. Screen readers scroll the grid itself, so it is
 * hidden from them.
 */
@Composable
fun FastScroller(state: LazyGridState, labelAt: (index: Int) -> String?, modifier: Modifier = Modifier) {
    // Only worth having when there are several screens to get through.
    val long by remember(state) {
        derivedStateOf {
            val info = state.layoutInfo
            info.totalItemsCount > info.visibleItemsInfo.size * MIN_SCREENS
        }
    }
    var dragging by remember { mutableStateOf(false) }
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(state) {
        snapshotFlow { state.isScrollInProgress || dragging }.collectLatest { moving ->
            if (!moving) delay(LINGER_MILLIS)
            shown = moving
        }
    }
    AnimatedVisibility(shown && long, modifier, enter = fadeIn(), exit = fadeOut()) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val track = with(LocalDensity.current) { (maxHeight - TepalSizes.MinTouchTarget).toPx() }
            var dragFraction by remember { mutableFloatStateOf(0f) }
            fun scrollFraction(): Float {
                val info = state.layoutInfo
                val last = info.totalItemsCount - info.visibleItemsInfo.size
                return if (last <= 0) 0f else (state.firstVisibleItemIndex.toFloat() / last).coerceIn(0f, 1f)
            }
            // Derived, so this only recomposes when the words change.
            val labelFor by rememberUpdatedState(labelAt)
            val label by remember {
                derivedStateOf { if (dragging) labelFor(state.firstVisibleItemIndex) else null }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    // Read while placing, so scrolling does not recompose anything here.
                    .offset { IntOffset(0, (track * if (dragging) dragFraction else scrollFraction()).roundToInt()) },
            ) {
                label?.let { words ->
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ) {
                        Text(
                            words,
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.padding(TepalSizes.ButtonPadding, TepalSizes.Space8),
                        )
                    }
                }
                Box(
                    contentAlignment = Alignment.CenterEnd,
                    modifier = Modifier
                        .testTag(FAST_SCROLLER_TAG)
                        .size(TepalSizes.MinTouchTarget)
                        .systemGestureExclusion()
                        .draggable(
                            orientation = Orientation.Vertical,
                            state = rememberDraggableState { delta ->
                                if (track > 0) dragFraction = (dragFraction + delta / track).coerceIn(0f, 1f)
                                val count = state.layoutInfo.totalItemsCount
                                if (count > 0) state.requestScrollToItem((dragFraction * (count - 1)).roundToInt())
                            },
                            onDragStarted = {
                                dragFraction = scrollFraction()
                                dragging = true
                            },
                            onDragStopped = { dragging = false },
                        )
                        .clearAndSetSemantics {},
                ) {
                    Box(
                        Modifier
                            .width(TepalSizes.ScrollerThumbWidth)
                            .size(TepalSizes.ScrollerThumbWidth, TepalSizes.MinTouchTarget)
                            .background(MaterialTheme.colorScheme.primary, CircleShape),
                    )
                }
            }
        }
    }
}

private const val MIN_SCREENS = 3
private const val LINGER_MILLIS = 1_500L

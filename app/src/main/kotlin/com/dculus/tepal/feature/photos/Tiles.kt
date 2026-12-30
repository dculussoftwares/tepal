package com.dculus.tepal.feature.photos

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import com.dculus.tepal.core.ui.TepalSizes

/** Which of the three tiles in a [Mosaic] of this [width] is at [at], counted from its start. */
internal fun mosaicTile(at: Offset, width: Float, gap: Float): Int {
    val small = (width - 2 * gap) / 3
    return when {
        at.x < width - small - gap / 2 -> 0
        at.y < small + gap / 2 -> 1
        else -> 2
    }
}

/** One tile two cells wide and tall, with two ordinary tiles stacked beside it. */
@Composable
internal fun Mosaic(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Layout(content, modifier) { measurables, constraints ->
        val gap = TepalSizes.TileGap.roundToPx()
        val width = constraints.maxWidth
        val small = (width - 2 * gap) / 3
        val large = width - gap - small
        val height = 2 * small + gap
        val placeables = measurables.mapIndexed { i, measurable ->
            measurable.measure(
                if (i == 0) Constraints.fixed(large, height) else Constraints.fixed(small, small),
            )
        }
        layout(width, height) {
            placeables.getOrNull(0)?.placeRelative(0, 0)
            placeables.getOrNull(1)?.placeRelative(large + gap, 0)
            placeables.getOrNull(2)?.placeRelative(large + gap, small + gap)
        }
    }
}

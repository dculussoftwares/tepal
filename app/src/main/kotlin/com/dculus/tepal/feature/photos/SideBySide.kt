package com.dculus.tepal.feature.photos

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import com.dculus.tepal.core.ui.TepalSizes

/** Equal widths in one row; stacked when large text would squeeze a label out of one line. */
@Composable
internal fun SideBySide(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Layout(content, modifier) { measurables, constraints ->
        val gap = TepalSizes.Space10.roundToPx()
        val width = constraints.maxWidth
        val count = measurables.size.coerceAtLeast(1)
        val each = (width - gap * (count - 1)) / count
        val stacked = measurables.any { it.maxIntrinsicWidth(Constraints.Infinity) > each }
        val cell = if (stacked) width else each
        val placeables = measurables.map { it.measure(Constraints(minWidth = cell, maxWidth = cell)) }
        val height = if (stacked) {
            placeables.sumOf { it.height }
        } else {
            placeables.maxOfOrNull { it.height } ?: 0
        }
        layout(width, height) {
            var x = 0
            var y = 0
            placeables.forEach {
                it.placeRelative(x, y)
                if (stacked) y += it.height else x += cell + gap
            }
        }
    }
}

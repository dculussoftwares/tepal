package com.dculus.tepal.feature.editor

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp

/**
 * Chips that share out the spare width of their line and move to another line when their words would not fit.
 * FlowRow's weights give every chip the same width, which cuts long words off in narrow places.
 */
@Composable
internal fun ChipRow(gap: Dp, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Layout(content, modifier) { measurables, constraints ->
        val space = gap.roundToPx()
        val limit = constraints.maxWidth
        val wanted = measurables.map { it.maxIntrinsicWidth(Constraints.Infinity).coerceAtMost(limit) }

        val lines = mutableListOf<MutableList<Int>>()
        var used = 0
        wanted.forEachIndexed { index, width ->
            if (lines.isEmpty() || used + space + width > limit) {
                lines += mutableListOf(index)
                used = width
            } else {
                lines.last() += index
                used += space + width
            }
        }
        val placed = lines.map { line ->
            val spare = limit - line.sumOf { wanted[it] } - space * (line.size - 1)
            line.mapIndexed { at, index ->
                val width = wanted[index] + spare / line.size + if (at < spare % line.size) 1 else 0
                measurables[index].measure(Constraints(minWidth = width, maxWidth = width))
            }
        }
        val heights = placed.map { line -> line.maxOf { it.height } }
        layout(limit, heights.sum() + space * (lines.size - 1).coerceAtLeast(0)) {
            var y = 0
            placed.forEachIndexed { row, line ->
                var x = 0
                line.forEach {
                    it.placeRelative(x, y)
                    x += it.width + space
                }
                y += heights[row] + space
            }
        }
    }
}

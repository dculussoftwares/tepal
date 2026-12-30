package com.dculus.tepal.core.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.clearAndSetSemantics

/**
 * Shows [first] or [second] in a space as large as the larger of the two, so that switching between them moves
 * nothing below. The one not shown can't be seen, touched or read out.
 */
@Composable
fun Swap(
    showSecond: Boolean,
    first: @Composable () -> Unit,
    second: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    Layout(
        contents = listOf(
            { Box(if (showSecond) Modifier.clearAndSetSemantics {} else Modifier, propagateMinConstraints = true) { first() } },
            { Box(if (showSecond) Modifier else Modifier.clearAndSetSemantics {}, propagateMinConstraints = true) { second() } },
        ),
        modifier = modifier,
    ) { (ones, others), constraints ->
        val one = ones.map { it.measure(constraints) }
        val other = others.map { it.measure(constraints) }
        val all = one + other
        layout(all.maxOfOrNull { it.width } ?: 0, all.maxOfOrNull { it.height } ?: 0) {
            (if (showSecond) other else one).forEach { it.placeRelative(0, 0) }
        }
    }
}

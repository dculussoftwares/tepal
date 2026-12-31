package com.dculus.tepal.core.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.SuspendingPointerInputModifierNode
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DelegatingNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private const val DEFAULT_MIN_COLUMNS = 2
private const val DEFAULT_MAX_COLUMNS = 8
private val DEFAULT_MIN_TILE_SIZE = 56.dp

private const val PINCH_SLOP = 0.04f
private const val STEP_OUT_SCALE = 1.28f
private const val STEP_IN_SCALE = 1f / STEP_OUT_SCALE
private const val VISUAL_DAMPING = 0.28f
private const val MIN_VISUAL_SCALE = 0.92f
private const val MAX_VISUAL_SCALE = 1.08f

/** Computed default and pinchable bounds for a photo grid of a given width. */
@Immutable
data class GridColumns(val default: Int, val min: Int, val max: Int)

/** Shared persisted grid column preference across gallery pages. */
@Immutable
data class GridColumnPreference(
    val saved: Int?,
    val onSave: (Int) -> Unit,
)

/**
 * Provides the shared gallery column preference so pinching one photo grid applies to the others.
 * Falls back to per-screen state when not provided.
 */
val LocalGridColumns = compositionLocalOf<GridColumnPreference?> { null }

/** Current column count, allowed range, and update callback for a pinchable photo grid. */
@Immutable
data class MutableGridColumns(
    val count: Int,
    val min: Int,
    val max: Int,
    val onChange: (Int) -> Unit,
)

/**
 * Computes default and pinchable column bounds from [availableWidth].
 * Keeps tiles at or above [minTileSize] so badges and corner checkboxes stay legible.
 */
fun gridColumns(
    availableWidth: Dp,
    defaultTarget: Dp = TepalSizes.TileTarget,
    defaultMin: Int = 3,
    minTileSize: Dp = DEFAULT_MIN_TILE_SIZE,
    minColumns: Int = DEFAULT_MIN_COLUMNS,
    maxCap: Int = DEFAULT_MAX_COLUMNS,
): GridColumns {
    val room = availableWidth - (TepalSizes.PhotoGridPadding * 2) + TepalSizes.TileGap
    val default = (room / (defaultTarget + TepalSizes.TileGap)).toInt().coerceAtLeast(defaultMin)
    val max = (room / (minTileSize + TepalSizes.TileGap)).toInt().coerceIn(default, maxCap)
    val min = minColumns.coerceAtMost(default)
    return GridColumns(default = default, min = min, max = max)
}

/**
 * Remembers the user's pinched column count across gallery pages and restarts via [LocalGridColumns]
 * (or per-screen `rememberSaveable` when absent), clamping it to the current grid's safe bounds
 * without overwriting the shared preference when a narrower page has a lower cap.
 */
@Composable
fun rememberGridColumns(
    availableWidth: Dp,
    defaultTarget: Dp = TepalSizes.TileTarget,
    defaultMin: Int = 3,
    minTileSize: Dp = DEFAULT_MIN_TILE_SIZE,
    minColumns: Int = DEFAULT_MIN_COLUMNS,
    maxCap: Int = DEFAULT_MAX_COLUMNS,
): MutableGridColumns {
    val bounds = remember(availableWidth, defaultTarget, defaultMin, minTileSize, minColumns, maxCap) {
        gridColumns(availableWidth, defaultTarget, defaultMin, minTileSize, minColumns, maxCap)
    }
    val shared = LocalGridColumns.current
    var localSaved by rememberSaveable { mutableStateOf<Int?>(null) }
    val saved = shared?.saved ?: localSaved
    val current = saved?.coerceIn(bounds.min, bounds.max) ?: bounds.default
    return remember(current, bounds, shared) {
        MutableGridColumns(
            count = current,
            min = bounds.min,
            max = bounds.max,
        ) { next ->
            val clamped = next.coerceIn(bounds.min, bounds.max)
            if (shared != null) shared.onSave(clamped) else localSaved = clamped
        }
    }
}

/**
 * Holds layer-phase transform state for pinch-to-resize feedback so pinching updates graphics
 * layers without triggering recomposition or relayout on every pointer frame.
 */
@Stable
class PinchGridState {
    var scale by mutableFloatStateOf(1f)
        private set

    var originY by mutableFloatStateOf(0.5f)
        internal set

    private var settleJob: Job? = null

    internal fun previewScale(value: Float) {
        settleJob?.cancel()
        settleJob = null
        scale = value
    }

    internal fun settle(scope: kotlinx.coroutines.CoroutineScope, from: Float = scale) {
        if (from == 1f && scale == 1f) return
        settleJob?.cancel()
        settleJob = scope.launch {
            val anim = Animatable(from)
            anim.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMediumLow,
                ),
            ) {
                scale = value
            }
            scale = 1f
        }
    }
}

@Composable
fun rememberPinchGridState(): PinchGridState = remember { PinchGridState() }

/**
 * Adds two-finger pinch-to-resize column support to a [androidx.compose.foundation.lazy.grid.LazyVerticalGrid].
 *
 * Place after `dragSelect` so an active drag-selection keeps priority. Single-finger taps, scrolls,
 * and flings pass through untouched on `PointerEventPass.Initial`.
 */
fun Modifier.pinchToResizeGrid(
    state: PinchGridState,
    columns: MutableGridColumns,
): Modifier = this
    .graphicsLayer {
        val currentScale = state.scale
        scaleX = currentScale
        scaleY = currentScale
        transformOrigin = TransformOrigin(0.5f, state.originY)
        clip = currentScale != 1f
    }
    .then(
        PinchToResizeGridElement(
            state = state,
            columns = columns.count,
            minColumns = columns.min,
            maxColumns = columns.max,
            onColumnsChange = columns.onChange,
        ),
    )

private data class PinchToResizeGridElement(
    val state: PinchGridState,
    val columns: Int,
    val minColumns: Int,
    val maxColumns: Int,
    val onColumnsChange: (Int) -> Unit,
) : ModifierNodeElement<PinchToResizeGridNode>() {
    override fun create() = PinchToResizeGridNode(state, columns, minColumns, maxColumns, onColumnsChange)

    override fun update(node: PinchToResizeGridNode) {
        node.state = state
        node.columns = columns
        node.minColumns = minColumns
        node.maxColumns = maxColumns
        node.onColumnsChange = onColumnsChange
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "pinchToResizeGrid"
        properties["columns"] = columns
        properties["minColumns"] = minColumns
        properties["maxColumns"] = maxColumns
    }
}

private class PinchToResizeGridNode(
    var state: PinchGridState,
    var columns: Int,
    var minColumns: Int,
    var maxColumns: Int,
    var onColumnsChange: (Int) -> Unit,
) : DelegatingNode(), CompositionLocalConsumerModifierNode {
    init {
        delegate(
            SuspendingPointerInputModifierNode {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    var pinching = false
                    var accumulatedZoom = 1f
                    var originSet = false
                    try {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            if (event.changes.none { it.pressed }) break
                            // Never hijack an active drag-selection or other gesture consuming on Initial.
                            if (!pinching && event.changes.any { it.isConsumed }) break

                            val pressedCount = event.changes.count { it.pressed }
                            if (pressedCount < 2) {
                                if (pinching) {
                                    // Consume trailing finger lift so ending a pinch never clicks or flings.
                                    event.changes.forEach { it.consume() }
                                }
                                continue
                            }

                            val zoom = event.calculateZoom()
                            if (zoom.isNaN() || zoom <= 0f) continue
                            accumulatedZoom *= zoom
                            if (!pinching) {
                                if (abs(accumulatedZoom - 1f) < PINCH_SLOP) continue
                                pinching = true
                            }

                            if (!originSet) {
                                val centroid = event.calculateCentroid(useCurrent = true)
                                if (centroid != Offset.Unspecified && size.height > 0) {
                                    state.originY = (centroid.y / size.height.toFloat()).coerceIn(0f, 1f)
                                    originSet = true
                                }
                            }

                            event.changes.forEach { it.consume() }

                            var nextColumns = columns
                            while (accumulatedZoom >= STEP_OUT_SCALE && nextColumns > minColumns) {
                                nextColumns -= 1
                                accumulatedZoom /= STEP_OUT_SCALE
                            }
                            while (accumulatedZoom <= STEP_IN_SCALE && nextColumns < maxColumns) {
                                nextColumns += 1
                                accumulatedZoom /= STEP_IN_SCALE
                            }

                            if (nextColumns != columns) {
                                val previousScale = state.scale
                                columns = nextColumns
                                onColumnsChange(nextColumns)
                                currentValueOf(LocalHapticFeedback)
                                    .performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                state.settle(coroutineScope, from = previousScale)
                            } else {
                                val visual = (1f + (accumulatedZoom - 1f) * VISUAL_DAMPING)
                                    .coerceIn(MIN_VISUAL_SCALE, MAX_VISUAL_SCALE)
                                state.previewScale(visual)
                            }
                        }
                    } finally {
                        if (pinching) {
                            state.settle(coroutineScope)
                        }
                    }
                }
            },
        )
    }
}

package com.dculus.tepal.feature.editor

import android.graphics.Bitmap
import android.graphics.ColorMatrixColorFilter
import android.graphics.DashPathEffect
import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.core.graphics.withTranslation
import com.dculus.tepal.R
import com.dculus.tepal.core.ui.LocalTepalPalette
import com.dculus.tepal.core.ui.TepalColors
import com.dculus.tepal.core.ui.TepalEditorSizes
import com.dculus.tepal.core.ui.TepalRadii
import com.dculus.tepal.feature.editor.edit.CropHandle
import com.dculus.tepal.feature.editor.edit.CropRect
import com.dculus.tepal.feature.editor.edit.EditParams
import com.dculus.tepal.feature.editor.edit.Orientation
import com.dculus.tepal.feature.editor.edit.TextItem
import com.dculus.tepal.feature.editor.edit.TextPainter
import com.dculus.tepal.feature.editor.edit.drawEdited
import com.dculus.tepal.feature.editor.edit.uprightPoint
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** While cropping: the whole picture with the frame over it. Otherwise: only what the copy will contain. */
@Composable
fun EditorPreview(
    state: EditorState,
    onDrag: (CropRect, CropHandle, Float, Float) -> Unit,
    onDragEnd: () -> Unit,
    onSelectText: (Int?) -> Unit,
    onDragText: (Float, Float, Float, Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val bitmap = state.photo?.preview ?: return
    val params = state.params
    val cropping = state.tab == EditorTab.Crop
    val writingOn = state.tab == EditorTab.Text
    val paint = remember(params.adjustments, params.filter, params.strength) {
        Paint(Paint.FILTER_BITMAP_FLAG).apply {
            // The same matrix the saved copy is drawn with.
            params.colorMatrix()?.let { colorFilter = ColorMatrixColorFilter(it) }
        }
    }
    val resources = LocalResources.current
    val painter = remember(resources) { TextPainter(resources.getFont(R.font.jakarta_bold)) }
    val description = stringResource(if (cropping) R.string.editor_preview_crop else R.string.editor_preview)

    BoxWithConstraints(modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val inset = with(density) { if (cropping) TepalEditorSizes.CropInset.toPx() else 0f }
        val turn = Orientation(turns = params.turns)
        val (width, height) = turn.size(bitmap.width, bitmap.height)
        val visible = if (cropping) CropRect.Full else params.crop
        val shown = Rect(
            visible.left * width,
            visible.top * height,
            visible.right * width,
            visible.bottom * height,
        )
        val box = Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat())
        val target = fit(shown.width, shown.height, box, inset)

        val touch = with(density) { TepalEditorSizes.HandleReach.toPx() }
        val current by rememberUpdatedState(params.crop)
        val drag by rememberUpdatedState(onDrag)
        val end by rememberUpdatedState(onDragEnd)
        val latest by rememberUpdatedState(params)
        val selected by rememberUpdatedState(state.selectedText)
        val select by rememberUpdatedState(onSelectText)
        val move by rememberUpdatedState(onDragText)
        val slack = with(density) { TepalEditorSizes.TextHitSlack.toPx() }
        val gestures = if (writingOn && state.saving == null) {
            Modifier
                .systemGestureExclusion()
                .pointerInput(target, shown, params.turns) {
                    val scale = shown.width / target.width
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        // The finger's place on the upright preview.
                        val (x, y) = uprightPoint(
                            (shown.left + (down.position.x - target.left) * scale) / width,
                            (shown.top + (down.position.y - target.top) * scale) / height,
                            latest.turns,
                        )
                        val hit = painter.at(
                            latest.texts, x * bitmap.width, y * bitmap.height,
                            bitmap.width, bitmap.height, slack * scale,
                        )
                        hit?.let { select(it.id) }
                        var fingers = 1
                        var travelled = Offset.Zero
                        var moving = false
                        do {
                            val event = awaitPointerEvent()
                            fingers = max(fingers, event.changes.count { it.pressed })
                            val pan = event.calculatePan()
                            travelled += pan
                            // One finger moves only the words it landed on; two work on the chosen ones from anywhere.
                            if (!moving) {
                                moving = fingers > 1 ||
                                    (hit != null && travelled.getDistance() > viewConfiguration.touchSlop)
                            }
                            if (moving && (hit != null || selected != null)) {
                                move(
                                    pan.x * scale / width,
                                    pan.y * scale / height,
                                    event.calculateZoom(),
                                    event.calculateRotation(),
                                )
                                event.changes.forEach { it.consume() }
                            }
                        } while (event.changes.any { it.pressed })
                        if (moving) end()
                    }
                }
        } else if (cropping && state.saving == null) {
            Modifier
                .systemGestureExclusion()
                .pointerInput(target) {
                    var start = CropRect.Full
                    var handle: CropHandle? = null
                    var moved = Offset.Zero
                    detectDragGestures(
                        onDragStart = { at ->
                            start = current
                            moved = Offset.Zero
                            handle = handleAt(at, frameIn(target, start), touch)
                        },
                        onDrag = { change, amount ->
                            handle?.let {
                                change.consume()
                                moved += amount
                                drag(start, it, moved.x / target.width, moved.y / target.height)
                            }
                        },
                        onDragEnd = { end() },
                        onDragCancel = { end() },
                    )
                }
        } else {
            Modifier
        }

        val scrim = LocalTepalPalette.current.scrim
        Canvas(
            Modifier
                .fillMaxSize()
                .semantics { contentDescription = description }
                .then(gestures),
        ) {
            val radius = if (cropping) 0f else TepalRadii.LargePhoto.toPx()
            val corners = Path().apply { addRoundRect(RoundRect(target, CornerRadius(radius))) }
            val outlined = if (writingOn) state.selectedText else null
            clipPath(corners) { drawPicture(bitmap, params, shown, target, paint, painter, outlined) }
            if (cropping) drawFrame(target, frameIn(target, params.crop), scrim)
        }
    }
}

private fun fit(width: Float, height: Float, box: Size, inset: Float): Rect {
    val scale = min((box.width - 2 * inset) / width, (box.height - 2 * inset) / height).coerceAtLeast(0f)
    val size = Size(width * scale, height * scale)
    return Rect(Offset((box.width - size.width) / 2, (box.height - size.height) / 2), size)
}

/** Draws the part [shown] of the edited picture into [target], with a dashed line around the chosen words. */
private fun DrawScope.drawPicture(
    bitmap: Bitmap,
    params: EditParams,
    shown: Rect,
    target: Rect,
    paint: Paint,
    painter: TextPainter,
    outlined: TextItem?,
) {
    if (shown.width <= 0f || shown.height <= 0f) return
    val zoom = target.width / shown.width
    clipRect(target.left, target.top, target.right, target.bottom) {
        drawIntoCanvas {
            val canvas = it.nativeCanvas
            canvas.withTranslation(target.left, target.top) {
                scale(zoom, target.height / shown.height)
                translate(-shown.left, -shown.top)
                drawEdited(this, bitmap, params, paint, painter)
                if (outlined == null) return@withTranslation
                concat(Orientation(turns = params.turns).matrix(bitmap.width, bitmap.height))
                translate(outlined.x * bitmap.width, outlined.y * bitmap.height)
                rotate(outlined.angle)
                val (halfWidth, halfHeight) = painter.halfSize(outlined, bitmap.width, bitmap.height)
                val dash = TepalEditorSizes.SelectionDash.toPx() / zoom
                val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = TepalEditorSizes.SelectionStroke.toPx() / zoom
                }
                // Dark under light dashes, so the line shows on any picture.
                line.color = TepalColors.MediaBackground.toArgb()
                drawRect(-halfWidth, -halfHeight, halfWidth, halfHeight, line)
                line.color = TepalColors.OnDark.toArgb()
                line.pathEffect = DashPathEffect(floatArrayOf(dash, dash), 0f)
                drawRect(-halfWidth, -halfHeight, halfWidth, halfHeight, line)
            }
        }
    }
}

private fun frameIn(image: Rect, crop: CropRect) = Rect(
    image.left + crop.left * image.width,
    image.top + crop.top * image.height,
    image.left + crop.right * image.width,
    image.top + crop.bottom * image.height,
)

private fun DrawScope.drawFrame(image: Rect, frame: Rect, dim: Color) {
    clipRect(frame.left, frame.top, frame.right, frame.bottom, clipOp = ClipOp.Difference) {
        drawRect(dim, image.topLeft, image.size)
    }
    val stroke = TepalEditorSizes.FrameStroke.toPx()
    // Inside the frame, so it is never clipped at the picture's edge.
    val line = frame.deflate(stroke / 2)
    drawRect(TepalColors.OnDark, line.topLeft, line.size, style = Stroke(stroke))
}

/** The corner or edge within reach of [at], else the whole frame when [at] is inside it. */
internal fun handleAt(at: Offset, frame: Rect, reach: Float): CropHandle? {
    // A small frame keeps its middle for moving it.
    val reachX = min(reach, frame.width / 3)
    val reachY = min(reach, frame.height / 3)
    fun near(value: Float, low: Float, high: Float, limit: Float): Int? {
        val toLow = abs(value - low)
        val toHigh = abs(value - high)
        return when {
            toLow <= reach && toLow <= toHigh && value <= low + limit -> -1
            toHigh <= reach && value >= high - limit -> 1
            value > low && value < high -> 0
            else -> null
        }
    }
    val x = near(at.x, frame.left, frame.right, reachX) ?: return null
    val y = near(at.y, frame.top, frame.bottom, reachY) ?: return null
    return CropHandle.entries.first { it.x == x && it.y == y }
}

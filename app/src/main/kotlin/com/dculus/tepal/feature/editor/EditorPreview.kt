package com.dculus.tepal.feature.editor

import android.graphics.Bitmap
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.dculus.tepal.R
import com.dculus.tepal.core.ui.TepalColors
import com.dculus.tepal.core.ui.TepalEditorSizes
import com.dculus.tepal.core.ui.TepalRadii
import com.dculus.tepal.core.ui.TepalViewerColors
import com.dculus.tepal.feature.editor.edit.CropHandle
import com.dculus.tepal.feature.editor.edit.CropRect
import com.dculus.tepal.feature.editor.edit.Orientation
import kotlin.math.abs
import kotlin.math.min

/** While cropping: the whole picture with the frame over it. Otherwise: only what the copy will contain. */
@Composable
fun EditorPreview(
    state: EditorState,
    onDrag: (CropRect, CropHandle, Float, Float) -> Unit,
    onDragEnd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bitmap = state.photo?.preview ?: return
    val params = state.params
    val cropping = state.tab == EditorTab.Crop
    val paint = remember(params.adjustments) {
        Paint(Paint.FILTER_BITMAP_FLAG).apply {
            // The same matrix the saved copy is drawn with.
            params.adjustments.colorMatrix()?.let { colorFilter = ColorMatrixColorFilter(it) }
        }
    }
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
        val gestures = if (cropping && state.saving == null) {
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

        Canvas(
            Modifier
                .fillMaxSize()
                .semantics { contentDescription = description }
                .then(gestures),
        ) {
            val radius = if (cropping) 0f else TepalRadii.LargePhoto.toPx()
            val corners = Path().apply { addRoundRect(RoundRect(target, CornerRadius(radius))) }
            clipPath(corners) { drawPicture(bitmap, turn, shown, target, paint) }
            if (cropping) drawFrame(target, frameIn(target, params.crop))
        }
    }
}

private fun fit(width: Float, height: Float, box: Size, inset: Float): Rect {
    val scale = min((box.width - 2 * inset) / width, (box.height - 2 * inset) / height).coerceAtLeast(0f)
    val size = Size(width * scale, height * scale)
    return Rect(Offset((box.width - size.width) / 2, (box.height - size.height) / 2), size)
}

/** Draws the part [shown] of the turned [bitmap] into [target]. */
private fun DrawScope.drawPicture(bitmap: Bitmap, turn: Orientation, shown: Rect, target: Rect, paint: Paint) {
    if (shown.width <= 0f || shown.height <= 0f) return
    clipRect(target.left, target.top, target.right, target.bottom) {
        drawIntoCanvas {
            val canvas = it.nativeCanvas
            val restore = canvas.save()
            canvas.translate(target.left, target.top)
            canvas.scale(target.width / shown.width, target.height / shown.height)
            canvas.translate(-shown.left, -shown.top)
            canvas.drawBitmap(bitmap, turn.matrix(bitmap.width, bitmap.height), paint)
            canvas.restoreToCount(restore)
        }
    }
}

private fun frameIn(image: Rect, crop: CropRect) = Rect(
    image.left + crop.left * image.width,
    image.top + crop.top * image.height,
    image.left + crop.right * image.width,
    image.top + crop.bottom * image.height,
)

private fun DrawScope.drawFrame(image: Rect, frame: Rect) {
    val dim = TepalViewerColors.Scrim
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

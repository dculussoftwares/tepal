package com.dculus.tepal.feature.clearer

import android.graphics.Rect as PixelRect
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.dculus.tepal.R
import com.dculus.tepal.core.clearer.ClearerPhoto
import com.dculus.tepal.core.clearer.ClearerPreview
import com.dculus.tepal.core.ui.LocalTepalPalette
import com.dculus.tepal.core.ui.TepalClearerSizes
import com.dculus.tepal.core.ui.TepalColors
import com.dculus.tepal.core.ui.TepalSizes
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** As it is on the left of a line that can be dragged, and made clearer on its right. */
@Composable
internal fun Compare(preview: ClearerPreview, modifier: Modifier = Modifier) {
    var split by rememberSaveable { mutableFloatStateOf(0.5f) }
    val before = remember(preview) { preview.before.asImageBitmap() }
    val after = remember(preview) { preview.after.asImageBitmap() }
    val words = stringResource(R.string.clearer_compare)
    BoxWithConstraints(
        modifier
            .pointerInput(Unit) {
                detectHorizontalDragGestures { change, moved ->
                    change.consume()
                    split = (split + moved / size.width).coerceIn(0f, 1f)
                }
            }
            .semantics {
                contentDescription = words
                progressBarRangeInfo = ProgressBarRangeInfo(split, 0f..1f)
                setProgress { split = it.coerceIn(0f, 1f); true }
            },
    ) {
        val line = LocalTepalPalette.current.onMedia
        Canvas(Modifier.fillMaxSize()) {
            val at = size.width * split
            clipRect(right = at) { fill(before) }
            clipRect(left = at) { fill(after) }
            val width = TepalClearerSizes.Line.toPx()
            drawRect(line, Offset(at - width / 2, 0f), Size(width, size.height))
        }
        Chip(R.string.clearer_before, AbsoluteAlignment.TopLeft)
        Chip(R.string.clearer_after, AbsoluteAlignment.TopRight)
        val wide = constraints.maxWidth
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .align(AbsoluteAlignment.CenterLeft)
                // At the ends half of it would be cut off.
                .absoluteOffset {
                    val handle = TepalSizes.MinTouchTarget.toPx()
                    IntOffset((wide * split - handle / 2).coerceIn(0f, max(0f, wide - handle)).roundToInt(), 0)
                }
                .size(TepalSizes.MinTouchTarget)
                .background(TepalColors.Surface, CircleShape),
        ) {
            Icon(painterResource(R.drawable.ic_clearer_compare), contentDescription = null, tint = TepalColors.Ink)
        }
    }
}

@Composable
private fun BoxScope.Chip(words: Int, alignment: Alignment) {
    val palette = LocalTepalPalette.current
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .align(alignment)
            .padding(TepalSizes.Space16)
            .heightIn(min = TepalClearerSizes.ChipHeight)
            .background(palette.media.copy(alpha = TepalClearerSizes.CHIP_ALPHA), CircleShape)
            .padding(horizontal = TepalSizes.Space14),
    ) {
        Text(
            stringResource(words),
            color = palette.onMedia,
            fontSize = TepalClearerSizes.ChipText,
            style = MaterialTheme.typography.labelLarge,
        )
    }
}

/** Covers the whole space and cuts off what is too much, from both sides alike. */
private fun DrawScope.fill(picture: ImageBitmap) {
    val scale = max(size.width / picture.width, size.height / picture.height)
    val width = picture.width * scale
    val height = picture.height * scale
    drawImage(
        picture,
        dstOffset = IntOffset(((size.width - width) / 2).roundToInt(), ((size.height - height) / 2).roundToInt()),
        dstSize = IntSize(width.roundToInt(), height.roundToInt()),
    )
}

@Composable
internal fun WholePhoto(photo: ClearerPhoto) {
    Image(
        remember(photo) { photo.picture.asImageBitmap() },
        contentDescription = stringResource(R.string.clearer_photo),
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxSize(),
    )
}

/** The whole photo, small. A tap looks at that place, and a frame shows which [area] is on show. */
@Composable
internal fun Overview(photo: ClearerPhoto, area: PixelRect?, onLook: (Float, Float) -> Unit) {
    val words = stringResource(R.string.clearer_overview)
    val actions = listOf(
        stringResource(R.string.clearer_look_top) to 0f,
        stringResource(R.string.clearer_look_middle) to 0.5f,
        stringResource(R.string.clearer_look_bottom) to 1f,
    ).map { (label, y) -> CustomAccessibilityAction(label) { onLook(0.5f, y); true } }
    val picture = remember(photo) { photo.picture.asImageBitmap() }
    val frame = MaterialTheme.colorScheme.tertiary
    Canvas(
        Modifier
            .size(TepalClearerSizes.Overview)
            .clip(RoundedCornerShape(TepalClearerSizes.OverviewRadius))
            .background(LocalTepalPalette.current.media)
            .pointerInput(photo) {
                detectTapGestures { tap ->
                    val scale = min(size.width / photo.width.toFloat(), size.height / photo.height.toFloat())
                    onLook(
                        (0.5f + (tap.x - size.width / 2f) / (photo.width * scale)).coerceIn(0f, 1f),
                        (0.5f + (tap.y - size.height / 2f) / (photo.height * scale)).coerceIn(0f, 1f),
                    )
                }
            }
            .semantics {
                contentDescription = words
                customActions = actions
            },
    ) {
        val scale = min(size.width / photo.width, size.height / photo.height)
        val left = (size.width - photo.width * scale) / 2
        val top = (size.height - photo.height * scale) / 2
        drawImage(
            picture,
            dstOffset = IntOffset(left.roundToInt(), top.roundToInt()),
            dstSize = IntSize(
                (photo.width * scale).roundToInt().coerceAtLeast(1),
                (photo.height * scale).roundToInt().coerceAtLeast(1),
            ),
        )
        if (area != null) {
            val stroke = TepalClearerSizes.OverviewFrame.toPx()
            drawRect(
                frame,
                Offset(left + area.left * scale + stroke / 2, top + area.top * scale + stroke / 2),
                Size(
                    (area.width() * scale - stroke).coerceAtLeast(stroke),
                    (area.height() * scale - stroke).coerceAtLeast(stroke),
                ),
                style = Stroke(stroke),
            )
        }
    }
}

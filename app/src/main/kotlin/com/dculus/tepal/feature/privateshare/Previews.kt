package com.dculus.tepal.feature.privateshare

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import com.dculus.tepal.R
import com.dculus.tepal.core.faces.FaceBox
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.ui.LocalTepalPalette
import com.dculus.tepal.core.ui.TepalShareSizes
import com.dculus.tepal.core.ui.TepalSizes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Reads the small picture shown for a photo. Null when it cannot be opened. */
internal typealias PreviewOf = suspend (MediaItem) -> Bitmap?

/** The chosen photos beside each other, each whole: with blurring on the person has to see all of it. */
@Composable
internal fun Previews(ui: ShareUi, preview: PreviewOf, onMarks: (Long, Marks) -> Unit, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier) {
        val wide = maxWidth - TepalSizes.ScreenPadding * 2
        val high = maxHeight - TepalSizes.Space12 * 2
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(TepalShareSizes.PreviewGap),
            contentPadding = PaddingValues(horizontal = TepalSizes.ScreenPadding, vertical = TepalSizes.Space12),
            modifier = Modifier.fillMaxSize(),
        ) {
            itemsIndexed(ui.photos, key = { _, item -> item.id }) { index, item ->
                val loaded by produceState<Loaded?>(null, item.id, item.modifiedAtSeconds) {
                    value = Loaded(preview(item))
                }
                val bitmap = loaded?.bitmap
                val shape = RoundedCornerShape(TepalShareSizes.PreviewRadius)
                if (bitmap == null) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(minOf(wide, high * 0.75f), high)) {
                        if (loaded != null) {
                            Text(stringResource(R.string.private_share_preview_failed), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                } else {
                    val scale = minOf(wide / bitmap.width, high / bitmap.height)
                    Preview(
                        bitmap = bitmap,
                        description = stringResource(R.string.private_share_preview, index + 1, ui.photos.size),
                        faces = ui.faces(item).takeIf { ui.options.blurFaces },
                        marks = ui.marks[item.id] ?: Marks(),
                        onMarks = { onMarks(item.id, it) },
                        modifier = Modifier.size(scale * bitmap.width, scale * bitmap.height).clip(shape),
                    )
                }
            }
        }
    }
}

private class Loaded(val bitmap: Bitmap?)

/** One photo as its copy will look. With [faces] a tap changes what is blurred. */
@Composable
private fun Preview(
    bitmap: Bitmap,
    description: String,
    faces: List<FaceBox>?,
    marks: Marks,
    onMarks: (Marks) -> Unit,
    modifier: Modifier,
) {
    val width = bitmap.width
    val height = bitmap.height
    val ovals = if (faces == null) emptyList() else ovals(faces, marks, width, height)
    val shown by produceState(bitmap, bitmap, ovals) {
        value = if (ovals.isEmpty()) {
            bitmap
        } else {
            withContext(Dispatchers.Default) {
                bitmap.copy(Bitmap.Config.ARGB_8888, true).also { copy -> ovals.forEach(copy::hide) }
            }
        }
    }
    val current by rememberUpdatedState(marks)
    val change by rememberUpdatedState(onMarks)
    val resources = LocalResources.current
    val actions = faces?.let { found ->
        buildList {
            found.indices.forEach { i ->
                val clear = i in marks.clear
                val label = resources.getString(
                    if (clear) R.string.private_share_blur_face else R.string.private_share_clear_face,
                    i + 1,
                )
                add(
                    CustomAccessibilityAction(label) {
                        onMarks(marks.copy(clear = if (clear) marks.clear - i else marks.clear + i))
                        true
                    },
                )
            }
            marks.spots.indices.forEach { i ->
                add(
                    CustomAccessibilityAction(resources.getString(R.string.private_share_remove_spot, i + 1)) {
                        onMarks(marks.copy(spots = marks.spots.filterIndexed { at, _ -> at != i }))
                        true
                    },
                )
            }
            add(
                CustomAccessibilityAction(resources.getString(R.string.private_share_blur_middle)) {
                    onMarks(marks.copy(spots = marks.spots + Spot(0.5f, 0.5f)))
                    true
                },
            )
        }
    }
    Box(
        modifier
            .semantics {
                contentDescription = description
                if (actions != null) customActions = actions
            }
            .then(
                if (faces == null) {
                    Modifier
                } else {
                    Modifier.pointerInput(faces, width, height) {
                        detectTapGestures { at ->
                            change(tap(faces, current, at.x / size.width, at.y / size.height, width, height))
                        }
                    }
                },
            ),
    ) {
        Image(shown.asImageBitmap(), null, contentScale = ContentScale.FillBounds, modifier = Modifier.fillMaxSize())
        if (faces != null) Outlines(faces, marks, width, height, Modifier.fillMaxSize())
    }
}

/** A line round each found face, broken when it is left clear, and round each added spot. */
@Composable
private fun Outlines(faces: List<FaceBox>, marks: Marks, width: Int, height: Int, modifier: Modifier) {
    val colour = LocalTepalPalette.current.onMedia
    Canvas(modifier) {
        val dash = TepalShareSizes.OutlineDash.toPx()
        fun outline(oval: Oval, broken: Boolean) = drawOval(
            color = colour,
            topLeft = Offset((oval.centreX - oval.radiusX) * size.width, (oval.centreY - oval.radiusY) * size.height),
            size = Size(oval.radiusX * 2 * size.width, oval.radiusY * 2 * size.height),
            style = Stroke(
                width = TepalShareSizes.Outline.toPx(),
                pathEffect = if (broken) PathEffect.dashPathEffect(floatArrayOf(dash, dash)) else null,
            ),
        )
        faces.forEachIndexed { i, face -> outline(ovalOf(face), i in marks.clear) }
        marks.spots.forEach { outline(ovalOf(it, width, height), false) }
    }
}

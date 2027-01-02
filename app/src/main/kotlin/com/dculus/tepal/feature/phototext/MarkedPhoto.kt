package com.dculus.tepal.feature.phototext

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import coil3.request.ImageRequest
import com.dculus.tepal.R
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.text.Quad
import com.dculus.tepal.core.text.TextLine
import com.dculus.tepal.core.ui.TepalColors
import com.dculus.tepal.core.ui.TepalPhotoTextSizes
import com.dculus.tepal.core.ui.TepalRadii
import com.dculus.tepal.core.ui.TepalSizes
import me.saket.telephoto.ExperimentalTelephotoApi
import me.saket.telephoto.zoomable.Viewport
import me.saket.telephoto.zoomable.ZoomableState
import me.saket.telephoto.zoomable.coil3.ZoomableAsyncImage
import me.saket.telephoto.zoomable.rememberZoomableImageState
import me.saket.telephoto.zoomable.rememberZoomableState
import me.saket.telephoto.zoomable.spatial.CoordinateSpace

/** The photo with its [lines] marked. It can be zoomed, and the marks go with it. */
@Composable
internal fun MarkedPhoto(
    item: MediaItem,
    lines: List<TextLine>,
    /** The numbers of the chosen lines, or null while nobody is choosing. */
    chosen: Set<Int>?,
    onLine: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val zoomable = rememberZoomableState()
    val near = with(LocalDensity.current) { TepalSizes.MinTouchTarget.toPx() / 2 }
    // The photo keeps the first tap handler it is given, from before there were lines.
    val onTap by rememberUpdatedState { at: Offset ->
        lineAt(lines, zoomable.photoBounds(), at, near)?.let(onLine)
        Unit
    }
    Box(modifier, contentAlignment = Alignment.Center) {
        Box(Modifier.shapeOf(item).clip(RoundedCornerShape(TepalRadii.LargePhoto))) {
            ZoomableAsyncImage(
                model = remember(item.uri, item.modifiedAtSeconds) {
                    // The viewer's own key, so that a photo opened from there is on screen at once.
                    val key = "full:${item.uri}:${item.modifiedAtSeconds}"
                    ImageRequest.Builder(context).data(item.uri).memoryCacheKey(key).diskCacheKey(key).build()
                },
                contentDescription = stringResource(R.string.phototext_photo),
                state = rememberZoomableImageState(zoomable),
                onClick = { onTap(it) },
                modifier = Modifier.fillMaxSize(),
            )
            val marks = MaterialTheme.colorScheme.tertiary
            Canvas(Modifier.fillMaxSize()) {
                val photo = zoomable.photoBounds()
                if (photo.isEmpty || photo.isInfinite) return@Canvas
                val round = PathEffect.cornerPathEffect(TepalPhotoTextSizes.LineRadius.toPx())
                lines.forEachIndexed { index, line ->
                    val path = line.place.pathIn(photo)
                    val isChosen = chosen?.contains(index)
                    val alpha = when (isChosen) {
                        null -> TepalPhotoTextSizes.MARKED_ALPHA
                        true -> TepalPhotoTextSizes.CHOSEN_ALPHA
                        false -> TepalPhotoTextSizes.LEFT_ALPHA
                    }
                    drawPath(path, marks, alpha = alpha)
                    // Not by colour alone.
                    if (isChosen == true) {
                        drawPath(
                            path,
                            TepalColors.OnDark,
                            style = Stroke(TepalPhotoTextSizes.LineEdge.toPx(), pathEffect = round),
                        )
                    }
                }
            }
        }
    }
}

/** Where the whole photo is now, also the parts that are zoomed out of view. */
@OptIn(ExperimentalTelephotoApi::class)
private fun ZoomableState.photoBounds(): Rect =
    with(coordinateSystem) { contentBounds(clipToViewport = false).rectIn(CoordinateSpace.Viewport) }

/** The photo's own shape, except that a long screenshot keeps enough width to be zoomed in. */
private fun Modifier.shapeOf(item: MediaItem): Modifier =
    if (item.width > 0 && item.height > 0) aspectRatio((item.width.toFloat() / item.height).coerceIn(0.6f, 2f)) else fillMaxSize()

private fun Quad.pathIn(photo: Rect) = Path().apply {
    corners.forEachIndexed { index, corner ->
        val x = photo.left + corner.x * photo.width
        val y = photo.top + corner.y * photo.height
        if (index == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}

/** The line under a finger at [at], or the closest one within [near]: a line can be much thinner than a finger. */
internal fun lineAt(lines: List<TextLine>, photo: Rect, at: Offset, near: Float): Int? {
    if (photo.isEmpty || photo.isInfinite) return null
    // In pixels of the screen, so that near means the same in both directions.
    val places = lines.map { line ->
        line.place.corners.map { Offset(photo.left + it.x * photo.width, photo.top + it.y * photo.height) }
    }
    val x = (at.x - photo.left) / photo.width
    val y = (at.y - photo.top) / photo.height
    lines.indexOfFirst { it.place.contains(x, y) }.takeIf { it >= 0 }?.let { return it }
    return places.indices.minByOrNull { distance(places[it], at) }?.takeIf { distance(places[it], at) <= near }
}

private fun distance(corners: List<Offset>, at: Offset): Float = corners.indices.minOf { i ->
    val from = corners[i]
    val along = corners[(i + 1) % corners.size] - from
    val length = along.getDistanceSquared()
    val part = if (length == 0f) 0f else (((at - from).x * along.x + (at - from).y * along.y) / length).coerceIn(0f, 1f)
    (at - (from + along * part)).getDistance()
}

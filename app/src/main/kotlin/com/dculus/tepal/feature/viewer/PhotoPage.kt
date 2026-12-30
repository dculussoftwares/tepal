package com.dculus.tepal.feature.viewer

import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import androidx.compose.animation.core.SnapSpec
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import com.dculus.tepal.R
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.ui.PillButton
import com.dculus.tepal.core.ui.PillButtonColors
import com.dculus.tepal.core.ui.TepalColors
import com.dculus.tepal.core.ui.TepalRadii
import com.dculus.tepal.core.ui.TepalSizes
import com.dculus.tepal.core.ui.TepalViewerSizes
import com.dculus.tepal.core.ui.thumbnailRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import me.saket.telephoto.zoomable.ZoomableState
import me.saket.telephoto.zoomable.coil3.ZoomableAsyncImage
import me.saket.telephoto.zoomable.rememberZoomableImageState
import me.saket.telephoto.zoomable.rememberZoomableState
import me.saket.telephoto.zoomable.zoomable

private const val PLACEHOLDER_PX = 512
private const val ANIMATION_MAX_PX = 2048

/** One photo in the pager. [rounded] is off when the controls are hidden and it fills the screen. */
@Composable
fun PhotoPage(
    item: MediaItem,
    settled: Boolean,
    rounded: Boolean,
    description: String,
    location: LocationAccess,
    onTap: () -> Unit,
) {
    // Permission changes what the file contains, so it is tried afresh.
    var failed by remember(item.uri, item.modifiedAtSeconds, location.needed) { mutableStateOf(false) }
    val zoomable = rememberZoomableState()
    // A page that is swiped away must not come back still zoomed.
    if (!settled) LaunchedEffect(Unit) { zoomable.resetZoom(SnapSpec()) }

    val radius = if (rounded) TepalRadii.LargePhoto else 0.dp
    val animated = rememberAnimation(item)
    when {
        failed -> UnreadablePhoto(location, onTap)
        animated != null -> AnimatedPhoto(animated, settled, radius, description, onTap)
        else -> {
            val context = LocalContext.current
            val state = rememberZoomableImageState(zoomable)
            Box(Modifier.fillMaxSize()) {
                if (!state.isImageDisplayed) Placeholder(item, radius)
                ZoomableAsyncImage(
                    model = remember(item.uri, item.modifiedAtSeconds) {
                        ImageRequest.Builder(context)
                            .data(item.uri)
                            .memoryCacheKey("full:${item.uri}:${item.modifiedAtSeconds}")
                            .diskCacheKey("full:${item.uri}:${item.modifiedAtSeconds}")
                            .listener(onError = { _, _ -> failed = true })
                            .build()
                    },
                    contentDescription = description,
                    state = state,
                    onClick = { onTap() },
                    modifier = Modifier
                        .fillMaxSize()
                        .roundContent(zoomable, radius),
                )
            }
        }
    }
}

/** Rounds the corners of the picture itself, which moves and grows with zoom. */
private fun Modifier.roundContent(state: ZoomableState, radius: Dp) = graphicsLayer {
    if (radius > 0.dp) {
        val bounds = state.transformedContentBounds
        clip = true
        shape = if (bounds.isEmpty) RectangleShape else RoundedPart(bounds, radius)
    }
}

/** A rounded rectangle over [bounds], cut off at the edges of the layer. */
private data class RoundedPart(val bounds: Rect, val radius: Dp) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val visible = bounds.intersect(Rect(0f, 0f, size.width, size.height))
        val corner = with(density) { radius.toPx() }
        return Outline.Rounded(
            RoundRect(visible.left, visible.top, visible.right, visible.bottom, corner, corner),
        )
    }
}

/** The small picture, in the same place the full one will take. */
@Composable
fun Placeholder(item: MediaItem, radius: Dp) {
    val context = LocalContext.current
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        AsyncImage(
            model = remember(item.uri, item.modifiedAtSeconds) {
                thumbnailRequest(context, item, PLACEHOLDER_PX)
            },
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fitted(item)
                .clip(RoundedCornerShape(radius)),
        )
    }
}

/** The shape of [item] inside the space available, when its size is known. */
fun Modifier.fitted(item: MediaItem): Modifier =
    if (item.width > 0 && item.height > 0) aspectRatio(item.width.toFloat() / item.height) else fillMaxSize()

/** A photo that would not decode, told apart from one Android damaged by hiding its location. */
@Composable
internal fun UnreadablePhoto(location: LocationAccess, onTap: () -> Unit) {
    if (location.needed) {
        UnreadableFile(stringResource(R.string.viewer_needs_location), onTap) {
            PillButton(
                stringResource(R.string.viewer_allow_location),
                location.ask,
                colors = PillButtonColors.of(TepalColors.Ink, container = TepalColors.Background),
            )
        }
    } else {
        UnreadableFile(stringResource(R.string.viewer_cannot_open), onTap)
    }
}

@Composable
fun UnreadableFile(message: String, onTap: () -> Unit, action: @Composable () -> Unit = {}) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(TepalViewerSizes.RowGap, Alignment.CenterVertically),
        modifier = Modifier
            .fillMaxSize()
            .clickable(onClick = onTap)
            // At large text in landscape the message and button are taller than the page.
            .verticalScroll(rememberScrollState())
            .padding(TepalViewerSizes.SheetPadding),
    ) {
        Icon(
            painterResource(R.drawable.ic_viewer_broken),
            contentDescription = null,
            tint = TepalColors.MutedTextOnDark,
            modifier = Modifier.size(TepalSizes.MinTouchTarget),
        )
        Text(
            text = message,
            style = MaterialTheme.typography.bodyLarge,
            color = TepalColors.MutedTextOnDark,
            textAlign = TextAlign.Center,
        )
        action()
    }
}

/**
 * GIF and animated WebP, played by Android itself. Null for still pictures and while loading, which then go the
 * normal way.
 */
@Composable
private fun rememberAnimation(item: MediaItem): AnimatedImageDrawable? {
    val context = LocalContext.current
    val animation by produceState<AnimatedImageDrawable?>(null, item.uri, item.modifiedAtSeconds) {
        if (item.mimeType != "image/gif" && item.mimeType != "image/webp") return@produceState
        value = withContext(Dispatchers.IO) {
            runCatching {
                val source = ImageDecoder.createSource(context.contentResolver, item.uri)
                ImageDecoder.decodeDrawable(source) { decoder, info, _ ->
                    val longest = maxOf(info.size.width, info.size.height)
                    if (longest > ANIMATION_MAX_PX) {
                        decoder.setTargetSize(
                            (info.size.width * ANIMATION_MAX_PX / longest).coerceAtLeast(1),
                            (info.size.height * ANIMATION_MAX_PX / longest).coerceAtLeast(1),
                        )
                    }
                } as? AnimatedImageDrawable
            }.getOrNull()
        }
    }
    return animation
}

@Composable
private fun AnimatedPhoto(
    drawable: AnimatedImageDrawable,
    settled: Boolean,
    radius: Dp,
    description: String,
    onTap: () -> Unit,
) {
    // Its own state: the still picture shown while loading leaves telephoto's state set up for itself.
    val zoomable = rememberZoomableState()
    if (!settled) LaunchedEffect(Unit) { zoomable.resetZoom(SnapSpec()) }
    val painter = remember(drawable) { AnimatedDrawablePainter(drawable) }
    DisposableEffect(drawable, settled) {
        drawable.callback = painter
        if (settled) drawable.start()
        onDispose {
            drawable.stop()
            drawable.callback = null
        }
    }
    // The whole page zooms, not just the picture's rectangle: telling telephoto where an animation sits left it
    // drawn at the wrong size after the controls were hidden and shown.
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .zoomable(zoomable, onClick = { onTap() }),
    ) {
        Image(
            painter = painter,
            contentDescription = description,
            modifier = Modifier
                .aspectRatio(painter.intrinsicSize.width / painter.intrinsicSize.height)
                .clip(RoundedCornerShape(radius)),
        )
    }
}

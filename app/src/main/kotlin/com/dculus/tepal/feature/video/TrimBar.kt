package com.dculus.tepal.feature.video

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.runtime.CompositionLocalProvider
import com.dculus.tepal.R
import com.dculus.tepal.core.ui.TepalColors
import com.dculus.tepal.core.ui.TepalRadii
import com.dculus.tepal.core.ui.TepalVideoSizes
import kotlin.math.roundToLong

/**
 * A strip of frames with a handle at each end of the part to keep. To TalkBack each handle is a slider that moves a
 * second at a time. Time runs left to right in every language, as on the player's own bar.
 */
@Composable
internal fun TrimBar(
    frames: List<Bitmap>,
    duration: Long,
    range: TrimRange,
    enabled: Boolean,
    onStart: (Long) -> Unit,
    onEnd: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        BoxWithConstraints(modifier.fillMaxWidth().height(TepalVideoSizes.StripHeight)) {
            val handle = TepalVideoSizes.HandleTarget
            // The handles sit outside the part they mark, so the strip leaves room for one at each end.
            val track = maxWidth - handle * 2
            val length = duration.coerceAtLeast(1)
            val startX = track * (range.startMillis.toFloat() / length)
            val endX = track * (range.endMillis.toFloat() / length)

            Row(
                Modifier
                    .padding(horizontal = handle)
                    .fillMaxWidth()
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(TepalRadii.PhotoTile))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            ) {
                frames.forEach {
                    Image(
                        bitmap = remember(it) { it.asImageBitmap() },
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.width(track / frames.size).fillMaxHeight(),
                    )
                }
            }
            // What will be cut away is dimmed.
            Dim(handle, startX)
            Dim(handle + endX, track - endX)
            Box(
                Modifier
                    .offset(x = handle + startX)
                    .width(endX - startX)
                    .fillMaxHeight()
                    .border(TepalVideoSizes.Frame, TepalColors.HeroGreen),
            )
            val trackPx = with(LocalDensity.current) { track.toPx() }
            val millisPerPx = length / trackPx.coerceAtLeast(1f)
            Handle(
                label = stringResource(R.string.video_trim_start),
                value = range.startMillis,
                duration = length,
                millisPerPx = millisPerPx,
                enabled = enabled,
                onValue = onStart,
                modifier = Modifier.offset(x = startX),
                alignment = Alignment.CenterEnd,
            )
            Handle(
                label = stringResource(R.string.video_trim_end),
                value = range.endMillis,
                duration = length,
                millisPerPx = millisPerPx,
                enabled = enabled,
                onValue = onEnd,
                modifier = Modifier.offset(x = handle + endX),
                alignment = Alignment.CenterStart,
            )
        }
    }
}

@Composable
private fun Dim(x: Dp, width: Dp) {
    Box(
        Modifier
            .offset(x = x)
            .width(width)
            .fillMaxHeight()
            .background(MaterialTheme.colorScheme.background.copy(alpha = TepalVideoSizes.DIM_ALPHA)),
    )
}

@Composable
private fun Handle(
    label: String,
    value: Long,
    duration: Long,
    millisPerPx: Float,
    enabled: Boolean,
    onValue: (Long) -> Unit,
    modifier: Modifier,
    alignment: Alignment,
) {
    // Where the finger is, which may be past where the handle is allowed to go.
    val dragged = remember { mutableFloatStateOf(0f) }
    val current by rememberUpdatedState(value)
    val spoken = spokenTime(value)
    Box(
        contentAlignment = alignment,
        modifier = modifier
            .width(TepalVideoSizes.HandleTarget)
            .fillMaxHeight()
            .draggable(
                rememberDraggableState { delta ->
                    dragged.floatValue += delta * millisPerPx
                    onValue(dragged.floatValue.roundToLong())
                },
                Orientation.Horizontal,
                enabled = enabled,
                onDragStarted = { dragged.floatValue = current.toFloat() },
            )
            .focusable(enabled)
            .semantics(mergeDescendants = true) {
                contentDescription = label
                stateDescription = spoken
                // One step is a second.
                progressBarRangeInfo = ProgressBarRangeInfo(
                    value.toFloat(),
                    0f..duration.toFloat(),
                    (duration / 1_000 - 1).coerceAtLeast(0).toInt(),
                )
                setProgress { wanted ->
                    if (enabled) onValue(wanted.roundToLong())
                    enabled
                }
            },
    ) {
        Box(
            Modifier
                .width(TepalVideoSizes.HandleWidth)
                .fillMaxHeight()
                .background(TepalColors.HeroGreen, RoundedCornerShape(TepalVideoSizes.HandleRadius)),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier
                    .width(TepalVideoSizes.Frame)
                    .height(TepalVideoSizes.GripHeight)
                    .background(TepalColors.OnDark),
            )
        }
    }
}

package com.dculus.tepal.feature.photos

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import com.dculus.tepal.R
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.ui.MediaThumbnail
import com.dculus.tepal.core.ui.TepalColors
import com.dculus.tepal.core.ui.TepalRadii
import com.dculus.tepal.core.ui.TepalSizes

@Composable
internal fun PhotoTile(
    item: MediaItem,
    date: String,
    length: String,
    onOpen: (MediaItem) -> Unit,
    modifier: Modifier = Modifier,
    radius: Dp = TepalRadii.PhotoTile,
) {
    val description = if (item.isVideo) {
        stringResource(R.string.photos_video_description, date, length)
    } else {
        stringResource(R.string.photos_photo_description, date)
    }
    val open = stringResource(R.string.photos_open)
    Box(
        modifier
            .clip(RoundedCornerShape(radius))
            .clickable(onClickLabel = open) { onOpen(item) }
            .clearAndSetSemantics {
                contentDescription = description
                role = Role.Button
                onClick(open) {
                    onOpen(item)
                    true
                }
            },
    ) {
        MediaThumbnail(item, Modifier.matchParentSize())
        if (item.isVideo) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(TepalSizes.BadgeInset)
                    .background(TepalColors.Ink, CircleShape)
                    .heightIn(min = TepalSizes.BadgeHeight)
                    .padding(horizontal = TepalSizes.Space8),
            ) {
                Icon(
                    painterResource(R.drawable.ic_play),
                    contentDescription = null,
                    tint = TepalColors.OnDark,
                    modifier = Modifier.size(TepalSizes.BadgeIcon),
                )
                Text(length, style = MaterialTheme.typography.labelMedium, color = TepalColors.OnDark)
            }
        }
    }
}

/** One tile two cells wide and tall, with two ordinary tiles stacked beside it. */
@Composable
internal fun Mosaic(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Layout(content, modifier) { measurables, constraints ->
        val gap = TepalSizes.TileGap.roundToPx()
        val width = constraints.maxWidth
        val small = (width - 2 * gap) / 3
        val large = width - gap - small
        val height = 2 * small + gap
        val placeables = measurables.mapIndexed { i, measurable ->
            measurable.measure(
                if (i == 0) Constraints.fixed(large, height) else Constraints.fixed(small, small),
            )
        }
        layout(width, height) {
            placeables.getOrNull(0)?.placeRelative(0, 0)
            placeables.getOrNull(1)?.placeRelative(large + gap, 0)
            placeables.getOrNull(2)?.placeRelative(large + gap, small + gap)
        }
    }
}

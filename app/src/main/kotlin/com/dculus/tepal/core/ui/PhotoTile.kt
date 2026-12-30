package com.dculus.tepal.core.ui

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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import com.dculus.tepal.R
import com.dculus.tepal.core.media.MediaItem

@Composable
fun PhotoTile(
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

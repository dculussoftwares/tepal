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
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.dculus.tepal.R
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.ui.selection.SelectedCheck
import com.dculus.tepal.core.ui.selection.SelectionState
import com.dculus.tepal.core.ui.selection.selectionRing

@Composable
fun PhotoTile(
    item: MediaItem,
    date: String,
    length: String,
    selection: SelectionState,
    onOpen: (MediaItem) -> Unit,
    modifier: Modifier = Modifier,
    radius: Dp = 0.dp,
) {
    val description = if (item.isVideo) {
        stringResource(R.string.photos_video_description, date, length)
    } else {
        stringResource(R.string.photos_photo_description, date)
    }
    val open = stringResource(R.string.photos_open)
    val select = stringResource(R.string.select_action)
    val remove = stringResource(R.string.select_remove)
    val selecting = selection.active
    // Derived, so a change to the selection redraws only the tiles it is about.
    val selected by remember(item.id, selection) { derivedStateOf { item.id in selection.ids } }
    val press = { if (selecting) selection.toggle(item.id) else onOpen(item) }
    val pressLabel = when {
        !selecting -> open
        selected -> remove
        else -> select
    }
    val clipModifier = if (radius > 0.dp) Modifier.clip(RoundedCornerShape(radius)) else Modifier.clipToBounds()
    val palette = LocalTepalPalette.current
    Box(
        modifier
            .selectionRing(selected, radius)
            .then(clipModifier)
            .clickable(onClickLabel = pressLabel) { press() }
            .clearAndSetSemantics {
                contentDescription = description
                if (selecting) {
                    role = Role.Checkbox
                    this.selected = selected
                    toggleableState = ToggleableState(selected)
                } else {
                    role = Role.Button
                    // For screen readers, which can't long press and drag.
                    customActions = listOf(
                        CustomAccessibilityAction(select) {
                            selection.toggle(item.id)
                            true
                        },
                    )
                    onLongClick(select) {
                        selection.toggle(item.id)
                        true
                    }
                }
                onClick(pressLabel) {
                    press()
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
                    .background(palette.bar, CircleShape)
                    .heightIn(min = TepalSizes.BadgeHeight)
                    .padding(horizontal = TepalSizes.Space8),
            ) {
                Icon(
                    painterResource(R.drawable.ic_play),
                    contentDescription = null,
                    tint = palette.onBar,
                    modifier = Modifier.size(TepalSizes.BadgeIcon),
                )
                Text(
                    length,
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.onBar,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
        if (selected) SelectedCheck(Modifier.align(Alignment.TopEnd))
    }
}

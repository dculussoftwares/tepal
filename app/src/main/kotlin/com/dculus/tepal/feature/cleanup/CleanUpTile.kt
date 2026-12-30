package com.dculus.tepal.feature.cleanup

import android.text.format.Formatter
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.dculus.tepal.R
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.ui.MediaThumbnail
import com.dculus.tepal.core.ui.TepalCleanUpSizes
import com.dculus.tepal.core.ui.TepalColors
import com.dculus.tepal.core.ui.TepalRadii
import com.dculus.tepal.core.ui.TepalSelectionSizes
import com.dculus.tepal.core.ui.TepalSizes
import com.dculus.tepal.core.ui.TepalViewerColors
import com.dculus.tepal.core.ui.selection.SelectedCheck
import com.dculus.tepal.core.ui.selection.SelectionState
import com.dculus.tepal.core.ui.selection.selectionRing

/** Tapping the picture shows it large, to compare; tapping the circle in its corner selects it. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun CleanUpTile(
    item: MediaItem,
    best: Boolean,
    date: String,
    length: String,
    selection: SelectionState,
    onView: () -> Unit,
) {
    val context = LocalContext.current
    val size = Formatter.formatShortFileSize(context, item.sizeBytes)
    var description = if (item.isVideo) {
        stringResource(R.string.cleanup_video_description, date, length, size)
    } else {
        stringResource(R.string.cleanup_photo_description, date, size)
    }
    if (best) description = stringResource(R.string.cleanup_description_best, description)
    if (item.isFavourite) description = stringResource(R.string.cleanup_description_favourite, description)
    val select = stringResource(R.string.cleanup_select_item, description)
    val selected by remember(item.id, selection) { derivedStateOf { item.id in selection.ids } }
    Box(Modifier.aspectRatio(1f).selectionRing(selected, TepalRadii.PhotoTile)) {
        Box(
            Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(TepalRadii.PhotoTile))
                .combinedClickable(
                    onClickLabel = stringResource(R.string.cleanup_view),
                    onClick = onView,
                    onLongClickLabel = stringResource(R.string.select_action),
                    onLongClick = { selection.toggle(item.id) },
                )
                .semantics { contentDescription = description },
        ) {
            MediaThumbnail(item, Modifier.matchParentSize())
            Column(Modifier.align(Alignment.BottomStart).padding(TepalSizes.BadgeInset)) {
                if (best) Badge(stringResource(R.string.cleanup_best))
                if (item.isVideo) Badge(size)
            }
            if (item.isFavourite) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(TepalSizes.BadgeInset)
                        .size(TepalCleanUpSizes.Badge)
                        .background(TepalColors.Ink, CircleShape),
                ) {
                    Icon(
                        painterResource(R.drawable.ic_viewer_star_filled),
                        contentDescription = null,
                        tint = TepalColors.LightGreen,
                        modifier = Modifier.size(TepalCleanUpSizes.Star),
                    )
                }
            }
        }
        Box(
            Modifier
                .align(Alignment.TopEnd)
                .size(TepalSizes.MinTouchTarget)
                .toggleable(selected, role = Role.Checkbox) { selection.toggle(item.id) }
                .semantics { contentDescription = select },
        ) {
            if (selected) {
                SelectedCheck(Modifier.align(Alignment.TopEnd))
            } else {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(TepalSelectionSizes.CheckInset)
                        .size(TepalSelectionSizes.Check)
                        // Dark under light, so the ring shows on any photo.
                        .background(TepalViewerColors.Scrim, CircleShape)
                        .border(TepalSelectionSizes.Ring, TepalColors.OnDark, CircleShape),
                )
            }
        }
    }
}

@Composable
private fun Badge(text: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .background(TepalColors.Ink, CircleShape)
            .heightIn(min = TepalSizes.BadgeHeight)
            .padding(horizontal = TepalSizes.Space8),
    ) {
        Text(text, style = MaterialTheme.typography.labelMedium, color = TepalColors.OnDark)
    }
}

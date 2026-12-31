package com.dculus.tepal.feature.viewer

import android.text.format.Formatter
import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import com.dculus.tepal.R
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.ui.LocalTepalPalette
import com.dculus.tepal.core.ui.PillButton
import com.dculus.tepal.core.ui.PillButtonColors
import com.dculus.tepal.core.ui.TepalSizes
import com.dculus.tepal.core.ui.TepalViewerColors
import com.dculus.tepal.core.ui.TepalViewerSizes

@Composable
fun ViewerTopBar(
    item: MediaItem?,
    onBack: () -> Unit,
    onFavourite: () -> Unit,
    onDetails: () -> Unit,
    modifier: Modifier = Modifier,
    town: String? = null,
    onMore: (() -> Unit)? = null,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .padding(start = TepalViewerSizes.TopBarStart, end = TepalViewerSizes.TopBarEnd, top = TepalViewerSizes.TopBarTop),
    ) {
        TopIconButton(R.drawable.ic_viewer_back, stringResource(R.string.viewer_back), onBack)
        Column(Modifier.weight(1f)) {
            if (item != null) Title(item, town)
        }
        if (item != null) {
            TopIconButton(
                icon = if (item.isFavourite) R.drawable.ic_viewer_heart_filled else R.drawable.ic_viewer_heart,
                label = stringResource(
                    if (item.isFavourite) R.string.viewer_remove_favourite else R.string.viewer_add_favourite,
                ),
                onClick = onFavourite,
                tint = if (item.isFavourite) TepalViewerColors.FavouriteOn else LocalTepalPalette.current.onMedia,
            )
            TopIconButton(
                icon = R.drawable.ic_viewer_info,
                label = stringResource(
                    if (item.isVideo) R.string.viewer_video_details else R.string.viewer_photo_details,
                ),
                onClick = onDetails,
            )
            if (onMore != null) {
                TopIconButton(R.drawable.ic_viewer_more, stringResource(R.string.viewer_more), onMore)
            }
        }
    }
}

@Composable
private fun Title(item: MediaItem, town: String?) {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    Text(
        text = dayTitle(item.takenAtMillis, locale),
        style = MaterialTheme.typography.titleSmall.copy(
            fontSize = TepalViewerSizes.TitleText,
            lineHeight = TepalViewerSizes.TitleLineHeight,
        ),
        modifier = Modifier.semantics { heading() },
    )
    val time = timeOfDay(context, item.takenAtMillis)
    Text(
        text = listOfNotNull(
            time,
            Formatter.formatShortFileSize(context, item.sizeBytes).takeIf { item.isVideo },
            town,
        ).joinToString(),
        style = MaterialTheme.typography.bodySmall.copy(
            fontSize = TepalViewerSizes.SubtitleText,
            lineHeight = TepalViewerSizes.SubtitleLineHeight,
        ),
        color = LocalTepalPalette.current.mutedOnMedia,
    )
}

@Composable
private fun TopIconButton(
    @DrawableRes icon: Int,
    label: String,
    onClick: () -> Unit,
    tint: Color = LocalTepalPalette.current.onMedia,
) {
    IconButton(onClick = onClick, modifier = Modifier.size(TepalSizes.MinTouchTarget)) {
        Icon(painterResource(icon), contentDescription = label, tint = tint, modifier = Modifier.size(TepalViewerSizes.TopIcon))
    }
}

private const val LARGE_FONT = 1.5f

/** A video's own buttons, in place of Edit and More. */
class VideoTools(val onTrim: () -> Unit, val onSaveFrame: () -> Unit, val enabled: Boolean)

/** Edit appears only for photos, and only when the app can open an editor. */
@Composable
fun ViewerBottomBar(
    isVideo: Boolean,
    onEdit: (() -> Unit)?,
    onShare: () -> Unit,
    onDelete: () -> Unit,
    onMore: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    videoTools: VideoTools? = null,
) {
    // With large text each worded button gets its own line, or the words would break apart. Where there is width for
    // one line, as in landscape, it is kept: stacked buttons would leave the photo almost no height.
    val large = LocalDensity.current.fontScale >= LARGE_FONT
    val narrow = with(LocalDensity.current) {
        LocalWindowInfo.current.containerSize.width.toDp() < TepalViewerSizes.OneLineWidth
    }
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(TepalViewerSizes.ButtonGap, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(TepalViewerSizes.ButtonGap),
        itemVerticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = TepalViewerSizes.BottomBarMargin)
            .padding(bottom = if (compact) TepalViewerSizes.StripGap else TepalViewerSizes.BottomBarBottom),
    ) {
        val pill = if (large && narrow) Modifier.fillMaxWidth() else Modifier.weight(1f)
        if (!isVideo && onEdit != null) {
            PillButton(
                text = stringResource(R.string.viewer_edit),
                icon = R.drawable.ic_viewer_edit,
                onClick = onEdit,
                colors = PillButtonColors.of(
                    LocalTepalPalette.current.onLightButton,
                    container = LocalTepalPalette.current.lightButton,
                ),
                modifier = pill,
            )
        }
        if (videoTools != null) {
            PillButton(
                text = stringResource(R.string.video_trim),
                icon = R.drawable.ic_editor_crop,
                onClick = videoTools.onTrim,
                enabled = videoTools.enabled,
                colors = PillButtonColors.of(
                    LocalTepalPalette.current.onLightButton,
                    container = LocalTepalPalette.current.lightButton,
                ),
                modifier = if (large && narrow) pill else Modifier,
            )
            PillButton(
                text = stringResource(R.string.video_save_frame),
                icon = R.drawable.ic_viewer_image,
                onClick = videoTools.onSaveFrame,
                enabled = videoTools.enabled,
                colors = PillButtonColors.of(LocalTepalPalette.current.onMedia),
                border = outline(),
                modifier = pill,
            )
            CircleButton(R.drawable.ic_viewer_share, stringResource(R.string.viewer_share), onShare)
        } else {
            PillButton(
                text = stringResource(R.string.viewer_share),
                icon = R.drawable.ic_viewer_share,
                onClick = onShare,
                colors = PillButtonColors.of(LocalTepalPalette.current.onMedia),
                border = outline(),
                modifier = pill,
            )
        }
        CircleButton(R.drawable.ic_viewer_delete, stringResource(R.string.viewer_delete), onDelete)
        if (videoTools == null) {
            CircleButton(R.drawable.ic_viewer_more, stringResource(R.string.viewer_more), onMore)
        }
    }
}

@Composable
fun outline() = BorderStroke(TepalViewerSizes.ButtonStroke, LocalTepalPalette.current.mutedOnMedia)

@Composable
private fun CircleButton(@DrawableRes icon: Int, label: String, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.size(TepalSizes.MinTouchTarget)) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(TepalSizes.ButtonHeight)
                .border(outline(), CircleShape),
        ) {
            Icon(
                painterResource(icon),
                contentDescription = label,
                tint = LocalTepalPalette.current.onMedia,
                modifier = Modifier.size(TepalViewerSizes.CircleIcon),
            )
        }
    }
}

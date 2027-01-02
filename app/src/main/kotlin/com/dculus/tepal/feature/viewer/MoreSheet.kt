package com.dculus.tepal.feature.viewer

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import com.dculus.tepal.R
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.ui.PillButton
import com.dculus.tepal.core.ui.PillButtonColors
import com.dculus.tepal.core.ui.TepalSheet
import com.dculus.tepal.core.ui.TepalSizes
import com.dculus.tepal.core.ui.TepalViewerSizes

/** Design 13 without Lock, Slideshow and "For you", which are later features. */
@Composable
fun MoreSheet(
    item: MediaItem,
    onDismiss: () -> Unit,
    onAlbum: (() -> Unit)?,
    onPrint: () -> Unit,
    onUseAs: () -> Unit,
    onRename: () -> Unit,
    onMakeSmaller: (() -> Unit)? = null,
    tools: List<PhotoTool> = emptyList(),
    onTool: (PhotoTool) -> Unit = {},
) {
    TepalSheet(onDismiss, scrim = Color.Transparent, overMedia = true) {
        MoreActions(item, onDismiss, onAlbum, onPrint, onUseAs, onRename, onMakeSmaller, tools, onTool)
    }
}

@Composable
fun ColumnScope.MoreActions(
    item: MediaItem,
    onDismiss: () -> Unit,
    onAlbum: (() -> Unit)?,
    onPrint: () -> Unit,
    onUseAs: () -> Unit,
    onRename: () -> Unit,
    onMakeSmaller: (() -> Unit)? = null,
    tools: List<PhotoTool> = emptyList(),
    onTool: (PhotoTool) -> Unit = {},
) {
    Text(
        text = stringResource(R.string.viewer_what_next),
        style = MaterialTheme.typography.titleLarge.copy(
            fontSize = TepalViewerSizes.SheetTitleText,
            lineHeight = TepalViewerSizes.SheetTitleLineHeight,
        ),
        modifier = Modifier
            .padding(bottom = TepalViewerSizes.CardPadding)
            .semantics { heading() },
    )
    if (tools.isNotEmpty()) PhotoTools(tools, onTool)
    val canPrint = !item.isVideo
    if (onAlbum != null || canPrint) {
        Row(Modifier.fillMaxWidth().padding(bottom = TepalViewerSizes.PillIconGap)) {
            if (onAlbum != null) {
                CircleAction(R.drawable.ic_viewer_album, R.string.viewer_album, onAlbum, Modifier.weight(1f))
            }
            if (canPrint) {
                CircleAction(R.drawable.ic_viewer_print, R.string.viewer_print, onPrint, Modifier.weight(1f))
            }
        }
    }
    if (!item.isVideo) {
        SheetRow(
            icon = R.drawable.ic_viewer_use_as,
            title = stringResource(R.string.viewer_use_as),
            subtitle = stringResource(R.string.viewer_use_as_hint),
            onClick = onUseAs,
        )
        HorizontalDivider()
    }
    if (onMakeSmaller != null) {
        SheetRow(
            icon = R.drawable.ic_video_smaller,
            title = stringResource(R.string.video_smaller_title),
            subtitle = stringResource(R.string.video_smaller_hint),
            onClick = onMakeSmaller,
        )
        HorizontalDivider()
    }
    SheetRow(
        icon = R.drawable.ic_viewer_edit,
        title = stringResource(R.string.viewer_rename),
        subtitle = item.name,
        onClick = onRename,
    )
    PillButton(
        text = stringResource(R.string.viewer_close),
        onClick = onDismiss,
        colors = PillButtonColors.of(MaterialTheme.colorScheme.onPrimary, container = MaterialTheme.colorScheme.primary),
        modifier = Modifier.fillMaxWidth().padding(top = TepalViewerSizes.RowGap),
    )
}

/** What other features can do with this photo, as tiles: three in a row, or two with large text. */
@Composable
private fun PhotoTools(tools: List<PhotoTool>, onTool: (PhotoTool) -> Unit) {
    Text(
        stringResource(R.string.viewer_tools),
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier
            .padding(bottom = TepalViewerSizes.ButtonGap)
            .semantics { heading() },
    )
    // Three would break long words with very large text.
    val across = if (LocalDensity.current.fontScale >= TWO_ACROSS_FONT) 2 else 3
    Column(verticalArrangement = Arrangement.spacedBy(TepalViewerSizes.ButtonGap)) {
        tools.chunked(across).forEach { row ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(TepalViewerSizes.ButtonGap),
                modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max),
            ) {
                row.forEach { ToolTile(it, { onTool(it) }, Modifier.weight(1f).fillMaxHeight()) }
                repeat(across - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
    Row(
        horizontalArrangement = Arrangement.spacedBy(TepalViewerSizes.StripGap, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().padding(vertical = TepalViewerSizes.CardPadding),
    ) {
        val muted = MaterialTheme.colorScheme.onSurfaceVariant
        Icon(
            painterResource(R.drawable.ic_people_phone),
            contentDescription = null,
            tint = muted,
            modifier = Modifier.size(TepalViewerSizes.PillIcon),
        )
        Text(stringResource(R.string.viewer_original_stays), style = MaterialTheme.typography.bodySmall, color = muted)
    }
    HorizontalDivider(Modifier.padding(bottom = TepalViewerSizes.CardPadding))
}

private const val TWO_ACROSS_FONT = 1.5f

@Composable
private fun ToolTile(tool: PhotoTool, onClick: () -> Unit, modifier: Modifier) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(TepalViewerSizes.ToolTileRadius),
        color = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = modifier.semantics { role = Role.Button },
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(TepalViewerSizes.PillIconGap),
            modifier = Modifier.padding(horizontal = TepalSizes.Space4, vertical = TepalSizes.Space12),
        ) {
            IconCircle(tool.icon, TepalViewerSizes.ToolCircle)
            Text(
                text = stringResource(tool.label),
                style = MaterialTheme.typography.titleSmall,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun CircleAction(@DrawableRes icon: Int, label: Int, onClick: () -> Unit, modifier: Modifier) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(TepalViewerSizes.StripGap),
        modifier = modifier.clickable(role = Role.Button, onClick = onClick),
    ) {
        IconCircle(icon, TepalViewerSizes.ActionCircle)
        Text(
            text = stringResource(label),
            style = MaterialTheme.typography.labelMedium,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
fun IconCircle(@DrawableRes icon: Int, size: Dp = TepalViewerSizes.RowIconCircle) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(size)
            .background(MaterialTheme.colorScheme.secondaryContainer, CircleShape),
    ) {
        Icon(
            painterResource(icon),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.size(TepalViewerSizes.CircleIcon),
        )
    }
}

/** An icon circle beside one or two lines, used by both sheets. */
@Composable
fun SheetRow(@DrawableRes icon: Int, title: String, subtitle: String?, onClick: (() -> Unit)? = null) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(TepalViewerSizes.RowGap),
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (onClick != null) {
                    Modifier.clickable(role = Role.Button, onClick = onClick)
                } else {
                    Modifier.semantics(mergeDescendants = true) {}
                },
            )
            .heightIn(min = TepalViewerSizes.RowMinHeight)
            .padding(vertical = TepalViewerSizes.StripGap),
    ) {
        IconCircle(icon)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall.copy(fontSize = TepalViewerSizes.TitleText))
            if (subtitle != null) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = TepalViewerSizes.SubtitleText),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

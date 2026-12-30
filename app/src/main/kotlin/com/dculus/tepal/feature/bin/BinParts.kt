package com.dculus.tepal.feature.bin

import android.text.format.Formatter
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import com.dculus.tepal.R
import com.dculus.tepal.core.ui.PillButton
import com.dculus.tepal.core.ui.PillButtonColors
import com.dculus.tepal.core.ui.TepalRadii
import com.dculus.tepal.core.ui.TepalSelectionSizes
import com.dculus.tepal.core.ui.TepalSizes
import com.dculus.tepal.core.ui.TepalViewerSizes
import com.dculus.tepal.core.ui.selection.SelectionState

private const val LARGE_FONT = 1.5f

@Composable
internal fun BinHeader(onBack: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            .padding(
                start = TepalSelectionSizes.HeaderStart,
                top = TepalSizes.TitlePaddingTop,
                end = TepalSizes.TitlePaddingEnd,
                bottom = TepalSizes.TitlePaddingBottom,
            )
            .heightIn(min = TepalSizes.TitleRowHeight),
    ) {
        IconButton(onClick = onBack, modifier = Modifier.size(TepalSizes.MinTouchTarget)) {
            Icon(
                painterResource(R.drawable.ic_viewer_back),
                contentDescription = stringResource(R.string.bin_back),
                modifier = Modifier.size(TepalSelectionSizes.HeaderIcon),
            )
        }
        Column(Modifier.weight(1f)) {
            Text(
                stringResource(R.string.bin_title),
                style = MaterialTheme.typography.titleLarge.copy(
                    fontSize = TepalSelectionSizes.TitleText,
                    lineHeight = TepalSelectionSizes.TitleLineHeight,
                ),
                modifier = Modifier.semantics { heading() },
            )
            Text(
                stringResource(R.string.bin_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** How much is in the bin, and how much of it is selected. */
@Composable
internal fun BinCard(count: Int, bytes: Long, selection: SelectionState, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val selected = selection.count
    Surface(
        shape = RoundedCornerShape(TepalRadii.Card),
        color = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = modifier.fillMaxWidth(),
    ) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(TepalSizes.Space16),
            itemVerticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .padding(
                    horizontal = TepalSelectionSizes.CardPaddingHorizontal,
                    vertical = TepalSelectionSizes.CardPaddingVertical,
                )
                .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        ) {
            Text(
                stringResource(R.string.bin_count, count),
                style = MaterialTheme.typography.displaySmall.copy(
                    fontSize = TepalSelectionSizes.BigNumberText,
                    lineHeight = TepalSelectionSizes.BigNumberLineHeight,
                ),
            )
            Column(Modifier.weight(1f).widthIn(min = TepalSelectionSizes.BigNumberWidth)) {
                Text(
                    pluralStringResource(R.plurals.bin_card_items, count, Formatter.formatShortFileSize(context, bytes)),
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    if (selected == 0) {
                        stringResource(R.string.bin_card_hint)
                    } else {
                        pluralStringResource(R.plurals.bin_selected, selected, selected)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** "Restore all" and "Empty bin", or the same two for the selected items. */
@Composable
internal fun BinBar(selection: SelectionState, onRestore: () -> Unit, onDelete: () -> Unit) {
    val count by remember(selection) { derivedStateOf { selection.count } }
    Surface(
        shape = RoundedCornerShape(topStart = TepalRadii.BottomBarTop, topEnd = TepalRadii.BottomBarTop),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        // With large text each button gets its own line.
        val large = LocalDensity.current.fontScale >= LARGE_FONT
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(TepalViewerSizes.ButtonGap),
            verticalArrangement = Arrangement.spacedBy(TepalViewerSizes.ButtonGap),
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal),
                )
                .padding(
                    start = TepalSizes.ScreenPadding,
                    end = TepalSizes.ScreenPadding,
                    top = TepalSelectionSizes.BinBarTop,
                    bottom = TepalSelectionSizes.BinBarBottom,
                ),
        ) {
            val button = if (large) Modifier.fillMaxWidth() else Modifier.weight(1f)
            val colors = MaterialTheme.colorScheme
            BarButton(
                if (count == 0) stringResource(R.string.bin_restore_all) else stringResource(R.string.bin_restore_some, count),
                R.drawable.ic_undo,
                onRestore,
                button,
                PillButtonColors.of(colors.onBackground, container = colors.background),
            )
            BarButton(
                if (count == 0) stringResource(R.string.bin_empty) else stringResource(R.string.bin_delete_some, count),
                R.drawable.ic_viewer_delete,
                onDelete,
                button,
                PillButtonColors.of(colors.onPrimary, container = colors.primary),
            )
        }
    }
}

@Composable
private fun BarButton(
    text: String,
    @DrawableRes icon: Int,
    onClick: () -> Unit,
    modifier: Modifier,
    colors: androidx.compose.material3.ButtonColors,
) = PillButton(text = text, onClick = onClick, modifier = modifier, icon = icon, colors = colors)

/** Nothing in the bin, or it could not be read: an icon, a title, a sentence and one button. */
@Composable
internal fun BinMessageCard(
    @DrawableRes icon: Int,
    title: String,
    body: String,
    button: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(TepalRadii.Hero),
        color = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = modifier.widthIn(max = TepalSizes.ContentMaxWidth).fillMaxWidth(),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(
                start = TepalSizes.MessageCardPadding,
                end = TepalSizes.MessageCardPadding,
                top = TepalSizes.MessageCardPaddingTop,
                bottom = TepalSizes.MessageCardPadding,
            ),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(TepalSizes.MessageIconBox)
                    .background(
                        MaterialTheme.colorScheme.secondaryContainer,
                        RoundedCornerShape(TepalRadii.IconBox),
                    ),
            ) {
                Icon(
                    painterResource(icon),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(TepalSizes.MessageIcon),
                )
            }
            Text(
                title,
                style = MaterialTheme.typography.titleLarge,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .padding(top = TepalSizes.Space20, bottom = TepalSizes.Space8)
                    .semantics { heading() },
            )
            Text(
                body,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            PillButton(
                text = button,
                onClick = onClick,
                colors = PillButtonColors.soft(),
                modifier = Modifier.fillMaxWidth().padding(top = TepalSizes.Space16),
            )
        }
    }
}

package com.dculus.tepal.core.ui.selection

import android.text.format.Formatter
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.dculus.tepal.R
import com.dculus.tepal.core.ui.TepalColors
import com.dculus.tepal.core.ui.TepalSelectionSizes
import com.dculus.tepal.core.ui.TepalSizes

/** The green ring just outside a selected tile. Put it before the clip. */
fun Modifier.selectionRing(selected: Boolean, radius: Dp): Modifier =
    if (!selected) {
        this
    } else {
        drawWithContent {
            drawContent()
            val width = TepalSelectionSizes.Ring.toPx()
            if (radius <= 0.dp) {
                // Draw inside the tile so thin photo grid gaps never overlap or clip at screen edges.
                val half = width / 2
                drawRect(
                    TepalColors.HeroGreen,
                    topLeft = Offset(half, half),
                    size = Size(size.width - width, size.height - width),
                    style = Stroke(width),
                )
            } else {
                val corner = radius.toPx() + width / 2
                drawRoundRect(
                    TepalColors.HeroGreen,
                    topLeft = Offset(-width / 2, -width / 2),
                    size = Size(size.width + width, size.height + width),
                    cornerRadius = CornerRadius(corner, corner),
                    style = Stroke(width),
                )
            }
        }
    }

/** The check mark in a selected tile's top corner. */
@Composable
fun SelectedCheck(modifier: Modifier = Modifier) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .padding(TepalSelectionSizes.CheckInset)
            .size(TepalSelectionSizes.Check)
            .background(TepalColors.HeroGreen, CircleShape),
    ) {
        Icon(
            painterResource(R.drawable.ic_select_check),
            contentDescription = null,
            tint = TepalColors.OnDark,
            modifier = Modifier.size(TepalSelectionSizes.CheckIcon),
        )
    }
}

/** From this font scale on, a button beside a title goes under it. */
const val LARGE_TEXT = 1.5f

/** Takes the place of the screen's title while selecting. */
@Composable
fun SelectionTopBar(
    count: Int,
    totalBytes: Long,
    onClose: () -> Unit,
    onSelectAll: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    // With large text the button goes under the title, which would otherwise break into a narrow column.
    val stacked = LocalDensity.current.fontScale >= LARGE_TEXT
    val action: @Composable () -> Unit = {
        SelectionTextButton(
            stringResource(if (count == 0) R.string.select_all else R.string.select_clear),
            if (count == 0) onSelectAll else onClear,
        )
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .padding(
                start = TepalSelectionSizes.HeaderStart,
                top = TepalSizes.TitlePaddingTop,
                end = TepalSizes.TitlePaddingEnd,
                bottom = TepalSizes.TitlePaddingBottom,
            )
            .heightIn(min = TepalSizes.TitleRowHeight),
    ) {
        IconButton(onClick = onClose, modifier = Modifier.size(TepalSizes.MinTouchTarget)) {
            Icon(
                painterResource(R.drawable.ic_select_close),
                contentDescription = stringResource(R.string.select_stop),
                modifier = Modifier.size(TepalSelectionSizes.HeaderIcon),
            )
        }
        Column(Modifier.weight(1f)) {
            Column(
                Modifier
                    // Read out as it changes.
                    .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
            ) {
                Text(
                    if (count == 0) {
                        stringResource(R.string.select_photos)
                    } else {
                        pluralStringResource(R.plurals.select_count, count, count)
                    },
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontSize = TepalSelectionSizes.TitleText,
                        lineHeight = TepalSelectionSizes.TitleLineHeight,
                    ),
                    modifier = Modifier.semantics { heading() },
                )
                Text(
                    if (count == 0) {
                        stringResource(R.string.select_nothing)
                    } else {
                        Formatter.formatShortFileSize(context, totalBytes)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (stacked) action()
        }
        if (!stacked) action()
    }
}

/** A green word that can be pressed, as in "Clear". */
@Composable
fun SelectionTextButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    TextButton(onClick = onClick, modifier = modifier.heightIn(min = TepalSizes.MinTouchTarget)) {
        Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary)
    }
}

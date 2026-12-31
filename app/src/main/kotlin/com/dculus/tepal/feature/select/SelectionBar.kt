package com.dculus.tepal.feature.select

import androidx.annotation.DrawableRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import com.dculus.tepal.core.ui.LocalTepalPalette
import com.dculus.tepal.R
import com.dculus.tepal.core.ui.TepalSelectionSizes
import com.dculus.tepal.core.ui.selection.ExtraAction

private const val LARGE_FONT = 1.5f

/**
 * The dark bar of actions on the selected items. A null [onAlbum] leaves that action out. An [extra] action of the
 * page comes first and takes the favourite action's place, which keeps four to a line.
 */
@Composable
internal fun SelectionBar(
    favourite: Boolean,
    onShare: () -> Unit,
    onFavourite: () -> Unit,
    onAlbum: (() -> Unit)?,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    extra: ExtraAction? = null,
    onExtra: () -> Unit = {},
) {
    val palette = LocalTepalPalette.current
    Surface(
        color = palette.bar,
        contentColor = palette.onBar,
        shape = RoundedCornerShape(TepalSelectionSizes.BarRadius),
        modifier = modifier.fillMaxWidth(),
    ) {
        // With large text two to a row, or the words would break apart.
        val perRow = if (LocalDensity.current.fontScale >= LARGE_FONT) 2 else Int.MAX_VALUE
        FlowRow(
            maxItemsInEachRow = perRow,
            modifier = Modifier.padding(
                horizontal = TepalSelectionSizes.BarPaddingHorizontal,
                vertical = TepalSelectionSizes.BarPaddingVertical,
            ),
        ) {
            val item = Modifier.weight(1f)
            if (extra != null) Action(extra.icon, extra.label, onExtra, item)
            Action(R.drawable.ic_viewer_share, R.string.select_share, onShare, item)
            when {
                extra != null -> Unit
                favourite -> Action(R.drawable.ic_viewer_heart, R.string.select_favourite, onFavourite, item)
                else -> Action(R.drawable.ic_viewer_heart_filled, R.string.select_unfavourite, onFavourite, item)
            }
            if (onAlbum != null) Action(R.drawable.ic_viewer_album, R.string.select_album, onAlbum, item)
            Action(R.drawable.ic_viewer_delete, R.string.select_delete, onDelete, item)
        }
    }
}

@Composable
private fun Action(@DrawableRes icon: Int, label: Int, onClick: () -> Unit, modifier: Modifier) =
    Action(icon, stringResource(label), onClick, modifier)

@Composable
private fun Action(@DrawableRes icon: Int, label: String, onClick: () -> Unit, modifier: Modifier) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(TepalSelectionSizes.BarGap, Alignment.CenterVertically),
        modifier = modifier
            .clip(RoundedCornerShape(TepalSelectionSizes.BarRadius))
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = TepalSelectionSizes.BarAction),
    ) {
        Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(TepalSelectionSizes.BarIcon))
        Text(
            label,
            style = MaterialTheme.typography.labelMedium.copy(fontSize = TepalSelectionSizes.BarText),
            textAlign = TextAlign.Center,
        )
    }
}

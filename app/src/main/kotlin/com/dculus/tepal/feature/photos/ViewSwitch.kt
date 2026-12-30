package com.dculus.tepal.feature.photos

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import com.dculus.tepal.R
import com.dculus.tepal.core.ui.TepalSizes
import com.dculus.tepal.core.ui.selectedSegmentColors

enum class PhotosView(@param:StringRes val label: Int) {
    Days(R.string.photos_days),
    Months(R.string.photos_months),
    Years(R.string.photos_years),
}

/** Looks 44 dp tall as designed; each choice can be touched over 48 dp. */
@Composable
internal fun ViewSwitch(selected: PhotosView, onSelect: (PhotosView) -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val track = colors.surfaceContainer
    val (fill, onFill) = selectedSegmentColors()
    Row(
        horizontalArrangement = Arrangement.spacedBy(TepalSizes.SwitchPadding),
        modifier = modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .drawBehind {
                val inset = TepalSizes.SwitchTrackInset.toPx()
                val height = size.height - 2 * inset
                drawRoundRect(
                    track,
                    topLeft = Offset(0f, inset),
                    size = Size(size.width, height),
                    cornerRadius = CornerRadius(height / 2),
                )
            }
            .padding(horizontal = TepalSizes.SwitchPadding)
            .selectableGroup(),
    ) {
        PhotosView.entries.forEach { view ->
            val isSelected = view == selected
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .heightIn(min = TepalSizes.SwitchHeight)
                    .selectable(isSelected, role = Role.Tab) { onSelect(view) }
                    .padding(vertical = TepalSizes.SwitchTrackInset + TepalSizes.SwitchPadding)
                    .background(if (isSelected) fill else Color.Transparent, CircleShape),
            ) {
                Text(
                    stringResource(view.label),
                    style = MaterialTheme.typography.titleSmall,
                    color = if (isSelected) onFill else colors.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(TepalSizes.Space4),
                )
            }
        }
    }
}

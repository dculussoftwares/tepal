package com.dculus.tepal.core.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import com.dculus.tepal.R
import com.dculus.tepal.core.data.ThemeChoice

val ThemeChoice.label: Int
    get() = when (this) {
        ThemeChoice.System -> R.string.theme_system
        ThemeChoice.Day -> R.string.theme_day
        ThemeChoice.Night -> R.string.theme_night
        ThemeChoice.Tepal -> R.string.theme_tepal
    }

private val ThemeChoice.hint: Int
    get() = when (this) {
        ThemeChoice.System -> R.string.theme_system_hint
        ThemeChoice.Day -> R.string.theme_day_hint
        ThemeChoice.Night -> R.string.theme_night_hint
        ThemeChoice.Tepal -> R.string.theme_tepal_hint
    }

/** The list of themes. Choosing is left to the caller, which also closes the sheet. */
@Composable
fun ThemeSheet(selected: ThemeChoice, onSelect: (ThemeChoice) -> Unit, onDismiss: () -> Unit) {
    TepalSheet(onDismiss) {
        Text(
            stringResource(R.string.theme_title),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(bottom = TepalSizes.Space8).semantics { heading() },
        )
        Column(Modifier.selectableGroup()) {
            ThemeChoice.entries.forEach { theme ->
                if (theme != ThemeChoice.entries.first()) {
                    HorizontalDivider(thickness = TepalSizes.Divider, color = MaterialTheme.colorScheme.outlineVariant)
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(TepalSizes.Space12),
                    modifier = Modifier
                        .fillMaxWidth()
                        .selectable(theme == selected, role = Role.RadioButton) { onSelect(theme) }
                        .heightIn(min = TepalThemeListSizes.RowHeight)
                        .padding(vertical = TepalThemeListSizes.RowPadding),
                ) {
                    ThemePreview(theme)
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(theme.label), style = MaterialTheme.typography.titleSmall)
                        Text(
                            stringResource(theme.hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    RadioButton(selected = theme == selected, onClick = null)
                }
            }
        }
    }
}

/** A tiny screen in the colours of a look. "Phone's setting" is Day on the left and Tepal on the right. */
@Composable
private fun ThemePreview(theme: ThemeChoice) {
    val shape = RoundedCornerShape(TepalThemeListSizes.PreviewRadius)
    Canvas(
        Modifier
            .size(TepalThemeListSizes.Preview)
            .clip(shape)
            .border(TepalThemeListSizes.PreviewEdge, MaterialTheme.colorScheme.outlineVariant, shape),
    ) {
        when (theme) {
            ThemeChoice.System -> {
                clipRect(right = size.width / 2) { drawLook(DayColors) }
                clipRect(left = size.width / 2) { drawLook(GreenColors) }
            }
            ThemeChoice.Day -> drawLook(DayColors)
            ThemeChoice.Night -> drawLook(NightColors)
            ThemeChoice.Tepal -> drawLook(GreenColors)
        }
    }
}

private fun DrawScope.drawLook(colors: ColorScheme) = with(TepalThemeListSizes) {
    val inset = PreviewInset.toPx()
    drawRect(colors.background)
    drawRect(colors.onBackground, Offset(inset, inset), Size(BarWidth.toPx(), BarHeight.toPx()))
    drawRoundRect(
        colors.surfaceContainer,
        Offset(inset, CardTop.toPx()),
        Size(CardWidth.toPx(), CardHeight.toPx()),
        CornerRadius(CardRadius.toPx()),
    )
    val radius = Dot.toPx() / 2
    val centre = DotInset.toPx() + radius
    drawCircle(TepalColors.HeroGreen, radius, Offset(size.width - centre, size.height - centre))
}

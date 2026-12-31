package com.dculus.tepal.feature.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import com.dculus.tepal.core.ui.LocalTepalPalette
import com.dculus.tepal.core.ui.TepalColors
import com.dculus.tepal.core.ui.TepalRadii
import com.dculus.tepal.core.ui.TepalSettingsSizes
import com.dculus.tepal.core.ui.TepalSizes

@Composable
internal fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier
            .padding(
                start = TepalSizes.Space24,
                end = TepalSizes.Space24,
                top = TepalSizes.Space14,
                bottom = TepalSizes.Space8,
            )
            .semantics { heading() },
    )
}

/** One card of rows with a line between them. */
@Composable
internal fun SettingsCard(content: @Composable ColumnScope.() -> Unit) {
    Surface(
        shape = RoundedCornerShape(TepalRadii.Card),
        color = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.fillMaxWidth().padding(horizontal = TepalSizes.ScreenPadding),
    ) {
        Column(
            Modifier.padding(horizontal = TepalSizes.Space20, vertical = TepalSettingsSizes.CardPadding),
            content = content,
        )
    }
}

@Composable
internal fun RowDivider() = HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

/** A row that only shows something, or that opens something when [onClick] is given. */
@Composable
internal fun SettingsRow(
    title: String,
    value: String? = null,
    action: String? = null,
    onClick: (() -> Unit)? = null,
) {
    RowFrame(
        if (onClick == null) {
            // Read as one thing, not as a title and then a loose value.
            Modifier.semantics(mergeDescendants = true) {}
        } else {
            Modifier.clickable(onClickLabel = action, role = Role.Button, onClick = onClick)
        },
    ) {
        Labels(title, value, Modifier.weight(1f))
        if (action != null) {
            Text(
                action,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.secondary,
            )
        }
    }
}

@Composable
internal fun SwitchRow(title: String, hint: String, checked: Boolean, onToggle: (Boolean) -> Unit) {
    val switchOff = LocalTepalPalette.current.switchOff
    RowFrame(Modifier.toggleable(checked, role = Role.Switch, onValueChange = onToggle)) {
        Labels(title, hint, Modifier.weight(1f))
        // The row is the control, so the switch takes no clicks or focus of its own.
        Switch(
            checked = checked,
            onCheckedChange = null,
            colors = SwitchDefaults.colors(
                checkedThumbColor = TepalColors.Surface,
                checkedTrackColor = TepalColors.HeroGreen,
                checkedBorderColor = TepalColors.HeroGreen,
                uncheckedThumbColor = TepalColors.Surface,
                uncheckedTrackColor = switchOff,
                uncheckedBorderColor = switchOff,
            ),
        )
    }
}

@Composable
private fun RowFrame(modifier: Modifier, content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(TepalSizes.Space12),
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = TepalSettingsSizes.RowHeight)
            .padding(vertical = TepalSizes.Space8),
        content = content,
    )
}

@Composable
private fun Labels(title: String, value: String?, modifier: Modifier) {
    Column(modifier) {
        Text(title, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold))
        if (value != null) {
            Text(
                value,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

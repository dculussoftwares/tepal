package com.dculus.tepal.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import com.dculus.tepal.R
import com.dculus.tepal.core.data.ThemeChoice
import com.dculus.tepal.core.ui.TepalSheet
import com.dculus.tepal.core.ui.TepalSizes
import com.dculus.tepal.core.ui.TepalViewerSizes

internal val ThemeChoice.label: Int
    get() = when (this) {
        ThemeChoice.System -> R.string.settings_theme_system
        ThemeChoice.Day -> R.string.settings_theme_day
        ThemeChoice.Night -> R.string.settings_theme_night
        ThemeChoice.Tepal -> R.string.settings_theme_tepal
    }

@Composable
internal fun ThemeSheet(selected: ThemeChoice, onSelect: (ThemeChoice) -> Unit, onDismiss: () -> Unit) {
    TepalSheet(onDismiss) {
        Text(
            stringResource(R.string.settings_theme),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(bottom = TepalSizes.Space8).semantics { heading() },
        )
        Column(Modifier.selectableGroup()) {
            ThemeChoice.entries.forEach { theme ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(TepalSizes.Space12),
                    modifier = Modifier
                        .fillMaxWidth()
                        .selectable(theme == selected, role = Role.RadioButton) { onSelect(theme) }
                        .heightIn(min = TepalViewerSizes.RowMinHeight),
                ) {
                    RadioButton(selected = theme == selected, onClick = null)
                    Text(stringResource(theme.label), style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
    }
}

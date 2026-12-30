package com.dculus.tepal.core.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics

/** A question with two answers, as in design 08. */
@Composable
fun ConfirmSheet(
    title: String,
    message: String,
    confirm: String,
    cancel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    overMedia: Boolean = false,
    /** For what can't be undone: the confirming button is red. */
    destructive: Boolean = false,
) {
    TepalSheet(onDismiss, overMedia = overMedia) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge.copy(
                fontSize = TepalViewerSizes.SheetTitleText,
                lineHeight = TepalViewerSizes.SheetTitleLineHeight,
            ),
            modifier = Modifier.semantics { heading() },
        )
        Text(
            text = message,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = TepalViewerSizes.StripGap, bottom = TepalViewerSizes.SheetButtonGap),
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(TepalViewerSizes.ButtonGap), modifier = Modifier.fillMaxWidth()) {
            PillButton(
                text = cancel,
                onClick = onDismiss,
                colors = PillButtonColors.of(MaterialTheme.colorScheme.onBackground, container = MaterialTheme.colorScheme.background),
                modifier = Modifier.weight(1f),
            )
            PillButton(
                text = confirm,
                onClick = onConfirm,
                colors = with(MaterialTheme.colorScheme) {
                    if (destructive) {
                        PillButtonColors.of(onError, container = error)
                    } else {
                        PillButtonColors.of(onPrimary, container = primary)
                    }
                },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

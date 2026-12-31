package com.dculus.tepal.feature.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.FlowRowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.dculus.tepal.R
import com.dculus.tepal.core.ui.LocalTepalPalette
import com.dculus.tepal.core.ui.PillButton
import com.dculus.tepal.core.ui.PillButtonColors
import com.dculus.tepal.core.ui.TepalColors
import com.dculus.tepal.core.ui.TepalEditorSizes
import com.dculus.tepal.core.ui.TepalSheet
import com.dculus.tepal.feature.editor.edit.SaveError
import com.dculus.tepal.feature.editor.edit.SavePlan

@Composable
private fun Sheet(
    title: String,
    paragraphs: List<String>,
    onDismiss: () -> Unit,
    buttons: @Composable FlowRowScope.() -> Unit,
) {
    TepalSheet(onDismiss, overMedia = true) {
        Column(verticalArrangement = Arrangement.spacedBy(TepalEditorSizes.SheetGap)) {
            Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
            paragraphs.forEach {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(TepalEditorSizes.SheetButtonGap),
                verticalArrangement = Arrangement.spacedBy(TepalEditorSizes.SheetButtonGap),
                modifier = Modifier.fillMaxWidth(),
                content = buttons,
            )
        }
    }
}

@Composable
fun UnsavedSheet(onKeep: () -> Unit, onDiscard: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Sheet(
        title = stringResource(R.string.editor_leave_title),
        paragraphs = listOf(stringResource(R.string.editor_leave_body)),
        onDismiss = onKeep,
    ) {
        PillButton(
            stringResource(R.string.editor_keep), onKeep, Modifier.weight(1f),
            colors = PillButtonColors.of(colors.onSurface, colors.background),
        )
        PillButton(
            stringResource(R.string.editor_discard), onDiscard, Modifier.weight(1f),
            colors = PillButtonColors.of(colors.onError, colors.error),
        )
    }
}

@Composable
fun NoticeSheet(plan: SavePlan, onCancel: () -> Unit, onSave: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val size = plan.size
    val reduced = if (size.reduced) {
        stringResource(R.string.editor_notice_smaller, size.width, size.height)
    } else {
        null
    }
    val location = if (plan.losesLocation) stringResource(R.string.editor_notice_location) else null
    Sheet(
        title = stringResource(R.string.editor_notice_title),
        paragraphs = listOfNotNull(reduced, location),
        onDismiss = onCancel,
    ) {
        PillButton(
            stringResource(R.string.editor_cancel), onCancel, Modifier.weight(1f),
            colors = PillButtonColors.of(colors.onSurface, colors.background),
        )
        PillButton(
            stringResource(R.string.editor_save), onSave, Modifier.weight(1f),
            colors = PillButtonColors.of(colors.onPrimary, colors.primary),
        )
    }
}

@Composable
fun ErrorSheet(error: SaveError, onDismiss: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val message = when (error) {
        SaveError.NoSpace -> R.string.editor_error_space
        SaveError.NoMemory -> R.string.editor_error_memory
        SaveError.Gone -> R.string.editor_error_gone
        SaveError.Unreadable -> R.string.editor_error_unreadable
        SaveError.Failed -> R.string.editor_error_other
    }
    Sheet(
        title = stringResource(R.string.editor_error_title),
        paragraphs = listOf(stringResource(message)),
        onDismiss = onDismiss,
    ) {
        PillButton(
            stringResource(R.string.editor_ok), onDismiss, Modifier.weight(1f),
            colors = PillButtonColors.of(colors.onPrimary, colors.primary),
        )
    }
}

@Composable
fun SavingOverlay(progress: Float, onCancel: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(TepalEditorSizes.SheetGap, Alignment.CenterVertically),
        modifier = Modifier
            .fillMaxSize()
            .background(LocalTepalPalette.current.media.copy(alpha = TepalEditorSizes.SAVING_ALPHA))
            .verticalScroll(rememberScrollState())
            .padding(TepalEditorSizes.PanelPadding),
    ) {
        Text(
            text = stringResource(R.string.editor_saving),
            style = MaterialTheme.typography.titleMedium,
            color = LocalTepalPalette.current.onMedia,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
        LinearProgressIndicator(
            progress = { progress },
            color = TepalColors.HeroGreen,
            trackColor = LocalTepalPalette.current.mutedOnMedia,
        )
        PillButton(stringResource(R.string.editor_cancel), onCancel, colors = lightPill())
    }
}

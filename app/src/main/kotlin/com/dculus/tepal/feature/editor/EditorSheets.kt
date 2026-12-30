package com.dculus.tepal.feature.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.dculus.tepal.R
import com.dculus.tepal.core.ui.TepalColors
import com.dculus.tepal.core.ui.TepalEditorSizes
import com.dculus.tepal.core.ui.TepalRadii
import com.dculus.tepal.feature.editor.edit.SaveError
import com.dculus.tepal.feature.editor.edit.SavePlan

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Sheet(
    title: String,
    paragraphs: List<String>,
    onDismiss: () -> Unit,
    buttons: @Composable androidx.compose.foundation.layout.FlowRowScope.() -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        // The sheet has a window of its own: the screen behind it is dark, and the sheet follows the theme.
        properties = ModalBottomSheetProperties(
            isAppearanceLightStatusBars = false,
            isAppearanceLightNavigationBars = colors.surfaceContainer == TepalColors.Surface,
        ),
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = TepalRadii.Card, topEnd = TepalRadii.Card),
        containerColor = colors.surfaceContainer,
        contentColor = colors.onSurface,
        scrimColor = TepalColors.MediaBackground.copy(alpha = TepalEditorSizes.DIM_ALPHA),
        dragHandle = {
            Box(
                Modifier
                    .padding(top = TepalEditorSizes.SheetHandleTop, bottom = TepalEditorSizes.SheetHandleBottom)
                    .size(TepalEditorSizes.SheetHandleWidth, TepalEditorSizes.SheetHandleHeight)
                    .background(colors.outlineVariant, CircleShape),
            )
        },
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(TepalEditorSizes.SheetGap),
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(TepalEditorSizes.SheetPadding),
        ) {
            Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
            paragraphs.forEach {
                Text(it, style = MaterialTheme.typography.bodyLarge, color = colors.onSurfaceVariant)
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
            stringResource(R.string.editor_keep), colors.background, colors.onSurface, onKeep, Modifier.weight(1f),
        )
        PillButton(
            stringResource(R.string.editor_discard), colors.error, colors.onError, onDiscard, Modifier.weight(1f),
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
            stringResource(R.string.editor_cancel), colors.background, colors.onSurface, onCancel, Modifier.weight(1f),
        )
        PillButton(
            stringResource(R.string.editor_save), colors.primary, colors.onPrimary, onSave, Modifier.weight(1f),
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
            stringResource(R.string.editor_ok), colors.primary, colors.onPrimary, onDismiss, Modifier.weight(1f),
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
            .background(TepalColors.MediaBackground.copy(alpha = TepalEditorSizes.SAVING_ALPHA))
            .verticalScroll(rememberScrollState())
            .padding(TepalEditorSizes.PanelPadding),
    ) {
        Text(
            text = stringResource(R.string.editor_saving),
            style = MaterialTheme.typography.titleMedium,
            color = TepalColors.OnDark,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
        LinearProgressIndicator(
            progress = { progress },
            color = TepalColors.HeroGreen,
            trackColor = TepalColors.MutedTextOnDark,
        )
        PillButton(stringResource(R.string.editor_cancel), TepalColors.Background, TepalColors.Ink, onCancel)
    }
}

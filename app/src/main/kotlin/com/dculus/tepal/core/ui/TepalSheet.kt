package com.dculus.tepal.core.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

/** The bottom sheet from the designs: 30 top corners, a small handle, content that scrolls when it has to. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TepalSheet(
    onDismiss: () -> Unit,
    scrim: Color = LocalTepalPalette.current.scrim,
    /** True when what stays visible above the sheet is dark in every theme, so the status bar needs light icons. */
    overMedia: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = TepalRadii.Card, topEnd = TepalRadii.Card),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
        scrimColor = scrim,
        properties = ModalBottomSheetProperties(
            isAppearanceLightStatusBars = !overMedia && MaterialTheme.colorScheme.background.luminance() > 0.5f,
            isAppearanceLightNavigationBars = MaterialTheme.colorScheme.surfaceContainer.luminance() > 0.5f,
        ),
        // Material wraps a drag handle in an unnamed button smaller than a touch target. The handle here is only
        // drawn; swiping down, tapping outside and Back close the sheet.
        dragHandle = null,
    ) {
        Box(
            Modifier
                .align(Alignment.CenterHorizontally)
                .padding(top = TepalViewerSizes.SheetHandleTop, bottom = TepalViewerSizes.SheetHandleBottom)
                .size(TepalViewerSizes.SheetHandleWidth, TepalViewerSizes.SheetHandleHeight)
                .background(MaterialTheme.colorScheme.outlineVariant, CircleShape),
        )
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(
                    start = TepalViewerSizes.SheetPadding,
                    end = TepalViewerSizes.SheetPadding,
                    bottom = TepalViewerSizes.SheetBottom,
                ),
            content = content,
        )
    }
}

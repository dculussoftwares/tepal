package com.dculus.tepal.feature.cleanup

import android.text.format.Formatter
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dculus.tepal.R
import com.dculus.tepal.core.ui.ToolRow

/** Clean up on the Tools tab, with what earlier looks found. */
@Composable
fun CleanUpToolRow(onOpen: () -> Unit, viewModel: CleanUpCardViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val bytes = state?.bytes
    ToolRow(
        icon = R.drawable.ic_cleanup_copies,
        title = stringResource(R.string.cleanup_title),
        hint = if (bytes == null) {
            stringResource(R.string.cleanup_tool_hint)
        } else {
            stringResource(R.string.cleanup_tool_found, Formatter.formatShortFileSize(LocalContext.current, bytes))
        },
        onOpen = onOpen,
    )
}

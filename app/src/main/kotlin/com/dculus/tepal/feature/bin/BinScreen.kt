package com.dculus.tepal.feature.bin

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dculus.tepal.R
import com.dculus.tepal.core.media.RunMediaRequests
import com.dculus.tepal.core.ui.ConfirmSheet
import com.dculus.tepal.core.ui.NoticeBar
import com.dculus.tepal.core.ui.TepalSelectionSizes
import com.dculus.tepal.core.ui.selection.SelectionState

/** What the person can do on the bin screen. */
internal data class BinActions(
    val onBack: () -> Unit = {},
    val onRestore: () -> Unit = {},
    val onDelete: () -> Unit = {},
    val onConfirm: () -> Unit = {},
    val onDismissConfirm: () -> Unit = {},
    val onDismissMessage: () -> Unit = {},
    val onRetry: () -> Unit = {},
)

@Composable
internal fun BinScreen(model: BinViewModel, onBack: () -> Unit) {
    val state by model.state.collectAsStateWithLifecycle()
    RunMediaRequests(model.requests)
    BackHandler(enabled = model.selection.count > 0, onBack = model.selection::stop)
    BinContent(
        state,
        model.selection,
        BinActions(
            onBack = onBack,
            onRestore = model::restore,
            onDelete = model::deleteForever,
            onConfirm = model::confirmDelete,
            onDismissConfirm = model::dismissConfirm,
            onDismissMessage = model::dismissMessage,
            onRetry = model::retry,
        ),
    )
}

@Composable
internal fun BinContent(
    state: BinState,
    selection: SelectionState,
    actions: BinActions,
) {
    Scaffold(
        topBar = { BinHeader(actions.onBack) },
        bottomBar = {
            if (!state.items.isNullOrEmpty()) {
                BinBar(selection, actions.onRestore, actions.onDelete)
            }
        },
        snackbarHost = {
            state.message?.let {
                Box(Modifier.padding(TepalSelectionSizes.BarMargin)) {
                    NoticeBar(messageText(it), onTimeout = actions.onDismissMessage)
                }
            }
        },
    ) { padding ->
        BinBody(state, selection, actions, Modifier.padding(padding))
    }

    state.confirm?.let { confirm ->
        val count = confirm.items.size
        ConfirmSheet(
            title = if (confirm.everything) {
                stringResource(R.string.bin_ask_empty)
            } else {
                pluralStringResource(R.plurals.bin_ask_some, count, count)
            },
            message = pluralStringResource(R.plurals.bin_ask_body, count),
            confirm = stringResource(R.string.bin_delete_forever),
            cancel = stringResource(R.string.bin_cancel),
            onConfirm = actions.onConfirm,
            onDismiss = actions.onDismissConfirm,
            destructive = true,
        )
    }
}

@Composable
private fun messageText(message: BinMessage): String = when (message) {
    is BinMessage.Restored -> pluralStringResource(R.plurals.bin_restored, message.count, message.count)
    is BinMessage.Deleted -> pluralStringResource(R.plurals.bin_deleted, message.count, message.count)
    BinMessage.NothingChanged -> stringResource(R.string.bin_nothing_changed)
    BinMessage.Failed -> stringResource(R.string.bin_failed)
}

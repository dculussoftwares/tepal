package com.dculus.tepal.feature.select

import android.content.ActivityNotFoundException
import android.content.Context
import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dculus.tepal.R
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.media.RunMediaRequests
import com.dculus.tepal.core.ui.ConfirmSheet
import com.dculus.tepal.core.ui.NoticeBar
import com.dculus.tepal.core.ui.TepalSelectionSizes
import com.dculus.tepal.core.ui.TepalSizes
import com.dculus.tepal.core.ui.selection.ExtraAction

/**
 * The frame around a screen whose items can be selected: while selecting, [bottomBar] gives way to the actions on the
 * selection; the delete question and the Undo bar are shown here too.
 *
 * [aboveBar] stays above either of them.
 *
 * The screen itself shows what is selected, through [SelectionViewModel.selection]. A null [onAddToAlbum] leaves that
 * action out. [beforeDelete] can hold items back just before they go to the bin. An [extraAction] is shown first in
 * the bar, and selecting stops after it.
 */
@Composable
fun SelectionScaffold(
    model: SelectionViewModel,
    aboveBar: @Composable () -> Unit = {},
    bottomBar: @Composable () -> Unit = {},
    onAddToAlbum: ((List<MediaItem>) -> Unit)? = null,
    beforeDelete: (suspend (List<MediaItem>) -> List<MediaItem>)? = null,
    extraAction: ExtraAction? = null,
    content: @Composable (PaddingValues) -> Unit,
) {
    val state by model.state.collectAsStateWithLifecycle()
    val selection = model.selection
    val context = LocalContext.current
    RunMediaRequests(model.requests)
    LaunchedEffect(model, context) {
        model.shares.collect { context.share(it)?.let(model::show) }
    }
    // Leaving for another screen ends the offer to undo; turning the phone does not.
    val activity = LocalActivity.current
    DisposableEffect(model) {
        onDispose {
            if (activity?.isChangingConfigurations != true) model.dismissUndo()
        }
    }

    val empty by remember(selection) { derivedStateOf { selection.count == 0 } }
    val notice: (@Composable () -> Unit)? = notice(state, model)
    Scaffold(
        bottomBar = {
            Column {
                aboveBar()
                if (!selection.active) {
                    bottomBar()
                } else {
                    // As tall as the tab bar it replaces, so the screen above keeps its size.
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .windowInsetsPadding(
                                WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal),
                            )
                            .heightIn(min = TepalSizes.BottomBarHeight)
                            .padding(
                                horizontal = TepalSelectionSizes.BarMargin,
                                vertical = TepalSelectionSizes.BarBottom,
                            ),
                    ) {
                        if (empty) {
                            notice?.invoke()
                        } else {
                            Actions(model, onAddToAlbum, beforeDelete, extraAction)
                        }
                    }
                }
            }
        },
        snackbarHost = {
            if (notice != null && !(selection.active && empty)) {
                Box(Modifier.padding(TepalSelectionSizes.BarMargin)) { notice() }
            }
        },
    ) { padding ->
        content(padding)
        // Composed after the content, so it comes before the content's own back handling.
        BackHandler(enabled = selection.active, onBack = selection::stop)
    }

    state.confirm?.let { items -> ConfirmBin(items, { model.confirmDelete(beforeDelete) }, model::dismissConfirm) }
}

@Composable
private fun Actions(
    model: SelectionViewModel,
    onAddToAlbum: ((List<MediaItem>) -> Unit)?,
    beforeDelete: (suspend (List<MediaItem>) -> List<MediaItem>)?,
    extra: ExtraAction?,
) {
    val library by model.library.collectAsStateWithLifecycle()
    val favourite by remember(model, library) {
        derivedStateOf {
            // Read so that this follows the selection.
            model.selection.ids
            !model.selectedItems().all { it.isFavourite }
        }
    }
    SelectionBar(
        favourite = favourite,
        onShare = model::share,
        onFavourite = model::toggleFavourite,
        onAlbum = onAddToAlbum?.let { add -> { add(model.selectedItems()) } },
        onDelete = { model.delete(beforeDelete) },
        extra = extra,
        onExtra = {
            val items = model.selectedItems()
            model.selection.stop()
            extra?.onClick?.invoke(items)
        },
    )
}

/** The message or Undo bar to show, if any. */
@Composable
private fun notice(state: SelectState, model: SelectionViewModel): (@Composable () -> Unit)? {
    val message = state.message
    val undo = state.undo
    return when {
        message != null -> {
            { NoticeBar(text(message), onTimeout = model::dismissMessage) }
        }
        undo != null -> {
            {
                NoticeBar(
                    text = pluralStringResource(R.plurals.select_binned, undo.size, undo.size),
                    action = stringResource(R.string.select_undo),
                    onAction = model::undo,
                    onTimeout = model::dismissUndo,
                )
            }
        }
        else -> null
    }
}

@Composable
private fun text(message: SelectMessage): String = when (message) {
    SelectMessage.NothingChanged -> stringResource(R.string.select_nothing_changed)
    SelectMessage.Failed -> stringResource(R.string.select_failed)
    SelectMessage.TooManyToShare -> pluralStringResource(R.plurals.select_share_limit, SHARE_LIMIT, SHARE_LIMIT)
    SelectMessage.NoApp -> stringResource(R.string.select_no_app)
    is SelectMessage.Changed -> pluralStringResource(R.plurals.select_changed, message.count, message.count)
    is SelectMessage.Favourited ->
        pluralStringResource(R.plurals.select_favourited, message.count, message.count)
    is SelectMessage.Unfavourited ->
        pluralStringResource(R.plurals.select_unfavourited, message.count, message.count)
}

@Composable
private fun ConfirmBin(items: List<MediaItem>, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val size = Formatter.formatShortFileSize(context, items.sumOf { it.sizeBytes })
    ConfirmSheet(
        title = pluralStringResource(R.plurals.select_bin_title, items.size, items.size),
        message = pluralStringResource(R.plurals.select_bin_message, items.size, size),
        confirm = stringResource(R.string.select_bin_confirm),
        cancel = stringResource(R.string.select_cancel),
        onConfirm = onConfirm,
        onDismiss = onDismiss,
    )
}

/** Null when the chooser opened. */
private fun Context.share(items: List<MediaItem>): SelectMessage? = try {
    startActivity(shareIntent(items))
    null
} catch (e: ActivityNotFoundException) {
    SelectMessage.NoApp
} catch (e: RuntimeException) {
    // Android reports an intent too large to send this way.
    SelectMessage.TooManyToShare
}

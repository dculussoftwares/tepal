package com.dculus.tepal.core.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.dculus.tepal.R
import com.dculus.tepal.core.media.FailureReason
import com.dculus.tepal.core.media.TransferCenter
import com.dculus.tepal.core.media.TransferProgress
import com.dculus.tepal.core.media.TransferReport
import com.dculus.tepal.core.media.TransferState
import com.dculus.tepal.core.media.rememberMediaRequestLauncher
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

@HiltViewModel
class TransferViewModel @Inject constructor(val center: TransferCenter) : ViewModel()

/**
 * Launches Android's requests for the last step of a move, only while the app is in front. There must be exactly one of
 * these in the app, above every screen.
 */
@Composable
fun TransferRequests(viewModel: TransferViewModel = hiltViewModel()) {
    val center = viewModel.center
    val state by center.state.collectAsStateWithLifecycle()
    val launcher = rememberMediaRequestLauncher()
    // A new token after the activity is recreated, so the lost answer is noticed.
    val owner = remember { Any() }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(state.ask?.requests, lifecycle) {
        if (state.ask == null) return@LaunchedEffect
        // Android's answer arrives before this screen is in front again.
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            val ask = center.state.value.ask ?: return@repeatOnLifecycle
            if (ask.owner == null) {
                center.launched(owner)
                launcher.launch(ask.requests) { center.answered(it.approvedRequests, it.refused) }
            } else {
                center.answerLost(owner)
            }
        }
    }
}

/** True while [TransferCard] has something to show. */
@Composable
fun transferCardShown(viewModel: TransferViewModel = hiltViewModel()): Boolean {
    val state by viewModel.center.state.collectAsStateWithLifecycle()
    val progress by viewModel.center.progress.collectAsStateWithLifecycle()
    return progress != null || state.question != null || state.reports.isNotEmpty()
}

/** What is running, what has to be asked and how it ended. It sits at the bottom of whichever screen is shown. */
@Composable
fun TransferCard(modifier: Modifier = Modifier, viewModel: TransferViewModel = hiltViewModel()) {
    val center = viewModel.center
    val state by center.state.collectAsStateWithLifecycle()
    val progress by center.progress.collectAsStateWithLifecycle()
    TransferBar(
        state = state,
        progress = progress,
        onCancel = center::cancel,
        onFinish = center::confirmFinish,
        onKeepBoth = center::declineFinish,
        onDismiss = center::dismiss,
        onMarkFavourites = center::markFavourites,
        modifier = modifier,
    )
}

/** One card at a time: progress first, then a question, then the oldest result. */
@Composable
fun TransferBar(
    state: TransferState,
    progress: TransferProgress?,
    onCancel: () -> Unit,
    onFinish: () -> Unit,
    onKeepBoth: () -> Unit,
    onDismiss: (Long) -> Unit,
    onMarkFavourites: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val question = state.question
    val report = state.reports.firstOrNull()
    if (progress == null && question == null && report == null) return
    Surface(
        shape = RoundedCornerShape(TepalRadii.Card),
        color = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shadowElevation = TepalSizes.Space4,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = TepalSizes.Space12, vertical = TepalSizes.Space8),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(TepalSizes.Space8),
            modifier = Modifier
                .heightIn(max = TepalAlbumSizes.BarMaxHeight)
                .verticalScroll(rememberScrollState())
                .padding(TepalSizes.Space16),
        ) {
            when {
                progress != null -> Progress(progress, onCancel)
                question != null -> {
                    Text(
                        pluralStringResource(R.plurals.transfer_finish_title, question.count, question.count),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        stringResource(
                            if (question.cancelled) {
                                R.string.transfer_finish_cancelled
                            } else {
                                R.string.transfer_finish_interrupted
                            },
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    SideBySide {
                        PillButton(
                            stringResource(R.string.transfer_keep_both),
                            onKeepBoth,
                            colors = PillButtonColors.soft(),
                        )
                        PillButton(stringResource(R.string.transfer_finish), onFinish)
                    }
                }
                report != null -> Report(report, onDismiss, onMarkFavourites)
            }
        }
    }
}

@Composable
private fun Progress(progress: TransferProgress, onCancel: () -> Unit) {
    val words = stringResource(
        if (progress.isMove) R.string.transfer_moving else R.string.transfer_copying,
        minOf(progress.done + 1, progress.total),
        progress.total,
    )
    Text(words, style = MaterialTheme.typography.titleMedium)
    val fraction = if (progress.bytesTotal > 0) progress.bytesDone.toFloat() / progress.bytesTotal else 0f
    LinearProgressIndicator(
        progress = { fraction },
        color = MaterialTheme.colorScheme.tertiary,
        trackColor = MaterialTheme.colorScheme.outlineVariant,
        modifier = Modifier.fillMaxWidth().heightIn(min = TepalAlbumSizes.ProgressHeight),
    )
    PillButton(
        stringResource(R.string.transfer_cancel),
        onCancel,
        Modifier.fillMaxWidth(),
        colors = PillButtonColors.soft(),
    )
}

@Composable
private fun Report(report: TransferReport, onDismiss: (Long) -> Unit, onMarkFavourites: (Long) -> Unit) {
    Column(
        verticalArrangement = Arrangement.spacedBy(TepalSizes.Space4),
        modifier = Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
    ) {
        reportLines(report).forEachIndexed { i, line ->
            Text(
                line,
                style = if (i == 0) {
                    MaterialTheme.typography.titleMedium
                } else {
                    MaterialTheme.typography.bodyMedium
                },
            )
        }
    }
    SideBySide {
        if (report.favouritesNotKept.isNotEmpty()) {
            PillButton(
                stringResource(R.string.transfer_mark_favourites),
                { onMarkFavourites(report.key) },
                colors = PillButtonColors.soft(),
            )
        }
        PillButton(stringResource(R.string.transfer_ok), { onDismiss(report.key) })
    }
}

/** What happened, never claiming more than did. */
@Composable
fun reportLines(report: TransferReport): List<String> = buildList {
    val done = report.done
    val target = report.target
    if (report.cancelled) add(stringResource(R.string.transfer_cancelled))
    if (done > 0) {
        add(
            when {
                report.isMove && target != null ->
                    pluralStringResource(R.plurals.transfer_moved_to, done, done, target)
                report.isMove -> pluralStringResource(R.plurals.transfer_moved, done, done)
                target != null -> pluralStringResource(R.plurals.transfer_copied_to, done, done, target)
                else -> pluralStringResource(R.plurals.transfer_copied, done, done)
            },
        )
    }
    if (report.keptBoth > 0) {
        add(pluralStringResource(R.plurals.transfer_kept_both, report.keptBoth, report.keptBoth))
    }
    if (done == 0 && report.keptBoth == 0) {
        add(stringResource(if (report.isMove) R.string.transfer_nothing_moved else R.string.transfer_nothing_copied))
    }
    report.stayed.forEach { (reason, count) ->
        add(pluralStringResource(R.plurals.transfer_stayed, count, count, stringResource(words(reason))))
    }
    report.failed.forEach { (reason, count) ->
        add(pluralStringResource(R.plurals.transfer_failed, count, count, stringResource(words(reason))))
    }
    val favourites = report.favouritesNotKept.size
    if (favourites > 0) add(pluralStringResource(R.plurals.transfer_favourites, favourites, favourites))
    if (report.favouritesUnchanged) add(stringResource(R.string.transfer_favourites_unchanged))
}

@StringRes
private fun words(reason: FailureReason): Int = when (reason) {
    FailureReason.NoSpace -> R.string.reason_no_space
    FailureReason.StorageRemoved -> R.string.reason_storage_removed
    FailureReason.SourceMissing -> R.string.reason_source_missing
    FailureReason.SourceChanged -> R.string.reason_source_changed
    FailureReason.NotReadable -> R.string.reason_not_readable
    FailureReason.CouldNotWrite -> R.string.reason_could_not_write
    FailureReason.NotVerified -> R.string.reason_not_verified
    FailureReason.LocationHidden -> R.string.reason_location_hidden
    FailureReason.CouldNotBin -> R.string.reason_could_not_bin
    FailureReason.FolderNotAllowed -> R.string.reason_folder_not_allowed
    FailureReason.AlreadyThere -> R.string.reason_already_there
    FailureReason.Interrupted -> R.string.reason_interrupted
}

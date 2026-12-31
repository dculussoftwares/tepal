package com.dculus.tepal.feature.video

import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dculus.tepal.R
import com.dculus.tepal.core.media.rememberMediaRequestLauncher
import com.dculus.tepal.core.ui.ConfirmSheet
import com.dculus.tepal.core.ui.LoadingPage
import com.dculus.tepal.core.ui.PillButton
import com.dculus.tepal.core.ui.PillButtonColors
import com.dculus.tepal.core.ui.TepalSizes

/** Sizes to choose from, each with an estimate; once saved, the person may move the original to the bin. */
@Composable
internal fun SmallerScreen(model: VideoViewModel, onClose: () -> Unit, onOriginalBinned: () -> Unit) {
    val state by model.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val launcher = rememberMediaRequestLauncher()
    LaunchedEffect(model, launcher) {
        model.prompts.collect { prompt ->
            launcher.launch(prompt.requests) { prompt.onOutcome(it.approvedRequests > 0) }
        }
    }
    LaunchedEffect(state.done) { if (state.done) onOriginalBinned() }
    fun size(bytes: Long) = Formatter.formatShortFileSize(context, bytes)

    VideoPageFrame(stringResource(R.string.video_smaller_title), onClose) {
        val item = state.item
        val info = state.info
        if (state.problem != null) {
            Announced(stringResource(state.problem!!.message), isError = true)
        } else if (item == null || info == null) {
            LoadingPage(text = stringResource(R.string.loading))
        } else {
            Text(
                stringResource(R.string.video_now, info.shortSide, size(item.sizeBytes)),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.semantics { heading() },
            )
            val saved = state.saved
            val progress = state.progress
            if (saved != null) {
                Announced(stringResource(R.string.video_smaller_saved, size(saved.bytes), size(item.sizeBytes)))
                LocationNote(state.keepsLocation)
                MainButton(stringResource(R.string.video_keep_both), onClose)
                PillButton(
                    text = stringResource(R.string.video_bin_original),
                    onClick = model::binOriginal,
                    colors = PillButtonColors.soft(),
                    modifier = Modifier.fillMaxWidth(),
                )
            } else if (state.choices.isEmpty()) {
                Announced(stringResource(R.string.video_no_smaller))
            } else {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                ) {
                    Column(Modifier.selectableGroup().padding(vertical = TepalSizes.Space8)) {
                        state.choices.forEach { choice ->
                            Choice(
                                title = stringResource(R.string.video_resolution, choice.shortSide),
                                size = stringResource(R.string.video_about, size(choice.estimatedBytes)),
                                selected = choice == state.choice,
                                enabled = progress == null,
                                onClick = { model.choose(choice) },
                            )
                        }
                    }
                }
                Text(
                    stringResource(if (info.isHdr) R.string.video_smaller_hint_hdr else R.string.video_smaller_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                LocationNote(state.keepsLocation)
                state.error?.let { Announced(stringResource(it.message), isError = true) }
                if (progress != null) {
                    Working(progress, model::cancel)
                } else {
                    MainButton(stringResource(R.string.video_make_copy), model::makeSmaller)
                }
            }
        }
    }
    if (state.confirmBin) {
        ConfirmSheet(
            title = stringResource(R.string.video_bin_title),
            message = stringResource(R.string.video_bin_message),
            confirm = stringResource(R.string.video_bin_confirm),
            cancel = stringResource(R.string.video_cancel),
            onConfirm = model::confirmBin,
            onDismiss = model::dismissBin,
        )
    }
}

@Composable
private fun Choice(title: String, size: String, selected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(TepalSizes.Space12),
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected, enabled = enabled, role = Role.RadioButton, onClick = onClick)
            .heightIn(min = TepalSizes.MinTouchTarget)
            .padding(horizontal = TepalSizes.Space16, vertical = TepalSizes.Space8),
    ) {
        RadioButton(selected = selected, onClick = null, enabled = enabled)
        Column {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                size,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

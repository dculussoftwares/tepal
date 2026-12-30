package com.dculus.tepal.feature.video

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import com.dculus.tepal.R
import com.dculus.tepal.core.ui.PillButton
import com.dculus.tepal.core.ui.PillButtonColors
import com.dculus.tepal.core.ui.TepalSizes

@get:StringRes
internal val VideoError.message: Int
    get() = when (this) {
        VideoError.NoSpace -> R.string.video_error_space
        VideoError.Unsupported -> R.string.video_error_unsupported
        VideoError.Damaged -> R.string.video_error_damaged
        VideoError.Protected -> R.string.video_error_protected
        VideoError.Gone -> R.string.video_error_gone
        VideoError.NotVerified -> R.string.video_error_not_verified
        VideoError.NotSmaller -> R.string.video_error_not_smaller
        VideoError.CopyGone -> R.string.video_error_copy_gone
    VideoError.NoFrame -> R.string.video_error_frame
        VideoError.Failed -> R.string.video_error_failed
    }

/** Read out by TalkBack as soon as it appears. */
@Composable
internal fun Announced(text: String, modifier: Modifier = Modifier, isError: Boolean = false) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyLarge,
        color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onBackground,
        textAlign = TextAlign.Center,
        modifier = modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
    )
}

/** Progress and cancel. Back cancels too, and the screen stays on so that the work is not stopped by sleep. */
@Composable
internal fun Working(progress: Float, onCancel: () -> Unit) {
    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
    BackHandler(onBack = onCancel)
    val label = stringResource(R.string.video_saving)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(TepalSizes.Space8),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Announced(label)
        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier.fillMaxWidth().semantics { contentDescription = label },
        )
        Text(
            stringResource(R.string.video_keep_open),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        PillButton(
            text = stringResource(R.string.video_cancel),
            onClick = onCancel,
            colors = PillButtonColors.soft(),
            modifier = Modifier.fillMaxWidth().padding(top = TepalSizes.Space4),
        )
    }
}

@Composable
internal fun MainButton(text: String, onClick: () -> Unit, enabled: Boolean = true) {
    PillButton(
        text = text,
        onClick = onClick,
        enabled = enabled,
        colors = PillButtonColors.of(MaterialTheme.colorScheme.onPrimary, container = MaterialTheme.colorScheme.primary),
        modifier = Modifier.fillMaxWidth(),
    )
}

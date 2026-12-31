package com.dculus.tepal.core.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import kotlinx.coroutines.delay

private const val NOTICE_MILLIS = 6_000L
private const val ACTION_NOTICE_MILLIS = 10_000L

/** The rounded bar from design 09: a short message, sometimes with one action. Goes away by itself. */
@Composable
fun NoticeBar(
    text: String,
    onTimeout: () -> Unit,
    modifier: Modifier = Modifier,
    action: String? = null,
    onAction: () -> Unit = {},
) {
    val accessibility = LocalAccessibilityManager.current
    val timeout by rememberUpdatedState(onTimeout)
    LaunchedEffect(text, action) {
        val normal = if (action == null) NOTICE_MILLIS else ACTION_NOTICE_MILLIS
        // People who need longer to read set that in Android; this respects it.
        delay(accessibility?.calculateRecommendedTimeoutMillis(normal, containsControls = action != null) ?: normal)
        timeout()
    }
    val palette = LocalTepalPalette.current
    Surface(
        color = palette.bar,
        contentColor = palette.onBar,
        shape = RoundedCornerShape(TepalRadii.Card),
        modifier = modifier
            .fillMaxWidth()
            .semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(TepalViewerSizes.RowGap),
            modifier = Modifier
                .heightIn(min = TepalViewerSizes.NoticeMinHeight)
                .padding(start = TepalViewerSizes.SheetPadding, end = TepalViewerSizes.StripGap),
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier
                    .weight(1f)
                    .padding(vertical = TepalViewerSizes.RowGap),
            )
            if (action != null) {
                PillButton(
                    text = action,
                    onClick = onAction,
                    colors = PillButtonColors.of(palette.onLightButton, container = palette.lightButton),
                    textSize = TepalViewerSizes.SmallPillTextSize,
                )
            }
        }
    }
}

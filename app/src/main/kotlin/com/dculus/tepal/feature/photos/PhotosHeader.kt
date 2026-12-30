package com.dculus.tepal.feature.photos

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import com.dculus.tepal.R
import com.dculus.tepal.core.ui.ScreenTitle
import com.dculus.tepal.core.ui.SettingsButton
import com.dculus.tepal.core.ui.Swap
import com.dculus.tepal.core.ui.TepalSizes
import com.dculus.tepal.core.ui.selection.SelectButton
import com.dculus.tepal.core.ui.selection.SelectionState
import com.dculus.tepal.core.ui.selection.SelectionTopBar

/** The title with its buttons, or what is selected. Both take the same room. */
@Composable
internal fun PhotosHeader(timeline: Timeline, selection: SelectionState, onSettings: () -> Unit) {
    Swap(
        showSecond = selection.active,
        first = {
            ScreenTitle(stringResource(R.string.tab_photos)) {
                SelectButton(selection::start)
                SettingsButton(onSettings)
            }
        },
        second = { SelectionTopBar(timeline.items, selection) },
    )
}

/** Where the view switch was, and as tall, so the grid does not move under the finger. */
@Composable
internal fun SelectionHint() {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = TepalSizes.SwitchHeight)
            .padding(horizontal = TepalSizes.ScreenPadding),
    ) {
        Text(
            stringResource(R.string.select_hint),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

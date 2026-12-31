package com.dculus.tepal.feature.photos

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import com.dculus.tepal.R
import com.dculus.tepal.core.data.ThemeChoice
import com.dculus.tepal.core.ui.ScreenTitle
import com.dculus.tepal.core.ui.SettingsButton
import com.dculus.tepal.core.ui.Swap
import com.dculus.tepal.core.ui.TepalLook
import com.dculus.tepal.core.ui.TepalSelectionSizes
import com.dculus.tepal.core.ui.TepalSizes
import com.dculus.tepal.core.ui.label
import com.dculus.tepal.core.ui.look
import com.dculus.tepal.core.ui.selection.SelectButton
import com.dculus.tepal.core.ui.selection.SelectionState
import com.dculus.tepal.core.ui.selection.SelectionTopBar

/** The title with its buttons, or what is selected. Both take the same room. */
@Composable
internal fun PhotosHeader(
    timeline: Timeline,
    selection: SelectionState,
    theme: ThemeChoice,
    onTheme: () -> Unit,
    onSettings: () -> Unit,
) {
    Swap(
        showSecond = selection.active,
        first = {
            ScreenTitle(stringResource(R.string.tab_photos)) {
                ThemeButton(theme, onTheme)
                SelectButton(selection::start)
                SettingsButton(onSettings)
            }
        },
        second = { SelectionTopBar(timeline.items, selection) },
    )
}

/** Its icon is the look in use, also when the phone decides it. */
@Composable
internal fun ThemeButton(theme: ThemeChoice, onClick: () -> Unit) {
    val (icon, name) = when (theme.look()) {
        TepalLook.Day -> R.drawable.ic_theme_day to ThemeChoice.Day
        TepalLook.Night -> R.drawable.ic_theme_night to ThemeChoice.Night
        TepalLook.Tepal -> R.drawable.ic_theme_tepal to ThemeChoice.Tepal
    }
    IconButton(onClick = onClick, modifier = Modifier.size(TepalSizes.MinTouchTarget)) {
        Icon(
            painterResource(icon),
            contentDescription = stringResource(R.string.theme_button, stringResource(name.label)),
            modifier = Modifier.size(TepalSelectionSizes.HeaderIcon),
        )
    }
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

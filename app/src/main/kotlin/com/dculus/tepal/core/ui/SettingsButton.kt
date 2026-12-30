package com.dculus.tepal.core.ui

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.dculus.tepal.R

/** The gear at the end of a tab's title row. */
@Composable
fun SettingsButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    IconButton(onClick, modifier.size(TepalSizes.MinTouchTarget)) {
        Icon(painterResource(R.drawable.ic_settings), stringResource(R.string.settings_title))
    }
}

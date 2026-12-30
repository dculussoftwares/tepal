package com.dculus.tepal.feature.albums

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.dculus.tepal.R
import com.dculus.tepal.core.ui.ScreenTitle

@Composable
fun AlbumsScreen(modifier: Modifier = Modifier) {
    Column(modifier.fillMaxSize()) {
        ScreenTitle(stringResource(R.string.tab_albums))
    }
}

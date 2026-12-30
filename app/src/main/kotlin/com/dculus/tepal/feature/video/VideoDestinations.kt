package com.dculus.tepal.feature.video

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import kotlinx.serialization.Serializable

/** Trims the video with this MediaStore id. */
@Serializable
data class TrimRoute(val id: Long)

/** Makes a smaller copy of the video with this MediaStore id. */
@Serializable
data class SmallerRoute(val id: Long)

fun NavGraphBuilder.videoScreens(onClose: () -> Unit) {
    composable<TrimRoute> {
        Page { TrimScreen(hiltViewModel(), onClose) }
    }
    composable<SmallerRoute> {
        Page { SmallerScreen(hiltViewModel(), onClose, onOriginalBinned = onClose) }
    }
}

@Composable
private fun Page(content: @Composable () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
        Box(Modifier.systemBarsPadding()) { content() }
    }
}

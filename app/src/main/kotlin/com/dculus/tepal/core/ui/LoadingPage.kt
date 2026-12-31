package com.dculus.tepal.core.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import com.dculus.tepal.R
import kotlinx.coroutines.delay

/** A quick load must not flash a spinner. */
internal const val LOADING_DELAY_MILLIS = 300L

/** A spinner and a line in the middle of the room left, shown only when loading takes a while. */
@Composable
fun LoadingPage(
    modifier: Modifier = Modifier,
    text: String = stringResource(R.string.loading_photos),
    color: Color = MaterialTheme.colorScheme.secondary,
    textColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(LOADING_DELAY_MILLIS)
        shown = true
    }
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        AnimatedVisibility(shown, enter = fadeIn()) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(TepalSizes.Space16),
                modifier = Modifier
                    .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }
                    .padding(TepalSizes.ScreenPadding),
            ) {
                // The text says it all: the spinner is not a second stop for TalkBack.
                CircularProgressIndicator(
                    color = color,
                    strokeWidth = TepalSizes.LoadingStroke,
                    modifier = Modifier.size(TepalSizes.LoadingSpinner).clearAndSetSemantics {},
                )
                Text(text, style = MaterialTheme.typography.bodyLarge, color = textColor, textAlign = TextAlign.Center)
            }
        }
    }
}

/** For a screen that cannot show anything because the library could not be read. */
@Composable
fun LibraryFailedPage() {
    MessagePage {
        MessageCard(
            R.drawable.ic_broken,
            stringResource(R.string.photos_failed_title),
            stringResource(R.string.photos_failed_body),
        )
    }
}

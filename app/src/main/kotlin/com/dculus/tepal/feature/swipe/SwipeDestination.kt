package com.dculus.tepal.feature.swipe

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.dculus.tepal.core.media.MediaItem
import kotlinx.serialization.Serializable

/** Swipe to clean. With a [pile] it opens on its cards, with the list of piles one step back. */
@Serializable
data class SwipeRoute(val pile: String? = null)

/** @param onView shows [MediaItem] large. */
fun NavGraphBuilder.swipeScreen(onBack: () -> Unit, onView: (MediaItem) -> Unit) {
    composable<SwipeRoute> { SwipeRouteScreen(onBack, onView) }
}

package com.dculus.tepal.feature.tools

import androidx.compose.runtime.Composable
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.navigation.ToolsRoute
import kotlinx.serialization.Serializable

/** The Tools tab. [tools] is built while drawing, so its words follow the phone's language. */
fun NavGraphBuilder.toolsTab(onSettings: () -> Unit, tools: @Composable () -> Tools) {
    composable<ToolsRoute> { ToolsScreen(tools(), onSettings) }
}

/**
 * Choosing photos for a tool that was opened from the Tools tab, where no photo is open yet. [tool] is a word of the
 * app's navigation and comes back with the choice. With [most] of 1 a tap is the choice; otherwise a button ends it.
 */
@Serializable
data class PickPhotosRoute(val tool: String, val most: Int = 1)

fun NavGraphBuilder.pickPhotos(onBack: () -> Unit, onPicked: (tool: String, photos: List<MediaItem>) -> Unit) {
    composable<PickPhotosRoute> { entry ->
        val route = entry.toRoute<PickPhotosRoute>()
        PickPhotosScreen(route.most, onBack, onPicked = { onPicked(route.tool, it) })
    }
}

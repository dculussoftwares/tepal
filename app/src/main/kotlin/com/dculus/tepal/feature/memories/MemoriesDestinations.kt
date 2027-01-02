package com.dculus.tepal.feature.memories

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.dculus.tepal.core.media.MediaItem
import kotlinx.serialization.Serializable

/** The story, starting at the memory from [yearsAgo] years back, or at the newest one. */
@Serializable
data class MemoriesRoute(val yearsAgo: Int = 0)

@Serializable
data object HiddenMemoriesRoute

/**
 * The story and the list of what was hidden, which go beside the tabs.
 *
 * @param onShare shares one photo or video.
 * @param onView shows one of [ids] in the viewer.
 */
fun NavGraphBuilder.memoriesScreens(
    onCloseStory: () -> Unit,
    onShare: (MediaItem) -> Unit,
    onView: (ids: List<Long>, id: Long) -> Unit,
    onBackFromHidden: () -> Unit,
) {
    composable<MemoriesRoute> { StoryScreen(hiltViewModel(), onCloseStory, onShare, onView) }
    composable<HiddenMemoriesRoute> {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Box(Modifier.safeDrawingPadding()) { HiddenScreen(onBackFromHidden, hiltViewModel()) }
        }
    }
}

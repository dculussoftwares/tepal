package com.dculus.tepal.feature.photos

import androidx.compose.runtime.Composable
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.ui.selection.SelectionState
import com.dculus.tepal.navigation.PhotosRoute

/**
 * [selection] is shared with whoever draws the actions for the selected items. [memories] gives the row above the
 * days, or null when there is none; it is another feature's.
 */
fun NavGraphBuilder.photosDestination(
    selection: SelectionState,
    onOpen: (MediaItem) -> Unit,
    onSettings: () -> Unit,
    onOpenPeople: () -> Unit,
    memories: @Composable () -> (@Composable (enabled: Boolean) -> Unit)? = { null },
) {
    composable<PhotosRoute> { PhotosScreen(onOpen, selection, onSettings, onOpenPeople, memories = memories()) }
}

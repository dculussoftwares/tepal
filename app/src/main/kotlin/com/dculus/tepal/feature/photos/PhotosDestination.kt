package com.dculus.tepal.feature.photos

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.ui.selection.SelectionState
import com.dculus.tepal.navigation.PhotosRoute

/** [selection] is shared with whoever draws the actions for the selected items. */
fun NavGraphBuilder.photosDestination(
    selection: SelectionState,
    onOpen: (MediaItem) -> Unit,
    onSettings: () -> Unit,
    onOpenPeople: () -> Unit,
) {
    composable<PhotosRoute> { PhotosScreen(onOpen, selection, onSettings, onOpenPeople) }
}

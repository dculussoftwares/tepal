package com.dculus.tepal.feature.search

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.dculus.tepal.core.media.AlbumKey
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.ui.selection.SelectionState
import com.dculus.tepal.navigation.SearchRoute

/** The Search tab. [selection] is shared with whoever draws the actions for the selected items. */
fun NavGraphBuilder.searchDestination(
    selection: SelectionState,
    onOpen: (MediaItem, String) -> Unit,
    onOpenAlbum: (AlbumKey) -> Unit,
    onOpenPlace: (Int) -> Unit,
    onSettings: () -> Unit,
    onOpenPerson: (Long) -> Unit,
    onOpenPeople: () -> Unit,
) {
    composable<SearchRoute> {
        SearchScreen(selection, onOpen, onOpenAlbum, onOpenPlace, onSettings, onOpenPerson, onOpenPeople)
    }
}

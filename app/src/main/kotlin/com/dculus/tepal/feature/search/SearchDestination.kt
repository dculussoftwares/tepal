package com.dculus.tepal.feature.search

import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.dculus.tepal.core.media.AlbumKey
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.ui.selection.SelectionState
import com.dculus.tepal.navigation.SearchRoute
import kotlinx.serialization.Serializable

/** The Search tab. [selection] is shared with whoever draws the actions for the selected items. */
fun NavGraphBuilder.searchDestination(
    selection: SelectionState,
    onOpen: (MediaItem, String) -> Unit,
    onOpenAlbum: (AlbumKey) -> Unit,
    onOpenPlace: (Int) -> Unit,
    onSettings: () -> Unit,
    onOpenPerson: (Long) -> Unit,
    onOpenPeople: () -> Unit,
    onOpenDescribed: (MediaItem, List<Long>) -> Unit,
    onDescribe: () -> Unit,
) {
    composable<SearchRoute> {
        SearchScreen(
            selection,
            onOpen,
            onOpenAlbum,
            onOpenPlace,
            onSettings,
            onOpenPerson,
            onOpenPeople,
            onOpenDescribed,
            onDescribe,
        )
    }
}

/** The page about search by description: asks first when it is off, else the download or the progress. */
@Serializable
data object DescribeRoute

/** A full screen page, which goes beside the tabs. */
fun NavGraphBuilder.describeScreen(onBack: () -> Unit) {
    composable<DescribeRoute> { DescribePage(hiltViewModel<DescribeViewModel>(), onBack) }
}

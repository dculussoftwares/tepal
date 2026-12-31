package com.dculus.tepal.feature.people

import androidx.compose.runtime.Composable
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.ui.selection.ExtraAction
import com.dculus.tepal.core.ui.selection.SelectionState
import kotlinx.serialization.Serializable

// A stand-in with the agreed signatures, to be replaced by the People screens.

@Serializable
data object PeopleRoute

@Serializable
data object PeopleSettingsRoute

@Serializable
data class PersonRoute(val personId: Long)

@Suppress("UNUSED_PARAMETER")
fun NavGraphBuilder.peopleScreens(
    navController: NavHostController,
    onOpen: (MediaItem, List<Long>) -> Unit,
    selectable: @Composable (extra: ExtraAction?, content: @Composable (SelectionState) -> Unit) -> Unit,
) {
    composable<PeopleRoute> {}
    composable<PeopleSettingsRoute> {}
    composable<PersonRoute> {}
}

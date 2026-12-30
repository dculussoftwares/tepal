package com.dculus.tepal.feature.places

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.ui.selection.SelectionState
import kotlinx.serialization.Serializable

@Serializable
data object PlacesRoute

@Serializable
data class PlaceRoute(val placeId: Int)

/**
 * The list of places and the page of one.
 *
 * @param onOpen a photo on a place's page was tapped.
 * @param selectable puts the actions on selected photos around a page that lets people select them.
 */
fun NavGraphBuilder.placesScreens(
    navController: NavHostController,
    onOpen: (MediaItem, Int) -> Unit,
    selectable: @Composable (content: @Composable (SelectionState) -> Unit) -> Unit,
) {
    composable<PlacesRoute> {
        val model = hiltViewModel<PlacesViewModel>()
        val index by model.index.collectAsStateWithLifecycle()
        Page {
            PlacesScreen(
                index = index,
                onBack = { navController.popBackStack() },
                onOpen = { navController.navigate(PlaceRoute(it.name.place.id)) { launchSingleTop = true } },
            )
        }
    }
    composable<PlaceRoute> { entry ->
        val id = entry.toRoute<PlaceRoute>().placeId
        val model = hiltViewModel<PlacesViewModel>()
        val index by model.index.collectAsStateWithLifecycle()
        selectable { selection ->
            Page {
                PlaceScreen(index, id, selection, { navController.popBackStack() }) { onOpen(it, id) }
            }
        }
    }
}

/** A full screen page: the background to the edges, the content clear of the system bars. */
@Composable
private fun Page(content: @Composable () -> Unit) {
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(Modifier.safeDrawingPadding()) { content() }
    }
}

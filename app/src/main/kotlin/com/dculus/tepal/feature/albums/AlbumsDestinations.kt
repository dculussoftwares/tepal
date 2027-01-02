package com.dculus.tepal.feature.albums

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import androidx.navigation.compose.dialog
import androidx.navigation.toRoute
import com.dculus.tepal.core.media.AlbumKey
import com.dculus.tepal.core.media.CopyMoveHandoff
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.ui.selection.SelectionState
import com.dculus.tepal.navigation.AlbumsRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.serialization.Serializable

@Serializable
data class AllAlbumsRoute(val filter: String)

/** Null for both means Favourites. */
@Serializable
data class AlbumRoute(val volume: String?, val relativePath: String?)

@Serializable
data class AddPhotosRoute(val volume: String, val relativePath: String)

/** The items are in [CopyMoveHandoff]. */
@Serializable
data object CopyMoveRoute

@HiltViewModel
class CopyMoveStarterViewModel @Inject constructor(val handoff: CopyMoveHandoff) : ViewModel()

/**
 * The one way to copy or move items: call the result with them, and the album to suggest if there is one.
 * Select and the viewer use this too.
 */
@Composable
fun rememberCopyMove(navController: NavHostController): (List<MediaItem>, AlbumKey?) -> Unit {
    val handoff = hiltViewModel<CopyMoveStarterViewModel>().handoff
    return { items, target ->
        if (items.isNotEmpty()) {
            handoff.put(items, target)
            navController.navigate(CopyMoveRoute) { launchSingleTop = true }
        }
    }
}

/** The Albums tab, which goes inside the tabs. Its pages are [albumsScreens]. */
fun NavGraphBuilder.albumsTab(
    onOpenAlbum: (AlbumKey?) -> Unit,
    onSeeAll: (AlbumFilter) -> Unit,
    onOpenBin: () -> Unit,
    onSettings: () -> Unit,
    onOpenPlaces: () -> Unit = {},
    hasPlaces: () -> Boolean = { false },
    onOpenPeople: () -> Unit = {},
    onOpenPerson: (Long) -> Unit = {},
) {
    composable<AlbumsRoute> {
        AlbumsScreen(
            onOpenAlbum,
            onSeeAll,
            onOpenBin,
            onSettings,
            onOpenPlaces = onOpenPlaces.takeIf { hasPlaces() },
            onOpenPeople = onOpenPeople,
            onOpenPerson = onOpenPerson,
        )
    }
}

fun NavHostController.openAlbum(key: AlbumKey?) = navigate(AlbumRoute(key?.volume, key?.relativePath))

fun NavHostController.openAllAlbums(filter: AlbumFilter) = navigate(AllAlbumsRoute(filter.name))

/**
 * The full screen pages and the picker, which go beside the tabs.
 *
 * @param onOpen a photo in an album was tapped; the album is null for Favourites.
 * @param selectable puts the actions on selected photos around a page that lets people select them.
 */
fun NavGraphBuilder.albumsScreens(
    navController: NavHostController,
    onOpen: (MediaItem, AlbumKey?) -> Unit,
    copyMove: (List<MediaItem>, AlbumKey?) -> Unit,
    selectable: @Composable (content: @Composable (SelectionState) -> Unit) -> Unit,
) {
    composable<AllAlbumsRoute> { entry ->
        Page {
            AllAlbumsScreen(
                initial = AlbumFilter.valueOf(entry.toRoute<AllAlbumsRoute>().filter),
                onBack = { navController.popBackStack() },
                onOpenAlbum = navController::openAlbum,
            )
        }
    }
    composable<AlbumRoute> { entry ->
        val route = entry.toRoute<AlbumRoute>()
        val key = route.volume?.let { AlbumKey(it, route.relativePath.orEmpty()) }
        val viewModel = hiltViewModel<AlbumViewModel, AlbumViewModel.Factory> { it.create(key) }
        selectable { selection ->
            Page {
                AlbumScreen(
                    viewModel = viewModel,
                    selection = selection,
                    onBack = { navController.popBackStack() },
                    onOpen = { onOpen(it, key) },
                    onAddPhotos = { key?.let { navController.navigate(AddPhotosRoute(it.volume, it.relativePath)) } },
                )
            }
        }
    }
    composable<AddPhotosRoute> { entry ->
        val route = entry.toRoute<AddPhotosRoute>()
        val album = AlbumKey(route.volume, route.relativePath)
        val viewModel = hiltViewModel<AddPhotosViewModel, AddPhotosViewModel.Factory> { it.create(album) }
        Page {
            AddPhotosScreen(
                viewModel = viewModel,
                onBack = { navController.popBackStack() },
                onAdd = {
                    // Closing the picker should land on the album, not back here.
                    navController.popBackStack()
                    copyMove(it, album)
                },
            )
        }
    }
    dialog<CopyMoveRoute>(dialogProperties = DialogProperties(usePlatformDefaultWidth = false)) {
        // The sheet brings its own scrim; the window behind it must not dim a second time.
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect { window?.setDimAmount(0f) }
        CopyMoveSheet(onClose = { navController.popBackStack<CopyMoveRoute>(inclusive = true) })
    }
}

/** A full screen page: the background to the edges, the content clear of the system bars. */
@Composable
private fun Page(content: @Composable () -> Unit) {
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(Modifier.safeDrawingPadding()) { content() }
    }
}

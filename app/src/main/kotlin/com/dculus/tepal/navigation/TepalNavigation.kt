package com.dculus.tepal.navigation

import android.widget.Toast
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.dculus.tepal.R
import com.dculus.tepal.core.media.MediaChanges
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.media.MediaRepository
import com.dculus.tepal.feature.albums.AlbumsScreen
import com.dculus.tepal.feature.editor.EditorRoute
import com.dculus.tepal.feature.editor.editorScreen
import com.dculus.tepal.feature.photos.photosDestination
import com.dculus.tepal.feature.viewer.ViewerRoute
import com.dculus.tepal.feature.viewer.ViewerSource
import com.dculus.tepal.feature.viewer.viewerScreen
import kotlinx.serialization.Serializable

@Serializable
internal data object TabsRoute

/** Full screen destinations are beside the tabs, not inside them, so opening one never resizes the grid behind it. */
@Composable
fun TepalNavigation(repository: MediaRepository, changes: MediaChanges) {
    val navController = rememberNavController()
    val context = LocalContext.current.applicationContext
    NavHost(
        navController = navController,
        startDestination = TabsRoute,
        enterTransition = { fadeIn() },
        exitTransition = { ExitTransition.None },
        popEnterTransition = { EnterTransition.None },
        popExitTransition = { fadeOut() },
    ) {
        composable<TabsRoute> {
            Tabs(
                onOpen = { item ->
                    navController.navigate(ViewerRoute.of(ViewerSource.Library, item.id)) { launchSingleTop = true }
                },
            )
        }
        viewerScreen(
            repository,
            changes,
            onBack = { navController.popBackStack<ViewerRoute>(inclusive = true) },
            onEdit = { item -> navController.navigate(EditorRoute(item.id)) { launchSingleTop = true } },
        )
        editorScreen(
            onClose = { navController.popBackStack<EditorRoute>(inclusive = true) },
            onSaved = { Toast.makeText(context, R.string.editor_saved, Toast.LENGTH_SHORT).show() },
        )
    }
}

@Composable
private fun Tabs(onOpen: (MediaItem) -> Unit) {
    val navController = rememberNavController()
    val entry by navController.currentBackStackEntryAsState()
    val selected = TopLevelTab.entries.firstOrNull { tab ->
        entry?.destination?.hierarchy?.any { it.hasRoute(tab.route::class) } == true
    } ?: TopLevelTab.Photos

    Scaffold(
        bottomBar = { TepalBottomBar(selected, onSelect = navController::switchTo) },
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = PhotosRoute,
            enterTransition = { EnterTransition.None },
            exitTransition = { ExitTransition.None },
            modifier = Modifier.padding(padding),
        ) {
            photosDestination(onOpen)
            composable<AlbumsRoute> { AlbumsScreen() }
        }
    }
}

private fun NavHostController.switchTo(tab: TopLevelTab) {
    navigate(tab.route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

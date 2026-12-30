package com.dculus.tepal.navigation

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.dculus.tepal.feature.albums.AlbumsScreen
import com.dculus.tepal.feature.photos.photosDestination

@Composable
fun TepalNavigation() {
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
            // Connect the viewer here: onOpen receives the tapped item.
            photosDestination(onOpen = {})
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

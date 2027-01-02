package com.dculus.tepal.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavHostController
import androidx.navigation.compose.currentBackStackEntryAsState
import com.dculus.tepal.core.stats.Screen
import com.dculus.tepal.core.stats.Stats
import com.dculus.tepal.core.stats.StatsEvent
import com.dculus.tepal.feature.albums.AddPhotosRoute
import com.dculus.tepal.feature.albums.AlbumRoute
import com.dculus.tepal.feature.albums.AllAlbumsRoute
import com.dculus.tepal.feature.albums.CopyMoveRoute
import com.dculus.tepal.feature.bin.BinRoute
import com.dculus.tepal.feature.cleanup.CleanUpRoute
import com.dculus.tepal.feature.clearer.ClearerRoute
import com.dculus.tepal.feature.editor.EditorRoute
import com.dculus.tepal.feature.memories.MemoriesRoute
import com.dculus.tepal.feature.phototext.PhotoTextRoute
import com.dculus.tepal.feature.places.PlacesRoute
import com.dculus.tepal.feature.recap.RecapRoute
import com.dculus.tepal.feature.privateshare.PrivateShareRoute
import com.dculus.tepal.feature.settings.SettingsRoute
import com.dculus.tepal.feature.swipe.SwipeRoute
import com.dculus.tepal.feature.video.SmallerRoute
import com.dculus.tepal.feature.video.TrimRoute
import com.dculus.tepal.feature.viewer.ViewerRoute

/** Counts each destination of [navController] as it opens. Only which screen, never what is on it. */
@Composable
internal fun TrackScreens(navController: NavHostController) {
    val entry by navController.currentBackStackEntryAsState()
    var counted by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(entry?.id) {
        val current = entry ?: return@LaunchedEffect
        // Turning the phone is not opening the screen again.
        if (current.id == counted) return@LaunchedEffect
        counted = current.id
        current.destination.screen()?.let { Stats.log(StatsEvent.ScreenOpened(it)) }
    }
}

private fun NavDestination.screen(): Screen? = when {
    hasRoute<PhotosRoute>() -> Screen.Photos
    hasRoute(TopLevelTab.Albums.route::class) -> Screen.Albums
    hasRoute(TopLevelTab.Search.route::class) -> Screen.Search
    hasRoute<ToolsRoute>() -> Screen.Tools
    hasRoute<AllAlbumsRoute>() -> Screen.AllAlbums
    hasRoute<AlbumRoute>() -> Screen.Album
    hasRoute<AddPhotosRoute>() -> Screen.AddPhotos
    hasRoute<CopyMoveRoute>() -> Screen.CopyMove
    hasRoute<ViewerRoute>() -> Screen.Viewer
    hasRoute<EditorRoute>() -> Screen.Editor
    hasRoute<TrimRoute>() || hasRoute<SmallerRoute>() -> Screen.VideoEditor
    hasRoute<BinRoute>() -> Screen.Bin
    hasRoute<PlacesRoute>() -> Screen.Places
    hasRoute<SettingsRoute>() -> Screen.Settings
    hasRoute<CleanUpRoute>() -> Screen.CleanUp
    hasRoute<RecapRoute>() -> Screen.Recap
    hasRoute<SwipeRoute>() -> Screen.Swipe
    hasRoute<PrivateShareRoute>() -> Screen.PrivateShare
    hasRoute<MemoriesRoute>() -> Screen.OnThisDay
    hasRoute<PhotoTextRoute>() -> Screen.PhotoText
    hasRoute<ClearerRoute>() -> Screen.Clearer
    // The People screens are left out on purpose: not even that face groups are used is counted.
    // The same goes for the page about search by description.
    else -> null
}

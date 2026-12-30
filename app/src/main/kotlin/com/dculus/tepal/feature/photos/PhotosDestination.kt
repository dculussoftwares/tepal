package com.dculus.tepal.feature.photos

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.navigation.PhotosRoute

fun NavGraphBuilder.photosDestination(onOpen: (MediaItem) -> Unit) {
    composable<PhotosRoute> { PhotosScreen(onOpen) }
}

package com.dculus.tepal.navigation

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.dculus.tepal.R
import kotlinx.serialization.Serializable

@Serializable
data object PhotosRoute

@Serializable
data object AlbumsRoute

@Serializable
data object SearchRoute

enum class TopLevelTab(
    val route: Any,
    @param:StringRes val label: Int,
    @param:DrawableRes val icon: Int,
) {
    Photos(PhotosRoute, R.string.tab_photos, R.drawable.ic_photos),
    Albums(AlbumsRoute, R.string.tab_albums, R.drawable.ic_albums),
    Search(SearchRoute, R.string.tab_search, R.drawable.ic_search),
}

package com.dculus.tepal.core.media

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

enum class PhotoAccess { All, Partial, None }

sealed interface MediaState {
    data object Loading : MediaState

    /** Newest first. */
    data class Ready(val items: List<MediaItem>) : MediaState

    /** MediaStore could not be read. The next refresh may succeed. */
    data object Failed : MediaState
}

/** The only way the app reads photos and videos. Reads happen off the main thread. */
interface MediaRepository {
    val access: StateFlow<PhotoAccess>

    /** Everything the app may see, except hidden, unfinished and binned items. */
    val library: StateFlow<MediaState>

    /** Items in the system bin. */
    val bin: StateFlow<MediaState>

    val albums: Flow<List<Album>>

    /** Call when the app returns to the front or a permission dialog closes: access may have changed. */
    fun onAccessMayHaveChanged()

    fun refresh()
}

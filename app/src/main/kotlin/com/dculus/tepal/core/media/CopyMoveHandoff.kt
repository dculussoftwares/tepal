package com.dculus.tepal.core.media

import javax.inject.Inject
import javax.inject.Singleton

/**
 * Carries the items to copy or move to the picker: thousands of them cannot go through a route. It is empty after the
 * app was killed, and the picker then closes.
 */
@Singleton
class CopyMoveHandoff @Inject constructor() {
    var items: List<MediaItem> = emptyList()
        private set

    /** The album already chosen, if any. */
    var target: AlbumKey? = null
        private set

    fun put(items: List<MediaItem>, target: AlbumKey? = null) {
        this.items = items.toList()
        this.target = target
    }
}

package com.dculus.tepal.feature.viewer

import com.dculus.tepal.core.media.MediaItem

/**
 * The items [source] covers, in the library's order. [keepId] stays in the favourites even after being unstarred, so
 * the photo doesn't jump away under the finger.
 */
fun List<MediaItem>.forSource(source: ViewerSource, keepId: Long?): List<MediaItem> = when (source) {
    ViewerSource.Library -> this
    ViewerSource.Favourites -> filter { it.isFavourite || it.id == keepId }
    is ViewerSource.Album -> filter { it.album == source.key }
}

/**
 * Which item to show after the list changed: the same one, else the nearest one that came after it, else the nearest
 * one before it. Null when nothing is left.
 */
fun nextCurrent(old: List<MediaItem>, new: List<MediaItem>, currentId: Long): Long? {
    if (new.isEmpty()) return null
    val present = new.mapTo(HashSet(new.size)) { it.id }
    if (currentId in present) return currentId
    val index = old.indexOfFirst { it.id == currentId }
    if (index >= 0) {
        for (i in index + 1..old.lastIndex) if (old[i].id in present) return old[i].id
        for (i in index - 1 downTo 0) if (old[i].id in present) return old[i].id
    }
    return new[index.coerceIn(0, new.lastIndex)].id
}

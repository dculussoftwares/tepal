package com.dculus.tepal.feature.viewer

import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.media.withoutWhatsApp

/**
 * The items [source] covers, in the library's order, or for a description in the order of its results. [keepId] stays in the favourites even after being unstarred, so
 * the photo doesn't jump away under the finger.
 */
fun List<MediaItem>.forSource(
    source: ViewerSource,
    keepId: Long?,
    showWhatsApp: Boolean = true,
    /** The ids in the source's place, search or people; only used for those three sources. */
    placed: Set<Long> = emptySet(),
): List<MediaItem> = when (source) {
    // The library is what Photos shows, so it follows the same choice.
    ViewerSource.Library -> if (showWhatsApp) this else withoutWhatsApp(keepId)
    ViewerSource.Favourites -> filter { it.isFavourite || it.id == keepId }
    is ViewerSource.Album -> filter { it.album == source.key }
    is ViewerSource.Group -> source.ids.toHashSet().let { ids -> filter { it.id in ids } }
    is ViewerSource.Described -> {
        val order = source.ids.withIndex().associate { (i, id) -> id to i }
        filter { it.id in order }.sortedBy { order[it.id] }
    }
    // Unstarring must not make the photo leave a search for favourites under the finger.
    is ViewerSource.Place, is ViewerSource.Search, is ViewerSource.People -> filter { it.id in placed || it.id == keepId }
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

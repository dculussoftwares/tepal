package com.dculus.tepal.feature.memories.widget

import com.dculus.tepal.core.media.AlbumKey
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.media.PhotoAccess
import com.dculus.tepal.core.memories.Memories
import com.dculus.tepal.core.memories.Memory
import java.time.LocalDate

/** What a widget can show. [P] is one photo it could use; the first that can still be read is taken. */
internal sealed interface WidgetChoice<out P> {
    /** Tepal may not see photos: only "Open Tepal". */
    data object NoAccess : WidgetChoice<Nothing>

    data object Empty : WidgetChoice<Nothing>

    data class Pictures<P>(val candidates: List<P>) : WidgetChoice<P>
}

/** How many photos are tried before giving up: one may have just been deleted. */
internal const val MOST_TRIED = 6

/** Newest year first, each year's card picture before the rest. */
internal fun onThisDayChoice(access: PhotoAccess, memories: Memories): WidgetChoice<Pair<Memory, MediaItem>> {
    if (access == PhotoAccess.None) return WidgetChoice.NoAccess
    val candidates = memories.list.asSequence()
        .flatMap { memory -> (sequenceOf(memory.cover) + memory.shown.asSequence()).map { memory to it } }
        .distinctBy { it.second.id }
        .take(MOST_TRIED)
        .toList()
    return if (candidates.isEmpty()) WidgetChoice.Empty else WidgetChoice.Pictures(candidates)
}

/**
 * The photos of [album] in the order they are tried on [day]. The order is mixed anew each day and stays the same
 * within it, also when photos are added to the album or taken from it.
 */
internal fun albumChoice(
    access: PhotoAccess,
    items: List<MediaItem>,
    album: AlbumKey?,
    day: LocalDate,
): WidgetChoice<MediaItem> {
    if (access == PhotoAccess.None) return WidgetChoice.NoAccess
    val candidates = items.asSequence()
        .filter { it.album == album && !it.isVideo }
        .sortedBy { mixed(it.id, day.toEpochDay()) }
        .take(MOST_TRIED)
        .toList()
    return if (candidates.isEmpty()) WidgetChoice.Empty else WidgetChoice.Pictures(candidates)
}

private fun mixed(id: Long, day: Long): Long {
    var x = id * 0x5851F42D4C957F2DL + day * 0x14057B7EF767814FL
    x = (x xor (x ushr 30)) * -0x40a7b892e31b1a47L
    x = (x xor (x ushr 27)) * -0x6b2fb644ecceee15L
    return x xor (x ushr 31)
}

package com.dculus.tepal.feature.albums

import com.dculus.tepal.core.media.AlbumKey
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.media.changes.isAllowedFolder

/** Why an album cannot be the target. */
enum class Blocked {
    /** Android does not let apps create this kind of file there. */
    NotAllowed,

    /** A move into the folder everything is already in. */
    AlreadyThere,
}

data class Destination(val album: AlbumEntry, val blocked: Blocked? = null)

/** What matters about the selection, worked out once however many items it has. */
data class SelectionFacts(
    val count: Int,
    val hasPhotos: Boolean,
    val hasVideos: Boolean,
    val bytes: Long,
    /** The one folder everything is in, or null. */
    val folder: AlbumKey?,
    val folderName: String?,
) {
    companion object {
        fun of(items: List<MediaItem>): SelectionFacts {
            val folder = items.firstOrNull()?.album?.takeIf { first -> items.all { it.album.isSameFolder(first) } }
            return SelectionFacts(
                count = items.size,
                hasPhotos = items.any { !it.isVideo },
                hasVideos = items.any { it.isVideo },
                bytes = items.sumOf { it.sizeBytes },
                folder = folder,
                folderName = folder?.let { items.first().albumName },
            )
        }
    }
}

internal fun AlbumKey.isSameFolder(other: AlbumKey) =
    volume == other.volume && relativePath.equals(other.relativePath, ignoreCase = true)

fun allows(folder: AlbumKey, photos: Boolean, videos: Boolean): Boolean =
    (!photos || isAllowedFolder(folder.relativePath, isVideo = false)) &&
        (!videos || isAllowedFolder(folder.relativePath, isVideo = true))

/** Every real album as a target, the chosen one first, then those that can be used. */
fun destinationsFor(
    albums: List<AlbumEntry>,
    facts: SelectionFacts,
    isMove: Boolean,
    preferred: AlbumKey?,
): List<Destination> = albums.mapNotNull { album ->
    val key = album.key ?: return@mapNotNull null
    val blocked = when {
        !allows(key, facts.hasPhotos, facts.hasVideos) -> Blocked.NotAllowed
        isMove && facts.folder?.isSameFolder(key) == true -> Blocked.AlreadyThere
        else -> null
    }
    Destination(album, blocked)
}.sortedBy {
    when {
        it.album.key == preferred -> 0
        it.blocked == null -> 1
        else -> 2
    }
}

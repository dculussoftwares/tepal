package com.dculus.tepal.feature.albums

import android.provider.MediaStore
import androidx.compose.runtime.Immutable
import com.dculus.tepal.core.media.Album
import com.dculus.tepal.core.media.AlbumKey
import com.dculus.tepal.core.media.AlbumOrigin
import com.dculus.tepal.core.media.MediaItem

/** Where an album is, shown only when another has the same name. */
data class AlbumPlace(val path: String, val onCard: Boolean)

/** An album as it is listed. A null [key] is Favourites. */
@Immutable
data class AlbumEntry(
    val key: AlbumKey?,
    /** Null for Favourites, which the screen names. */
    val name: String?,
    val count: Int,
    val cover: MediaItem?,
    val newestAtMillis: Long,
    val origin: AlbumOrigin,
    val place: AlbumPlace? = null,
)

/** The albums in the order given, telling apart those that share a name. */
fun entriesOf(albums: List<Album>): List<AlbumEntry> {
    val uses = albums.groupingBy { it.name.lowercase() }.eachCount()
    return albums.map { album ->
        AlbumEntry(
            key = album.key,
            name = album.name,
            count = album.count,
            cover = album.cover,
            newestAtMillis = album.newestAtMillis,
            origin = album.origin,
            place = if (uses.getValue(album.name.lowercase()) > 1) placeOf(album.key) else null,
        )
    }
}

internal fun placeOf(key: AlbumKey) = AlbumPlace(
    path = key.relativePath.trimEnd('/'),
    onCard = key.volume != MediaStore.VOLUME_EXTERNAL_PRIMARY && key.volume != MediaStore.VOLUME_EXTERNAL,
)

/** Parent folder name (prefixed with an ellipsis when nested deeper) for tight album cards. */
internal fun shortPlace(path: String): String {
    val parts = path.trimEnd('/').split('/').filter(String::isNotBlank)
    return when (parts.size) {
        0 -> ""
        1 -> parts[0]
        2 -> parts[0]
        else -> "…/${parts[parts.size - 2]}"
    }
}

/** Null when there are no favourites. [items] are newest first. */
fun favouritesEntry(items: List<MediaItem>): AlbumEntry? {
    val favourites = items.filter { it.isFavourite }
    val newest = favourites.firstOrNull() ?: return null
    return AlbumEntry(null, null, favourites.size, newest, newest.takenAtMillis, AlbumOrigin.Mine)
}

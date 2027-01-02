package com.dculus.tepal.core.media

import android.net.Uri
import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable

/** One photo or video as MediaStore described it when it was read. It may be gone by the time it is used. */
@Immutable
data class MediaItem(
    val id: Long,
    val uri: Uri,
    val isVideo: Boolean,
    val name: String,
    val mimeType: String,
    val album: AlbumKey,
    val albumName: String,
    /** Date taken, or date modified when the file has no date taken. */
    val takenAtMillis: Long,
    val modifiedAtSeconds: Long,
    val sizeBytes: Long,
    /** As displayed, after rotation. Zero when unknown. */
    val width: Int,
    val height: Int,
    /** Zero for photos. */
    val durationMillis: Long,
    val isFavourite: Boolean,
    /** When Android removes the item from the bin. Null outside the bin. */
    val binExpiresAtSeconds: Long? = null,
    /** False when MediaStore has no date taken, so [takenAtMillis] is a stand-in that may still be improved. */
    val hasDateTaken: Boolean = true,
    /** True when MediaStore had no date, and [takenAtMillis] is the one Tepal read from the file itself. */
    val dateFromFile: Boolean = false,
) {
    /** True when [takenAtMillis] is when it was really taken, and not when the file was saved on this phone. */
    val isDateReal get() = hasDateTaken || dateFromFile
}

/** A folder on one storage volume. The same path on the phone and on an SD card is two albums. */
@Immutable
@Serializable
data class AlbumKey(
    val volume: String,
    /** As MediaStore stores it, with a trailing slash: `DCIM/Camera/`. */
    val relativePath: String,
)

@Immutable
data class Album(
    val key: AlbumKey,
    val name: String,
    /** Null for a new album that has no photos yet. */
    val cover: MediaItem?,
    val count: Int,
    val newestAtMillis: Long,
    val origin: AlbumOrigin,
)

enum class AlbumOrigin { Mine, FromApp }

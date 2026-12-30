package com.dculus.tepal.core.media

import android.net.Uri

fun item(
    id: Long,
    takenAt: Long = 1_700_000_000_000 - id,
    path: String = "DCIM/Camera/",
    volume: String = "external_primary",
    video: Boolean = false,
) = MediaItem(
    id = id,
    uri = Uri.parse("content://media/$volume/images/media/$id"),
    isVideo = video,
    name = "$id.jpg",
    mimeType = if (video) "video/mp4" else "image/jpeg",
    album = AlbumKey(volume, path),
    albumName = path.trimEnd('/').substringAfterLast('/'),
    takenAtMillis = takenAt,
    modifiedAtSeconds = takenAt / 1000,
    sizeBytes = 100,
    width = 40,
    height = 30,
    durationMillis = if (video) 23_000 else 0,
    isFavourite = false,
)

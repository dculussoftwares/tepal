package com.dculus.tepal.core.media

/** One album per folder per volume, the one with the newest item first. [items] are newest first. */
internal fun albumsOf(items: List<MediaItem>): List<Album> =
    items.groupBy { it.album }.map { (key, inFolder) ->
        val newest = inFolder.first()
        Album(
            key = key,
            name = newest.albumName,
            cover = newest,
            count = inFolder.size,
            newestAtMillis = newest.takenAtMillis,
            origin = originOf(key.relativePath),
        )
    }.sortedByDescending { it.newestAtMillis }

/*
 * "Mine" is a folder the person made: Pictures/<name>/ (where Tepal makes new albums) or a folder of
 * their own at the top of the storage. Everything else is filled by the camera or by apps: DCIM,
 * Download, Android, screenshots, recordings, and the folders well-known apps create under Pictures.
 * MediaStore does not say who made a folder, so this goes by name.
 */
internal fun originOf(relativePath: String): AlbumOrigin {
    val parts = relativePath.split('/').filter(String::isNotBlank).map(String::lowercase)
    val top = parts.firstOrNull() ?: return AlbumOrigin.FromApp
    val mine = when (top) {
        "pictures" -> parts.size > 1 && parts[1] !in appFolders
        in systemFolders -> false
        else -> top !in appFolders
    }
    return if (mine) AlbumOrigin.Mine else AlbumOrigin.FromApp
}

private val systemFolders = setOf(
    "dcim", "download", "downloads", "android", "movies", "documents", "music", "recordings",
    "podcasts", "ringtones", "alarms", "notifications", "audiobooks",
)

private val appFolders = setOf(
    "screenshots", "screen recordings", "screenrecords", "whatsapp", "instagram", "telegram",
    "twitter", "x", "facebook", "messenger", "snapchat", "signal", "reddit", "pinterest",
    "tiktok", "discord", "sharechat", "quickshare", "bluetooth",
)

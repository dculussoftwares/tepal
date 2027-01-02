package com.dculus.tepal.core.media

import com.dculus.tepal.core.data.EmptyAlbum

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

/** [fromMedia] with the new albums that have no file yet, newest first. */
internal fun withEmptyAlbums(fromMedia: List<Album>, empty: List<EmptyAlbum>): List<Album> {
    val new = empty.filterNot { it.isAmong(fromMedia) }.map {
        Album(
            key = AlbumKey(it.volume, it.relativePath),
            name = it.relativePath.trimEnd('/').substringAfterLast('/'),
            cover = null,
            count = 0,
            newestAtMillis = it.createdAtMillis,
            origin = AlbumOrigin.Mine,
        )
    }
    return if (new.isEmpty()) fromMedia else (fromMedia + new).sortedByDescending { it.newestAtMillis }
}

/** MediaStore's folder names ignore case. */
internal fun EmptyAlbum.isAmong(albums: List<Album>): Boolean =
    albums.any { it.key.volume == volume && it.key.relativePath.equals(relativePath, ignoreCase = true) }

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

/** Whether a folder path, as MediaStore writes it, is or is inside a screenshots folder. */
internal fun isScreenshotFolder(relativePath: String): Boolean =
    relativePath.split('/').any { it.equals("Screenshots", ignoreCase = true) }

/** WhatsApp's folders, both the ordinary and the business app, wherever Android version put them. */
internal fun isWhatsApp(relativePath: String): Boolean =
    relativePath.split('/').any { it.lowercase() in whatsAppFolders }

private val whatsAppFolders = setOf(
    "whatsapp", "whatsapp business", "com.whatsapp", "com.whatsapp.w4b",
    "whatsapp images", "whatsapp video", "whatsapp animated gifs",
)

/** These items without WhatsApp's, asking once for each folder. */
fun List<MediaItem>.withoutWhatsApp(keepId: Long? = null): List<MediaItem> {
    val hidden = HashMap<AlbumKey, Boolean>()
    return filter { it.id == keepId || !hidden.getOrPut(it.album) { isWhatsApp(it.album.relativePath) } }
}

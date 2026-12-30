package com.dculus.tepal.core.media

import android.content.ContentUris
import android.database.Cursor
import android.net.Uri
import android.provider.MediaStore
import android.provider.MediaStore.Files.FileColumns

/** Turns MediaStore rows into [MediaItem]s. Any column but the id may be missing or nonsense. */
internal object MediaRows {
    val projection = arrayOf(
        FileColumns._ID,
        FileColumns.MEDIA_TYPE,
        FileColumns.DISPLAY_NAME,
        FileColumns.MIME_TYPE,
        FileColumns.RELATIVE_PATH,
        FileColumns.BUCKET_DISPLAY_NAME,
        FileColumns.VOLUME_NAME,
        FileColumns.DATE_TAKEN,
        FileColumns.DATE_MODIFIED,
        FileColumns.DATE_ADDED,
        FileColumns.SIZE,
        FileColumns.WIDTH,
        FileColumns.HEIGHT,
        FileColumns.ORIENTATION,
        FileColumns.DURATION,
        FileColumns.IS_FAVORITE,
        FileColumns.IS_PENDING,
        FileColumns.IS_TRASHED,
        FileColumns.DATE_EXPIRES,
    )

    /** Newest first; the id settles ties, so the order never changes between reads. */
    val newestFirst: Comparator<MediaItem> =
        compareByDescending<MediaItem> { it.takenAtMillis }.thenByDescending { it.id }

    fun read(cursor: Cursor, binned: Boolean, nowMillis: Long): List<MediaItem> {
        val columns = Columns(cursor)
        val items = ArrayList<MediaItem>(cursor.count.coerceAtLeast(0))
        while (cursor.moveToNext()) {
            columns.item(binned, nowMillis)?.let(items::add)
        }
        items.sortWith(newestFirst)
        return items
    }

    private class Columns(private val cursor: Cursor) {
        private val index = projection.associateWith { cursor.getColumnIndex(it) }

        private fun long(column: String): Long {
            val i = index.getValue(column)
            return if (i < 0 || cursor.isNull(i)) 0 else cursor.getLong(i)
        }

        private fun string(column: String): String? {
            val i = index.getValue(column)
            return if (i < 0 || cursor.isNull(i)) null else cursor.getString(i)
        }

        fun item(binned: Boolean, nowMillis: Long): MediaItem? {
            val id = long(FileColumns._ID)
            val type = long(FileColumns.MEDIA_TYPE).toInt()
            val isVideo = type == FileColumns.MEDIA_TYPE_VIDEO
            if (id <= 0 || (!isVideo && type != FileColumns.MEDIA_TYPE_IMAGE)) return null
            // The query already asks for this; a half-written or binned file must never slip in.
            if (long(FileColumns.IS_PENDING) != 0L) return null
            if ((long(FileColumns.IS_TRASHED) != 0L) != binned) return null

            val volume = string(FileColumns.VOLUME_NAME) ?: MediaStore.VOLUME_EXTERNAL_PRIMARY
            val path = string(FileColumns.RELATIVE_PATH).orEmpty()
            val turned = long(FileColumns.ORIENTATION).let { it == 90L || it == 270L }
            val width = long(FileColumns.WIDTH).coerceIn(0, Int.MAX_VALUE.toLong()).toInt()
            val height = long(FileColumns.HEIGHT).coerceIn(0, Int.MAX_VALUE.toLong()).toInt()
            val modified = long(FileColumns.DATE_MODIFIED).coerceAtLeast(0)
            val taken = long(FileColumns.DATE_TAKEN)
            return MediaItem(
                id = id,
                uri = uri(volume, id, isVideo),
                isVideo = isVideo,
                name = string(FileColumns.DISPLAY_NAME).orEmpty(),
                mimeType = string(FileColumns.MIME_TYPE) ?: if (isVideo) "video/*" else "image/*",
                album = AlbumKey(volume, path),
                albumName = string(FileColumns.BUCKET_DISPLAY_NAME)
                    ?: path.trimEnd('/').substringAfterLast('/'),
                hasDateTaken = plausible(taken, nowMillis),
                takenAtMillis = takenAt(
                    taken,
                    modified,
                    long(FileColumns.DATE_ADDED),
                    nowMillis,
                ),
                modifiedAtSeconds = modified,
                sizeBytes = long(FileColumns.SIZE).coerceAtLeast(0),
                width = if (turned) height else width,
                height = if (turned) width else height,
                durationMillis = if (isVideo) long(FileColumns.DURATION).coerceAtLeast(0) else 0,
                isFavourite = long(FileColumns.IS_FAVORITE) != 0L,
                binExpiresAtSeconds = if (binned) {
                    long(FileColumns.DATE_EXPIRES).takeIf { it > 0 }
                } else {
                    null
                },
            )
        }

        private fun uri(volume: String, id: Long, isVideo: Boolean): Uri {
            val collection = if (isVideo) {
                MediaStore.Video.Media.getContentUri(volume)
            } else {
                MediaStore.Images.Media.getContentUri(volume)
            }
            return ContentUris.withAppendedId(collection, id)
        }
    }

    /**
     * Date taken, else date modified, else date added, skipping values that cannot be right: zero,
     * negative, years past, or seconds stored where milliseconds belong (which lands in 1970).
     */
    private fun takenAt(takenMillis: Long, modifiedSeconds: Long, addedSeconds: Long, nowMillis: Long): Long {
        val latest = nowMillis + FUTURE_SLACK_MILLIS
        fun Long.plausible() = plausible(this, nowMillis)
        fun Long.secondsToMillis() = if (this in 0..latest / 1000) this * 1000 else 0

        return takenMillis.takeIf { it.plausible() }
            ?: modifiedSeconds.secondsToMillis().takeIf { it.plausible() }
            ?: addedSeconds.secondsToMillis().takeIf { it.plausible() }
            ?: 0
    }

    /** A time a camera can have meant. */
    fun plausible(millis: Long, nowMillis: Long): Boolean =
        millis in EARLIEST_MILLIS..nowMillis + FUTURE_SLACK_MILLIS

    /** 1 January 1971. */
    private const val EARLIEST_MILLIS = 31_536_000_000L

    /** Room for a camera clock that is set to another time zone. */
    private const val FUTURE_SLACK_MILLIS = 2 * 24 * 60 * 60 * 1000L
}

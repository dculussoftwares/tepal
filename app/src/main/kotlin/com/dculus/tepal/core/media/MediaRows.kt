package com.dculus.tepal.core.media

import android.database.Cursor
import android.net.Uri
import android.provider.MediaStore
import android.provider.MediaStore.Files.FileColumns
import androidx.core.net.toUri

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

    /** One cursor's columns. Everything is looked up once, because this runs for every file in the library. */
    private class Columns(private val cursor: Cursor) {
        private val idAt = at(FileColumns._ID)
        private val typeAt = at(FileColumns.MEDIA_TYPE)
        private val nameAt = at(FileColumns.DISPLAY_NAME)
        private val mimeTypeAt = at(FileColumns.MIME_TYPE)
        private val pathAt = at(FileColumns.RELATIVE_PATH)
        private val albumNameAt = at(FileColumns.BUCKET_DISPLAY_NAME)
        private val volumeAt = at(FileColumns.VOLUME_NAME)
        private val takenAt = at(FileColumns.DATE_TAKEN)
        private val modifiedAt = at(FileColumns.DATE_MODIFIED)
        private val addedAt = at(FileColumns.DATE_ADDED)
        private val sizeAt = at(FileColumns.SIZE)
        private val widthAt = at(FileColumns.WIDTH)
        private val heightAt = at(FileColumns.HEIGHT)
        private val orientationAt = at(FileColumns.ORIENTATION)
        private val durationAt = at(FileColumns.DURATION)
        private val favouriteAt = at(FileColumns.IS_FAVORITE)
        private val pendingAt = at(FileColumns.IS_PENDING)
        private val trashedAt = at(FileColumns.IS_TRASHED)
        private val expiresAt = at(FileColumns.DATE_EXPIRES)

        // Neighbouring rows mostly share these, so one copy of each is kept.
        private var lastAlbum: AlbumKey? = null
        private var lastAlbumName: String? = null
        private var lastMimeType: String? = null

        private val imageCollections = HashMap<String, String>()
        private val videoCollections = HashMap<String, String>()

        private fun at(column: String) = cursor.getColumnIndex(column)

        // No isNull first: the CursorWindow behind a query (and MatrixCursor) already answers 0 or null.
        private fun long(i: Int): Long = if (i < 0) 0 else cursor.getLong(i)

        private fun string(i: Int): String? = if (i < 0) null else cursor.getString(i)

        fun item(binned: Boolean, nowMillis: Long): MediaItem? {
            val id = long(idAt)
            val type = long(typeAt).toInt()
            val isVideo = type == FileColumns.MEDIA_TYPE_VIDEO
            if (id <= 0 || (!isVideo && type != FileColumns.MEDIA_TYPE_IMAGE)) return null
            // The query already asks for this; a half-written or binned file must never slip in.
            if (long(pendingAt) != 0L) return null
            if ((long(trashedAt) != 0L) != binned) return null

            val album = album(string(volumeAt) ?: MediaStore.VOLUME_EXTERNAL_PRIMARY, string(pathAt).orEmpty())
            val albumName = string(albumNameAt) ?: album.relativePath.trimEnd('/').substringAfterLast('/')
            val mimeType = string(mimeTypeAt) ?: if (isVideo) "video/*" else "image/*"
            val turned = long(orientationAt).let { it == 90L || it == 270L }
            val width = long(widthAt).coerceIn(0, Int.MAX_VALUE.toLong()).toInt()
            val height = long(heightAt).coerceIn(0, Int.MAX_VALUE.toLong()).toInt()
            val modified = long(modifiedAt).coerceAtLeast(0)
            val taken = long(takenAt)
            return MediaItem(
                id = id,
                uri = uri(album.volume, id, isVideo),
                isVideo = isVideo,
                name = string(nameAt).orEmpty(),
                mimeType = lastMimeType.takeIf { it == mimeType } ?: mimeType.also { lastMimeType = it },
                album = album,
                albumName = lastAlbumName.takeIf { it == albumName } ?: albumName.also { lastAlbumName = it },
                hasDateTaken = plausible(taken, nowMillis),
                takenAtMillis = takenAt(taken, modified, { long(addedAt) }, nowMillis),
                modifiedAtSeconds = modified,
                sizeBytes = long(sizeAt).coerceAtLeast(0),
                width = if (turned) height else width,
                height = if (turned) width else height,
                durationMillis = if (isVideo) long(durationAt).coerceAtLeast(0) else 0,
                isFavourite = long(favouriteAt) != 0L,
                binExpiresAtSeconds = if (binned) long(expiresAt).takeIf { it > 0 } else null,
            )
        }

        private fun album(volume: String, path: String): AlbumKey =
            lastAlbum?.takeIf { it.volume == volume && it.relativePath == path }
                // A new folder on the same card can still share the volume's name.
                ?: AlbumKey(lastAlbum?.volume?.takeIf { it == volume } ?: volume, path).also { lastAlbum = it }

        /**
         * The same address as `ContentUris.withAppendedId`, written as text: building it part by part
         * for every file was a large share of the time to read a library.
         */
        private fun uri(volume: String, id: Long, isVideo: Boolean): Uri {
            val collections = if (isVideo) videoCollections else imageCollections
            val collection = collections.getOrPut(volume) {
                if (isVideo) {
                    MediaStore.Video.Media.getContentUri(volume).toString()
                } else {
                    MediaStore.Images.Media.getContentUri(volume).toString()
                }
            }
            return "$collection/$id".toUri()
        }
    }

    /**
     * Date taken, else date modified, else date added, skipping values that cannot be right: zero,
     * negative, years past, or seconds stored where milliseconds belong (which lands in 1970).
     */
    private fun takenAt(
        takenMillis: Long,
        modifiedSeconds: Long,
        addedSeconds: () -> Long,
        nowMillis: Long,
    ): Long {
        val latest = nowMillis + FUTURE_SLACK_MILLIS
        fun Long.plausible() = plausible(this, nowMillis)
        fun Long.secondsToMillis() = if (this in 0..latest / 1000) this * 1000 else 0

        return takenMillis.takeIf { it.plausible() }
            ?: modifiedSeconds.secondsToMillis().takeIf { it.plausible() }
            ?: addedSeconds().secondsToMillis().takeIf { it.plausible() }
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

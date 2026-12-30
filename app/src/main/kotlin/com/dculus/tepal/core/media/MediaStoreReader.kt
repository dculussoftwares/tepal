package com.dculus.tepal.core.media

import android.content.ContentResolver
import android.os.Bundle
import android.os.CancellationSignal
import android.provider.MediaStore
import android.provider.MediaStore.Files.FileColumns
import android.util.Log

/** One query over the files collection of every mounted volume. Blocking; call off the main thread. */
internal class MediaStoreReader(
    private val resolver: ContentResolver,
    private val now: () -> Long = System::currentTimeMillis,
) {
    fun read(binned: Boolean): MediaState = try {
        val args = Bundle().apply {
            putString(
                ContentResolver.QUERY_ARG_SQL_SELECTION,
                "${FileColumns.MEDIA_TYPE} IN (${FileColumns.MEDIA_TYPE_IMAGE}, ${FileColumns.MEDIA_TYPE_VIDEO})",
            )
            putInt(MediaStore.QUERY_ARG_MATCH_PENDING, MediaStore.MATCH_EXCLUDE)
            putInt(
                MediaStore.QUERY_ARG_MATCH_TRASHED,
                if (binned) MediaStore.MATCH_ONLY else MediaStore.MATCH_EXCLUDE,
            )
        }
        val uri = MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL)
        resolver.query(uri, MediaRows.projection, args, null as CancellationSignal?)
            ?.use { MediaState.Ready(MediaRows.read(it, binned, now())) }
            ?: MediaState.Failed
    } catch (e: Exception) {
        // Access taken away, a card pulled out mid-read, or the media provider dying: all of these
        // can happen at any time, and the next refresh may succeed.
        Log.w("MediaStoreReader", "Could not read the library", e)
        MediaState.Failed
    }
}

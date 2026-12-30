package com.dculus.tepal.core.media

import android.content.Context
import android.media.MediaMetadataRetriever
import android.provider.MediaStore
import androidx.exifinterface.media.ExifInterface
import com.dculus.tepal.core.places.Coordinates

/**
 * The location inside one file. Only the untouched original will do: Android's ordinary copy has it blanked, so
 * there is no falling back to that. Damaged files make these libraries throw all sorts of errors.
 */
internal fun readSpot(context: Context, item: MediaItem): SpotRead = runCatching {
    val original = MediaStore.setRequireOriginal(item.uri)
    val at = if (item.isVideo) {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, original)
            Coordinates.parseIso6709(retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_LOCATION))
        } finally {
            retriever.release()
        }
    } else {
        val stream = context.contentResolver.openInputStream(original) ?: return SpotRead.Unreadable
        stream.use { ExifInterface(it).latLong }?.let { Coordinates.of(it[0], it[1]) }
    }
    if (at == null) SpotRead.Missing else SpotRead.Found(at)
}.getOrDefault(SpotRead.Unreadable)

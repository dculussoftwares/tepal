package com.dculus.tepal.feature.viewer

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.ImageDecoder
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.MediaStore
import androidx.exifinterface.media.ExifInterface
import com.dculus.tepal.core.media.MediaItem
import java.io.InputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

interface DetailsReader {
    /** Never fails: what can't be read is left empty. */
    suspend fun read(item: MediaItem): MediaDetails
}

private const val HISTOGRAM_SIDE = 256

/** Android hides where a photo was taken unless this permission is granted and the original is asked for. */
fun Context.canReadLocation(): Boolean =
    checkSelfPermission(Manifest.permission.ACCESS_MEDIA_LOCATION) == PackageManager.PERMISSION_GRANTED

/** The file's own bytes when Android allows it, otherwise the copy with the location blanked. */
fun Context.openOriginal(uri: Uri): InputStream? {
    if (canReadLocation()) {
        // Not every address has an original; those fall through to the plain one.
        runCatching { contentResolver.openInputStream(MediaStore.setRequireOriginal(uri)) }
            .getOrNull()
            ?.let { return it }
    }
    return contentResolver.openInputStream(uri)
}

class AndroidDetailsReader(private val context: Context) : DetailsReader {
    override suspend fun read(item: MediaItem): MediaDetails = withContext(Dispatchers.IO) {
        if (item.isVideo) {
            MediaDetails(coordinates = videoLocation(item.uri))
        } else {
            exif(item.uri).copy(histogram = histogram(item.uri))
        }
    }

    // Damaged files make these libraries throw all sorts of runtime errors, so anything goes to "unknown".
    private fun exif(uri: Uri): MediaDetails = runCatching {
        context.openOriginal(uri)?.use { stream ->
            val exif = ExifInterface(stream)
            MediaDetails(
                camera = cameraDetails(exif::getAttribute),
                coordinates = if (context.canReadLocation()) {
                    exif.latLong?.let { Coordinates.of(it[0], it[1]) }
                } else {
                    null
                },
            )
        }
    }.getOrNull() ?: MediaDetails()

    private fun videoLocation(uri: Uri): Coordinates? {
        if (!context.canReadLocation()) return null
        return runCatching {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, MediaStore.setRequireOriginal(uri))
                Coordinates.parseIso6709(retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_LOCATION))
            } finally {
                retriever.release()
            }
        }.getOrNull()
    }

    private fun histogram(uri: Uri): List<Float>? = runCatching {
        val source = ImageDecoder.createSource(context.contentResolver, uri)
        val bitmap = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            val longest = maxOf(info.size.width, info.size.height)
            if (longest > HISTOGRAM_SIDE) {
                decoder.setTargetSize(
                    (info.size.width * HISTOGRAM_SIDE / longest).coerceAtLeast(1),
                    (info.size.height * HISTOGRAM_SIDE / longest).coerceAtLeast(1),
                )
            }
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        bitmap.recycle()
        histogramOf(pixels)
    }.getOrNull()
}

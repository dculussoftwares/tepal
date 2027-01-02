package com.dculus.tepal.feature.viewer

import android.content.Context
import android.os.Build
import androidx.exifinterface.media.ExifInterface
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.media.filterJpeg
import com.dculus.tepal.core.media.filterPng
import com.dculus.tepal.core.media.filterWebp
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

interface LocationRemover {
    /** Only formats ExifInterface can safely write. */
    fun supports(mimeType: String): Boolean

    /** Writes [item] without any location. Throws, having written nothing, if that can't be guaranteed. */
    suspend fun writeWithoutLocation(item: MediaItem, out: OutputStream)
}

// Listed by hand: R8 removes the constants' fields, so finding them by reflection would find nothing in a release.
internal val GPS_TAGS = listOf(
    ExifInterface.TAG_GPS_VERSION_ID,
    ExifInterface.TAG_GPS_LATITUDE_REF,
    ExifInterface.TAG_GPS_LATITUDE,
    ExifInterface.TAG_GPS_LONGITUDE_REF,
    ExifInterface.TAG_GPS_LONGITUDE,
    ExifInterface.TAG_GPS_ALTITUDE_REF,
    ExifInterface.TAG_GPS_ALTITUDE,
    ExifInterface.TAG_GPS_TIMESTAMP,
    ExifInterface.TAG_GPS_SATELLITES,
    ExifInterface.TAG_GPS_STATUS,
    ExifInterface.TAG_GPS_MEASURE_MODE,
    ExifInterface.TAG_GPS_DOP,
    ExifInterface.TAG_GPS_SPEED_REF,
    ExifInterface.TAG_GPS_SPEED,
    ExifInterface.TAG_GPS_TRACK_REF,
    ExifInterface.TAG_GPS_TRACK,
    ExifInterface.TAG_GPS_IMG_DIRECTION_REF,
    ExifInterface.TAG_GPS_IMG_DIRECTION,
    ExifInterface.TAG_GPS_MAP_DATUM,
    ExifInterface.TAG_GPS_DEST_LATITUDE_REF,
    ExifInterface.TAG_GPS_DEST_LATITUDE,
    ExifInterface.TAG_GPS_DEST_LONGITUDE_REF,
    ExifInterface.TAG_GPS_DEST_LONGITUDE,
    ExifInterface.TAG_GPS_DEST_BEARING_REF,
    ExifInterface.TAG_GPS_DEST_BEARING,
    ExifInterface.TAG_GPS_DEST_DISTANCE_REF,
    ExifInterface.TAG_GPS_DEST_DISTANCE,
    ExifInterface.TAG_GPS_PROCESSING_METHOD,
    ExifInterface.TAG_GPS_AREA_INFORMATION,
    ExifInterface.TAG_GPS_DATESTAMP,
    ExifInterface.TAG_GPS_DIFFERENTIAL,
    ExifInterface.TAG_GPS_H_POSITIONING_ERROR,
)

private val WRITABLE = setOf("image/jpeg", "image/png", "image/webp")

/**
 * Writes a cleaned copy of the picture read by [open] into [target], and checks the result. Throws if any sign of a
 * location is left.
 */
fun cleanLocation(mimeType: String, open: () -> InputStream, target: File) {
    target.outputStream().buffered().use { out ->
        when (mimeType) {
            "image/jpeg" -> open().use { filterJpeg(it, out) }
            "image/png" -> open().use { filterPng(it, out) }
            "image/webp" -> filterWebp(open, out)
            else -> throw IOException("Unsupported type")
        }
    }
    val exif = ExifInterface(target)
    // Maker notes are private formats that may hold a position, and XMP can sit inside the EXIF block too.
    val sensitive = GPS_TAGS + ExifInterface.TAG_MAKER_NOTE + ExifInterface.TAG_XMP
    if (sensitive.any(exif::hasAttribute)) {
        sensitive.forEach { exif.setAttribute(it, null) }
        exif.saveAttributes()
    }
    verifyNoLocation(target)
}

private fun verifyNoLocation(file: File) {
    val exif = ExifInterface(file)
    val thumbnailHasIt = exif.thumbnail?.let { ExifInterface(it.inputStream()).latLong != null } == true
    if (exif.latLong != null || GPS_TAGS.any(exif::hasAttribute) || thumbnailHasIt ||
        file.contains("GPSLatitude") || file.contains("GPSLongitude")
    ) {
        throw IOException("Location still present")
    }
}

private fun File.contains(text: String): Boolean = inputStream().buffered().use { input ->
    val wanted = text.toByteArray()
    var matched = 0
    while (matched < wanted.size) {
        val byte = input.read()
        if (byte < 0) return@use false
        matched = when {
            byte.toByte() == wanted[matched] -> matched + 1
            byte.toByte() == wanted[0] -> 1
            else -> 0
        }
    }
    true
}

class AndroidLocationRemover(private val context: Context) : LocationRemover {
    override fun supports(mimeType: String) = mimeType in WRITABLE

    override suspend fun writeWithoutLocation(item: MediaItem, out: OutputStream) = withContext(Dispatchers.IO) {
        // Before Android 14 a file read with its location hidden may be damaged: see MediaGateway.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE && !context.canReadLocation()) {
            throw IOException("Only the original can be cleaned")
        }
        // Cleaned and checked in our own cache first, so nothing unchecked ever reaches shared storage.
        val temp = File.createTempFile("no-location", null, context.cacheDir)
        try {
            cleanLocation(item.mimeType, { context.openOriginal(item.uri) ?: throw IOException("Gone") }, temp)
            temp.inputStream().use { it.copyTo(out) }
            Unit
        } finally {
            temp.delete()
        }
    }
}

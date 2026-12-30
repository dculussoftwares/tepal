package com.dculus.tepal.core.media

import android.content.ContentResolver
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import java.io.IOException
import java.time.DateTimeException
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.ResolverStyle

internal sealed interface ExifDate {
    data class Found(val millis: Long) : ExifDate

    /** The file was read and holds no date that can be right. */
    data object Missing : ExifDate

    /** The file could not be opened or read this time. */
    data object Unreadable : ExifDate
}

private val exifFormat = DateTimeFormatter.ofPattern("uuuu:MM:dd HH:mm:ss").withResolverStyle(ResolverStyle.STRICT)

/**
 * When a photo says it was taken. Without a time zone the camera wrote its local time, read here as [zone]'s, so the
 * photo shows under the day written in it. Null for text that is no date or a date that cannot be right.
 */
internal fun exifMillis(dateTime: String?, offset: String?, zone: ZoneId, nowMillis: Long): Long? {
    val local = try {
        LocalDateTime.parse(dateTime?.trim() ?: return null, exifFormat)
    } catch (_: DateTimeException) {
        return null
    }
    val written = try {
        offset?.trim()?.let(ZoneOffset::of)
    } catch (_: DateTimeException) {
        null
    }
    val instant = written?.let(local::toInstant) ?: local.atZone(zone).toInstant()
    return instant.toEpochMilli().takeIf { MediaRows.plausible(it, nowMillis) }
}

/** Reads DateTimeOriginal from a file, without changing it. Blocking. */
internal fun readExifDate(resolver: ContentResolver, uri: Uri, zone: ZoneId, nowMillis: Long): ExifDate = try {
    resolver.openInputStream(uri)?.use { stream ->
        val exif = ExifInterface(stream)
        exifMillis(
            exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL),
            exif.getAttribute(ExifInterface.TAG_OFFSET_TIME_ORIGINAL),
            zone,
            nowMillis,
        )?.let(ExifDate::Found) ?: ExifDate.Missing
    } ?: ExifDate.Unreadable
} catch (_: IOException) {
    ExifDate.Unreadable
} catch (_: RuntimeException) {
    // Access taken away, or a damaged file that trips the parser.
    ExifDate.Unreadable
}

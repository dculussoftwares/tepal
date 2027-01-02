package com.dculus.tepal.feature.privateshare

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ColorSpace
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.exifinterface.media.ExifInterface
import androidx.exifinterface.media.ExifInterface as E
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.media.filterJpeg
import com.dculus.tepal.core.media.filterPng
import com.dculus.tepal.core.places.Coordinates
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import kotlin.math.max

/** What was read from a photo before anything is shared, to say on the sheet what will be removed. */
sealed interface PhotoFacts {
    /**
     * [point] is where it was taken, when Android lets Tepal see that and the file says it. [read] is false when the
     * file's details could not be read, so nothing may be said about what is in them.
     */
    data class Still(val point: Coordinates?, val model: String?, val read: Boolean) : PhotoFacts

    /** A moving picture, RAW, or a kind that cannot be opened. Never shared from here. */
    data object Unusable : PhotoFacts
}

/** A clean copy. [smaller] when it had to be made smaller than the original to fit in memory. */
data class CleanCopy(val file: File, val smaller: Boolean)

/** The copy still had something in it that should be gone, or does not open. */
class NotCleanException(what: String) : IOException(what)

/** Reads photos and makes the copies that are shared. The originals are only ever read. */
interface SharePictures {
    /** False when Android hides where photos were taken. Then no copy can keep the place. */
    fun seesPlace(): Boolean

    suspend fun facts(item: MediaItem): PhotoFacts

    /** Upright, its longer side at most [longest] pixels. Throws when the photo cannot be opened. */
    suspend fun picture(item: MediaItem, longest: Int): Bitmap

    /**
     * Writes the copy of [item] into [folder], named by [name] once the ending is known, and reads it back to check
     * it. [ovals] are what to blur, given the size of the picture. Throws, leaving no file, when anything is wrong:
     * there is never a fallback to the original.
     */
    suspend fun clean(
        item: MediaItem,
        options: ShareOptions,
        ovals: (width: Int, height: Int) -> List<Oval>,
        folder: File,
        name: (extension: String) -> String,
    ): CleanCopy
}

// All listed by hand: R8 removes the constants' fields, so finding them by reflection would find nothing in a release.

/**
 * What "camera details" keeps when the person leaves them in: what the sheet names, which is the phone, the date and
 * the settings. Never serial numbers or the owner's name.
 */
private val CAMERA_TAGS = listOf(
    E.TAG_DATETIME, E.TAG_DATETIME_ORIGINAL, E.TAG_DATETIME_DIGITIZED,
    E.TAG_SUBSEC_TIME, E.TAG_SUBSEC_TIME_ORIGINAL, E.TAG_SUBSEC_TIME_DIGITIZED,
    E.TAG_MAKE, E.TAG_MODEL, E.TAG_SOFTWARE, E.TAG_LENS_MAKE, E.TAG_LENS_MODEL, E.TAG_LENS_SPECIFICATION,
    E.TAG_F_NUMBER, E.TAG_APERTURE_VALUE, E.TAG_MAX_APERTURE_VALUE, E.TAG_EXPOSURE_TIME,
    E.TAG_SHUTTER_SPEED_VALUE, E.TAG_EXPOSURE_BIAS_VALUE, E.TAG_EXPOSURE_MODE, E.TAG_EXPOSURE_PROGRAM,
    E.TAG_PHOTOGRAPHIC_SENSITIVITY, E.TAG_SENSITIVITY_TYPE, E.TAG_ISO_SPEED,
    E.TAG_FOCAL_LENGTH, E.TAG_FOCAL_LENGTH_IN_35MM_FILM, E.TAG_DIGITAL_ZOOM_RATIO, E.TAG_FLASH,
    E.TAG_WHITE_BALANCE, E.TAG_METERING_MODE, E.TAG_SCENE_CAPTURE_TYPE,
)

/** Free text and time zones can say where too, so they stay only when the place does. */
private val WORDS_AND_ZONES = listOf(
    E.TAG_IMAGE_DESCRIPTION, E.TAG_USER_COMMENT,
    E.TAG_OFFSET_TIME, E.TAG_OFFSET_TIME_ORIGINAL, E.TAG_OFFSET_TIME_DIGITIZED,
)

/** What "the place" keeps when the person leaves it in: the point on the map and nothing else. */
private val PLACE_TAGS = listOf(
    E.TAG_GPS_VERSION_ID, E.TAG_GPS_LATITUDE, E.TAG_GPS_LATITUDE_REF, E.TAG_GPS_LONGITUDE, E.TAG_GPS_LONGITUDE_REF,
    E.TAG_GPS_ALTITUDE, E.TAG_GPS_ALTITUDE_REF,
)

/** Tags that must not be in any copy that has the place removed. */
private val ANY_PLACE = PLACE_TAGS + listOf(
    E.TAG_GPS_TIMESTAMP, E.TAG_GPS_DATESTAMP, E.TAG_GPS_PROCESSING_METHOD, E.TAG_GPS_AREA_INFORMATION,
    E.TAG_GPS_DEST_LATITUDE, E.TAG_GPS_DEST_LONGITUDE, E.TAG_GPS_IMG_DIRECTION, E.TAG_GPS_DEST_BEARING,
    E.TAG_GPS_SPEED, E.TAG_GPS_TRACK, E.TAG_GPS_H_POSITIONING_ERROR,
) + WORDS_AND_ZONES

/** Tags that name the camera or its owner, or say when. None may be in a copy that has camera details removed. */
private val ANY_CAMERA = listOf(
    E.TAG_DATETIME, E.TAG_DATETIME_ORIGINAL, E.TAG_DATETIME_DIGITIZED, E.TAG_MAKE, E.TAG_MODEL, E.TAG_SOFTWARE,
    E.TAG_ARTIST, E.TAG_COPYRIGHT, E.TAG_CAMERA_OWNER_NAME, E.TAG_BODY_SERIAL_NUMBER, E.TAG_LENS_MAKE,
    E.TAG_LENS_MODEL, E.TAG_LENS_SERIAL_NUMBER, E.TAG_USER_COMMENT, E.TAG_IMAGE_DESCRIPTION,
)

/** The picture chunks a PNG needs to look right. Text, times and everything unknown are left out. */
private val PNG_KEPT = setOf("IHDR", "PLTE", "IDAT", "IEND", "tRNS", "gAMA", "cHRM", "sRGB", "iCCP", "sBIT", "cICP")

private const val JPEG = "image/jpeg"
private const val PNG = "image/png"

/** Read with BitmapFactory, which leaves the turning to us. */
private val TURNED_BY_US = setOf(JPEG, PNG, "image/webp")

/** Read with ImageDecoder, which turns them itself. */
private val TURNED_BY_ANDROID = setOf("image/heif", "image/heic", "image/avif", "image/bmp", "image/x-ms-bmp", "image/gif")

private val MAY_MOVE = setOf("image/webp", "image/gif", "image/heif", "image/heic", "image/avif")

private const val QUALITY = 95

/** How large a picture is read to see that it opens. */
private const val CHECK_SIDE = 256

/** @param maxPixels how many pixels a picture may have right now. */
class PhotoCleaner(private val context: Context, private val maxPixels: () -> Long) : SharePictures {
    override fun seesPlace() =
        context.checkSelfPermission(Manifest.permission.ACCESS_MEDIA_LOCATION) == PackageManager.PERMISSION_GRANTED

    /** The file's own bytes when Android allows it, otherwise its copy with the place blanked. */
    private fun open(uri: Uri): InputStream {
        if (seesPlace()) {
            // Not every address has an original; those fall through to the plain one.
            runCatching { context.contentResolver.openInputStream(MediaStore.setRequireOriginal(uri)) }
                .getOrNull()
                ?.let { return it }
        }
        return context.contentResolver.openInputStream(uri) ?: throw java.io.FileNotFoundException("gone")
    }

    override suspend fun facts(item: MediaItem): PhotoFacts {
        val type = try {
            typeOf(item.uri)
        } catch (_: Exception) {
            return PhotoFacts.Unusable
        }
        if (type !in TURNED_BY_US && type !in TURNED_BY_ANDROID || isMoving(item.uri, type)) return PhotoFacts.Unusable
        // Damaged files make this library throw all sorts of runtime errors.
        val exif = runCatching { open(item.uri).use { ExifInterface(it) } }.getOrNull()
            ?: return PhotoFacts.Still(null, null, read = false)
        val point = if (seesPlace()) exif.latLong?.let { Coordinates.of(it[0], it[1]) } else null
        val model = exif.getAttribute(E.TAG_MODEL)?.trim()?.takeIf { it.isNotEmpty() }
        return PhotoFacts.Still(point, model, read = true)
    }

    /** From the file itself, not from what MediaStore calls it. */
    private fun typeOf(uri: Uri): String {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        open(uri).use { BitmapFactory.decodeStream(it, null, bounds) }
        return bounds.outMimeType?.takeIf { bounds.outWidth > 0 && bounds.outHeight > 0 }
            ?: throw IOException("unreadable")
    }

    private fun isMoving(uri: Uri, type: String): Boolean {
        if (type !in MAY_MOVE) return false
        var moving = false
        return try {
            // Decoding one tiny sample is the only way to ask.
            ImageDecoder.decodeBitmap(wholeSource(uri)) { decoder, info, _ ->
                moving = info.isAnimated
                decoder.setTargetSize(1, 1)
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }.recycle()
            moving
        } catch (_: Exception) {
            // What cannot be opened is found out when it is read.
            moving
        }
    }

    private fun wholeSource(uri: Uri) =
        ImageDecoder.createSource(ByteBuffer.wrap(open(uri).use { it.readBytes() }))

    override suspend fun picture(item: MediaItem, longest: Int): Bitmap =
        decode(item.uri, typeOf(item.uri)) { width, height ->
            var sample = 1
            while (max(width, height) / sample > longest) sample *= 2
            sample
        }.bitmap

    private class Decoded(val bitmap: Bitmap, val smaller: Boolean)

    /** Upright, changeable, and made smaller by [sampleFor], which is asked with the size in the file. */
    private fun decode(uri: Uri, type: String, sampleFor: (width: Int, height: Int) -> Int): Decoded {
        var sample = 1
        if (type in TURNED_BY_ANDROID) {
            val bitmap = ImageDecoder.decodeBitmap(wholeSource(uri)) { decoder, info, _ ->
                sample = sampleFor(info.size.width, info.size.height)
                decoder.setTargetSize(max(1, info.size.width / sample), max(1, info.size.height / sample))
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                decoder.isMutableRequired = true
                if (!saveable(info.colorSpace)) decoder.setTargetColorSpace(ColorSpace.get(ColorSpace.Named.SRGB))
            }
            return Decoded(bitmap, sample > 1)
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        open(uri).use { BitmapFactory.decodeStream(it, null, bounds) }
        sample = sampleFor(bounds.outWidth, bounds.outHeight)
        val options = BitmapFactory.Options().apply {
            inSampleSize = sample
            inMutable = true
            inPreferredConfig = Bitmap.Config.ARGB_8888
            if (!saveable(bounds.outColorSpace)) inPreferredColorSpace = ColorSpace.get(ColorSpace.Named.SRGB)
        }
        val raw = open(uri).use { BitmapFactory.decodeStream(it, null, options) } ?: throw IOException("unreadable")
        return Decoded(upright(raw, uri), sample > 1)
    }

    private fun saveable(space: ColorSpace?) =
        space == null || space is ColorSpace.Rgb && space.transferParameters != null

    /** Turns the pixels as the file's orientation says, since the copy carries no such note. */
    private fun upright(raw: Bitmap, uri: Uri): Bitmap {
        val exif = runCatching { open(uri).use { ExifInterface(it) } }.getOrNull() ?: return raw
        val flipped = exif.isFlipped
        val degrees = exif.rotationDegrees
        if (!flipped && degrees == 0) return raw
        val matrix = Matrix().apply {
            if (flipped) postScale(-1f, 1f)
            postRotate(degrees.toFloat())
        }
        val turned = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, false)
        if (turned !== raw) raw.recycle()
        if (turned.isMutable) return turned
        return turned.copy(Bitmap.Config.ARGB_8888, true).also { turned.recycle() }
    }

    override suspend fun clean(
        item: MediaItem,
        options: ShareOptions,
        ovals: (width: Int, height: Int) -> List<Oval>,
        folder: File,
        name: (extension: String) -> String,
    ): CleanCopy {
        val type = typeOf(item.uri)
        if (type !in TURNED_BY_US && type !in TURNED_BY_ANDROID || isMoving(item.uri, type)) {
            throw IOException("unsupported")
        }
        // Nothing to take out: the file itself, unless Android would hand over a blanked and maybe damaged one.
        val asItIs = !options.removePlace && !options.removeCamera && !options.blurFaces && seesPlace()
        var file: File? = null
        var done = false
        try {
            val result = if (asItIs) {
                val extension = item.name.substringAfterLast('.', "").filter(Char::isLetterOrDigit)
                    .ifEmpty { type.substringAfter('/') }
                val target = File(folder, name(extension)).also { file = it }
                val copied = open(item.uri).use { input -> target.outputStream().use(input::copyTo) }
                if (copied == 0L || target.length() != copied) throw NotCleanException("cut short")
                CleanCopy(target, smaller = false)
            } else {
                encode(item.uri, type, options, ovals, folder, name) { file = it }
            }
            done = true
            return result
        } finally {
            if (!done) file?.delete()
        }
    }

    /** Decodes the picture and writes it anew, so that only what is put in on purpose can be in the copy. */
    private fun encode(
        uri: Uri,
        type: String,
        options: ShareOptions,
        ovals: (width: Int, height: Int) -> List<Oval>,
        folder: File,
        name: (extension: String) -> String,
        made: (File) -> Unit,
    ): CleanCopy {
        val most = maxPixels()
        val decoded = decode(uri, type) { width, height ->
            var sample = 1
            // Turning makes a second picture, so such a photo may only be half as large.
            while (width.toLong() / sample * (height / sample) > most / 2) sample *= 2
            sample
        }
        val bitmap = decoded.bitmap
        try {
            // An HDR gain map is a second picture inside the file. It would show what is blurred, so it is left out.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) bitmap.gainmap = null
            ovals(bitmap.width, bitmap.height).forEach { bitmap.hide(it) }
            val png = type == PNG || type == "image/gif" || type.endsWith("bmp") ||
                bitmap.hasAlpha() && type != JPEG && type != "image/heic" && type != "image/heif"
            val target = File(folder, name(if (png) "png" else "jpg")).also(made)
            val encoded = File(folder, target.name + ".part")
            try {
                encoded.outputStream().buffered().use {
                    val format = if (png) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG
                    if (!bitmap.compress(format, QUALITY, it)) throw IOException("cannot encode")
                }
                target.outputStream().buffered().use { strip(encoded, it, png, keepExif = false) }
            } finally {
                encoded.delete()
            }
            val wrote = writeDetails(uri, target, options)
            check(target, png, bitmap.width, bitmap.height, options, wrote)
            return CleanCopy(target, decoded.smaller)
        } finally {
            bitmap.recycle()
        }
    }

    private fun strip(file: File, out: OutputStream, png: Boolean, keepExif: Boolean) = file.inputStream().use { input ->
        if (png) {
            filterPng(input, out) { it in PNG_KEPT || keepExif && it == "eXIf" }
        } else {
            filterJpeg(input, out, keepExif)
        }
    }

    /** Puts back only the details the person chose to keep. True when anything was written. */
    private fun writeDetails(uri: Uri, copy: File, options: ShareOptions): Boolean {
        val wanted = buildList {
            if (!options.removeCamera) addAll(CAMERA_TAGS)
            if (!options.removeCamera && !options.removePlace) addAll(WORDS_AND_ZONES)
            if (!options.removePlace) addAll(PLACE_TAGS)
        }
        if (wanted.isEmpty()) return false
        val from = open(uri).use { ExifInterface(it) }
        val found = wanted.mapNotNull { tag -> from.getAttribute(tag)?.let { tag to it } }
        if (found.isEmpty()) return false
        val to = ExifInterface(copy)
        found.forEach { (tag, value) -> to.setAttribute(tag, value) }
        to.setAttribute(E.TAG_ORIENTATION, E.ORIENTATION_NORMAL.toString())
        to.saveAttributes()
        return true
    }

    /** Reads the finished copy back. Throws unless it is what was meant. */
    private fun check(file: File, png: Boolean, width: Int, height: Int, options: ShareOptions, hasExif: Boolean) {
        // Only the parts a picture needs, and nothing after its end: no XMP, IPTC, comments, second image or video.
        var length = 0L
        val count = object : OutputStream() {
            override fun write(b: Int) {
                length++
            }

            override fun write(b: ByteArray, off: Int, len: Int) {
                length += len
            }
        }
        strip(file, count, png, hasExif)
        if (length != file.length()) throw NotCleanException("extra parts")

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        if (bounds.outWidth != width || bounds.outHeight != height) throw NotCleanException("wrong size")
        var sample = 1
        while (max(width, height) / sample > CHECK_SIDE) sample *= 2
        BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })?.recycle()
            ?: throw NotCleanException("does not open")

        val exif = ExifInterface(file)
        val orientation = exif.getAttributeInt(E.TAG_ORIENTATION, E.ORIENTATION_UNDEFINED)
        if (orientation != E.ORIENTATION_UNDEFINED && orientation != E.ORIENTATION_NORMAL) {
            throw NotCleanException("turned")
        }
        if (options.removePlace && (exif.latLong != null || ANY_PLACE.any(exif::hasAttribute))) {
            throw NotCleanException("place")
        }
        if (options.removeCamera && ANY_CAMERA.any(exif::hasAttribute)) throw NotCleanException("camera")
        if (exif.hasThumbnail() || exif.hasAttribute(E.TAG_XMP) || exif.hasAttribute(E.TAG_MAKER_NOTE)) {
            throw NotCleanException("hidden parts")
        }
    }
}

package com.dculus.tepal.feature.viewer

import androidx.exifinterface.media.ExifInterface
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/** What the file itself says. Anything missing or nonsensical is null and its row is not shown. */
data class MediaDetails(
    val camera: CameraDetails = CameraDetails(),
    val coordinates: Coordinates? = null,
    /** Relative bar heights from dark to bright, 0 to 1. Null for videos and unreadable files. */
    val histogram: List<Float>? = null,
)

data class CameraDetails(
    val name: String? = null,
    val lens: String? = null,
    val focalMillimetres: Double? = null,
    val aperture: Double? = null,
    val exposureSeconds: Double? = null,
    val iso: Long? = null,
    val exposureBias: Double? = null,
    val flashFired: Boolean? = null,
) {
    val isEmpty: Boolean get() = this == CameraDetails()
}

data class Coordinates(val latitude: Double, val longitude: Double) {
    companion object {
        /** Null when out of range, or exactly 0, 0, which cameras write when they have no fix. */
        fun of(latitude: Double, longitude: Double): Coordinates? {
            val valid = latitude in -90.0..90.0 && longitude in -180.0..180.0 && (latitude != 0.0 || longitude != 0.0)
            return if (valid) Coordinates(latitude, longitude) else null
        }

        private val ISO_6709 = Regex("""^([+-]\d+(?:\.\d+)?)([+-]\d+(?:\.\d+)?)""")

        /** The form videos use: "+10.0889+077.0595/". */
        fun parseIso6709(text: String?): Coordinates? {
            val match = text?.let { ISO_6709.find(it) } ?: return null
            return of(match.groupValues[1].toDouble(), match.groupValues[2].toDouble())
        }
    }
}

/** EXIF numbers come as "1.79" or "179/100". Zero denominators and non-numbers give null. */
fun parseExifNumber(text: String?): Double? {
    val first = text?.trim()?.substringBefore(',')?.ifEmpty { null } ?: return null
    val value = if ('/' in first) {
        val top = first.substringBefore('/').toDoubleOrNull() ?: return null
        val bottom = first.substringAfter('/').toDoubleOrNull() ?: return null
        if (bottom == 0.0) return null
        top / bottom
    } else {
        first.toDoubleOrNull() ?: return null
    }
    return value.takeIf { it.isFinite() }
}

private const val MAX_TEXT = 60

private fun clean(text: String?): String? =
    text?.filterNot { it.isISOControl() }?.trim()?.take(MAX_TEXT)?.ifEmpty { null }

/** [tag] returns the raw value of one EXIF tag. */
fun cameraDetails(tag: (String) -> String?): CameraDetails {
    fun number(name: String, range: ClosedFloatingPointRange<Double>) =
        parseExifNumber(tag(name))?.takeIf { it in range }

    val make = clean(tag(ExifInterface.TAG_MAKE))
    val model = clean(tag(ExifInterface.TAG_MODEL))
    val name = when {
        model == null -> make
        make == null || model.startsWith(make.substringBefore(' '), ignoreCase = true) -> model
        else -> "$make $model"
    }
    return CameraDetails(
        name = name,
        lens = clean(tag(ExifInterface.TAG_LENS_MODEL)),
        focalMillimetres = number(ExifInterface.TAG_FOCAL_LENGTH, 0.1..10_000.0),
        aperture = number(ExifInterface.TAG_F_NUMBER, 0.5..128.0),
        exposureSeconds = number(ExifInterface.TAG_EXPOSURE_TIME, 0.000_001..86_400.0),
        iso = number(ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY, 1.0..10_000_000.0)?.roundToLong(),
        exposureBias = number(ExifInterface.TAG_EXPOSURE_BIAS_VALUE, -100.0..100.0),
        flashFired = tag(ExifInterface.TAG_FLASH)?.trim()?.toIntOrNull()?.let { it and 1 == 1 },
    )
}

private fun decimal(value: Double, places: Int, locale: Locale): String {
    val format = java.text.NumberFormat.getNumberInstance(locale)
    format.maximumFractionDigits = places
    format.isGroupingUsed = false
    return format.format(value)
}

fun formatFocal(millimetres: Double, locale: Locale) = decimal(millimetres, 1, locale)

fun formatAperture(value: Double, locale: Locale) = decimal(value, 2, locale)

/** Short exposures read as "1/33", long ones as seconds. */
fun formatExposure(seconds: Double, locale: Locale): Pair<Boolean, String> =
    if (seconds < 0.3) {
        true to (1 / seconds).roundToLong().toString()
    } else {
        false to decimal(seconds, 1, locale)
    }

fun formatExposureBias(value: Double, locale: Locale): String {
    val text = decimal(abs(value), 1, locale)
    return when {
        (abs(value) * 10).roundToInt() == 0 -> "0"
        value > 0 -> "+$text"
        else -> "−$text"
    }
}

fun formatCoordinate(value: Double, locale: Locale): String = String.format(locale, "%.4f", abs(value))

/** Null below 0.1 MP, where the number says nothing. */
fun megapixels(width: Int, height: Int, locale: Locale): String? {
    val value = width.toLong() * height / 1_000_000.0
    if (width <= 0 || height <= 0 || value < 0.1) return null
    return decimal(value, if (value < 10) 1 else 0, locale)
}

fun typeName(mimeType: String): String? {
    val subtype = mimeType.substringAfter('/', "").removePrefix("x-").substringBefore('+')
    return when (subtype) {
        "" , "*" -> null
        "quicktime" -> "MOV"
        "matroska" -> "MKV"
        "adobe-dng" -> "DNG"
        else -> subtype.uppercase(Locale.ROOT)
    }
}

private const val BINS = 64

/** Brightness counts of ARGB [pixels], smoothed a little and scaled so the tallest is 1. */
fun histogramOf(pixels: IntArray): List<Float>? {
    if (pixels.isEmpty()) return null
    val counts = IntArray(BINS)
    for (pixel in pixels) {
        val luminance = (54 * (pixel shr 16 and 0xFF) + 183 * (pixel shr 8 and 0xFF) + 19 * (pixel and 0xFF)) shr 8
        counts[luminance * BINS / 256]++
    }
    val smooth = FloatArray(BINS) { i ->
        (counts[maxOf(i - 1, 0)] + 2 * counts[i] + counts[minOf(i + 1, BINS - 1)]) / 4f
    }
    val tallest = smooth.max()
    return smooth.map { it / tallest }
}

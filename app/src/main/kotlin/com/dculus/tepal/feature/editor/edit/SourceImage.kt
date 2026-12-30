package com.dculus.tepal.feature.editor.edit

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ColorSpace
import android.graphics.ImageDecoder
import androidx.exifinterface.media.ExifInterface
import java.io.DataInputStream
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.nio.ByteBuffer
import kotlin.math.max

/** Opens the same picture again from its first byte, as often as needed. */
fun interface ByteSource {
    fun open(): InputStream
}

/** A picture this editor cannot edit: animated, raw, vector or a format we do not write back faithfully. */
class UnsupportedPictureException : IOException("unsupported")

/**
 * What a picture file holds. [width] and [height] are as stored, and [orientation] is how to turn them for viewing.
 *
 * JPEG, PNG and WebP are read with BitmapFactory, which ignores the orientation tag, and can be read a strip at a
 * time. HEIF, AVIF and BMP cannot (BitmapRegionDecoder does not read them all), so they go through ImageDecoder,
 * which turns the picture itself and decodes it whole: their [orientation] is always [Orientation.Normal].
 */
data class SourceImage(
    val width: Int,
    val height: Int,
    val orientation: Orientation,
    val mimeType: String,
    val byStrips: Boolean,
) {
    /** The size the person sees. */
    val shownWidth: Int get() = orientation.size(width, height).first
    val shownHeight: Int get() = orientation.size(width, height).second

    companion object {
        private val STRIP_TYPES = setOf("image/jpeg", "image/png", "image/webp")
        private val WHOLE_TYPES =
            setOf("image/heif", "image/heic", "image/avif", "image/bmp", "image/x-ms-bmp")
        private const val MAX_PREVIEW_SIDE = 4096

        fun read(source: ByteSource): SourceImage {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            source.open().use { BitmapFactory.decodeStream(it, null, bounds) }
            val type = bounds.outMimeType
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0 || type == null) throw IOException("unreadable")
            if (type == "image/webp" && isAnimatedWebp(source)) throw UnsupportedPictureException()
            return when (type) {
                in STRIP_TYPES -> SourceImage(bounds.outWidth, bounds.outHeight, exifOrientation(source), type, true)
                in WHOLE_TYPES -> wholeImage(source, type)
                else -> throw UnsupportedPictureException()
            }
        }

        private fun wholeImage(source: ByteSource, type: String): SourceImage {
            var width = 0
            var height = 0
            // Decoding one tiny sample is the only way to ask ImageDecoder for the turned size.
            ImageDecoder.decodeBitmap(wholeSource(source)) { decoder, info, _ ->
                width = info.size.width
                height = info.size.height
                decoder.setTargetSize(1, 1)
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }.recycle()
            return SourceImage(width, height, Orientation.Normal, type, false)
        }

        private fun exifOrientation(source: ByteSource): Orientation = try {
            source.open().use {
                Orientation.fromExif(ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1))
            }
        } catch (_: IOException) {
            Orientation.Normal
        }

        /** An animated WebP says so in the flags of its first chunk. */
        private fun isAnimatedWebp(source: ByteSource): Boolean {
            val header = ByteArray(21)
            try {
                DataInputStream(source.open()).use { it.readFully(header) }
            } catch (_: EOFException) {
                return false
            }
            return String(header, 12, 4, Charsets.US_ASCII) == "VP8X" &&
                header[20].toInt() and 0x02 != 0
        }

        internal fun wholeSource(source: ByteSource): ImageDecoder.Source =
            ImageDecoder.createSource(ByteBuffer.wrap(source.open().use { it.readBytes() }))

        /** Turned upright and small enough for the screen: at most about [maxPixels]. */
        fun preview(source: ByteSource, image: SourceImage, maxPixels: Long): Bitmap {
            var sample = 1
            while (image.width.toLong() / sample * (image.height / sample) > maxPixels ||
                max(image.width, image.height) / sample > MAX_PREVIEW_SIDE
            ) {
                sample *= 2
            }
            if (!image.byStrips) return decodeWhole(source, image, sample)
            val options = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val raw = source.open().use { BitmapFactory.decodeStream(it, null, options) }
                ?: throw IOException("unreadable")
            if (image.orientation == Orientation.Normal) return raw
            val turned = Bitmap.createBitmap(
                raw, 0, 0, raw.width, raw.height, image.orientation.matrix(raw.width, raw.height), false,
            )
            if (turned !== raw) raw.recycle()
            return turned
        }

        internal fun decodeWhole(source: ByteSource, image: SourceImage, sample: Int): Bitmap =
            ImageDecoder.decodeBitmap(wholeSource(source)) { decoder, _, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                decoder.setTargetSize(max(1, image.width / sample), max(1, image.height / sample))
            }

        /** The colour space to work and save in, so wide colour photos keep their colours. */
        internal fun outputColorSpace(found: ColorSpace?): ColorSpace =
            if (found is ColorSpace.Rgb && found.transferParameters != null) found
            else ColorSpace.get(ColorSpace.Named.SRGB)
    }
}

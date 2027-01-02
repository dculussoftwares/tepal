package com.dculus.tepal.core.clearer

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ColorSpace
import android.graphics.ImageDecoder
import android.graphics.Rect
import android.net.Uri
import android.os.Build
import androidx.core.graphics.scale
import com.dculus.tepal.core.clearer.OpenedPhoto.Why
import com.dculus.tepal.core.faces.FaceFinder
import com.dculus.tepal.core.media.CopyFormat
import com.dculus.tepal.core.media.FailureReason
import com.dculus.tepal.core.media.MediaChanges
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.media.SaveResult
import com.dculus.tepal.core.media.copyExif
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.util.UUID
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal class DefaultClearer(
    cacheDir: File,
    /** Reads an item's bytes. The second value asks for the original, with its location. */
    private val bytes: (Uri, Boolean) -> InputStream,
    private val changes: MediaChanges,
    private val enlarger: Enlarger,
    private val findFaces: () -> FaceFinder,
    /** Waits while the phone is hot. It calls back before a real wait. */
    private val cool: suspend (onRest: () -> Unit) -> Unit,
    private val maxOutputPixels: () -> Long,
    private val io: CoroutineDispatcher,
) : Clearer {
    private val root = File(cacheDir, "clearer")
    private val alone = Mutex()
    private var cleared = false

    override suspend fun open(item: MediaItem, screenPixels: Long): OpenedPhoto = withContext(io) {
        try {
            alone.withLock { clearLeftovers() }
            val photo = decode(bytes(item.uri, false).use { it.readBytes() }, screenPixels)
            val canHavePlace = item.mimeType in setOf("image/jpeg", "image/heic", "image/heif")
            OpenedPhoto.Ready(
                ClearerPhoto(photo.picture, photo.width, photo.height, canHavePlace && !changes.canKeepLocation()),
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: RefusedException) {
            OpenedPhoto.Refused(e.why)
        } catch (_: FileNotFoundException) {
            OpenedPhoto.Refused(Why.Gone)
        } catch (_: SecurityException) {
            OpenedPhoto.Refused(Why.Gone)
        } catch (_: Exception) {
            OpenedPhoto.Refused(Why.Unreadable)
        } catch (_: OutOfMemoryError) {
            OpenedPhoto.Refused(Why.NoMemory)
        }
    }

    override suspend fun preview(photo: ClearerPhoto, x: Float, y: Float, aspect: Float): ClearerPreview? =
        withContext(io) {
            try {
                alone.withLock {
                    val area = previewArea(photo.width, photo.height, x, y, aspect)
                    var tileMillis = 0L
                    val after = enlarger.enlarge(photo.picture, area, facesIn(photo), cool = { cool {} }) {
                        tileMillis = it.tileMillis
                    }
                    val before = Bitmap.createBitmap(photo.picture, area.left, area.top, area.width(), area.height())
                    ClearerPreview(area, before, after, tileMillis * rounds(tilesFor(photo.width, photo.height).size))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            } catch (_: OutOfMemoryError) {
                null
            }
        }

    /** How many times [Enlarger.atOnce] tiles have to be done for [tiles] of them. */
    private fun rounds(tiles: Int) = (tiles + enlarger.atOnce - 1) / enlarger.atOnce

    override suspend fun saveCopy(
        item: MediaItem,
        photo: ClearerPhoto,
        onProgress: (ClearerProgress) -> Unit,
    ): ClearerResult = withContext(io) {
        alone.withLock {
            val folder = File(root, UUID.randomUUID().toString())
            try {
                clearLeftovers()
                if (!folder.mkdirs()) throw IOException("no cache folder")
                write(item, photo, folder, onProgress)
            } catch (e: CancellationException) {
                throw e
            } catch (_: ChangedException) {
                ClearerResult.Failed(ClearerError.Changed)
            } catch (e: FileNotFoundException) {
                ClearerResult.Failed(if (isFull(e)) ClearerError.NoSpace else ClearerError.Gone)
            } catch (_: SecurityException) {
                ClearerResult.Failed(ClearerError.Gone)
            } catch (e: IOException) {
                ClearerResult.Failed(if (isFull(e)) ClearerError.NoSpace else ClearerError.Unreadable)
            } catch (_: Exception) {
                ClearerResult.Failed(ClearerError.Failed)
            } catch (_: OutOfMemoryError) {
                ClearerResult.Failed(ClearerError.NoMemory)
            } finally {
                folder.deleteRecursively()
            }
        }
    }

    private suspend fun write(
        item: MediaItem,
        shown: ClearerPhoto,
        folder: File,
        onProgress: (ClearerProgress) -> Unit,
    ): ClearerResult {
        val context = currentCoroutineContext()
        onProgress(ClearerProgress(0f, null, false))
        // A private snapshot: every read sees the same bytes, whatever happens to the original meanwhile.
        val snapshot = File(folder, "source")
        openBest(item.uri).use { input -> snapshot.outputStream().use { copy(input, it) } }
        val source = decode(snapshot.readBytes(), 0)
        if (source.width != shown.width || source.height != shown.height) throw ChangedException()
        val width = source.width * TIMES
        val height = source.height * TIMES
        if (width.toLong() * height > maxOutputPixels()) return ClearerResult.Failed(ClearerError.NoMemory)

        // The bytes may have changed without changing size, so faces are looked for again.
        val faces = lookForFaces(source.picture)
        var progress = ClearerProgress(0f, null, false)
        val large = enlarger.enlarge(
            source.picture,
            Rect(0, 0, source.width, source.height),
            faces,
            cool = { cool { onProgress(progress.copy(isResting = true)) } },
        ) {
            val left = it.tileMillis * rounds(it.total - it.done)
            progress = ClearerProgress(TILES_SHARE * it.done / it.total, left, false)
            onProgress(progress)
        }
        val format = formatFor(source.mimeType)
        val isSrgb = large.colorSpace?.isSrgb != false
        val encoded = File(folder, "copy")
        try {
            context.ensureActive()
            // How much brighter each place may be on an HDR screen. It covers the whole photo whatever its size.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) large.gainmap = source.picture.gainmap
            val type = if (format == PNG) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG
            encoded.outputStream().use { if (!large.compress(type, JPEG_QUALITY, it)) throw IOException("could not encode") }
        } finally {
            large.recycle()
        }
        snapshot.inputStream().use { copyExif(it, encoded, width, height, isSrgb) }
        context.ensureActive()

        val result = changes.saveCopy(item, format) { output -> encoded.inputStream().use { copy(it, output) } }
        onProgress(ClearerProgress(1f, 0, false))
        return when (result) {
            is SaveResult.Saved -> ClearerResult.Saved(result.uri)
            is SaveResult.Failed -> ClearerResult.Failed(
                when (result.reason) {
                    FailureReason.NoSpace -> ClearerError.NoSpace
                    FailureReason.SourceMissing -> ClearerError.Gone
                    else -> ClearerError.Failed
                },
            )
        }
    }

    private fun facesIn(photo: ClearerPhoto): List<FaceArea>? =
        (photo.faces ?: Faces(lookForFaces(photo.picture)).also { photo.faces = it }).areas

    /** In pixels of [picture], or null when the finder does not run on this phone. */
    private fun lookForFaces(picture: Bitmap): List<FaceArea>? = try {
        // The finder misses faces of a few pixels, and those need care most. It sees them in a larger picture.
        val enlarge = max(picture.width, picture.height) <= FINDER_ENLARGES
        val seen = if (enlarge) picture.scale(picture.width * 2, picture.height * 2) else picture
        try {
            findFaces().use { it.find(seen) }.map {
                FaceArea(
                    it.left * picture.width, it.top * picture.height,
                    (it.right - it.left) * picture.width, (it.bottom - it.top) * picture.height,
                )
            }.filter { it.width > 0 && it.height > 0 }
        } finally {
            if (seen !== picture) seen.recycle()
        }
    } catch (_: Exception) {
        null
    } catch (_: LinkageError) {
        null
    }

    private class Decoded(val picture: Bitmap, val width: Int, val height: Int, val mimeType: String)

    private class RefusedException(val why: Why) : Exception()

    private class ChangedException : Exception()

    /** Upright. Photos too large to make clearer are made small enough for [screenPixels]. */
    private fun decode(content: ByteArray, screenPixels: Long): Decoded {
        var width = 0
        var height = 0
        var type = ""
        // ImageDecoder calls raw photos JPEG, because it shows the small JPEG inside them.
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(content, 0, content.size, bounds)
        bounds.outMimeType?.let { if (it !in KINDS) throw RefusedException(Why.Kind) }
        var refused = false
        val picture = try {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(ByteBuffer.wrap(content))) { decoder, info, _ ->
                width = info.size.width
                height = info.size.height
                type = info.mimeType
                if (info.isAnimated || type !in KINDS) {
                    refused = true
                    decoder.setTargetSize(1, 1)
                } else if (width.toLong() * height > LARGE_PHOTO) {
                    var sample = 2
                    while (width.toLong() * height / sample / sample > max(screenPixels, 1)) sample++
                    decoder.setTargetSampleSize(sample)
                }
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                if (!canWorkIn(info.colorSpace)) {
                    decoder.setTargetColorSpace(ColorSpace.get(ColorSpace.Named.SRGB))
                }
            }
        } catch (e: ImageDecoder.DecodeException) {
            // Cut short or damaged: half a photo is not worth enlarging.
            throw IOException(e)
        }
        if (refused) throw RefusedException(Why.Kind)
        val plain = if (picture.config == Bitmap.Config.ARGB_8888) picture else {
            picture.copy(Bitmap.Config.ARGB_8888, false) ?: throw OutOfMemoryError()
        }
        if (plain.hasAlpha() && isSeeThrough(plain)) throw RefusedException(Why.SeeThrough)
        return Decoded(plain, width, height, type)
    }

    private fun isSeeThrough(picture: Bitmap): Boolean {
        val row = IntArray(picture.width)
        return (0 until picture.height).any { y ->
            picture.getPixels(row, 0, row.size, 0, y, row.size, 1)
            row.any { it ushr 24 != 0xFF }
        }
    }

    /** Ordinary and wide colours. Those of HDR video do not fit in 8 bits and are turned into ordinary ones. */
    private fun canWorkIn(space: ColorSpace?) = space == null || (space is ColorSpace.Rgb && space.transferParameters != null)

    private fun formatFor(type: String) = if (type == PNG.mimeType) PNG else JPEG

    private fun openBest(uri: Uri): InputStream {
        if (changes.canKeepLocation()) {
            try {
                return bytes(uri, true)
            } catch (_: UnsupportedOperationException) {
                // Not a MediaStore item that can give its original bytes.
            } catch (_: SecurityException) {
                // The permission was taken back just now.
            }
        }
        return bytes(uri, false)
    }

    private suspend fun copy(input: InputStream, output: OutputStream) {
        val context = currentCoroutineContext()
        val buffer = ByteArray(128 * 1024)
        while (true) {
            context.ensureActive()
            val length = input.read(buffer)
            if (length < 0) return
            output.write(buffer, 0, length)
        }
    }

    /** Files left by a save that the app was stopped in the middle of. Once per process, before anything else. */
    private fun clearLeftovers() {
        if (cleared) return
        root.deleteRecursively()
        cleared = true
    }

    private fun isFull(e: IOException) = e.message.orEmpty().contains("ENOSPC")

    private companion object {
        val JPEG = CopyFormat("image/jpeg", "jpg")
        val PNG = CopyFormat("image/png", "png")
        val KINDS = setOf(
            "image/jpeg", "image/png", "image/webp", "image/heif", "image/heic", "image/avif", "image/bmp", "image/x-ms-bmp",
        )
        const val JPEG_QUALITY = 95
        const val FINDER_ENLARGES = 1_600

        /** The rest is writing the file. */
        const val TILES_SHARE = 0.95f
    }
}

/**
 * Around [x], [y] and inside the photo. One tile along its shorter side and up to two along the other, so that a look is
 * quick.
 */
internal fun previewArea(width: Int, height: Int, x: Float, y: Float, aspect: Float): Rect {
    val short = CORE
    val long = 2 * CORE - FADE
    val wide = if (aspect >= 1) min(long, (short * aspect).roundToInt()) else short
    val high = if (aspect >= 1) short else min(long, (short / aspect).roundToInt())
    val w = min(wide, width)
    val h = min(high, height)
    val left = (x * width - w / 2f).roundToInt().coerceIn(0, width - w)
    val top = (y * height - h / 2f).roundToInt().coerceIn(0, height - h)
    return Rect(left, top, left + w, top + h)
}

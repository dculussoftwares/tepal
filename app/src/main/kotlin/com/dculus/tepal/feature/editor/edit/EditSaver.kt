package com.dculus.tepal.feature.editor.edit

import android.graphics.Bitmap
import android.graphics.Typeface
import android.net.Uri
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
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

private const val JPEG_QUALITY = 95
private const val COPY_BUFFER = 128 * 1024

/** Reads an item's bytes. With [original] the location is not hidden; it needs ACCESS_MEDIA_LOCATION. */
fun interface ItemBytes {
    fun open(uri: Uri, original: Boolean): InputStream
}

/** A photo ready to edit: upright, screen sized [preview] of [image]. */
class LoadedPhoto(val image: SourceImage, val preview: Bitmap)

sealed interface LoadResult {
    data class Loaded(val photo: LoadedPhoto) : LoadResult

    data object Unsupported : LoadResult

    /** Gone, damaged, not allowed, or too big to show. */
    data object Unreadable : LoadResult
}

/**
 * How a save will go, decided before it starts so that the person can be told. The copy is made at [size] or not at
 * all: memory that shrinks in between must not quietly shrink the photo.
 */
data class SavePlan(val size: OutputSize, val losesLocation: Boolean) {
    val needsTelling: Boolean get() = size.reduced || losesLocation
}

enum class SaveError { NoSpace, NoMemory, Gone, Unreadable, Failed }

sealed interface SaveOutcome {
    data class Saved(val uri: Uri) : SaveOutcome

    data class Failed(val error: SaveError) : SaveOutcome
}

interface EditorImages {
    suspend fun load(item: MediaItem, maxPreviewPixels: Long): LoadResult

    fun plan(photo: LoadedPhoto, params: EditParams): SavePlan

    /** Saves a copy of the size in [plan]. [onProgress] goes from 0 to 1. Cancelling leaves nothing behind. */
    suspend fun save(item: MediaItem, params: EditParams, plan: SavePlan, onProgress: (Float) -> Unit): SaveOutcome
}

fun outputFormat(sourceType: String, hasAlpha: Boolean): CopyFormat {
    val keepsPng = sourceType == "image/png" ||
        (hasAlpha && sourceType != "image/jpeg" && sourceType != "image/heic" && sourceType != "image/heif")
    return if (keepsPng) CopyFormat("image/png", "png") else CopyFormat("image/jpeg", "jpg")
}

class EditSaver(
    cacheDir: File,
    private val bytes: ItemBytes,
    private val changes: MediaChanges,
    private val maxOutputPixels: () -> Long,
    private val io: CoroutineDispatcher,
    private val painter: TextPainter = TextPainter(Typeface.DEFAULT_BOLD),
) : EditorImages {
    private val root = File(cacheDir, "editor")
    private val saving = Mutex()
    private var cleared = false

    override suspend fun load(item: MediaItem, maxPreviewPixels: Long): LoadResult = withContext(io) {
        saving.withLock { clearLeftovers() }
        val source = ByteSource { bytes.open(item.uri, false) }
        try {
            val image = SourceImage.read(source)
            LoadResult.Loaded(LoadedPhoto(image, SourceImage.preview(source, image, maxPreviewPixels)))
        } catch (e: UnsupportedPictureException) {
            LoadResult.Unsupported
        } catch (_: Exception) {
            LoadResult.Unreadable
        } catch (_: OutOfMemoryError) {
            LoadResult.Unreadable
        }
    }

    override fun plan(photo: LoadedPhoto, params: EditParams): SavePlan {
        val size = outputSize(photo.image, params, maxOutputPixels())
        val canHaveLocation = photo.image.mimeType in setOf("image/jpeg", "image/heic", "image/heif")
        return SavePlan(size, canHaveLocation && !changes.canKeepLocation())
    }

    override suspend fun save(
        item: MediaItem,
        params: EditParams,
        plan: SavePlan,
        onProgress: (Float) -> Unit,
    ): SaveOutcome =
        withContext(io) {
            saving.withLock {
                clearLeftovers()
                val folder = File(root, UUID.randomUUID().toString())
                try {
                    if (!folder.mkdirs()) throw IOException("no cache folder")
                    write(item, params, plan.size, folder, onProgress)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: FileNotFoundException) {
                    SaveOutcome.Failed(if (isFull(e)) SaveError.NoSpace else SaveError.Gone)
                } catch (e: SecurityException) {
                    SaveOutcome.Failed(SaveError.Gone)
                } catch (e: IOException) {
                    SaveOutcome.Failed(if (isFull(e)) SaveError.NoSpace else SaveError.Unreadable)
                } catch (_: Exception) {
                    SaveOutcome.Failed(SaveError.Failed)
                } catch (_: OutOfMemoryError) {
                    SaveOutcome.Failed(SaveError.NoMemory)
                } finally {
                    folder.deleteRecursively()
                }
            }
        }

    private suspend fun write(
        item: MediaItem,
        params: EditParams,
        size: OutputSize,
        folder: File,
        onProgress: (Float) -> Unit,
    ): SaveOutcome {
        val context = currentCoroutineContext()
        // A private snapshot: every read sees the same bytes, whatever happens to the original meanwhile.
        val snapshot = File(folder, "source")
        openBest(item.uri).use { input -> snapshot.outputStream().use { copy(input, it) } }
        onProgress(0.1f)

        val source = ByteSource { snapshot.inputStream() }
        val image = SourceImage.read(source)
        // A full size plan that no longer fits the file means the file was changed under us.
        if (!size.reduced && size != outputSize(image, params, Long.MAX_VALUE)) throw IOException("changed")
        val encoded = File(folder, "copy")
        val bitmap = render(snapshot, image, params, size, context, painter) { onProgress(0.1f + 0.6f * it) }
        val format: CopyFormat
        val isSrgb: Boolean
        try {
            context.ensureActive()
            format = outputFormat(image.mimeType, bitmap.hasAlpha())
            isSrgb = bitmap.colorSpace?.isSrgb != false
            val type = if (format.mimeType == "image/png") Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG
            encoded.outputStream().use {
                if (!bitmap.compress(type, JPEG_QUALITY, it)) throw IOException("could not encode")
            }
        } finally {
            bitmap.recycle()
        }
        onProgress(0.9f)
        source.open().use { copyExif(it, encoded, size.width, size.height, isSrgb) }
        context.ensureActive()

        val result = changes.saveCopy(item, format) { output -> encoded.inputStream().use { copy(it, output) } }
        onProgress(1f)
        return when (result) {
            is SaveResult.Saved -> SaveOutcome.Saved(result.uri)
            is SaveResult.Failed -> SaveOutcome.Failed(
                when (result.reason) {
                    FailureReason.NoSpace -> SaveError.NoSpace
                    FailureReason.SourceMissing -> SaveError.Gone
                    else -> SaveError.Failed
                },
            )
        }
    }

    private fun openBest(uri: Uri): InputStream {
        if (changes.canKeepLocation()) {
            try {
                return bytes.open(uri, true)
            } catch (_: UnsupportedOperationException) {
                // Not a MediaStore item that can give its original bytes.
            } catch (_: SecurityException) {
                // The permission was taken back just now.
            }
        }
        return bytes.open(uri, false)
    }

    private suspend fun copy(input: InputStream, output: java.io.OutputStream) {
        val context = currentCoroutineContext()
        val buffer = ByteArray(COPY_BUFFER)
        while (true) {
            context.ensureActive()
            val length = input.read(buffer)
            if (length < 0) return
            output.write(buffer, 0, length)
        }
    }

    /** Files left by a save that the app was stopped in the middle of. Once per process, before the first save. */
    private fun clearLeftovers() {
        if (cleared) return
        root.deleteRecursively()
        cleared = true
    }

    private fun isFull(e: IOException) = e.message.orEmpty().contains("ENOSPC")
}

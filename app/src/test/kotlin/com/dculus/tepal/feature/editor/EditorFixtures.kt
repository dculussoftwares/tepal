package com.dculus.tepal.feature.editor

import android.content.IntentSender
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.net.Uri
import androidx.core.graphics.createBitmap
import androidx.exifinterface.media.ExifInterface
import com.dculus.tepal.core.media.AlbumKey
import com.dculus.tepal.core.media.BinOriginals
import com.dculus.tepal.core.media.CopyFormat
import com.dculus.tepal.core.media.FailureReason
import com.dculus.tepal.core.media.MediaChanges
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.media.RenameResult
import com.dculus.tepal.core.media.SaveResult
import com.dculus.tepal.core.media.TransferProgress
import com.dculus.tepal.core.media.TransferResult
import com.dculus.tepal.feature.editor.edit.ItemBytes
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileNotFoundException
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow

fun item(id: Long = 1, mimeType: String = "image/jpeg", isVideo: Boolean = false, name: String = "IMG.jpg") =
    MediaItem(
        id = id,
        uri = Uri.parse("content://media/external/images/media/$id"),
        isVideo = isVideo,
        name = name,
        mimeType = mimeType,
        album = AlbumKey("external_primary", "DCIM/Camera/"),
        albumName = "Camera",
        takenAtMillis = 1_700_000_000_000,
        modifiedAtSeconds = 1_700_000_000,
        sizeBytes = 1000,
        width = 0,
        height = 0,
        durationMillis = 0,
        isFavourite = false,
    )

/** The originals. Keeps every array it was given, so a test can see that none of them changed. */
class FakeBytes : ItemBytes {
    val files = mutableMapOf<Uri, ByteArray>()
    val askedForOriginal = mutableListOf<Boolean>()
    var refuseOriginal = false

    override fun open(uri: Uri, original: Boolean): InputStream {
        askedForOriginal += original
        if (original && refuseOriginal) throw UnsupportedOperationException("no original")
        return ByteArrayInputStream(files[uri]?.clone() ?: throw FileNotFoundException("gone"))
    }
}

class FakeChanges : MediaChanges {
    val saved = mutableListOf<Pair<CopyFormat, ByteArray>>()
    var keepsLocation = true
    var failWith: FailureReason? = null
    var throwWhileWriting: Throwable? = null

    override fun canKeepLocation() = keepsLocation
    override fun needsLocationAccess(isMove: Boolean) = !keepsLocation

    override suspend fun saveCopy(
        source: MediaItem,
        output: CopyFormat,
        write: suspend (OutputStream) -> Unit,
    ): SaveResult {
        failWith?.let { return SaveResult.Failed(it) }
        val written = ByteArrayOutputStream()
        throwWhileWriting?.let { throw it }
        write(written)
        saved += output to written.toByteArray()
        return SaveResult.Saved(Uri.parse("content://media/external/images/media/${100 + saved.size}"))
    }

    override fun skipsSystemConfirmation() = false
    override suspend fun binRequests(items: Collection<Uri>): List<IntentSender> = error("not used")
    override suspend fun restoreRequests(items: Collection<Uri>): List<IntentSender> = error("not used")
    override suspend fun favouriteRequests(items: Collection<Uri>, favourite: Boolean): List<IntentSender> =
        error("not used")
    override suspend fun deleteForeverRequests(items: Collection<Uri>): List<IntentSender> = error("not used")
    override suspend fun renameRequest(item: Uri): IntentSender? = error("not used")
    override suspend fun rename(item: Uri, newName: String): RenameResult = error("not used")
    override val transfer: StateFlow<TransferProgress?> = MutableStateFlow(null)
    override val results: Flow<TransferResult> = emptyFlow()
    override fun copy(items: List<MediaItem>, to: AlbumKey) = error("not used")
    override fun move(items: List<MediaItem>, to: AlbumKey) = error("not used")
    override fun cancelTransfer() = Unit
    override suspend fun originalsToBinRequests(transferId: Long): BinOriginals = error("not used")
    override suspend fun onOriginalsHandled(transferId: Long, binned: Boolean) = Unit
}

fun Bitmap.encode(format: Bitmap.CompressFormat = Bitmap.CompressFormat.JPEG): ByteArray =
    ByteArrayOutputStream().also { compress(format, 100, it) }.toByteArray()

fun ByteArray.decode(): Bitmap = BitmapFactory.decodeByteArray(this, 0, size)

fun solid(width: Int, height: Int, color: Int): Bitmap =
    createBitmap(width, height).apply { eraseColor(color) }

/** Red, green on top; blue, yellow below. Every turn and mirror of it looks different. */
fun quadrants(width: Int = 96, height: Int = 64): Bitmap {
    val bitmap = createBitmap(width, height)
    val canvas = Canvas(bitmap)
    listOf(Color.RED, Color.GREEN, Color.BLUE, Color.YELLOW).forEachIndexed { index, color ->
        val x = (index % 2) * width / 2f
        val y = (index / 2) * height / 2f
        canvas.drawRect(x, y, x + width / 2f, y + height / 2f, Paint().apply { this.color = color })
    }
    return bitmap
}

/**
 * The pixels a camera would store for [shown] with EXIF orientation [orientation], following the EXIF definition of
 * which side of the picture the stored first row and column are.
 */
fun storedAs(shown: Bitmap, orientation: Int): Bitmap {
    val w = shown.width
    val h = shown.height
    val stored = if (orientation >= 5) createBitmap(h, w) else createBitmap(w, h)
    for (y in 0 until h) for (x in 0 until w) {
        val (column, row) = when (orientation) {
            2 -> w - 1 - x to y
            3 -> w - 1 - x to h - 1 - y
            4 -> x to h - 1 - y
            5 -> y to x
            6 -> y to w - 1 - x
            7 -> h - 1 - y to w - 1 - x
            8 -> h - 1 - y to x
            else -> x to y
        }
        stored.setPixel(column, row, shown.getPixel(x, y))
    }
    return stored
}

/** Adds EXIF tags to an encoded picture. */
fun ByteArray.withExif(folder: File, vararg tags: Pair<String, String>): ByteArray {
    val file = File.createTempFile("exif", ".img", folder)
    file.writeBytes(this)
    ExifInterface(file).apply {
        tags.forEach { (tag, value) -> setAttribute(tag, value) }
        saveAttributes()
    }
    return file.readBytes().also { file.delete() }
}

/** A JPEG with an EXIF block that carries an embedded thumbnail, which ExifInterface cannot create itself. */
fun jpegWithThumbnail(picture: ByteArray, thumbnail: ByteArray): ByteArray {
    val tiff = ByteBuffer.allocate(8 + 18 + 30 + thumbnail.size).order(ByteOrder.LITTLE_ENDIAN)
    tiff.put("II".toByteArray()).putShort(42).putInt(8)
    fun entry(tag: Int, type: Int, value: Int) =
        tiff.putShort(tag.toShort()).putShort(type.toShort()).putInt(1).putInt(value)
    // IFD0: orientation, then a link to IFD1.
    tiff.putShort(1)
    entry(0x0112, 3, 1)
    tiff.putInt(26)
    // IFD1: where the thumbnail is.
    tiff.putShort(2)
    entry(0x0201, 4, 56)
    entry(0x0202, 4, thumbnail.size)
    tiff.putInt(0)
    tiff.put(thumbnail)

    val body = "Exif\u0000\u0000".toByteArray() + tiff.array()
    val length = body.size + 2
    val app1 = byteArrayOf(0xFF.toByte(), 0xE1.toByte(), (length shr 8).toByte(), length.toByte()) + body
    return picture.copyOfRange(0, 2) + app1 + picture.copyOfRange(2, picture.size)
}

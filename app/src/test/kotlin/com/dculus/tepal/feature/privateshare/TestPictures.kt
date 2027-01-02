package com.dculus.tepal.feature.privateshare

import android.Manifest
import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.net.Uri
import androidx.core.graphics.createBitmap
import androidx.exifinterface.media.ExifInterface
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.media.item
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.CRC32
import org.junit.rules.TemporaryFolder
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

internal const val LEFT = Color.RED
internal const val RIGHT = Color.BLUE

/** Red on the left, blue on the right, as stored. */
internal fun picture(
    format: Bitmap.CompressFormat = Bitmap.CompressFormat.JPEG,
    width: Int = 64,
    height: Int = 48,
    draw: Canvas.() -> Unit = {},
): ByteArray {
    val bitmap = createBitmap(width, height)
    Canvas(bitmap).apply {
        drawRect(0f, 0f, width / 2f, height.toFloat(), Paint().apply { color = LEFT })
        drawRect(width / 2f, 0f, width.toFloat(), height.toFloat(), Paint().apply { color = RIGHT })
        draw()
    }
    return ByteArrayOutputStream().also { bitmap.compress(format, 100, it) }.toByteArray()
}

/** Everything a camera writes that could say where, when and with what. */
internal fun TemporaryFolder.tagged(bytes: ByteArray, orientation: Int = 1): ByteArray {
    val file = newFile().apply { writeBytes(bytes) }
    ExifInterface(file).apply {
        setLatLong(10.0889, 77.0595)
        setAttribute(ExifInterface.TAG_MAKE, "TestMaker")
        setAttribute(ExifInterface.TAG_MODEL, "TestPhone")
        setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, "2026:12:24 10:12:00")
        setAttribute(ExifInterface.TAG_OFFSET_TIME_ORIGINAL, "+05:30")
        setAttribute(ExifInterface.TAG_BODY_SERIAL_NUMBER, "SERIAL123")
        setAttribute(ExifInterface.TAG_CAMERA_OWNER_NAME, "OwnerName")
        setAttribute(ExifInterface.TAG_SOFTWARE, "TestSoftware")
        setAttribute(ExifInterface.TAG_USER_COMMENT, "at the tea hills")
        setAttribute(ExifInterface.TAG_ORIENTATION, orientation.toString())
        saveAttributes()
    }
    return file.readBytes()
}

private fun segment(marker: Int, data: String): ByteArray {
    val bytes = data.toByteArray()
    val length = bytes.size + 2
    return byteArrayOf(0xFF.toByte(), marker.toByte(), (length shr 8).toByte(), length.toByte()) + bytes
}

/** A JPEG with XMP, IPTC, a comment, a second picture index and a motion video behind it. */
internal fun stuffed(jpeg: ByteArray): ByteArray = jpeg.copyOfRange(0, 2) +
    segment(0xE1, "http://ns.adobe.com/xap/1.0/\u0000<x:xmpmeta exif:GPSLatitude=\"XmpPlace\"/>") +
    segment(0xED, "Photoshop 3.0 IptcTown") +
    segment(0xFE, "CommentTown") +
    segment(0xE2, "MPF\u0000second") +
    jpeg.copyOfRange(2, jpeg.size) + "motionvideo+10.08+077.05".toByteArray()

/** A PNG with an XMP text chunk after the header. */
internal fun withText(png: ByteArray): ByteArray {
    val text = "XML:com.adobe.xmp\u0000\u0000\u0000\u0000\u0000<exif:GPSLatitude>XmpPlace</exif:GPSLatitude>".toByteArray()
    val body = "iTXt".toByteArray() + text
    val crc = CRC32().apply { update(body) }.value
    fun int(value: Long) = ByteArray(4) { (value shr (8 * (3 - it))).toByte() }
    // After the signature (8) and the header chunk (25).
    return png.copyOfRange(0, 33) + int(text.size.toLong()) + body + int(crc) + png.copyOfRange(33, png.size)
}

internal val SECRETS = listOf(
    "TestMaker", "TestPhone", "2026:12:24", "+05:30", "SERIAL123", "OwnerName", "TestSoftware", "tea hills",
    "XmpPlace", "IptcTown", "CommentTown", "motionvideo", "xmpmeta", "Photoshop", "GPSLatitude",
)

internal fun File.secrets(): List<String> = readText(Charsets.ISO_8859_1).let { text -> SECRETS.filter { it in text } }

internal fun app(): Application = RuntimeEnvironment.getApplication()

internal fun allowLocation(on: Boolean = true) {
    if (on) {
        shadowOf(app()).grantPermissions(Manifest.permission.ACCESS_MEDIA_LOCATION)
    } else {
        shadowOf(app()).denyPermissions(Manifest.permission.ACCESS_MEDIA_LOCATION)
    }
}

/** A photo that is a real file, so that it is read the way the app reads one. */
internal fun TemporaryFolder.photo(bytes: ByteArray, name: String = "IMG_1.jpg", id: Long = 1): Pair<MediaItem, File> {
    val file = File(newFolder(), name).apply { writeBytes(bytes) }
    return item(id).copy(uri = Uri.fromFile(file), name = name) to file
}

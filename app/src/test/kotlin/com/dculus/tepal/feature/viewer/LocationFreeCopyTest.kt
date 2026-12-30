package com.dculus.tepal.feature.viewer

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.exifinterface.media.ExifInterface
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.util.Base64
import java.util.zip.CRC32
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

private const val XMP = "http://ns.adobe.com/xap/1.0/\u0000<x:xmpmeta><rdf exif:GPSLatitude=\"10,5.3N\"/></x:xmpmeta>"

// A plain 64 x 48 WebP: Robolectric writes PNG when asked for one.
private const val WEBP = "UklGRkwAAABXRUJQVlA4IEAAAACQAwCdASpAADAAPm02mEkkIyKhIqgAgA2JZwB2AAAqNMY4fBmAAP7kAX/+tpM0KZD//8pX7svSTu6Qo1WCgAAA"

@RunWith(RobolectricTestRunner::class)
class LocationFreeCopyTest {
    @get:Rule
    val folder = TemporaryFolder()

    @Suppress("DEPRECATION")
    private fun picture(format: Bitmap.CompressFormat): ByteArray {
        val bitmap = Bitmap.createBitmap(64, 48, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(0xFF2F9A3C.toInt())
        return ByteArrayOutputStream().also { bitmap.compress(format, 90, it) }.toByteArray()
    }

    private fun tagged(bytes: ByteArray): ByteArray {
        val file = folder.newFile().apply { writeBytes(bytes) }
        ExifInterface(file).apply {
            setLatLong(10.0889, 77.0595)
            setAttribute(ExifInterface.TAG_MODEL, "Test camera")
            setAttribute(ExifInterface.TAG_ORIENTATION, "6")
            saveAttributes()
        }
        assertNotNull(ExifInterface(file).latLong)
        return file.readBytes()
    }

    private fun clean(mimeType: String, bytes: ByteArray): File {
        val target = folder.newFile()
        cleanLocation(mimeType, { bytes.inputStream() }, target)
        return target
    }

    private fun assertClean(file: File) {
        val exif = ExifInterface(file)
        assertNull(exif.latLong)
        assertNull(exif.getAttribute(ExifInterface.TAG_GPS_LATITUDE))
        assertNull(exif.getAttribute(ExifInterface.TAG_GPS_LONGITUDE))
        assertFalse("GPSLatitude" in file.readText(Charsets.ISO_8859_1))
        assertNotNull(BitmapFactory.decodeFile(file.path))
    }

    private fun segment(marker: Int, text: String): ByteArray {
        val data = text.toByteArray()
        val length = data.size + 2
        return byteArrayOf(0xFF.toByte(), marker.toByte(), (length shr 8).toByte(), length.toByte()) + data
    }

    @Test
    fun `a JPEG copy loses GPS, XMP and anything appended, and keeps the rest`() {
        val tagged = tagged(picture(Bitmap.CompressFormat.JPEG))
        val withExtras = tagged.copyOfRange(0, 2) + segment(0xE1, XMP) + segment(0xED, "Photoshop 3.0 Munnar") +
            segment(0xFE, "taken at Munnar") + tagged.copyOfRange(2, tagged.size) + "motionvideo+10.08+077.05".toByteArray()

        val result = clean("image/jpeg", withExtras)

        assertClean(result)
        val text = result.readText(Charsets.ISO_8859_1)
        assertFalse("Munnar" in text)
        assertFalse("motionvideo" in text)
        assertEquals("Test camera", ExifInterface(result).getAttribute(ExifInterface.TAG_MODEL))
        assertEquals("6", ExifInterface(result).getAttribute(ExifInterface.TAG_ORIENTATION))
    }

    @Test
    fun `a damaged JPEG is refused rather than copied unchecked`() {
        val whole = tagged(picture(Bitmap.CompressFormat.JPEG))

        assertThrows(IOException::class.java) { clean("image/jpeg", whole.copyOfRange(0, whole.size / 2)) }
        assertThrows(IOException::class.java) { clean("image/jpeg", ByteArray(0)) }
        assertThrows(IOException::class.java) { clean("image/jpeg", "not a picture".toByteArray()) }
    }

    @Test
    fun `a PNG copy loses GPS and its text chunks`() {
        val tagged = tagged(picture(Bitmap.CompressFormat.PNG))
        val text = "XML:com.adobe.xmp\u0000\u0000\u0000\u0000\u0000<exif:GPSLatitude>10</exif:GPSLatitude>".toByteArray()
        val body = "iTXt".toByteArray() + text
        val crc = CRC32().apply { update(body) }.value
        fun int(value: Long) = ByteArray(4) { (value shr (8 * (3 - it))).toByte() }
        // After the signature (8) and the header chunk (25).
        val withText = tagged.copyOfRange(0, 33) + int(text.size.toLong()) + body + int(crc) +
            tagged.copyOfRange(33, tagged.size)

        assertClean(clean("image/png", withText))
    }

    @Test
    fun `a WebP copy loses GPS and its XMP chunk`() {
        val tagged = tagged(Base64.getDecoder().decode(WEBP))
        val xmp = "<exif:GPSLatitude>10</exif:GPSLatitude>".toByteArray()
        fun little(value: Int) = ByteArray(4) { (value shr (8 * it)).toByte() }
        val chunk = "XMP ".toByteArray() + little(xmp.size) + xmp + ByteArray(xmp.size % 2)
        val whole = tagged + chunk
        little(whole.size - 8).copyInto(whole, 4)

        val result = clean("image/webp", whole)

        assertClean(result)
        assertTrue(result.length() < whole.size)
    }

    @Test
    fun `every GPS tag the library knows is cleared`() {
        val known = ExifInterface::class.java.fields
            .filter { it.name.startsWith("TAG_GPS_") }
            .map { it.get(null) as String }

        assertEquals(known.toSet(), GPS_TAGS.toSet())
    }

    @Test
    fun `formats that can't be written are not offered`() {
        val remover = AndroidLocationRemover(org.robolectric.RuntimeEnvironment.getApplication())

        assertFalse(remover.supports("image/heic"))
        assertFalse(remover.supports("image/gif"))
        assertFalse(remover.supports("video/mp4"))
        assertTrue(remover.supports("image/jpeg"))
    }
}

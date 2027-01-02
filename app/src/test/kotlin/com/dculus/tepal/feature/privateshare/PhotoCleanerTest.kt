package com.dculus.tepal.feature.privateshare

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import androidx.exifinterface.media.ExifInterface
import java.io.File
import java.io.IOException
import java.util.Base64
import kotlin.math.abs
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

// A GIF of two 2 x 2 frames.
private const val MOVING_GIF =
    "R0lGODlhAgACAIAAAP8AAAAA/yH/C05FVFNDQVBFMi4wAwEAAAAh+QQACgAAACwAAAAAAgACAAACAoRRACH5BAAKAAAALAAAAAACAAIAgAAA/" +
        "/8AAAIChFEAOw=="

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PhotoCleanerTest {
    @get:Rule
    val folder = TemporaryFolder()

    private var maxPixels = 10_000_000L
    private val cleaner by lazy { PhotoCleaner(app()) { maxPixels } }

    @Before
    fun allow() = allowLocation()

    private fun clean(
        bytes: ByteArray,
        options: ShareOptions = ShareOptions(),
        name: String = "IMG_1.jpg",
        ovals: List<Oval> = emptyList(),
    ): CleanCopy {
        val (item, original) = folder.photo(bytes, name)
        val out = folder.newFolder()
        val copy = runBlocking {
            cleaner.clean(item, options, { _, _ -> ovals }, out) { "photo-1.$it" }
        }
        assertArrayEquals("the original changed", bytes, original.readBytes())
        assertEquals("only the copy is left", listOf(copy.file), out.listFiles()!!.toList())
        return copy
    }

    private fun bitmap(file: File) = BitmapFactory.decodeFile(file.path)

    private fun assertNear(expected: Int, actual: Int) {
        val off = listOf(Color::red, Color::green, Color::blue).maxOf { abs(it(expected) - it(actual)) }
        assertTrue("$actual is not $expected", off < 40)
    }

    @Test
    fun `nothing a camera or an app wrote is left in a JPEG`() {
        val copy = clean(stuffed(folder.tagged(picture()))).file

        assertEquals("photo-1.jpg", copy.name)
        assertEquals(emptyList<String>(), copy.secrets())
        val exif = ExifInterface(copy)
        assertNull(exif.latLong)
        assertNull(exif.getAttribute(ExifInterface.TAG_MODEL))
        assertNull(exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL))
        assertEquals(64, bitmap(copy).width)
        // Nothing after the end of the picture.
        assertArrayEquals(byteArrayOf(0xFF.toByte(), 0xD9.toByte()), copy.readBytes().takeLast(2).toByteArray())
    }

    @Test
    fun `the pixels are turned, so that no note about turning is needed`() {
        // Stored lying, to be turned a quarter clockwise: red comes to be on top.
        val copy = clean(folder.tagged(picture(), orientation = 6)).file

        val result = bitmap(copy)
        assertEquals(48 to 64, result.width to result.height)
        assertNear(LEFT, result.getPixel(24, 8))
        assertNear(RIGHT, result.getPixel(24, 56))
    }

    @Test
    fun `a mirrored photo is shared as it is seen`() {
        val result = bitmap(clean(folder.tagged(picture(), orientation = 2)).file)

        assertNear(RIGHT, result.getPixel(8, 24))
        assertNear(LEFT, result.getPixel(56, 24))
    }

    @Test
    fun `keeping the place keeps the point on the map and nothing else`() {
        val copy = clean(stuffed(folder.tagged(picture())), ShareOptions(removePlace = false)).file

        val exif = ExifInterface(copy)
        assertEquals(10.0889, exif.latLong!![0], 0.001)
        assertNull(exif.getAttribute(ExifInterface.TAG_MODEL))
        assertEquals(emptyList<String>(), copy.secrets())
    }

    @Test
    fun `keeping camera details keeps no place, comment or time zone`() {
        val copy = clean(stuffed(folder.tagged(picture())), ShareOptions(removeCamera = false)).file

        val exif = ExifInterface(copy)
        assertNull(exif.latLong)
        assertEquals("TestPhone", exif.getAttribute(ExifInterface.TAG_MODEL))
        assertNull(exif.getAttribute(ExifInterface.TAG_USER_COMMENT))
        assertNull(exif.getAttribute(ExifInterface.TAG_OFFSET_TIME_ORIGINAL))
        // Not the serial number or the owner's name: the sheet does not say they are kept.
        assertEquals(listOf("TestMaker", "TestPhone", "2026:12:24", "TestSoftware"), copy.secrets())
    }

    @Test
    fun `with nothing to take out the file itself is shared, under a new name`() {
        val bytes = folder.tagged(picture())

        val copy = clean(bytes, ShareOptions(removePlace = false, removeCamera = false)).file

        assertArrayEquals(bytes, copy.readBytes())
    }

    @Test
    fun `without leave to see the place, the file is written anew even with nothing to take out`() {
        allowLocation(false)

        val copy = clean(stuffed(folder.tagged(picture())), ShareOptions(removePlace = false, removeCamera = false)).file

        // The test's file is not blanked as Android's would be, so the point is copied; nothing else gets through.
        assertTrue(listOf("XmpPlace", "IptcTown", "motionvideo").none { it in copy.secrets() })
    }

    @Test
    fun `with blurring on nothing of the original file comes along`() {
        val copy = clean(
            stuffed(folder.tagged(picture())),
            ShareOptions(removePlace = false, removeCamera = false, blurFaces = true),
            ovals = listOf(Oval(0.5f, 0.5f, 0.3f, 0.3f)),
        ).file

        assertTrue(listOf("XmpPlace", "IptcTown", "motionvideo").none { it in copy.secrets() })
        // The middle, where red met blue, is now a mix of both.
        val middle = bitmap(copy).getPixel(31, 24)
        assertTrue(Color.red(middle) in 40..215 && Color.blue(middle) in 40..215)
        assertNear(LEFT, bitmap(copy).getPixel(2, 2))
    }

    @Test
    fun `a PNG stays a PNG, keeps what is see through and loses its text`() {
        val png = picture(Bitmap.CompressFormat.PNG) {
            drawColor(Color.TRANSPARENT, android.graphics.PorterDuff.Mode.CLEAR)
        }

        val copy = clean(withText(folder.tagged(png)), name = "shot.png").file

        assertEquals("photo-1.png", copy.name)
        assertEquals(emptyList<String>(), copy.secrets())
        assertEquals(0, Color.alpha(bitmap(copy).getPixel(10, 10)))
    }

    @Test
    fun `a WebP becomes a JPEG without its details`() {
        val copy = clean(folder.tagged(picture(Bitmap.CompressFormat.WEBP_LOSSY)), name = "a.webp").file

        assertEquals("photo-1.jpg", copy.name)
        assertEquals(emptyList<String>(), copy.secrets())
        assertNull(ExifInterface(copy).latLong)
    }

    @Test
    fun `a photo too large for the memory is made smaller and says so`() {
        maxPixels = 2_000

        val copy = clean(picture())

        assertTrue(copy.smaller)
        assertEquals(32, bitmap(copy.file).width)
    }

    @Test
    fun `a file that cannot be read leaves nothing behind`() {
        val (item, _) = folder.photo("not a picture".toByteArray())
        val out = folder.newFolder()

        assertThrows(IOException::class.java) {
            runBlocking { cleaner.clean(item, ShareOptions(), { _, _ -> emptyList() }, out) { "photo-1.$it" } }
        }
        assertEquals(emptyList<File>(), out.listFiles()!!.toList())
        assertEquals(PhotoFacts.Unusable, runBlocking { cleaner.facts(item) })
    }

    @Test
    fun `a moving picture is never shared`() {
        val (item, _) = folder.photo(Base64.getDecoder().decode(MOVING_GIF), "a.gif")

        assertEquals(PhotoFacts.Unusable, runBlocking { cleaner.facts(item) })
        assertThrows(IOException::class.java) {
            runBlocking { cleaner.clean(item, ShareOptions(), { _, _ -> emptyList() }, folder.newFolder()) { "a.$it" } }
        }
    }

    @Test
    fun `facts say where and with what, and no place without leave to see it`() {
        val (item, _) = folder.photo(folder.tagged(picture()))

        val seen = runBlocking { cleaner.facts(item) } as PhotoFacts.Still
        assertNotNull(seen.point)
        assertEquals("TestPhone", seen.model)

        allowLocation(false)
        assertNull((runBlocking { cleaner.facts(item) } as PhotoFacts.Still).point)
    }
}

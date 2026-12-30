package com.dculus.tepal.feature.editor

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrixColorFilter
import android.graphics.ImageDecoder
import android.graphics.Paint
import androidx.core.graphics.createBitmap
import androidx.exifinterface.media.ExifInterface
import com.dculus.tepal.core.media.FailureReason
import com.dculus.tepal.feature.editor.edit.Adjustments
import com.dculus.tepal.feature.editor.edit.CropRect
import com.dculus.tepal.feature.editor.edit.EditParams
import com.dculus.tepal.feature.editor.edit.EditSaver
import com.dculus.tepal.feature.editor.edit.LoadResult
import com.dculus.tepal.feature.editor.edit.LoadedPhoto
import com.dculus.tepal.feature.editor.edit.SaveError
import com.dculus.tepal.feature.editor.edit.SaveOutcome
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileNotFoundException
import com.dculus.tepal.feature.editor.edit.outputSize
import com.dculus.tepal.feature.editor.edit.SourceImage
import com.dculus.tepal.feature.editor.edit.SavePlan
import com.dculus.tepal.feature.editor.edit.OutputSize
import com.dculus.tepal.feature.editor.edit.ByteSource
import com.dculus.tepal.core.media.MediaItem
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SaveTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val bytes = FakeBytes()
    private val changes = FakeChanges()
    private var maxPixels = 50_000_000L

    private val saver by lazy { EditSaver(folder.root, bytes, changes, { maxPixels }, Dispatchers.Unconfined) }

    private fun put(content: ByteArray, mimeType: String = "image/jpeg") =
        item(mimeType = mimeType).also { bytes.files[it.uri] = content }

    private fun save(content: ByteArray, params: EditParams, mimeType: String = "image/jpeg") = runBlocking {
        val item = put(content, mimeType)
        val outcome = saver.saveNow(item, params)
        assertTrue("$outcome", outcome is SaveOutcome.Saved)
        assertArrayEquals("the original changed", content, bytes.files[item.uri])
        assertNothingCached()
        changes.saved.last().second
    }

    private fun cachedFiles() = File(folder.root, "editor").walk().filter { it.isFile }.toList()

    private fun assertNothingCached() = assertEquals(emptyList<File>(), cachedFiles())

    private fun assertNear(expected: Int, actual: Int, tolerance: Int = 10, message: String = "") {
        val off = listOf(Color::red, Color::green, Color::blue, Color::alpha)
            .maxOf { abs(it(expected) - it(actual)) }
        assertTrue(
            "$message expected #${Integer.toHexString(expected)} but was #${Integer.toHexString(actual)}",
            off <= tolerance,
        )
    }

    private val edit = EditParams(adjustments = Adjustments(brightness = 10))

    @Test
    fun `the original is untouched when saving works, fails or runs out of memory`() {
        val original = quadrants().encode()
        save(original, edit)

        listOf(
            { changes.failWith = FailureReason.NoSpace } to SaveError.NoSpace,
            { changes.failWith = FailureReason.SourceMissing } to SaveError.Gone,
            { changes.failWith = FailureReason.CouldNotWrite } to SaveError.Failed,
            { changes.throwWhileWriting = IOException("write failed: ENOSPC") } to SaveError.NoSpace,
            { changes.throwWhileWriting = OutOfMemoryError() } to SaveError.NoMemory,
        ).forEach { (arrange, expected) ->
            changes.failWith = null
            changes.throwWhileWriting = null
            arrange()
            val item = put(original)

            val outcome = runBlocking { saver.saveNow(item, edit) }

            assertEquals(SaveOutcome.Failed(expected), outcome)
            assertArrayEquals(original, bytes.files[item.uri])
            assertNothingCached()
        }
        assertEquals(1, changes.saved.size)
    }

    @Test
    fun `a photo that has vanished or cannot be decoded is reported, not saved`() {
        val gone = runBlocking { saver.saveNow(item(id = 9), edit) }
        val damaged = runBlocking { saver.saveNow(put("not a picture".toByteArray()), edit) }

        assertEquals(SaveOutcome.Failed(SaveError.Gone), gone)
        assertEquals(SaveOutcome.Failed(SaveError.Unreadable), damaged)
        assertEquals(0, changes.saved.size)
        assertNothingCached()
    }

    @Test
    fun `cancelling at any point of the save leaves no output and nothing cached`() {
        val original = quadrants(64, 3000).encode()
        listOf(0.1f, 0.3f, 0.9f).forEach { at ->
            val item = put(original)
            runBlocking {
                lateinit var job: kotlinx.coroutines.Job
                job = launch(start = CoroutineStart.LAZY) {
                    saver.saveNow(item, edit) { if (it >= at) job.cancel() }
                }
                job.start()
                joinAll(job)
                assertTrue("cancelled at $at", job.isCancelled)
            }
            assertEquals("cancelled at $at", 0, changes.saved.size)
            assertArrayEquals(original, bytes.files[item.uri])
            assertNothingCached()
        }
    }

    @Test
    fun `files left by an earlier crash are removed`() {
        val leftover = File(folder.root, "editor/earlier/source").apply {
            parentFile!!.mkdirs()
            writeText("half a photo")
        }

        runBlocking { saver.load(put(quadrants().encode()), 1_000_000) }

        assertFalse(leftover.exists())
    }

    @Test
    fun `all eight EXIF orientations come out upright, turned and cropped as shown`() {
        val shown = quadrants()
        val crop = CropRect(0.25f, 0f, 1f, 0.75f)
        for (orientation in 1..8) {
            val source = storedAs(shown, orientation).encode()
                .withExif(folder.root, ExifInterface.TAG_ORIENTATION to "$orientation")
            // The fixture itself: Android must see the upright picture.
            val decoded = ImageDecoder.decodeBitmap(ImageDecoder.createSource(ByteBuffer.wrap(source))) { d, _, _ ->
                d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
            assertEquals("fixture $orientation", shown.width, decoded.width)
            assertNear(Color.RED, decoded.getPixel(10, 10), 20, "fixture $orientation")

            val preview = runBlocking { loaded(source) }.preview
            assertEquals("preview $orientation", shown.width to shown.height, preview.width to preview.height)
            assertNear(Color.GREEN, preview.getPixel(shown.width - 10, 10), 20, "preview $orientation")

            for (turns in 0..3) {
                val case = "orientation $orientation, $turns turns"
                var expected = shown
                repeat(turns) { expected = clockwise(expected) }
                val area = crop.toPixels(expected.width, expected.height)

                val result = save(source, EditParams(turns = turns, crop = crop)).decode()

                assertEquals(case, area.width() to area.height(), result.width to result.height)
                for (fx in listOf(0.1f, 0.9f)) for (fy in listOf(0.1f, 0.9f)) {
                    val x = (fx * (result.width - 1)).toInt()
                    val y = (fy * (result.height - 1)).toInt()
                    assertNear(expected.getPixel(area.left + x, area.top + y), result.getPixel(x, y), 24, case)
                }
                val exif = ExifInterface(ByteArrayInputStream(changes.saved.last().second))
                assertEquals(case, 1, exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, 0))
                assertEquals(case, result.width, exif.getAttributeInt(ExifInterface.TAG_PIXEL_X_DIMENSION, 0))
                assertEquals(case, result.height, exif.getAttributeInt(ExifInterface.TAG_IMAGE_LENGTH, 0))
            }
        }
    }

    private fun clockwise(source: Bitmap): Bitmap {
        val result = createBitmap(source.height, source.width)
        for (y in 0 until source.height) for (x in 0 until source.width) {
            result.setPixel(source.height - 1 - y, x, source.getPixel(x, y))
        }
        return result
    }

    private suspend fun loaded(content: ByteArray, mimeType: String = "image/jpeg"): LoadedPhoto =
        (saver.load(put(content, mimeType), 1_000_000) as LoadResult.Loaded).photo

    @Test
    fun `each adjustment gives the expected colour, and the preview matches the saved file`() {
        val colour = Color.rgb(100, 80, 60)
        val source = solid(8, 8, colour).encode(Bitmap.CompressFormat.PNG)
        listOf(
            Adjustments(brightness = 50) to Color.rgb(150, 120, 90),
            Adjustments(brightness = -50) to Color.rgb(50, 40, 30),
            Adjustments(contrast = 50) to Color.rgb(86, 56, 26),
            Adjustments(contrast = -50) to Color.rgb(114, 104, 94),
            Adjustments(colour = -50) to Color.rgb(83, 83, 83),
            Adjustments(colour = 50) to Color.rgb(117, 77, 37),
            Adjustments(warmth = 50) to Color.rgb(120, 80, 48),
            Adjustments(warmth = -50) to Color.rgb(80, 80, 72),
        ).forEach { (adjustments, expected) ->
            val saved = save(source, EditParams(adjustments = adjustments), "image/png").decode()

            assertNear(expected, saved.getPixel(3, 3), 2, "$adjustments")

            // What the screen does: the preview bitmap drawn through the same matrix.
            val preview = runBlocking { loaded(source, "image/png") }.preview
            val screen = createBitmap(preview.width, preview.height)
            val paint = Paint().apply { colorFilter = ColorMatrixColorFilter(adjustments.colorMatrix()!!) }
            Canvas(screen).drawBitmap(preview, 0f, 0f, paint)
            assertNear(screen.getPixel(3, 3), saved.getPixel(3, 3), 1, "preview for $adjustments")
        }
    }

    @Test
    fun `EXIF is carried over, but not the orientation or the old thumbnail`() {
        val tags = listOf(
            ExifInterface.TAG_DATETIME_ORIGINAL to "2021:03:04 05:06:07",
            ExifInterface.TAG_OFFSET_TIME_ORIGINAL to "+05:30",
            ExifInterface.TAG_MAKE to "Tepal",
            ExifInterface.TAG_MODEL to "Test camera",
            ExifInterface.TAG_LENS_MODEL to "24mm",
            ExifInterface.TAG_F_NUMBER to "1.8",
            ExifInterface.TAG_EXPOSURE_TIME to "0.01",
            ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY to "200",
            ExifInterface.TAG_GPS_LATITUDE to "12/1,58/1,0/1",
            ExifInterface.TAG_GPS_LATITUDE_REF to "N",
            ExifInterface.TAG_GPS_LONGITUDE to "77/1,35/1,0/1",
            ExifInterface.TAG_GPS_LONGITUDE_REF to "E",
        )
        val source = jpegWithThumbnail(quadrants().encode(), quadrants(16, 8).encode())
            .withExif(folder.root, *tags.toTypedArray(), ExifInterface.TAG_ORIENTATION to "6")
        val before = ExifInterface(ByteArrayInputStream(source))
        assertTrue("fixture needs a thumbnail", before.hasThumbnail())

        val exif = ExifInterface(ByteArrayInputStream(save(source, edit)))

        tags.forEach { (tag, _) -> assertEquals(tag, before.getAttribute(tag), exif.getAttribute(tag)) }
        assertEquals(1, exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, 0))
        assertEquals(64, exif.getAttributeInt(ExifInterface.TAG_PIXEL_X_DIMENSION, 0))
        assertEquals(96, exif.getAttributeInt(ExifInterface.TAG_PIXEL_Y_DIMENSION, 0))
        assertFalse(exif.hasThumbnail())
        assertTrue("location asked for", true in bytes.askedForOriginal)
    }

    @Test
    fun `without the location permission the person is told, and a refused original still saves`() {
        val source = quadrants().encode()
        val photo = runBlocking { loaded(source) }
        assertFalse(saver.plan(photo, edit).losesLocation)

        changes.keepsLocation = false
        assertTrue(saver.plan(photo, edit).losesLocation)

        changes.keepsLocation = true
        bytes.refuseOriginal = true
        save(source, edit)
    }

    @Test
    fun `transparency survives in PNG and WebP sources, which are saved as PNG`() {
        val source = createBitmap(4, 1).apply {
            setPixel(0, 0, Color.TRANSPARENT)
            setPixel(1, 0, Color.argb(128, 200, 100, 0))
            setPixel(2, 0, Color.RED)
            setPixel(3, 0, Color.RED)
        }
        @Suppress("DEPRECATION")
        val cases = listOf("image/png" to Bitmap.CompressFormat.PNG, "image/webp" to Bitmap.CompressFormat.WEBP_LOSSLESS)
        cases.forEach { (type, format) ->
            val result = save(source.encode(format), edit, type).decode()

            assertEquals(type, "image/png", changes.saved.last().first.mimeType)
            assertEquals(type, 0, Color.alpha(result.getPixel(0, 0)))
            assertEquals(type, 128, Color.alpha(result.getPixel(1, 0)))
            assertEquals(type, 255, Color.alpha(result.getPixel(2, 0)))
        }
    }

    @Test
    fun `JPEG sources and opaque WebP sources are saved as JPEG`() {
        save(quadrants().encode(), edit)
        assertEquals("image/jpeg", changes.saved.last().first.mimeType)
        assertEquals("jpg", changes.saved.last().first.extension)

        save(quadrants().encode(Bitmap.CompressFormat.WEBP_LOSSY), edit, "image/webp")
        assertEquals("image/jpeg", changes.saved.last().first.mimeType)
    }

    @Test
    fun `a BMP, which carries no EXIF, is saved as JPEG`() {
        // A 2 x 2, 24 bit bitmap: two headers, then two rows of two red pixels padded to four bytes.
        val bmp = ByteBuffer.allocate(70).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("BM".toByteArray()).putInt(70).putInt(0).putInt(54)
            putInt(40).putInt(2).putInt(2).putShort(1).putShort(24).putInt(0).putInt(16)
            putInt(2835).putInt(2835).putInt(0).putInt(0)
            repeat(2) { put(byteArrayOf(0, 0, -1, 0, 0, -1, 0, 0)) }
        }.array()

        val result = save(bmp, edit, "image/bmp").decode()

        assertEquals("image/jpeg", changes.saved.last().first.mimeType)
        assertEquals(2 to 2, result.width to result.height)
        assertNear(Color.RED, result.getPixel(0, 0), 40)
    }

    @Test
    fun `animated and unknown pictures are unsupported, damaged ones unreadable`() {
        val gif = "GIF89a".toByteArray() + byteArrayOf(1, 0, 1, 0, 0x80.toByte(), 0, 0, 0, 0, 0, -1, -1, -1) +
            byteArrayOf(0x2C, 0, 0, 0, 0, 1, 0, 1, 0, 0, 2, 2, 0x44, 1, 0, 0x3B)

        assertEquals(LoadResult.Unsupported, runBlocking { saver.load(put(gif, "image/gif"), 1_000_000) })
        assertEquals(LoadResult.Unreadable, runBlocking { saver.load(put(ByteArray(40), "image/jpeg"), 1_000_000) })
        assertEquals(LoadResult.Unreadable, runBlocking { saver.load(item(id = 9), 1_000_000) })
    }

    /** Each row has its own grey, so a strip drawn in the wrong place shows up. */
    private fun rows(width: Int, height: Int): Bitmap {
        val bitmap = createBitmap(width, height)
        val canvas = Canvas(bitmap)
        val paint = Paint()
        for (y in 0 until height) {
            paint.color = grey(y)
            canvas.drawRect(0f, y.toFloat(), width.toFloat(), y + 1f, paint)
        }
        return bitmap
    }

    private fun grey(row: Int) = (row / 12).coerceAtMost(255).let { Color.rgb(it, it, it) }

    @Test
    fun `a tall picture is assembled from strips without gaps, shifts or seams`() {
        val source = rows(64, 3000).encode(Bitmap.CompressFormat.PNG)

        val result = save(source, EditParams(crop = CropRect(0f, 0.1f, 1f, 1f)), "image/png").decode()

        assertEquals(64 to 2700, result.width to result.height)
        for (y in 0 until result.height) assertNear(grey(y + 300), result.getPixel(32, y), 0, "row $y")
    }

    @Test
    fun `a photo too large for memory is saved smaller, and the person is told first`() {
        maxPixels = 48_000
        val source = rows(64, 3000).encode(Bitmap.CompressFormat.PNG)
        val photo = runBlocking { loaded(source, "image/png") }

        val told = saver.plan(photo, edit).size
        val result = save(source, EditParams(), "image/png").decode()

        assertTrue(told.reduced)
        assertEquals(32 to 1500, told.width to told.height)
        assertEquals(32 to 1500, result.width to result.height)
        for (y in 0 until result.height) assertNear(grey(y * 2), result.getPixel(16, y), 2, "row $y")
    }

    @Test
    fun `memory that shrinks after the person was asked does not shrink the copy`() {
        val source = rows(64, 3000).encode(Bitmap.CompressFormat.PNG)
        val item = put(source, "image/png")
        val plan = saver.plan(runBlocking { loaded(source, "image/png") }, edit)
        maxPixels = 48_000

        runBlocking { saver.save(item, edit, plan) {} }

        val result = changes.saved.single().second.decode()
        assertEquals(64 to 3000, result.width to result.height)
    }

    @Test
    fun `a photo that fits is saved at full size with no notice`() {
        val photo = runBlocking { loaded(quadrants(200, 100).encode()) }

        assertFalse(saver.plan(photo, edit).needsTelling)
    }

    @Test
    fun `a tiny picture can be cropped to a single pixel`() {
        val result = save(
            solid(20, 20, Color.RED).encode(Bitmap.CompressFormat.PNG),
            EditParams(crop = CropRect(0.5f, 0.5f, 0.501f, 0.501f)),
            "image/png",
        ).decode()

        assertEquals(1 to 1, result.width to result.height)
    }

    /** Plans and saves in one go, as the screen does when there is nothing to tell. */
    private suspend fun EditSaver.saveNow(
        item: MediaItem,
        params: EditParams,
        onProgress: (Float) -> Unit = {},
    ): SaveOutcome {
        val source = ByteSource { bytes.files[item.uri]?.inputStream() ?: throw FileNotFoundException() }
        val size = try {
            outputSize(SourceImage.read(source), params, maxPixels)
        } catch (_: IOException) {
            // Saving will report what is wrong with it.
            OutputSize(1, 1, true)
        }
        return save(item, params, SavePlan(size, false), onProgress)
    }
}

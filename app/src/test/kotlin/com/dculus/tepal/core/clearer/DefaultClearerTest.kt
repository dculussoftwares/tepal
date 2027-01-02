package com.dculus.tepal.core.clearer

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import androidx.core.graphics.createBitmap
import androidx.exifinterface.media.ExifInterface
import com.dculus.tepal.core.clearer.OpenedPhoto.Why
import com.dculus.tepal.core.faces.FaceBox
import com.dculus.tepal.core.faces.FaceFinder
import com.dculus.tepal.core.media.FailureReason
import com.dculus.tepal.feature.editor.FakeBytes
import com.dculus.tepal.feature.editor.FakeChanges
import com.dculus.tepal.feature.editor.encode
import com.dculus.tepal.feature.editor.item
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.util.Base64
import java.util.concurrent.Executors
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DefaultClearerTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val threads = Executors.newFixedThreadPool(2)
    private val bytes = FakeBytes()
    private val changes = FakeChanges()
    private var finder: () -> FaceFinder = { Finder(emptyList()) }
    private var maxPixels = 50_000_000L
    private var hot = 0

    private val clearer by lazy {
        DefaultClearer(
            folder.root, bytes::open, changes,
            Enlarger(FakeModel::open, 2, threads.asCoroutineDispatcher(), System::currentTimeMillis),
            { finder() },
            { onRest -> if (hot > 0) { hot--; onRest() } },
            { maxPixels }, Dispatchers.Unconfined,
        )
    }

    private class Finder(val found: List<FaceBox>) : FaceFinder {
        override fun find(picture: Bitmap) = found
        override fun close() = Unit
    }

    @Before
    fun reset() = FakeModel.reset()

    @After
    fun stop() = threads.shutdown()

    private fun put(content: ByteArray, mimeType: String = "image/jpeg") =
        item(mimeType = mimeType).also { bytes.files[it.uri] = content }

    private fun open(content: ByteArray, mimeType: String = "image/jpeg") =
        runBlocking { clearer.open(put(content, mimeType), 1_000_000) }

    private fun ready(content: ByteArray, mimeType: String = "image/jpeg") =
        (open(content, mimeType) as OpenedPhoto.Ready).photo

    private fun cachedFiles() = File(folder.root, "clearer").walk().filter { it.isFile }.toList()

    private fun withExif(content: ByteArray, vararg tags: Pair<String, String>): ByteArray {
        val file = folder.newFile().apply { writeBytes(content) }
        ExifInterface(file).apply {
            tags.forEach { setAttribute(it.first, it.second) }
            saveAttributes()
        }
        return file.readBytes()
    }

    @Test
    fun `the copy is twice as large, says when and where, and the original is untouched`() {
        val original = withExif(
            scene(300, 200).encode(),
            ExifInterface.TAG_DATETIME_ORIGINAL to "2019:05:04 03:02:01",
            ExifInterface.TAG_GPS_LATITUDE to "10/1,5/1,0/1",
            ExifInterface.TAG_GPS_LATITUDE_REF to "N",
            ExifInterface.TAG_GPS_LONGITUDE to "77/1,3/1,0/1",
            ExifInterface.TAG_GPS_LONGITUDE_REF to "E",
            ExifInterface.TAG_SOFTWARE to "Camera 1.0",
            ExifInterface.TAG_ORIENTATION to "6",
        )
        val photo = ready(original)
        assertEquals("shown upright", 200 to 300, photo.width to photo.height)
        val parts = ArrayList<ClearerProgress>()

        val result = runBlocking { clearer.saveCopy(item(), photo) { parts += it } }

        assertTrue("$result", result is ClearerResult.Saved)
        assertArrayEquals(original, bytes.files[item().uri])
        val (format, copy) = changes.saved.single()
        assertEquals("image/jpeg", format.mimeType)
        val exif = ExifInterface(ByteArrayInputStream(copy))
        assertEquals("2019:05:04 03:02:01", exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL))
        assertEquals("Camera 1.0", exif.getAttribute(ExifInterface.TAG_SOFTWARE))
        assertNotNull(exif.latLong)
        assertEquals(1, exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, 0))
        assertEquals(400 to 600, exif.getAttributeInt(ExifInterface.TAG_PIXEL_X_DIMENSION, 0) to exif.getAttributeInt(ExifInterface.TAG_PIXEL_Y_DIMENSION, 0))
        val made = BitmapFactory.decodeByteArray(copy, 0, copy.size)
        assertEquals(400 to 600, made.width to made.height)
        assertTrue(parts.zipWithNext().all { (a, b) -> b.part >= a.part } && parts.last().part == 1f)
        assertEquals(emptyList<File>(), cachedFiles())
    }

    @Test
    fun `a PNG stays one, and one that is solid but could be see-through is taken`() {
        val solid = scene(60, 40).copy(Bitmap.Config.ARGB_8888, true).apply { setHasAlpha(true) }
        val content = solid.encode(Bitmap.CompressFormat.PNG)
        val photo = ready(content, "image/png")
        runBlocking { clearer.saveCopy(item(mimeType = "image/png"), photo) {} }
        assertEquals("image/png", changes.saved.single().first.mimeType)
    }

    @Test
    fun `what cannot be done well is refused with the reason`() {
        val hole = createBitmap(40, 40).apply { eraseColor(Color.RED); setPixel(20, 20, Color.TRANSPARENT) }
        assertEquals(OpenedPhoto.Refused(Why.SeeThrough), open(hole.encode(Bitmap.CompressFormat.PNG), "image/png"))
        val gif = Base64.getDecoder().decode("R0lGODlhAQABAIAAAAAAAP///yH5BAEAAAAALAAAAAABAAEAAAIBRAA7")
        assertEquals(OpenedPhoto.Refused(Why.Kind), open(gif, "image/gif"))
        assertEquals(OpenedPhoto.Refused(Why.Unreadable), open("not a picture".toByteArray()))
        assertEquals(OpenedPhoto.Refused(Why.Gone), runBlocking { clearer.open(item(id = 9), 1000) })
    }

    @Test
    fun `a large photo is shown smaller and called large`() {
        val photo = ready(scene(2000, 1200).encode())
        assertTrue(photo.isLarge)
        assertEquals(2000 to 1200, photo.width to photo.height)
        assertTrue(photo.picture.width.toLong() * photo.picture.height <= 1_000_000)
        assertFalse(ready(scene(1600, 1200).encode()).isLarge)
    }

    @Test
    fun `failures are told apart, leave the original alone and nothing behind`() {
        val original = scene(64, 48).encode()
        val photo = ready(original)
        listOf(
            { changes.failWith = FailureReason.NoSpace } to ClearerError.NoSpace,
            { changes.failWith = FailureReason.SourceMissing } to ClearerError.Gone,
            { changes.failWith = FailureReason.CouldNotWrite } to ClearerError.Failed,
            { changes.throwWhileWriting = IOException("write failed: ENOSPC") } to ClearerError.NoSpace,
            { changes.throwWhileWriting = OutOfMemoryError() } to ClearerError.NoMemory,
            { maxPixels = 1000 } to ClearerError.NoMemory,
        ).forEach { (arrange, expected) ->
            changes.failWith = null
            changes.throwWhileWriting = null
            maxPixels = 50_000_000
            arrange()
            assertEquals(ClearerResult.Failed(expected), runBlocking { clearer.saveCopy(item(), photo) {} })
            assertArrayEquals(original, bytes.files[item().uri])
            assertEquals(emptyList<File>(), cachedFiles())
        }
        assertEquals(0, changes.saved.size)
    }

    @Test
    fun `a photo that vanished or changed since it was opened is not saved`() {
        val photo = ready(scene(64, 48).encode())
        put(scene(80, 48).encode())
        assertEquals(ClearerResult.Failed(ClearerError.Changed), runBlocking { clearer.saveCopy(item(), photo) {} })
        bytes.files.clear()
        assertEquals(ClearerResult.Failed(ClearerError.Gone), runBlocking { clearer.saveCopy(item(), photo) {} })
        assertEquals(0, changes.saved.size)
    }

    @Test
    fun `cancelling at any point saves nothing and leaves nothing`() {
        val original = scene(900, 500).encode()
        val photo = ready(original)
        listOf(0f, 0.3f, 0.95f).forEach { at ->
            runBlocking {
                lateinit var job: Job
                job = launch(start = CoroutineStart.LAZY) {
                    clearer.saveCopy(item(), photo) { if (it.part >= at) job.cancel() }
                }
                job.start()
                job.join()
                assertTrue("$at", job.isCancelled)
            }
            assertEquals("$at", 0, changes.saved.size)
            assertArrayEquals(original, bytes.files[item().uri])
            assertEquals(emptyList<File>(), cachedFiles())
            assertEquals(FakeModel.opened.get(), FakeModel.closed.get())
        }
    }

    @Test
    fun `a hot phone rests, and says so`() {
        val photo = ready(scene(640, 300).encode())
        hot = 1
        val parts = ArrayList<ClearerProgress>()
        runBlocking { clearer.saveCopy(item(), photo) { parts += it } }
        assertTrue(parts.any { it.isResting } && !parts.last().isResting)
    }

    @Test
    fun `the preview shows the same place before and after, and how long all of it takes`() {
        val photo = ready(scene(900, 700).encode())
        val preview = runBlocking { clearer.preview(photo, 0.9f, 0.5f, 0.8f) }!!
        assertEquals(CORE to 260, preview.area.width() to preview.area.height())
        assertEquals(900, preview.area.right)
        assertEquals(preview.before.width * 2, preview.after.width)
        assertEquals(preview.before.height * 2, preview.after.height)
        assertTrue(preview.wholeMillis >= 0)

        val tiny = ready(scene(50, 30).encode())
        assertEquals(50 to 30, runBlocking { clearer.preview(tiny, 0f, 1f, 1f) }!!.area.let { it.width() to it.height() })
    }

    @Test
    fun `without a working finder it still works, gently`() {
        finder = { throw IllegalStateException("no finder on this phone") }
        val photo = ready(scene(64, 48).encode())
        assertNotNull(runBlocking { clearer.preview(photo, 0.5f, 0.5f, 1f) })
        assertEquals(null, photo.faces!!.areas)
    }

    @Test
    fun `where Android hides the place, that is known before saving`() {
        changes.keepsLocation = false
        assertTrue(ready(scene(64, 48).encode()).losesPlace)
        assertFalse(ready(scene(64, 48).encode(Bitmap.CompressFormat.PNG), "image/png").losesPlace)
    }

    @Test
    fun `files left by an earlier crash are removed`() {
        val left = File(folder.root, "clearer/earlier/source").apply { parentFile!!.mkdirs(); writeText("half") }
        open(scene(20, 20).encode())
        assertFalse(left.exists())
    }
}

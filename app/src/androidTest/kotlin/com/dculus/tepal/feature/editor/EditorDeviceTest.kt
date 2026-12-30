package com.dculus.tepal.feature.editor

import android.Manifest
import android.app.ActivityManager
import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorSpace
import android.graphics.Gainmap
import android.graphics.Paint
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.provider.MediaStore.MediaColumns
import androidx.exifinterface.media.ExifInterface
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import com.dculus.tepal.R
import com.dculus.tepal.core.data.TepalDatabase
import com.dculus.tepal.core.media.AlbumKey
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.media.changes.AndroidMediaGateway
import com.dculus.tepal.core.media.changes.DefaultMediaChanges
import com.dculus.tepal.feature.editor.edit.Adjustments
import com.dculus.tepal.feature.editor.edit.CropRect
import com.dculus.tepal.feature.editor.edit.EditParams
import com.dculus.tepal.feature.editor.edit.EditSaver
import com.dculus.tepal.feature.editor.edit.Filter
import com.dculus.tepal.feature.editor.edit.ItemBytes
import com.dculus.tepal.feature.editor.edit.LoadResult
import com.dculus.tepal.feature.editor.edit.SaveOutcome
import com.dculus.tepal.feature.editor.edit.SavePlan
import com.dculus.tepal.feature.editor.edit.TextColour
import com.dculus.tepal.feature.editor.edit.TextItem
import com.dculus.tepal.feature.editor.edit.TextPainter
import com.dculus.tepal.feature.editor.edit.maxOutputPixels
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileNotFoundException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

private const val VOLUME = MediaStore.VOLUME_EXTERNAL_PRIMARY
private const val PREFIX = "TepalEditTest-"

/**
 * Saving edits with the real decoders, encoders and MediaStore, using only files made here.
 *
 * What this cannot show: the files belong to the app, so Android does not hide their location from it; and no real
 * camera's HEIC, Ultra HDR or wide colour files are used.
 */
@RunWith(AndroidJUnit4::class)
class EditorDeviceTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val resolver: ContentResolver = context.contentResolver
    private val database = Room.inMemoryDatabaseBuilder(context, TepalDatabase::class.java).build()
    private val changes = DefaultMediaChanges(
        AndroidMediaGateway(context), database.journal(), CoroutineScope(SupervisorJob() + Dispatchers.IO),
        Dispatchers.IO, System::currentTimeMillis,
    )
    private val memory = context.getSystemService(ActivityManager::class.java)
    private val pixels = {
        val info = ActivityManager.MemoryInfo().also(memory::getMemoryInfo)
        maxOutputPixels(info.availMem, info.threshold, info.totalMem)
    }
    private val cache = File(context.cacheDir, "editor-test")
    private val saver = EditSaver(
        cache,
        ItemBytes { uri, original ->
            resolver.openInputStream(if (original) MediaStore.setRequireOriginal(uri) else uri)
                ?: throw FileNotFoundException()
        },
        changes, pixels, Dispatchers.IO, TextPainter(context.resources.getFont(R.font.jakarta_bold)),
    )
    private val run = System.nanoTime().toString()
    private val folder = "Pictures/$PREFIX$run/"

    @Before
    fun allowLocation() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            InstrumentationRegistry.getInstrumentation().uiAutomation
                .adoptShellPermissionIdentity(Manifest.permission.ACCESS_MEDIA_LOCATION)
        }
    }

    @After
    fun removeOurOwnTestFiles() {
        InstrumentationRegistry.getInstrumentation().uiAutomation.dropShellPermissionIdentity()
        ours().forEach { resolver.delete(it, everything()) }
        cache.deleteRecursively()
        database.close()
    }

    private fun everything() = Bundle().apply {
        putInt(MediaStore.QUERY_ARG_MATCH_PENDING, MediaStore.MATCH_INCLUDE)
        putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_INCLUDE)
    }

    private fun ours(): List<Uri> {
        val files = MediaStore.Files.getContentUri(VOLUME)
        val arguments = everything().apply {
            putString(ContentResolver.QUERY_ARG_SQL_SELECTION, "${MediaColumns.RELATIVE_PATH} = ?")
            putStringArray(ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, arrayOf(folder))
        }
        return resolver.query(files, arrayOf(MediaColumns._ID), arguments, null)!!.use {
            buildList { while (it.moveToNext()) add(ContentUris.withAppendedId(files, it.getLong(0))) }
        }
    }

    private fun create(name: String, mimeType: String, content: ByteArray): MediaItem {
        val values = ContentValues().apply {
            put(MediaColumns.DISPLAY_NAME, name)
            put(MediaColumns.MIME_TYPE, mimeType)
            put(MediaColumns.RELATIVE_PATH, folder)
        }
        val uri = resolver.insert(MediaStore.Images.Media.getContentUri(VOLUME), values)!!
        resolver.openOutputStream(uri)!!.use { it.write(content) }
        return MediaItem(
            id = ContentUris.parseId(uri), uri = uri, isVideo = false, name = name, mimeType = mimeType,
            album = AlbumKey(VOLUME, folder), albumName = "test", takenAtMillis = 1_600_000_000_000,
            modifiedAtSeconds = 0, sizeBytes = content.size.toLong(), width = 0, height = 0, durationMillis = 0,
            isFavourite = false,
        )
    }

    private fun read(uri: Uri) = resolver.openInputStream(uri)!!.use { it.readBytes() }

    private fun hash(uri: Uri) = MessageDigest.getInstance("SHA-256").digest(read(uri))

    private suspend fun plan(item: MediaItem, params: EditParams): SavePlan =
        saver.plan((saver.load(item, 1_000_000) as LoadResult.Loaded).photo, params)

    /** Saves and checks that the original did not change by a byte and nothing stayed in the cache. */
    private fun save(item: MediaItem, params: EditParams): Uri {
        val before = hash(item.uri)
        val outcome = runBlocking { saver.save(item, params, plan(item, params)) {} }
        assertTrue("$outcome", outcome is SaveOutcome.Saved)
        assertArrayEquals(before, hash(item.uri))
        assertNothingCached()
        return (outcome as SaveOutcome.Saved).uri
    }

    private fun assertNothingCached() =
        assertEquals(emptyList<File>(), cache.walk().filter { it.isFile }.toList())

    private fun Bitmap.encode(format: Bitmap.CompressFormat = Bitmap.CompressFormat.JPEG): ByteArray =
        ByteArrayOutputStream().also { compress(format, 100, it) }.toByteArray()

    private fun decode(uri: Uri): Bitmap = read(uri).let { BitmapFactory.decodeByteArray(it, 0, it.size) }

    private fun quadrants(width: Int = 96, height: Int = 64, space: ColorSpace? = null): Bitmap {
        val bitmap = Bitmap.createBitmap(
            width, height, Bitmap.Config.ARGB_8888, true, space ?: ColorSpace.get(ColorSpace.Named.SRGB),
        )
        val canvas = Canvas(bitmap)
        listOf(Color.RED, Color.GREEN, Color.BLUE, Color.YELLOW).forEachIndexed { index, color ->
            val x = (index % 2) * width / 2f
            val y = (index / 2) * height / 2f
            canvas.drawRect(x, y, x + width / 2f, y + height / 2f, Paint().apply { this.color = color })
        }
        return bitmap
    }

    private fun assertNear(expected: Int, actual: Int, tolerance: Int = 24, message: String = "") {
        val off = listOf(Color::red, Color::green, Color::blue).maxOf { abs(it(expected) - it(actual)) }
        assertTrue("$message ${Integer.toHexString(expected)} ${Integer.toHexString(actual)}", off <= tolerance)
    }

    private fun withExif(content: ByteArray, vararg tags: Pair<String, String>): ByteArray {
        val file = File.createTempFile("exif", ".jpg", context.cacheDir)
        file.writeBytes(content)
        ExifInterface(file).apply {
            tags.forEach { (tag, value) -> setAttribute(tag, value) }
            saveAttributes()
        }
        return file.readBytes().also { file.delete() }
    }

    @Test
    fun theCopyIsPublishedBesideTheOriginalWithItsDetails() {
        val source = withExif(
            quadrants().encode(),
            ExifInterface.TAG_ORIENTATION to "6",
            ExifInterface.TAG_DATETIME_ORIGINAL to "2021:03:04 05:06:07",
            ExifInterface.TAG_OFFSET_TIME_ORIGINAL to "+05:30",
            ExifInterface.TAG_MODEL to "Test camera",
            ExifInterface.TAG_GPS_LATITUDE to "12/1,58/1,0/1",
            ExifInterface.TAG_GPS_LATITUDE_REF to "N",
            ExifInterface.TAG_GPS_LONGITUDE to "77/1,35/1,0/1",
            ExifInterface.TAG_GPS_LONGITUDE_REF to "E",
        )
        val item = create("IMG_1.jpg", "image/jpeg", source)

        val copy = save(item, EditParams(adjustments = Adjustments(brightness = 5)))

        resolver.query(
            copy, arrayOf(MediaColumns.DISPLAY_NAME, MediaColumns.RELATIVE_PATH, MediaColumns.IS_PENDING,
                MediaColumns.WIDTH, MediaColumns.HEIGHT), null, null,
        )!!.use {
            assertTrue(it.moveToFirst())
            assertEquals("IMG_1_edited.jpg", it.getString(0))
            assertEquals(folder, it.getString(1))
            assertEquals(0, it.getInt(2))
            assertEquals(64, it.getInt(3))
            assertEquals(96, it.getInt(4))
        }
        val exif = resolver.openInputStream(MediaStore.setRequireOriginal(copy))!!.use { ExifInterface(it) }
        assertEquals("2021:03:04 05:06:07", exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL))
        assertEquals("+05:30", exif.getAttribute(ExifInterface.TAG_OFFSET_TIME_ORIGINAL))
        assertEquals("Test camera", exif.getAttribute(ExifInterface.TAG_MODEL))
        assertEquals(1, exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, 0))
        assertEquals(12.9666, exif.latLong!![0], 0.001)
        assertEquals(77.5833, exif.latLong!![1], 0.001)
        assertFalse(exif.hasThumbnail())
    }

    @Test
    fun everyExifOrientationSavesAsItWasPreviewed() {
        for (orientation in 1..8) {
            val source = withExif(quadrants().encode(), ExifInterface.TAG_ORIENTATION to "$orientation")
            val item = create("IMG_o$orientation.jpg", "image/jpeg", source)
            val preview = (runBlocking { saver.load(item, 1_000_000) } as LoadResult.Loaded).photo.preview
            val crop = CropRect(0.25f, 0f, 1f, 0.75f)

            val saved = decode(save(item, EditParams(crop = crop)))

            // The preview is what Android's own viewers show: the saved copy is that, cropped.
            val area = crop.toPixels(preview.width, preview.height)
            assertEquals("$orientation", area.width() to area.height(), saved.width to saved.height)
            for (fx in listOf(0.1f, 0.9f)) for (fy in listOf(0.1f, 0.9f)) {
                val x = (fx * (saved.width - 1)).toInt()
                val y = (fy * (saved.height - 1)).toInt()
                assertNear(preview.getPixel(area.left + x, area.top + y), saved.getPixel(x, y), message = "$orientation")
            }
        }
    }

    @Test
    fun wideColourPhotosKeepTheirColourSpaceAndColours() {
        val wide = ColorSpace.get(ColorSpace.Named.DISPLAY_P3)
        val source = quadrants(space = wide)
        val item = create("IMG_p3.jpg", "image/jpeg", source.encode())
        val original = decode(item.uri)
        assertEquals("fixture", wide, original.colorSpace)

        val saved = decode(save(item, EditParams(turns = 2)))

        assertEquals(wide, saved.colorSpace)
        assertNear(original.getPixel(10, 10), saved.getPixel(85, 53), 6)
        assertEquals(original.getColor(10, 10).red(), saved.getColor(85, 53).red(), 0.03f)
    }

    @Test
    fun transparencyIsKeptAsPng() {
        val source = quadrants().apply { eraseColor(Color.TRANSPARENT) }
        source.setPixel(0, 0, Color.argb(128, 255, 0, 0))
        val item = create("cutout.png", "image/png", source.encode(Bitmap.CompressFormat.PNG))

        val saved = decode(save(item, EditParams(adjustments = Adjustments(contrast = 20))))

        assertEquals(128, Color.alpha(saved.getPixel(0, 0)))
        assertEquals(0, Color.alpha(saved.getPixel(50, 30)))
    }

    @Test
    fun webpAndBmpPhotosOpenAndSave() {
        @Suppress("DEPRECATION") // The newer lossy and lossless names need no particular behaviour here.
        val webp = quadrants().encode(Bitmap.CompressFormat.WEBP)
        val bmp = ByteBuffer.allocate(70).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("BM".toByteArray()).putInt(70).putInt(0).putInt(54)
            putInt(40).putInt(2).putInt(2).putShort(1).putShort(24).putInt(0).putInt(16)
            putInt(2835).putInt(2835).putInt(0).putInt(0)
            repeat(2) { put(byteArrayOf(0, 0, -1, 0, 0, -1, 0, 0)) }
        }.array()
        for ((type, content) in listOf("image/webp" to webp, "image/bmp" to bmp)) {
            val item = create("picture.${type.substringAfter('/')}", type, content)
            assertTrue(type, runBlocking { saver.load(item, 1_000_000) } is LoadResult.Loaded)

            val saved = decode(save(item, EditParams(turns = 1)))

            assertNear(if (type == "image/bmp") Color.RED else Color.BLUE, saved.getPixel(0, 0), 40, type)
        }
    }

    @Test
    fun heifPhotosAreSavedAsJpeg() {
        val heic = InstrumentationRegistry.getInstrumentation().context.assets
            .open("editor_quadrants.heic").use { it.readBytes() }
        val item = create("IMG_h.heic", "image/heic", heic)

        val saved = save(item, EditParams(turns = 1))

        assertEquals("image/jpeg", resolver.getType(saved))
        val picture = decode(saved)
        assertEquals(64 to 96, picture.width to picture.height)
        assertNear(Color.BLUE, picture.getPixel(10, 10), 40)
        assertNear(Color.RED, picture.getPixel(54, 10), 40)
    }

    @Test
    fun fiftyMegapixelsSaveAtFullSizeWhenMemoryAllows() = saveLarge(8660, 5774)

    @Test
    fun overAHundredMegapixelsSaveWithoutRunningOutOfMemory() = saveLarge(12240, 9180)

    private fun saveLarge(width: Int, height: Int) {
        val content = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).let { bitmap ->
            bitmap.eraseColor(Color.rgb(40, 120, 80))
            bitmap.encode().also { bitmap.recycle() }
        }
        val item = create("large.jpg", "image/jpeg", content)
        val params = EditParams(turns = 1, adjustments = Adjustments(warmth = 10))
        val photo = (runBlocking { saver.load(item, 2_000_000) } as LoadResult.Loaded).photo
        assertTrue(photo.preview.width * photo.preview.height <= 2_000_000)
        val told = saver.plan(photo, params)

        val outcome = runBlocking { saver.save(item, params, told) {} }
        assertTrue("$outcome", outcome is SaveOutcome.Saved)
        assertNothingCached()
        val saved = (outcome as SaveOutcome.Saved).uri

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(saved)!!.use { BitmapFactory.decodeStream(it, null, bounds) }
        val expected = told.size.width to told.size.height
        if (!told.size.reduced) assertEquals(height to width, expected)
        android.util.Log.i("EditorDeviceTest", "$width x $height saved as ${bounds.outWidth} x ${bounds.outHeight}")
        assertEquals(expected, bounds.outWidth to bounds.outHeight)
    }

    @Test
    fun aFilterAndTextAreSavedOntoTheCopyAndTheOriginalIsUntouched() {
        // Tall enough to be assembled from several strips, with words lying over a join.
        val content = Bitmap.createBitmap(1200, 3000, Bitmap.Config.ARGB_8888).let { bitmap ->
            bitmap.eraseColor(Color.rgb(200, 120, 60))
            bitmap.encode().also { bitmap.recycle() }
        }
        val item = create("IMG_t.jpg", "image/jpeg", content)
        val params = EditParams(
            filter = Filter.Mono,
            texts = listOf(
                TextItem(1, "████", 0.5f, 832f / 3000, 0.3f, colour = TextColour.Red),
                TextItem(2, "வணக்கம் 👋 مرحبا", 0.5f, 0.7f, 0.1f, 15f, background = true),
            ),
        )

        // save() compares the original's bytes before and after.
        val saved = decode(save(item, params))

        assertArrayEquals(content, read(item.uri))
        assertEquals(1200 to 3000, saved.width to saved.height)
        val plain = saved.getPixel(20, 20)
        assertTrue("filtered", abs(Color.red(plain) - Color.blue(plain)) <= 4)
        for (y in 790..880 step 5) assertNear(TextColour.Red.argb, saved.getPixel(600, y), message = "row $y")
    }

    @Test
    fun cancellingLeavesNoFileAndNoCache() {
        val item = create("IMG_c.jpg", "image/jpeg", quadrants(3000, 2000).encode())
        val plan = runBlocking { plan(item, EditParams(turns = 1)) }
        for (at in listOf(0.1f, 0.4f, 0.9f)) {
            runBlocking {
                lateinit var job: kotlinx.coroutines.Job
                job = launch(Dispatchers.Default, CoroutineStart.LAZY) {
                    saver.save(item, EditParams(turns = 1), plan) { if (it >= at) job.cancel() }
                }
                job.start()
                joinAll(job)
                assertTrue(job.isCancelled)
            }
            assertEquals("cancelled at $at", listOf(item.id), ours().map(ContentUris::parseId))
            assertNothingCached()
        }
    }

    @Test
    @SdkSuppress(minSdkVersion = 34)
    fun anUltraHdrGainMapFollowsCropAndTurnButNotColourChanges() {
        assumeTrue(Build.VERSION.SDK_INT >= 34)
        val base = quadrants()
        val map = Bitmap.createBitmap(48, 32, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.GRAY) }
        Canvas(map).drawRect(0f, 0f, 24f, 16f, Paint().apply { color = Color.WHITE })
        base.gainmap = Gainmap(map).apply { setRatioMax(4f, 4f, 4f) }
        val content = withExif(base.encode(), ExifInterface.TAG_MODEL to "HDR camera")
        val item = create("IMG_hdr.jpg", "image/jpeg", content)
        assertTrue("fixture", decode(item.uri).hasGainmap())

        val turned = decode(save(item, EditParams(turns = 1)))
        val recoloured = decode(save(item, EditParams(adjustments = Adjustments(brightness = 10))))

        assertTrue(turned.hasGainmap())
        val gain = turned.gainmap!!.gainmapContents
        assertTrue("turned with the picture", gain.height > gain.width)
        // The bright corner was top left and is now top right.
        assertTrue(Color.red(gain.getPixel(gain.width - 3, 3)) > 220)
        assertTrue(Color.red(gain.getPixel(3, 3)) < 180)
        assertEquals(4f, turned.gainmap!!.ratioMax[0], 0.05f)
        assertFalse(recoloured.hasGainmap())
    }
}

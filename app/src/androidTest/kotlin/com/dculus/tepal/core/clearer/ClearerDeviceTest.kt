package com.dculus.tepal.core.clearer

import android.Manifest
import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorSpace
import android.graphics.Gainmap
import android.graphics.ImageDecoder
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Shader
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Debug
import android.os.SystemClock
import android.provider.MediaStore
import android.provider.MediaStore.MediaColumns
import androidx.exifinterface.media.ExifInterface
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import com.dculus.tepal.core.data.TepalDatabase
import com.dculus.tepal.core.media.AlbumKey
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.media.changes.AndroidMediaGateway
import com.dculus.tepal.core.media.changes.DefaultMediaChanges
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

private const val VOLUME = MediaStore.VOLUME_EXTERNAL_PRIMARY

/**
 * Making photos clearer with the real model, face finder, decoders and MediaStore, using only files made here. Times and
 * memory go to the test's output; they are not checked, because they say little about other devices.
 */
@RunWith(AndroidJUnit4::class)
class ClearerDeviceTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val resolver: ContentResolver = context.contentResolver
    private val database = Room.inMemoryDatabaseBuilder(context, TepalDatabase::class.java).build()
    private val clearer = ClearerModule.clearerOn(
        context,
        DefaultMediaChanges(
            AndroidMediaGateway(context), database.journal(), CoroutineScope(SupervisorJob() + Dispatchers.IO),
            Dispatchers.IO, System::currentTimeMillis,
        ),
    )
    private val folder = "Pictures/TepalClearerTest-${System.nanoTime()}/"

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
        ours().forEach { resolver.delete(it, null, null) }
        database.close()
    }

    private fun ours(): List<Uri> {
        val images = MediaStore.Images.Media.getContentUri(VOLUME)
        val query = Bundle().apply {
            putString(ContentResolver.QUERY_ARG_SQL_SELECTION, "${MediaColumns.RELATIVE_PATH} = ?")
            putStringArray(ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, arrayOf(folder))
            putInt(MediaStore.QUERY_ARG_MATCH_PENDING, MediaStore.MATCH_INCLUDE)
        }
        return resolver.query(images, arrayOf(MediaColumns._ID), query, null)!!.use {
            buildList { while (it.moveToNext()) add(ContentUris.withAppendedId(images, it.getLong(0))) }
        }
    }

    private fun create(content: ByteArray, mimeType: String = "image/jpeg"): MediaItem {
        val values = ContentValues().apply {
            put(MediaColumns.DISPLAY_NAME, "small.${mimeType.substringAfter('/')}")
            put(MediaColumns.MIME_TYPE, mimeType)
            put(MediaColumns.RELATIVE_PATH, folder)
        }
        val uri = resolver.insert(MediaStore.Images.Media.getContentUri(VOLUME), values)!!
        resolver.openOutputStream(uri)!!.use { it.write(content) }
        return MediaItem(
            id = ContentUris.parseId(uri), uri = uri, isVideo = false, name = "small", mimeType = mimeType,
            album = AlbumKey(VOLUME, folder), albumName = "test", takenAtMillis = 1_600_000_000_000,
            modifiedAtSeconds = 0, sizeBytes = content.size.toLong(), width = 0, height = 0, durationMillis = 0,
            isFavourite = false,
        )
    }

    private fun read(uri: Uri) = resolver.openInputStream(uri)!!.use { it.readBytes() }

    private fun decode(uri: Uri) = ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, uri)) { decoder, _, _ ->
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
    }

    private fun Bitmap.encode(format: Bitmap.CompressFormat = Bitmap.CompressFormat.JPEG): ByteArray =
        ByteArrayOutputStream().also { compress(format, 95, it) }.toByteArray()

    private fun scene(width: Int, height: Int, space: ColorSpace.Named = ColorSpace.Named.SRGB): Bitmap {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888, false, ColorSpace.get(space))
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.shader = LinearGradient(
            0f, 0f, width.toFloat(), height.toFloat(), intArrayOf(0xFF204060.toInt(), 0xFFE0B070.toInt(), 0xFF305020.toInt()),
            null, Shader.TileMode.CLAMP,
        )
        canvas.drawPaint(paint)
        paint.shader = null
        paint.textSize = 22f
        for (row in 0..height / 40) {
            paint.color = if (row % 2 == 0) Color.WHITE else Color.DKGRAY
            canvas.drawText("Small photo with words $row and more words than fit", 5f + row % 7, row * 40f + 25, paint)
            canvas.drawCircle(width * 0.7f, row * 40f, 14f, paint)
        }
        return bitmap
    }

    private fun withExif(content: ByteArray, vararg tags: Pair<String, String>): ByteArray {
        val file = File.createTempFile("exif", ".jpg", context.cacheDir).apply { writeBytes(content) }
        ExifInterface(file).apply {
            tags.forEach { (tag, value) -> setAttribute(tag, value) }
            saveAttributes()
        }
        return file.readBytes().also { file.delete() }
    }

    private fun open(item: MediaItem): ClearerPhoto =
        (runBlocking { clearer.open(item, 2_000_000) } as OpenedPhoto.Ready).photo

    /** Checks that the original did not change by a byte and nothing stayed in the cache. */
    private fun save(item: MediaItem): Uri {
        val before = read(item.uri)
        val started = SystemClock.elapsedRealtime()
        var most = 0
        var first: Long? = null
        val photo = open(item)
        val result = runBlocking {
            clearer.saveCopy(item, photo) {
                if (first == null) first = it.leftMillis
                most = maxOf(most, memory())
            }
        }
        say("${photo.width} x ${photo.height}: saved in ${SystemClock.elapsedRealtime() - started} ms, first told $first, all memory $most MB")
        assertTrue("$result", result is ClearerResult.Saved)
        assertArrayEquals(before, read(item.uri))
        assertEquals(emptyList<File>(), File(context.cacheDir, "clearer").walk().filter { it.isFile }.toList())
        return (result as ClearerResult.Saved).uri
    }

    /** All of the app's memory, in MB. */
    private fun memory() = Debug.MemoryInfo().also(Debug::getMemoryInfo).totalPss / 1024

    private fun say(words: String) = InstrumentationRegistry.getInstrumentation()
        .sendStatus(0, Bundle().apply { putString("clearer", words) })

    /** In halves, so that every pixel counts. */
    private fun Bitmap.smaller(): Bitmap {
        var picture = this
        while (picture.width >= 80) {
            picture = Bitmap.createScaledBitmap(picture, picture.width / 2, maxOf(1, picture.height / 2), true)
        }
        return Bitmap.createScaledBitmap(picture, 40, 40, true)
    }

    /** Alike when looked at from afar, whatever became sharper. */
    private fun assertAlike(expected: Bitmap, actual: Bitmap) {
        val a = expected.smaller()
        val b = actual.smaller()
        var off = 0L
        for (y in 0 until 40) for (x in 0 until 40) for (part in listOf(Color::red, Color::green, Color::blue)) {
            off += abs(part(a.getPixel(x, y)) - part(b.getPixel(x, y)))
        }
        assertTrue("off by ${off / 4800f}", off / 4800f < 4f)
    }

    @Test
    fun aTurnedPhotoIsSavedUprightWithItsDateAndPlace() {
        val content = withExif(
            scene(480, 360).encode(),
            ExifInterface.TAG_ORIENTATION to "6",
            ExifInterface.TAG_DATETIME_ORIGINAL to "2019:05:04 03:02:01",
            ExifInterface.TAG_GPS_LATITUDE to "10/1,30/1,0/1", ExifInterface.TAG_GPS_LATITUDE_REF to "N",
            ExifInterface.TAG_GPS_LONGITUDE to "77/1,30/1,0/1", ExifInterface.TAG_GPS_LONGITUDE_REF to "E",
        )
        val item = create(content)
        val copy = save(item)

        val made = decode(copy)
        assertEquals(720 to 960, made.width to made.height)
        assertAlike(decode(item.uri), made)
        val exif = ExifInterface(read(copy).inputStream())
        assertEquals("2019:05:04 03:02:01", exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL))
        assertNotNull(exif.latLong)
        assertEquals(1, exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, 0))
    }

    @Test
    fun aPartComesOutAsInTheWholePhoto() {
        val photo = scene(640, 500)
        val model = mapModel(context)
        val enlarger = Enlarger({ LiteRtTileModel(model, 2) }, Dispatchers.Default, SystemClock::elapsedRealtime)
        val whole = runBlocking { enlarger.enlarge(photo, Rect(0, 0, 640, 500), emptyList()) }
        val area = Rect(150, 130, 358, 338)
        val part = runBlocking { enlarger.enlarge(photo, area, emptyList()) }
        var worst = 0
        for (y in 0 until part.height step 3) for (x in 0 until part.width step 3) {
            val a = whole.getPixel(x + area.left * 2, y + area.top * 2)
            val b = part.getPixel(x, y)
            worst = maxOf(worst, abs(Color.red(a) - Color.red(b)), abs(Color.green(a) - Color.green(b)), abs(Color.blue(a) - Color.blue(b)))
        }
        say("worst difference between a part and the whole: $worst of 255")
        assertTrue("$worst", worst <= 6)
    }

    @Test
    fun wideColoursStayWide() {
        val item = create(scene(320, 240, ColorSpace.Named.DISPLAY_P3).encode())
        val made = decode(save(item))
        assertEquals(ColorSpace.get(ColorSpace.Named.DISPLAY_P3), made.colorSpace)
        assertAlike(decode(item.uri), made)
    }

    @Test
    @SdkSuppress(minSdkVersion = Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    fun brightnessForHdrScreensStaysInItsPlace() {
        val picture = scene(400, 300)
        val gains = Bitmap.createBitmap(100, 75, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.BLACK)
            Canvas(this).drawRect(0f, 0f, 50f, 75f, Paint().apply { color = Color.WHITE })
        }
        picture.gainmap = Gainmap(gains).apply { setRatioMax(4f, 4f, 4f) }
        for (orientation in listOf("1", "6")) {
            val item = create(withExif(picture.encode(), ExifInterface.TAG_ORIENTATION to orientation))
            val before = decode(item.uri)
            val after = decode(save(item))
            assertNotNull("the test photo has one", before.gainmap)
            assertNotNull(after.gainmap)
            assertEquals(before.gainmap!!.ratioMax[0], after.gainmap!!.ratioMax[0], 0.05f)
            assertAlike(before.gainmap!!.gainmapContents.plain(), after.gainmap!!.gainmapContents.plain())
        }
    }

    private fun Bitmap.plain() = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also {
        val paint = Paint()
        Canvas(it).drawBitmap(copy(Bitmap.Config.ARGB_8888, false), 0f, 0f, paint)
    }

    @Test
    fun timesForSmallAndLargestPhotos() {
        val item = create(scene(640, 800).encode())
        val photo = open(item)
        val started = SystemClock.elapsedRealtime()
        val preview = runBlocking { clearer.preview(photo, 0.5f, 0.5f, 0.8f) }!!
        say("preview in ${SystemClock.elapsedRealtime() - started} ms, tells ${preview.wholeMillis} ms for the whole")
        val again = SystemClock.elapsedRealtime()
        runBlocking { clearer.preview(photo, 0.2f, 0.2f, 0.8f) }!!
        say("second preview in ${SystemClock.elapsedRealtime() - again} ms")
        save(item)
        save(create(scene(1600, 1200).encode()))
    }
}

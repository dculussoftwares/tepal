package com.dculus.tepal.feature.privateshare

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Gainmap
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.core.graphics.createBitmap
import androidx.exifinterface.media.ExifInterface
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import com.dculus.tepal.core.media.AlbumKey
import com.dculus.tepal.core.media.MediaItem
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Clean copies made by the phone's own codecs, of files this test made itself. */
@RunWith(AndroidJUnit4::class)
class PrivateShareDeviceTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val resolver = context.contentResolver
    private val made = mutableListOf<Uri>()
    private val folder = newShareFolder(context.cacheDir)
    private val cleaner = PhotoCleaner(context) { 50_000_000 }

    @After
    fun tidyUp() {
        // Only files this test made.
        made.forEach { runCatching { resolver.delete(it, null, null) } }
        folder.deleteRecursively()
    }

    private fun add(name: String, type: String, write: (java.io.OutputStream) -> Unit): MediaItem {
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, type)
            put(MediaStore.MediaColumns.RELATIVE_PATH, "Pictures/TepalTest/")
        }
        val volume = MediaStore.VOLUME_EXTERNAL_PRIMARY
        val uri = checkNotNull(resolver.insert(MediaStore.Images.Media.getContentUri(volume), values))
        made += uri
        resolver.openOutputStream(uri)!!.use(write)
        return MediaItem(
            id = ContentUris.parseId(uri),
            uri = uri,
            isVideo = false,
            name = name,
            mimeType = type,
            album = AlbumKey(volume, "Pictures/TepalTest/"),
            albumName = "TepalTest",
            takenAtMillis = 0,
            modifiedAtSeconds = 0,
            sizeBytes = 0,
            width = 0,
            height = 0,
            durationMillis = 0,
            isFavourite = false,
        )
    }

    private fun tagged(bitmap: Bitmap): ByteArray {
        val file = File(folder, "source.jpg")
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 95, it) }
        ExifInterface(file).apply {
            setLatLong(10.0889, 77.0595)
            setAttribute(ExifInterface.TAG_MODEL, "TestPhone")
            setAttribute(ExifInterface.TAG_ORIENTATION, "6")
            saveAttributes()
        }
        return file.readBytes().also { file.delete() }
    }

    private fun clean(item: MediaItem): File = runBlocking {
        cleaner.clean(item, ShareOptions(), { _, _ -> emptyList() }, folder) { "photo-1.$it" }.file
    }

    private fun assertClean(file: File) {
        val exif = ExifInterface(file)
        assertNull(exif.latLong)
        assertNull(exif.getAttribute(ExifInterface.TAG_MODEL))
        val text = file.readText(Charsets.ISO_8859_1)
        assertFalse("TestPhone" in text)
        assertFalse("http://ns.adobe.com" in text)
    }

    private fun bytes(item: MediaItem) = resolver.openInputStream(item.uri)!!.use { it.readBytes() }

    @Test
    fun aJpegIsTurnedAndLosesItsDetails() {
        InstrumentationRegistry.getInstrumentation().uiAutomation
            .grantRuntimePermission(context.packageName, android.Manifest.permission.ACCESS_MEDIA_LOCATION)
        val picture = createBitmap(800, 600).apply { eraseColor(Color.GREEN) }
        val original = tagged(picture)
        val item = add("tepal_share.jpg", "image/jpeg") { it.write(original) }
        val before = bytes(item)

        val copy = clean(item)

        assertClean(copy)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(copy.path, bounds)
        assertEquals(600 to 800, bounds.outWidth to bounds.outHeight)
        assertArrayEquals(before, bytes(item))
    }

    @Test
    fun aHeicBecomesACleanJpeg() {
        val heic = InstrumentationRegistry.getInstrumentation().context.assets.open("editor_quadrants.heic")
            .use { it.readBytes() }
        val item = add("tepal_share.heic", "image/heic") { it.write(heic) }

        val copy = clean(item)

        assertEquals("photo-1.jpg", copy.name)
        assertClean(copy)
    }

    /** Android writes a gain map as a second picture with XMP of its own. None of that may reach the copy. */
    @SdkSuppress(minSdkVersion = Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    @Test
    fun anHdrPhotoBecomesAnOrdinaryOne() {
        val picture = createBitmap(800, 600).apply {
            eraseColor(Color.GREEN)
            gainmap = Gainmap(createBitmap(200, 150).apply { eraseColor(Color.GRAY) })
        }
        val item = add("tepal_share_hdr.jpg", "image/jpeg") {
            picture.compress(Bitmap.CompressFormat.JPEG, 95, it)
        }

        val copy = clean(item)

        assertClean(copy)
        assertTrue(BitmapFactory.decodeFile(copy.path).gainmap == null)
    }
}

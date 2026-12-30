package com.dculus.tepal.core.media

import android.Manifest
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.provider.MediaStore
import androidx.core.graphics.createBitmap
import androidx.exifinterface.media.ExifInterface
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.dculus.tepal.core.places.PlaceLookup
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Real files and the real MediaStore, using only files made here. */
@RunWith(AndroidJUnit4::class)
class SpotReaderTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val resolver = context.contentResolver
    private val made = mutableListOf<Uri>()

    @Before
    fun allowLocation() = InstrumentationRegistry.getInstrumentation().uiAutomation
        .grantRuntimePermission(context.packageName, Manifest.permission.ACCESS_MEDIA_LOCATION)

    @After
    fun removeOurOwnTestFiles() = made.forEach {
        // One is already gone, which Android reports as no access.
        runCatching { resolver.delete(it, null, null) }
    }

    private fun photo(at: Pair<Double, Double>?): MediaItem {
        val collection = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val name = "TepalTest-spot-${System.nanoTime()}.jpg"
        val uri = resolver.insert(
            collection,
            ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
            },
        )!!
        made += uri
        resolver.openOutputStream(uri)!!.use { createBitmap(16, 16).compress(Bitmap.CompressFormat.JPEG, 90, it) }
        if (at != null) {
            resolver.openFileDescriptor(uri, "rw")!!.use {
                ExifInterface(it.fileDescriptor).apply {
                    setLatLong(at.first, at.second)
                    saveAttributes()
                }
            }
        }
        return MediaItem(
            id = ContentUris.parseId(uri), uri = uri, isVideo = false, name = name, mimeType = "image/jpeg",
            album = AlbumKey(MediaStore.VOLUME_EXTERNAL_PRIMARY, "Pictures/"), albumName = "Pictures",
            takenAtMillis = 0, modifiedAtSeconds = 0, sizeBytes = 0, width = 16, height = 16, durationMillis = 0,
            isFavourite = false,
        )
    }

    @Test
    fun theLocationInsideAPhotoIsReadAndNamed() {
        val spot = readSpot(context, photo(10.0889 to 77.0595)) as SpotRead.Found

        assertEquals(10.0889, spot.at.latitude, 0.001)
        val places = context.assets.open("places.bin").use(PlaceLookup::read)
        assertEquals("Munnar", places.nearest(spot.at)?.town)
    }

    @Test
    fun aPhotoWithoutALocationOrWithAnEmptyOneHasNone() {
        assertEquals(SpotRead.Missing, readSpot(context, photo(null)))
        assertEquals(SpotRead.Missing, readSpot(context, photo(0.0 to 0.0)))
    }

    @Test
    fun aVanishedPhotoTeachesNothing() {
        val item = photo(10.0 to 77.0)
        resolver.delete(item.uri, null, null)

        assertEquals(SpotRead.Unreadable, readSpot(context, item))
    }
}

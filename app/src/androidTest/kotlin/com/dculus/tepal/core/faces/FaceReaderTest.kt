package com.dculus.tepal.core.faces

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.net.Uri
import android.provider.MediaStore
import androidx.core.graphics.createBitmap
import androidx.exifinterface.media.ExifInterface
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dculus.tepal.core.media.AlbumKey
import com.dculus.tepal.core.media.MediaItem
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** The real models in the real app, on a face drawn here. Nobody's photo is needed for this. */
@RunWith(AndroidJUnit4::class)
class FaceReaderTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val resolver = context.contentResolver
    private val made = mutableListOf<Uri>()
    private val reader = LiteRtFaceReader(resolver, checkNotNull(PlayFaceModels(context).open()), threads = 2)

    @After
    fun tidyUp() {
        reader.close()
        // Only files this test made.
        made.forEach { runCatching { resolver.delete(it, null, null) } }
    }

    /** A plain face, [size] pixels high, with its middle at [x], [y]. */
    private fun Canvas.face(x: Float, y: Float, size: Float) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        fun oval(colour: Int, atX: Float, atY: Float, across: Float, down: Float, soft: Float = 0.01f) {
            paint.color = colour
            paint.maskFilter = BlurMaskFilter(soft * size, BlurMaskFilter.Blur.NORMAL)
            drawOval(x + (atX - across / 2) * size, y + (atY - down / 2) * size, x + (atX + across / 2) * size, y + (atY + down / 2) * size, paint)
        }
        val skin = Color.rgb(222, 178, 150)
        val shade = Color.rgb(186, 138, 112)
        val hair = Color.rgb(52, 36, 28)
        oval(hair, 0f, -0.12f, 0.92f, 1.06f)
        oval(shade, 0f, 0.5f, 0.36f, 0.5f)
        oval(skin, 0f, 0.03f, 0.74f, 0.98f, soft = 0.02f)
        for (side in listOf(-1f, 1f)) {
            oval(shade, side * 0.17f, -0.05f, 0.2f, 0.12f, soft = 0.03f)
            oval(hair, side * 0.17f, -0.14f, 0.2f, 0.035f)
            oval(Color.WHITE, side * 0.17f, -0.045f, 0.14f, 0.065f, soft = 0.005f)
            oval(Color.rgb(50, 30, 20), side * 0.17f, -0.045f, 0.06f, 0.06f, soft = 0.005f)
            oval(shade, side * 0.05f, 0.155f, 0.05f, 0.03f)
        }
        oval(shade, 0f, 0.13f, 0.12f, 0.06f, soft = 0.02f)
        oval(Color.rgb(236, 198, 172), 0f, 0.05f, 0.05f, 0.18f, soft = 0.02f)
        oval(Color.rgb(176, 76, 76), 0f, 0.285f, 0.27f, 0.085f)
        oval(Color.rgb(110, 40, 40), 0f, 0.282f, 0.25f, 0.014f, soft = 0.004f)
    }

    private fun picture(width: Int, height: Int, draw: Canvas.() -> Unit): Bitmap =
        createBitmap(width, height).also { Canvas(it).apply { drawColor(Color.rgb(120, 140, 150)) }.draw() }

    private fun photo(bitmap: Bitmap, orientation: Int? = null): MediaItem {
        val name = "TepalTest-face-${System.nanoTime()}.jpg"
        val uri = checkNotNull(
            resolver.insert(
                MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY),
                ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                    put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
                },
            ),
        )
        made += uri
        checkNotNull(resolver.openOutputStream(uri)).use { bitmap.compress(Bitmap.CompressFormat.JPEG, 95, it) }
        if (orientation != null) {
            checkNotNull(resolver.openFileDescriptor(uri, "rw")).use {
                ExifInterface(it.fileDescriptor).apply {
                    setAttribute(ExifInterface.TAG_ORIENTATION, orientation.toString())
                    saveAttributes()
                }
            }
        }
        return MediaItem(
            id = ContentUris.parseId(uri), uri = uri, isVideo = false, name = name, mimeType = "image/jpeg",
            album = AlbumKey(MediaStore.VOLUME_EXTERNAL_PRIMARY, "Pictures/"), albumName = "Pictures",
            takenAtMillis = 0, modifiedAtSeconds = 0, sizeBytes = 0, width = bitmap.width, height = bitmap.height,
            durationMillis = 0, isFavourite = false,
        )
    }

    private fun read(item: MediaItem) = checkNotNull(reader.read(item))

    /** The finder built into the app, which private share uses without face groups. */
    @Test
    fun theBuiltInFinderFindsAFace() {
        val picture = createBitmap(1200, 900)
        Canvas(picture).apply {
            drawColor(Color.rgb(120, 140, 160))
            face(400f, 450f, 260f)
        }

        val found = openFaceFinder(context).use { it.find(picture) }

        assertEquals(1, found.size)
        assertTrue(400f / 1200 > found[0].left && 400f / 1200 < found[0].right)
    }

    @Test
    fun aFaceIsFoundWhereItIs() {
        val face = read(photo(picture(1200, 900) { face(400f, 450f, 300f) })).single()

        assertEquals(400f, (face.edges.left + face.edges.right) / 2 * 1200, 40f)
        assertEquals(450f, (face.edges.top + face.edges.bottom) / 2 * 900, 50f)
        assertEquals(1f, face.print likeness face.print, 0.001f)
    }

    @Test
    fun aPhotoStoredOnItsSideIsReadUpright() {
        val upright = picture(900, 1200) { face(300f, 500f, 300f) }
        val side = createBitmap(1200, 900)
        // Turned a quarter to the left, with a note to turn it back.
        Canvas(side).apply {
            translate(0f, 900f)
            rotate(-90f)
            drawBitmap(upright, 0f, 0f, null)
        }
        val one = read(photo(upright)).single()
        val other = read(photo(side, ExifInterface.ORIENTATION_ROTATE_90)).single()

        assertTrue("${one.edges} ${other.edges}", one.edges.overlap(other.edges) > 0.9f)
        assertTrue("${one.print likeness other.print}", one.print likeness other.print > 0.95f)
    }

    @Test
    fun smallFacesOfALargePhotoAreReadFromTheFileItself() {
        val large = read(photo(picture(4000, 3000) { repeat(4) { face(600f + it * 900, 1500f, 160f) } }))
        val alone = read(photo(picture(320, 320) { face(160f, 160f, 160f) })).single()

        assertEquals(4, large.size)
        for (face in large) assertTrue("${face.print likeness alone.print}", face.print likeness alone.print > 0.8f)
    }

    @Test
    fun aPhotoWithoutAFaceHasNone() {
        assertEquals(0, read(photo(picture(1200, 900) { })).size)
        assertEquals(0, read(photo(picture(1, 1) { })).size)
        assertEquals(0, read(photo(picture(4000, 20) { })).size)
    }

    @Test
    fun damagedAndVanishedPhotosAreSaidToBeUnreadable() {
        val damaged = photo(picture(100, 100) { })
        checkNotNull(resolver.openOutputStream(damaged.uri, "wt")).use { it.write(ByteArray(500) { 7 }) }
        assertNull(reader.read(damaged))

        val gone = photo(picture(100, 100) { })
        resolver.delete(gone.uri, null, null)
        assertNull(reader.read(gone))
    }
}

package com.dculus.tepal.core.text

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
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
import kotlin.math.abs
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** The real models in the real app, on words written here with the phone's own letters. */
@RunWith(AndroidJUnit4::class)
class PhotoTextReaderTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val resolver = context.contentResolver
    private val made = mutableListOf<Uri>()
    private val text = TextModule.text(context)

    @After
    fun tidyUp() {
        // Only files this test made.
        made.forEach { runCatching { resolver.delete(it, null, null) } }
    }

    private fun picture(width: Int, height: Int, draw: Canvas.() -> Unit = {}): Bitmap =
        createBitmap(width, height).also { Canvas(it).apply { drawColor(Color.rgb(244, 242, 236)) }.draw() }

    private fun Canvas.write(words: String, x: Float, y: Float, size: Float) =
        drawText(words, x, y, Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = size })

    private fun photo(bitmap: Bitmap, orientation: Int? = null): MediaItem {
        val name = "TepalTest-text-${System.nanoTime()}.jpg"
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
        checkNotNull(resolver.openOutputStream(uri)).use { bitmap.compress(Bitmap.CompressFormat.JPEG, 92, it) }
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

    private fun read(item: MediaItem) = (runBlocking { text.read(item) } as TextResult.Read).text

    private fun PhotoText.words() = rows.map { row -> row.joinToString(" ") { it.text } }

    private val bill: Canvas.() -> Unit = {
        write("City Tea House", 100f, 200f, 72f)
        write("Masala tea", 100f, 360f, 48f)
        write("₹80.00", 800f, 360f, 48f)
        write("Total", 100f, 460f, 48f)
        write("₹1,284.50", 800f, 460f, 48f)
    }
    private val billWords = listOf("City Tea House", "Masala tea ₹80.00", "Total ₹1,284.50")

    @Test
    fun aBillIsReadRowByRowWhereItStands() {
        val found = read(photo(picture(1200, 900, bill)))

        assertEquals(billWords, found.words())
        val title = found.lines.first().place
        assertTrue("$title", title.contains(0.2f, 0.2f) && title.topLeft.x < 0.1f && title.height < 0.15f)
    }

    @Test
    fun aPhotoStoredOnItsSideIsReadUpright() {
        val upright = picture(1200, 900, bill)
        val side = createBitmap(900, 1200)
        // Turned a quarter to the left, with a note to turn it back.
        Canvas(side).apply {
            translate(0f, 1200f)
            rotate(-90f)
            drawBitmap(upright, 0f, 0f, null)
        }
        val one = read(photo(upright)).lines.first().place.middle
        val other = read(photo(side, ExifInterface.ORIENTATION_ROTATE_90))

        assertEquals(billWords, other.words())
        assertTrue(abs(one.x - other.lines.first().place.middle.x) < 0.02f && abs(one.y - other.lines.first().place.middle.y) < 0.02f)
    }

    @Test
    fun aPaperThatLiesSidewaysUpsideDownOrSlantingIsRead() {
        for (degrees in listOf(90f, 180f, 270f, 12f)) {
            val turned = picture(1600, 1600) {
                rotate(degrees, 800f, 800f)
                translate(200f, 350f)
                bill()
            }
            assertEquals("$degrees", billWords, read(photo(turned)).words())
        }
    }

    @Test
    fun smallPrintInALargePhotoIsRead() {
        val lines = List(12) { "Clause ${it + 1}: keep this paper for your records" }
        val page = picture(4000, 3000) { lines.forEachIndexed { i, words -> write(words, 300f + i * 150, 300f + i * 200, 40f) } }

        assertEquals(lines, read(photo(page)).words())
    }

    @Test
    fun theIndianScriptsItNamesAreRead() {
        for (words in listOf("पानी का बिल", "குடிநீர் கட்டணம்", "నీటి బిల్లు")) {
            assertEquals(listOf(words), read(photo(picture(1200, 500) { write(words, 100f, 280f, 90f) })).words())
        }
    }

    @Test
    fun picturesWithoutTextHaveNone() {
        assertEquals(emptyList<String>(), read(photo(picture(1200, 900))).words())
        assertEquals(emptyList<String>(), read(photo(picture(1, 1))).words())
        assertEquals(emptyList<String>(), read(photo(picture(4000, 20))).words())
    }

    @Test
    fun damagedAndVanishedPhotosAreSaidToBeUnreadable() {
        val damaged = photo(picture(100, 100))
        checkNotNull(resolver.openOutputStream(damaged.uri, "wt")).use { it.write(ByteArray(500) { 7 }) }
        assertEquals(TextResult.Unreadable, runBlocking { text.read(damaged) })

        val gone = photo(picture(100, 100))
        resolver.delete(gone.uri, null, null)
        assertEquals(TextResult.Unreadable, runBlocking { text.read(gone) })
    }
}

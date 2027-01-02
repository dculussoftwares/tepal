package com.dculus.tepal.core.describe

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.net.Uri
import android.os.SystemClock
import android.provider.MediaStore
import android.util.Log
import androidx.core.graphics.createBitmap
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dculus.tepal.core.media.AlbumKey
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.models.PlayModelPack
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** The real model in the real app, on pictures drawn here. */
@RunWith(AndroidJUnit4::class)
class ReadersTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val resolver = context.contentResolver
    private val pack = PlayModelPack(context, "describemodel", listOf(SEE, READ, PIECES, LIMITS))
    private val made = mutableListOf<Uri>()
    private val photos = checkNotNull(photoReader(resolver, pack))
    private val words = checkNotNull(wordReader(pack))

    @After
    fun tidyUp() {
        photos.close()
        words.close()
        // Only files this test made.
        made.forEach { runCatching { resolver.delete(it, null, null) } }
    }

    private fun save(write: (java.io.OutputStream) -> Unit): MediaItem {
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "tepal-test-${SystemClock.elapsedRealtimeNanos()}.jpg")
            put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
            put(MediaStore.MediaColumns.RELATIVE_PATH, "Pictures/TepalTest/")
        }
        val uri = checkNotNull(resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)).also(made::add)
        checkNotNull(resolver.openOutputStream(uri)).use(write)
        return MediaItem(
            id = ContentUris.parseId(uri),
            uri = uri,
            name = "test.jpg",
            mimeType = "image/jpeg",
            isVideo = false,
            takenAtMillis = 0,
            modifiedAtSeconds = 0,
            sizeBytes = 0,
            width = 0,
            height = 0,
            durationMillis = 0,
            isFavourite = false,
            album = AlbumKey("external_primary", "Pictures/TepalTest/"),
            albumName = "TepalTest",
        )
    }

    private fun picture(draw: Canvas.(Paint) -> Unit) = save { out ->
        createBitmap(1600, 1200).also { Canvas(it).apply { drawColor(Color.WHITE) }.draw(Paint(Paint.ANTI_ALIAS_FLAG)) }
            .compress(Bitmap.CompressFormat.JPEG, 95, out)
    }

    @Test
    fun whatIsDrawnIsFoundByItsDescription() = runBlocking {
        val circle = picture { paint -> drawCircle(800f, 600f, 400f, paint.apply { color = Color.RED }) }
        val square = picture { paint -> drawRect(450f, 250f, 1150f, 950f, paint.apply { color = Color.BLUE }) }
        val items = listOf(circle, square)
        val start = SystemClock.elapsedRealtime()
        val rows = items.associate { it.version to (photos.read(it) as Seen.Meaning).numbers }
        val between = SystemClock.elapsedRealtime()
        val first = words.read("a red circle")
        Log.i("ReadersTest", "Photo ${(between - start) / 2} ms, words ${SystemClock.elapsedRealtime() - between} ms")
        val table = Table.Empty.becoming(rows.keys.toList()) { rows }

        fun nearest(wanted: Wanted) = table.find(Wanted(wanted.meaning, -1f), items).best.first().id
        assertEquals(circle.id, nearest(first))
        assertEquals(square.id, nearest(words.read("a blue square")))
    }

    @Test
    fun aDamagedFileIsSaidToBeDamagedAndAMissingOneIsNot() {
        assertEquals(Seen.Damaged, photos.read(save { it.write(ByteArray(5_000) { i -> i.toByte() }) }))
        val gone = picture { }
        resolver.delete(gone.uri, null, null)
        assertTrue(photos.read(gone) is Seen.NotOpened)
    }
}

package com.dculus.tepal.feature.recap

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.core.graphics.createBitmap
import androidx.exifinterface.media.ExifInterface
import androidx.test.core.app.ApplicationProvider
import com.dculus.tepal.core.media.CopyFormat
import com.dculus.tepal.core.media.MediaChanges
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.media.SaveResult
import com.dculus.tepal.feature.viewer.FakeChanges
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.OutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

internal class SavingChanges(private val other: MediaChanges = FakeChanges()) : MediaChanges by other {
    val saved = mutableListOf<Pair<MediaItem, ByteArray>>()

    override suspend fun saveCopy(
        source: MediaItem,
        output: CopyFormat,
        write: suspend (OutputStream) -> Unit,
    ): SaveResult {
        val bytes = ByteArrayOutputStream().also { write(it) }.toByteArray()
        saved += source to bytes
        return SaveResult.Saved(Uri.parse("content://media/external_primary/images/media/99"))
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ExportTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val changes = SavingChanges()
    private val export by lazy { CardExport(folder.root, changes, Dispatchers.Unconfined) }
    private val picture: Bitmap = createBitmap(PICTURE_WIDTH, PICTURE_HEIGHT)

    private fun assertPlain(bytes: ByteArray) {
        val bounds = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        assertEquals(PICTURE_WIDTH to PICTURE_HEIGHT, bounds.width to bounds.height)
        val exif = ExifInterface(ByteArrayInputStream(bytes))
        assertNull(exif.latLong)
        assertNull(exif.getAttribute(ExifInterface.TAG_MODEL))
        assertNull(exif.getAttribute(ExifInterface.TAG_DATETIME))
    }

    @Test
    fun `saving makes a new picture in Pictures Tepal`() = runBlocking {
        val result = export.save(picture, Period(2026, 5), nowMillis = 1_000_000)
        assertTrue(result is SaveResult.Saved)
        val (place, bytes) = changes.saved.single()
        assertEquals("Pictures/Tepal/", place.album.relativePath)
        assertEquals("Tepal_recap_2026_05.jpg", place.name)
        assertEquals(1_000_000L, place.takenAtMillis)
        assertPlain(bytes)
    }

    @Test
    fun `sharing writes one file without details, in place of the one before`() = runBlocking {
        val first = export.shareFile(picture, Period(2025))
        val second = export.shareFile(picture, Period(2026))
        assertFalse(first.exists())
        assertEquals(File(folder.root, "share/recap/Tepal_recap_2026.jpg"), second)
        assertPlain(second.readBytes())
    }

    @Test
    fun `starting the app removes shared cards and nothing else`() = runBlocking {
        val shared = export.shareFile(picture, Period(2026))
        val other = File(folder.root, "share/clean.jpg").apply { writeText("x") }
        clearRecapShares(folder.root)
        assertFalse(shared.exists())
        assertTrue(other.exists())
    }

    @Test
    fun `the chooser gets the file through the share provider, to read only`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val file = CardExport(context.cacheDir, changes, Dispatchers.Unconfined).shareFile(picture, Period(2026))
        val chooser = shareCardIntent(context, file)
        @Suppress("DEPRECATION")
        val send = chooser.getParcelableExtra<android.content.Intent>(android.content.Intent.EXTRA_INTENT)!!
        val uri = send.clipData!!.getItemAt(0).uri
        assertEquals("com.dculus.tepal.share", uri.authority)
        assertEquals("image/jpeg", send.type)
        assertEquals(
            android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION,
            send.flags and (android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or
                android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION),
        )
    }
}

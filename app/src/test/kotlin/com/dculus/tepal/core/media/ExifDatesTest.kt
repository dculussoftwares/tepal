package com.dculus.tepal.core.media

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import androidx.test.core.app.ApplicationProvider
import java.io.File
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ExifDatesTest {
    @get:Rule val folder = TemporaryFolder()

    private val kolkata = ZoneId.of("Asia/Kolkata")
    private val now = LocalDateTime.of(2026, 12, 30, 12, 0).toInstant(ZoneOffset.UTC).toEpochMilli()

    private fun utc(year: Int, month: Int, day: Int, hour: Int, minute: Int) =
        LocalDateTime.of(year, month, day, hour, minute).toInstant(ZoneOffset.UTC).toEpochMilli()

    private fun parse(text: String?, offset: String? = null, zone: ZoneId = kolkata) =
        exifMillis(text, offset, zone, now)

    @Test
    fun `a written time zone is used as written`() {
        assertEquals(utc(2023, 5, 14, 8, 30), parse("2023:05:14 10:30:00", "+02:00"))
        assertEquals(utc(2023, 5, 14, 15, 30), parse("2023:05:14 10:30:00", "-05:00"))
        assertEquals(utc(2023, 5, 14, 10, 30), parse("2023:05:14 10:30:00", "Z"))
    }

    @Test
    fun `without a time zone it is the phone's local time, so the day stays the one written`() {
        assertEquals(utc(2023, 5, 14, 5, 0), parse("2023:05:14 10:30:00"))
        assertEquals(utc(2023, 5, 13, 18, 45), parse("2023:05:14 00:15:00"))
        assertEquals(utc(2023, 5, 14, 17, 30), parse("2023:05:14 10:30:00", zone = ZoneId.of("America/Los_Angeles")))
    }

    @Test
    fun `a time zone that is nonsense is ignored`() {
        assertEquals(parse("2023:05:14 10:30:00"), parse("2023:05:14 10:30:00", "   :  "))
    }

    @Test
    fun `dates that cannot be right are refused`() {
        listOf(
            null,
            "",
            "0000:00:00 00:00:00",
            "    :  :     :  :  ",
            "2023:02:30 10:00:00",
            "2023:13:01 10:00:00",
            "2023-05-14 10:30:00",
            "yesterday",
            "1969:12:31 23:00:00",
            "2027:06:01 10:00:00",
        ).forEach { assertNull("$it", parse(it)) }
    }

    private fun photo(vararg attributes: Pair<String, String>): File {
        val file = folder.newFile()
        file.outputStream().use {
            Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.JPEG, 90, it)
        }
        if (attributes.isNotEmpty()) {
            ExifInterface(file).apply {
                attributes.forEach { (tag, value) -> setAttribute(tag, value) }
                saveAttributes()
            }
        }
        return file
    }

    private fun read(file: File) = readExifDate(
        ApplicationProvider.getApplicationContext<Context>().contentResolver,
        Uri.fromFile(file),
        kolkata,
        now,
    )

    @Test
    fun `reads the original date from a file and leaves the file as it was`() {
        val file = photo(
            ExifInterface.TAG_DATETIME_ORIGINAL to "2023:05:14 10:30:00",
            ExifInterface.TAG_OFFSET_TIME_ORIGINAL to "+02:00",
        )
        val before = file.readBytes()
        val modified = file.lastModified()

        assertEquals(ExifDate.Found(utc(2023, 5, 14, 8, 30)), read(file))

        assertEquals(before.toList(), file.readBytes().toList())
        assertEquals(modified, file.lastModified())
    }

    @Test
    fun `a photo without a date is told apart from one that cannot be opened`() {
        assertEquals(ExifDate.Missing, read(photo()))
        assertEquals(ExifDate.Missing, read(folder.newFile().apply { writeText("not a picture") }))
        assertEquals(ExifDate.Unreadable, read(File(folder.root, "vanished.jpg")))
    }
}

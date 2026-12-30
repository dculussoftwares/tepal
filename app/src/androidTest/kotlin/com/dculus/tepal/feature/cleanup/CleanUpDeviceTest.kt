package com.dculus.tepal.feature.cleanup

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import android.provider.MediaStore.MediaColumns
import androidx.core.graphics.createBitmap
import androidx.core.graphics.scale
import androidx.exifinterface.media.ExifInterface
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.dculus.tepal.core.media.AndroidPrintReader
import com.dculus.tepal.core.media.MediaState
import com.dculus.tepal.core.media.MediaStoreReader
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.random.Random
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Scanning and grouping against the real MediaStore and its thumbnails, using only files made here. */
@RunWith(AndroidJUnit4::class)
class CleanUpDeviceTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val resolver = context.contentResolver
    private val folder = "Pictures/TepalCleanUp-${System.nanoTime()}/"
    private val made = mutableListOf<Uri>()

    @Before
    fun allow() {
        val read = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_IMAGES else Manifest.permission.READ_EXTERNAL_STORAGE
        for (permission in listOf(read, Manifest.permission.ACCESS_MEDIA_LOCATION)) {
            InstrumentationRegistry.getInstrumentation().uiAutomation
                .grantRuntimePermission(context.packageName, permission)
        }
    }

    @After
    fun removeOurOwnTestFiles() {
        made.forEach { resolver.delete(it, null) }
    }

    /** Big soft shapes and a gradient: detail a camera photo would have. */
    private fun scene(seed: Int): Bitmap {
        val random = Random(seed)
        val bitmap = createBitmap(1200, 900)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.rgb(90, 130, 100))
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        repeat(14) {
            paint.color = Color.rgb(random.nextInt(256), random.nextInt(256), random.nextInt(256))
            canvas.drawCircle(
                random.nextInt(1200).toFloat(),
                random.nextInt(900).toFloat(),
                (80 + random.nextInt(200)).toFloat(),
                paint,
            )
        }
        return bitmap
    }

    private fun flat(colour: Int) = createBitmap(1200, 900).apply { eraseColor(colour) }

    private fun jpeg(bitmap: Bitmap, quality: Int = 95): ByteArray =
        ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.JPEG, quality, it) }.toByteArray()

    private fun add(name: String, bytes: ByteArray, taken: String = "2021:03:04 05:06:00"): Long {
        val values = ContentValues().apply {
            put(MediaColumns.DISPLAY_NAME, name)
            put(MediaColumns.MIME_TYPE, "image/jpeg")
            put(MediaColumns.RELATIVE_PATH, folder)
            put(MediaColumns.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), values)!!
        made += uri
        resolver.openOutputStream(uri)!!.use { it.write(bytes) }
        resolver.openFileDescriptor(uri, "rw")!!.use {
            ExifInterface(it.fileDescriptor).apply {
                setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, taken)
                setAttribute(ExifInterface.TAG_OFFSET_TIME_ORIGINAL, "+00:00")
                saveAttributes()
            }
        }
        resolver.update(uri, ContentValues().apply { put(MediaColumns.IS_PENDING, 0) }, null, null)
        return uri.lastPathSegment!!.toLong()
    }

    private fun shell(command: String): String {
        val output = InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(command)
        return ParcelFileDescriptor.AutoCloseInputStream(output).use { it.readBytes().decodeToString() }
    }

    /** Files of another app, the same but for where they were taken. */
    @Test
    fun aCopyWithAnotherLocationIsNoExactCopy(): Unit = runBlocking {
        val name = "TepalCleanUp-${System.nanoTime()}"
        // In a shared folder, because the shell cannot read the app's own one on Android 11.
        val pictures = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
        val own = File(pictures, "Source-$name.jpg")
        fun place(suffix: String, latitude: Double, longitude: Double) {
            own.writeBytes(jpeg(scene(4)))
            ExifInterface(own).apply {
                setLatLong(latitude, longitude)
                saveAttributes()
            }
            shell("cp ${own.path} /sdcard/Pictures/$name-$suffix.jpg")
            shell("content call --uri content://media/ --method scan_file --arg /storage/emulated/0/Pictures/$name-$suffix.jpg")
        }
        try {
            place("a", 10.0889, 77.0595)
            place("b", 9.9252, 78.1198)
            place("c", 10.0889, 77.0595)
            val items = (MediaStoreReader(resolver).read(binned = false) as MediaState.Ready)
                .items.filter { it.name.startsWith(name) }.sortedBy { it.name }
            assertEquals(3, items.size)
            assertEquals(1, items.map { it.sizeBytes }.distinct().size)
            val reader = AndroidPrintReader(context)
            val (a, b, c) = items.map { reader.digest(it) }
            assertNotNull(a)
            assertNotEquals(a, b)
            assertEquals(a, c)
        } finally {
            own.delete()
            shell("rm -f /sdcard/Pictures/$name-a.jpg /sdcard/Pictures/$name-b.jpg /sdcard/Pictures/$name-c.jpg")
        }
    }

    @Test
    fun copiesAndLookAlikesAreFoundAndNothingElse(): Unit = runBlocking {
        val original = jpeg(scene(1))
        val first = add("a.jpg", original)
        val copy = add("a-copy.jpg", original)
        // The same moment, saved smaller and rougher.
        val near = add("a-near.jpg", jpeg(scene(1).scale(800, 600), 60), "2021:03:04 05:07:00")
        // The same picture a week later is no look-alike.
        add("a-later.jpg", jpeg(scene(1), 70), "2021:03:11 05:06:00")
        add("b.jpg", jpeg(scene(2)))
        add("c.jpg", jpeg(scene(3)), "2021:03:04 05:06:30")
        add("black-1.jpg", jpeg(flat(Color.BLACK), 95))
        add("black-2.jpg", jpeg(flat(Color.BLACK), 50), "2021:03:04 05:06:10")
        add("white.jpg", jpeg(flat(Color.WHITE)))

        val ours = (MediaStoreReader(resolver).read(binned = false) as MediaState.Ready)
            .items.filter { it.album.relativePath == folder }
        assertEquals(9, ours.size)
        val reader = AndroidPrintReader(context)
        val shots = ours.map { it.toShot() }
        val prints = ours.associate { it.id to reader.print(it)!! }
        val byId = ours.associateBy { it.id }
        val digests = sameSize(shots).associate { it.id to reader.digest(byId.getValue(it.id))!! }

        val found = findings(shots, prints, digests, System.currentTimeMillis())

        assertEquals(listOf(setOf(first, copy)), found.exact.map { g -> g.map { it.id }.toSet() })
        val alike = found.lookAlikes.single().map { it.id }.toSet()
        assertEquals(2, alike.size)
        assertEquals(true, near in alike)
        assertEquals(true, alike.any { it == first || it == copy })
    }
}

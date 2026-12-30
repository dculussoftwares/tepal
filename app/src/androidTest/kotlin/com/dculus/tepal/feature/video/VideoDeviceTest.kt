package com.dculus.tepal.feature.video

import android.Manifest
import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.graphics.BitmapFactory
import android.media.MediaExtractor
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Bundle
import android.os.StatFs
import android.provider.MediaStore
import android.provider.MediaStore.MediaColumns
import androidx.exifinterface.media.ExifInterface
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.dculus.tepal.core.data.TepalDatabase
import com.dculus.tepal.core.media.AlbumKey
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.media.changes.AndroidMediaGateway
import com.dculus.tepal.core.media.changes.DefaultMediaChanges
import java.io.File
import java.security.MessageDigest
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

private const val VOLUME = MediaStore.VOLUME_EXTERNAL_PRIMARY
private const val PREFIX = "TepalVideoTest-"
private const val TAKEN = 1_600_000_000_000

/**
 * Trim, save a frame and make smaller with the real codecs and MediaStore, on clips made here.
 *
 * What this cannot show: an emulator's software codecs are not a phone's. HDR, HEVC 4K60, slow motion, variable
 * frame rate and a very large file need a real phone.
 */
@RunWith(AndroidJUnit4::class)
class VideoDeviceTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val resolver: ContentResolver = context.contentResolver
    private val database = Room.inMemoryDatabaseBuilder(context, TepalDatabase::class.java).build()
    private val changes = DefaultMediaChanges(
        AndroidMediaGateway(context), database.journal(), CoroutineScope(SupervisorJob() + Dispatchers.IO),
        Dispatchers.IO, System::currentTimeMillis,
    )
    private val probe = AndroidVideoProbe(context)
    private val exporter = TransformerExporter(context)
    private val saver = VideoSaver(
        context.cacheDir, probe, exporter, changes,
        object : FreeSpace {
            override fun cache() = StatFs(context.cacheDir.path).availableBytes
            override fun volume(name: String): Long? = null
            override fun sameStorage(volume: String) = true
        },
        Dispatchers.IO,
    )
    private val frameSaver = FrameSaver(context, probe, exporter, changes, Dispatchers.IO)
    private val run = System.nanoTime().toString()
    private val folder = "DCIM/$PREFIX$run/"

    @Before
    fun allowLocation() = InstrumentationRegistry.getInstrumentation().uiAutomation
        .grantRuntimePermission(context.packageName, Manifest.permission.ACCESS_MEDIA_LOCATION)

    @After
    fun removeOurOwnTestFiles() {
        inFolder().forEach { resolver.delete(it, everything()) }
        database.close()
    }

    @Test
    fun trimKeepsExactlyTheShownPartWithSoundDateAndPlace() = runBlocking {
        val source = clip("clip.mp4", 640, 360, seconds = 6)
        val before = hash(source.uri)

        // Halfway between two key frames: the cut must not slip back to one.
        val saved = saved(saver.trim(source, TrimRange(2_500, 4_500)) {})

        val made = probe.read(saved)
        assertTrue("length ${made.durationMillis}", abs(made.durationMillis - 2_000) <= 100)
        assertEquals(640 to 360, made.width to made.height)
        assertTrue(made.hasAudio)
        assertEquals(75, frameNumber(frameAt(saved, 0)))
        assertArrayEquals(before, hash(source.uri))
        assertEquals("clip_edited.mp4", column(saved, MediaColumns.DISPLAY_NAME))
        assertEquals(folder, column(saved, MediaColumns.RELATIVE_PATH))
        assertEquals("date taken", TAKEN, column(saved, MediaColumns.DATE_TAKEN)?.toLong())
        assertNotNull("location", location(saved))
        assertEquals(emptyList<File>(), leftovers())
    }

    @Test
    fun trimFromTheStartCopiesTheSamePictureData() = runBlocking {
        val source = clip("clip.mp4", 640, 360, seconds = 6)

        val saved = saved(saver.trim(source, TrimRange(0, 3_000)) {})

        val made = probe.read(saved)
        assertTrue("length ${made.durationMillis}", abs(made.durationMillis - 3_000) <= 100)
        val copied = videoSamples(saved)
        // Not encoded again: every frame of the copy is byte for byte a frame of the original.
        assertEquals(videoSamples(source.uri).take(copied.size), copied)
    }

    @Test
    fun aSilentVideoStaysSilent() = runBlocking {
        val source = clip("silent.mp4", 640, 360, seconds = 4, sound = false)

        val saved = saved(saver.trim(source, TrimRange(1_000, 3_000)) {})

        assertFalse(probe.read(saved).hasAudio)
    }

    @Test
    fun trimKeepsATurnedVideoTurned() = runBlocking {
        val source = clip("turned.mp4", 640, 360, seconds = 4, rotation = 90)

        val saved = saved(saver.trim(source, TrimRange(1_000, 3_000)) {})

        val made = probe.read(saved)
        assertEquals(360 to 640, made.width to made.height)
        assertEquals(30, frameNumber(frameAt(saved, 0), rotation = 90))
    }

    @Test
    fun aSavedFrameIsTheFrameAskedForAtFullSizeAndTheRightWayUp() = runBlocking {
        val source = clip("turned.mp4", 1280, 720, seconds = 4, rotation = 90)
        val before = hash(source.uri)

        // Frame 50 is on screen from 1.667 s.
        val saved = saved(frameSaver.save(source, 50 * 1_000_000L / CLIP_FRAME_RATE))

        val picture = resolver.openInputStream(saved)!!.use(BitmapFactory::decodeStream)!!
        assertEquals(720 to 1280, picture.width to picture.height)
        assertEquals(50, frameNumber(picture, rotation = 90))
        assertArrayEquals(before, hash(source.uri))
        assertEquals("image/jpeg", resolver.getType(saved))
        assertEquals(folder, column(saved, MediaColumns.RELATIVE_PATH))
        assertEquals("date taken", TAKEN + 1_666, column(saved, MediaColumns.DATE_TAKEN)!!.toLong())
        val exif = resolver.openInputStream(MediaStore.setRequireOriginal(saved))!!.use { ExifInterface(it).latLong }
        assertEquals(12.5, exif!![0], 0.001)
        assertEquals(emptyList<File>(), leftovers())
    }

    @Test
    fun aSmallerCopyIsSmallerAsLongAndWithSound() = runBlocking {
        val source = clip("large.mp4", 1280, 720, seconds = 4)
        val before = hash(source.uri)
        val choice = smallerChoices(probe.read(source.uri), source.sizeBytes).single()
        var last = 0f

        val outcome = saver.makeSmaller(source, choice) { last = it }
        val saved = saved(outcome)

        val made = probe.read(saved)
        assertEquals(480, made.shortSide)
        assertTrue(made.width > made.height)
        assertTrue(made.hasAudio)
        assertTrue("length ${made.durationMillis}", abs(made.durationMillis - 4_000) <= 100)
        assertTrue("${(outcome as VideoOutcome.Saved).bytes} of ${source.sizeBytes}", outcome.bytes < source.sizeBytes)
        assertEquals("date taken", TAKEN, column(saved, MediaColumns.DATE_TAKEN)?.toLong())
        assertEquals(1f, last, 0.01f)
        assertArrayEquals(before, hash(source.uri))
    }

    @Test
    fun cancellingLeavesOnlyTheOriginal() = runBlocking {
        val source = clip("large.mp4", 1280, 720, seconds = 8)
        val before = hash(source.uri)
        var progressed = false
        var outcome: VideoOutcome? = null

        val job = launch(Dispatchers.Default) {
            outcome = saver.makeSmaller(source, SmallerChoice(480, 1_000_000, 1_000_000)) { progressed = true }
        }
        while (!progressed && job.isActive) delay(20)
        job.cancelAndJoin()
        delay(500)

        assertEquals("finished before it could be cancelled", null, outcome)
        assertEquals(listOf(source.uri), inFolder())
        assertEquals(emptyList<File>(), leftovers())
        assertArrayEquals(before, hash(source.uri))
    }

    @Test
    fun aDamagedAndAVanishedVideoSaySo() = runBlocking {
        val broken = item(insert("broken.mp4", ByteArray(4_000) { it.toByte() }), 4_000)
        assertEquals(VideoOutcome.Failed(VideoError.Damaged), saver.trim(broken, TrimRange(0, 2_000)) {})

        val gone = clip("gone.mp4", 640, 360, seconds = 2)
        resolver.delete(gone.uri, everything())
        assertEquals(VideoOutcome.Failed(VideoError.Gone), saver.trim(gone, TrimRange(0, 1_000)) {})
        assertEquals(VideoOutcome.Failed(VideoError.Gone), frameSaver.save(gone, 0))
        assertEquals(emptyList<File>(), leftovers())
    }

    private fun saved(outcome: VideoOutcome): Uri =
        (outcome as? VideoOutcome.Saved ?: error("not saved: $outcome")).uri

    private fun clip(
        name: String,
        width: Int,
        height: Int,
        seconds: Int,
        rotation: Int = 0,
        sound: Boolean = true,
    ): MediaItem {
        val file = File.createTempFile("clip", ".mp4", context.cacheDir)
        try {
            writeClip(file, width, height, seconds, rotation, sound = sound)
            val bytes = file.readBytes()
            return item(insert(name, bytes), bytes.size.toLong())
        } finally {
            file.delete()
        }
    }

    private fun insert(name: String, bytes: ByteArray): Uri {
        val values = ContentValues().apply {
            put(MediaColumns.DISPLAY_NAME, name)
            put(MediaColumns.MIME_TYPE, "video/mp4")
            put(MediaColumns.RELATIVE_PATH, folder)
            put(MediaColumns.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Video.Media.getContentUri(VOLUME), values)!!
        resolver.openOutputStream(uri)!!.use { it.write(bytes) }
        resolver.update(uri, ContentValues().apply { put(MediaColumns.IS_PENDING, 0) }, null, null)
        return uri
    }

    private fun item(uri: Uri, size: Long) = MediaItem(
        id = ContentUris.parseId(uri), uri = uri, isVideo = true, name = column(uri, MediaColumns.DISPLAY_NAME)!!,
        mimeType = "video/mp4", album = AlbumKey(VOLUME, folder), albumName = "test", takenAtMillis = TAKEN,
        modifiedAtSeconds = column(uri, MediaColumns.DATE_MODIFIED)!!.toLong(), sizeBytes = size, width = 0,
        height = 0, durationMillis = 0, isFavourite = false,
    )

    private fun everything() = Bundle().apply {
        putInt(MediaStore.QUERY_ARG_MATCH_PENDING, MediaStore.MATCH_INCLUDE)
        putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_INCLUDE)
    }

    /** Also pending files, so a half written one would be seen. */
    private fun inFolder(): List<Uri> {
        val arguments = everything().apply {
            putString(ContentResolver.QUERY_ARG_SQL_SELECTION, "${MediaColumns.RELATIVE_PATH} LIKE ?")
            putStringArray(ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, arrayOf("%$PREFIX$run%"))
        }
        val files = MediaStore.Files.getContentUri(VOLUME)
        return resolver.query(files, arrayOf(MediaColumns._ID, MediaColumns.MIME_TYPE), arguments, null)!!.use {
            buildList {
                while (it.moveToNext()) {
                    val kind = if (it.getString(1).startsWith("video")) "video" else "images"
                    add(ContentUris.withAppendedId(Uri.parse("content://media/$VOLUME/$kind/media"), it.getLong(0)))
                }
            }
        }
    }

    private fun column(uri: Uri, name: String): String? =
        resolver.query(uri, arrayOf(name), null, null, null)!!.use { if (it.moveToFirst()) it.getString(0) else null }

    private fun leftovers() = File(context.cacheDir, VIDEO_CACHE).listFiles().orEmpty().toList()

    private fun hash(uri: Uri): ByteArray = resolver.openInputStream(MediaStore.setRequireOriginal(uri))!!.use {
        MessageDigest.getInstance("SHA-256").digest(it.readBytes())
    }

    private fun frameAt(uri: Uri, micros: Long) = MediaMetadataRetriever().use {
        it.setDataSource(context, uri)
        it.getFrameAtTime(micros, MediaMetadataRetriever.OPTION_CLOSEST)!!
    }

    private fun location(uri: Uri) = MediaMetadataRetriever().use {
        it.setDataSource(context, MediaStore.setRequireOriginal(uri))
        it.extractMetadata(MediaMetadataRetriever.METADATA_KEY_LOCATION)
    }

    /** A fingerprint of each frame's compressed bytes, in order. */
    private fun videoSamples(uri: Uri): List<Int> {
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(context, uri, null)
            val track = (0 until extractor.trackCount).first {
                extractor.getTrackFormat(it).getString("mime")!!.startsWith("video/")
            }
            extractor.selectTrack(track)
            val buffer = java.nio.ByteBuffer.allocate(4 shl 20)
            return buildList {
                while (true) {
                    val size = extractor.readSampleData(buffer, 0)
                    if (size < 0) break
                    val bytes = ByteArray(size).also { buffer.get(it); buffer.clear() }
                    // Start codes or lengths may differ between containers; the end of the frame does not.
                    add(bytes.copyOfRange(maxOf(0, size - 64), size).contentHashCode())
                    extractor.advance()
                }
            }
        } finally {
            extractor.release()
        }
    }
}

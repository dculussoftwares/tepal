package com.dculus.tepal.feature.video

import android.content.IntentSender
import android.net.Uri
import com.dculus.tepal.core.media.AlbumKey
import com.dculus.tepal.core.media.CopyFormat
import com.dculus.tepal.core.media.FailureReason
import com.dculus.tepal.core.media.MediaChanges
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.media.SaveResult
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.OutputStream
import java.lang.reflect.Proxy
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

private val SOURCE = Uri.parse("content://media/external_primary/video/media/7")
private val COPY = Uri.parse("content://media/external_primary/video/media/8")

private fun video(size: Long = 1_000) = MediaItem(
    id = 7, uri = SOURCE, isVideo = true, name = "clip.mp4", mimeType = "video/mp4",
    album = AlbumKey("external_primary", "DCIM/Camera/"), albumName = "Camera", takenAtMillis = 1_700_000_000_000,
    modifiedAtSeconds = 1_700_000_000, sizeBytes = size, width = 1920, height = 1080, durationMillis = 10_000,
    isFavourite = false,
)

/** Only saving a copy; anything else must not be called by the saver. */
private class FakeSaving(var fails: FailureReason? = null) {
    var saved: ByteArray? = null
    var asked: MediaItem? = null

    val changes: MediaChanges = object : MediaChanges by unused() {
        override fun canKeepLocation() = false

        override suspend fun saveCopy(source: MediaItem, output: CopyFormat, write: suspend (OutputStream) -> Unit): SaveResult {
            asked = source
            fails?.let { return SaveResult.Failed(it) }
            saved = ByteArrayOutputStream().also { write(it) }.toByteArray()
            return SaveResult.Saved(COPY)
        }
    }

    private companion object {
        fun unused(): MediaChanges = Proxy.newProxyInstance(
            MediaChanges::class.java.classLoader,
            arrayOf(MediaChanges::class.java),
        ) { _, method, _ -> error("not expected: ${method.name}") } as MediaChanges
    }
}

@RunWith(RobolectricTestRunner::class)
class VideoSaverTest {
    @get:Rule val folder = TemporaryFolder()

    private val saving = FakeSaving()
    private var source = info(duration = 10_000)
    private var made = info(duration = 5_000)
    private var sourceProblem: VideoError? = null
    private var written = 300
    private var jobs = mutableListOf<ExportJob>()
    private var free: Long = Long.MAX_VALUE
    private var export: suspend (File) -> Unit = { it.writeBytes(ByteArray(written)) }

    private fun saver() = VideoSaver(
        folder.root,
        { uri ->
            if (uri == SOURCE) sourceProblem?.let { throw VideoFailure(it) }
            if (uri == SOURCE) source else made
        },
        { job, output, _ ->
            jobs += job
            export(output)
        },
        saving.changes,
        object : FreeSpace {
            override fun cache() = free
            override fun volume(name: String) = free
            override fun sameStorage(volume: String) = true
        },
        Dispatchers.Unconfined,
    )

    private fun leftovers() = File(folder.root, "video").listFiles().orEmpty().toList()

    private fun trim(range: TrimRange = TrimRange(2_000, 7_000)) = runBlocking { saver().trim(video(), range) {} }

    @Test
    fun `a trimmed copy is checked, saved and its cache file removed`() {
        val outcome = trim()

        assertEquals(VideoOutcome.Saved(COPY, 300), outcome)
        assertEquals(300, saving.saved!!.size)
        assertEquals(300L, saving.asked!!.sizeBytes)
        assertEquals(2_000L to 7_000L, jobs.single().startMillis to jobs.single().endMillis)
        assertEquals(emptyList<File>(), leftovers())
    }

    @Test
    fun `a copy that lost its HDR says so, and one that kept it does not`() {
        source = source.copy(isHdr = true)
        assertEquals(VideoOutcome.Saved(COPY, 300, lostHdr = true), trim())

        made = made.copy(isHdr = true)
        assertEquals(VideoOutcome.Saved(COPY, 300), trim())
    }

    @Test
    fun `a saved copy that is gone does not open`() = runBlocking {
        assertTrue(saver().opens(COPY))
        sourceProblem = VideoError.Gone
        assertEquals(false, saver().opens(SOURCE))
    }

    @Test
    fun `no silent track is added to a video without sound`() {
        source = info(duration = 10_000, hasAudio = false)
        made = info(duration = 5_000, hasAudio = false)

        trim()

        assertTrue(jobs.single().removeAudio)
    }

    @Test
    fun `a trim to the end of the video does not clip the end`() {
        made = info(duration = 8_000)

        trim(TrimRange(2_000, 10_000))

        assertEquals(null, jobs.single().endMillis)
    }

    @Test
    fun `a copy of the wrong length is thrown away`() {
        made = info(duration = 8_000)

        assertEquals(VideoOutcome.Failed(VideoError.NotVerified), trim())
        assertEquals(null, saving.saved)
        assertEquals(emptyList<File>(), leftovers())
    }

    @Test
    fun `a smaller copy that is not smaller is thrown away`() {
        made = info(duration = 10_000, width = 1280, height = 720)
        written = 1_000

        val outcome = runBlocking { saver().makeSmaller(video(size = 1_000), SmallerChoice(720, 1, 500)) {} }

        assertEquals(VideoOutcome.Failed(VideoError.NotSmaller), outcome)
        assertEquals(null, saving.saved)
    }

    @Test
    fun `without room nothing is started`() {
        free = 1_000

        assertEquals(VideoOutcome.Failed(VideoError.NoSpace), trim())
        assertTrue(jobs.isEmpty())
    }

    @Test
    fun `a vanished or protected video is named as such`() {
        sourceProblem = VideoError.Gone
        assertEquals(VideoOutcome.Failed(VideoError.Gone), trim())
        sourceProblem = VideoError.Protected
        assertEquals(VideoOutcome.Failed(VideoError.Protected), trim())
    }

    @Test
    fun `a failed export and a failed save leave no cache file`() {
        export = {
            it.writeBytes(ByteArray(10))
            throw VideoFailure(VideoError.Unsupported)
        }
        assertEquals(VideoOutcome.Failed(VideoError.Unsupported), trim())
        assertEquals(emptyList<File>(), leftovers())

        export = { it.writeBytes(ByteArray(written)) }
        saving.fails = FailureReason.NoSpace
        assertEquals(VideoOutcome.Failed(VideoError.NoSpace), trim())
        assertEquals(emptyList<File>(), leftovers())
    }

    @Test
    fun `cancelling saves nothing and leaves no cache file`() = runBlocking {
        export = {
            it.writeBytes(ByteArray(10))
            awaitCancellation()
        }
        var outcome: VideoOutcome? = null
        val job = launch(Dispatchers.Unconfined) { outcome = saver().trim(video(), TrimRange(2_000, 7_000)) {} }
        yield()
        job.cancelAndJoin()

        assertEquals(null, outcome)
        assertEquals(null, saving.saved)
        assertEquals(emptyList<File>(), leftovers())
    }

    @Test
    fun `what an earlier run left is removed at start`() {
        val old = File(folder.root, "video/abc").apply { mkdirs() }
        File(old, "video.mp4").writeBytes(ByteArray(5))

        clearVideoLeftovers(folder.root)
        repeat(100) { if (old.exists()) Thread.sleep(10) }

        assertEquals(emptyList<File>(), leftovers())
    }
}

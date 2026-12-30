package com.dculus.tepal.core.media.changes

import com.dculus.tepal.core.media.CopyFormat
import com.dculus.tepal.core.media.FailureReason
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.media.SaveResult
import com.dculus.tepal.core.media.changes.FakeGateway.Companion.SD
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.IOException
import java.io.OutputStream

private val JPEG = CopyFormat("image/jpeg", "jpg")
private val EDITED = "the edited picture".toByteArray()

@RunWith(RobolectricTestRunner::class)
class SaveCopyTest {
    private val write: suspend (OutputStream) -> Unit = { it.write(EDITED) }

    private fun Harness.save(item: MediaItem, writer: suspend (OutputStream) -> Unit = write) =
        runBlocking { changes().saveCopy(item, JPEG, writer) }

    private fun Harness.saved(result: SaveResult) = gateway.files.getValue((result as SaveResult.Saved).uri)

    @Test
    fun savesBesideTheSourceWithoutTouchingIt() {
        val h = Harness()
        val item = h.gateway.add("IMG_1234.jpg")
        val original = h.gateway.files.getValue(item.uri).bytes.clone()

        val saved = h.saved(h.save(item))

        assertEquals("IMG_1234_edited.jpg", saved.name)
        assertEquals("DCIM/Camera/", saved.relativePath)
        assertFalse(saved.isPending)
        assertArrayEquals(EDITED, saved.bytes)
        assertArrayEquals(original, h.gateway.files.getValue(item.uri).bytes)
        runBlocking { assertTrue(h.entries().isEmpty()) }
    }

    @Test
    fun namesDoNotClash() {
        val h = Harness()
        val item = h.gateway.add("IMG_1.png")

        val names = List(3) { h.saved(h.save(item)).name }

        assertEquals(listOf("IMG_1_edited.jpg", "IMG_1_edited_2.jpg", "IMG_1_edited_3.jpg"), names)
    }

    @Test
    fun sourceInAFolderWeCannotWriteToSavesInPictures() {
        val h = Harness()
        val item = h.gateway.add("a.jpg", path = "Download/", volume = SD)

        val saved = h.saved(h.save(item))

        assertEquals("Pictures/", saved.relativePath)
        assertEquals(SD, saved.volume)
    }

    @Test
    fun writerThatThrowsLeavesNothing() {
        val h = Harness()
        val item = h.gateway.add("a.jpg")

        val result = h.save(item) {
            it.write(1)
            throw IllegalStateException("encoder failed")
        }

        assertEquals(SaveResult.Failed(FailureReason.CouldNotWrite), result)
        assertEquals(setOf(item.uri), h.gateway.files.keys)
    }

    @Test
    fun writerThatWritesNothingLeavesNothing() {
        val h = Harness()
        val item = h.gateway.add("a.jpg")

        assertEquals(SaveResult.Failed(FailureReason.CouldNotWrite), h.save(item) {})
        assertEquals(setOf(item.uri), h.gateway.files.keys)
    }

    @Test
    fun writerThatClosesTheStreamStillSaves() {
        val h = Harness()
        val result = h.save(h.gateway.add("a.jpg")) { stream -> stream.use { it.write(EDITED) } }
        assertArrayEquals(EDITED, h.saved(result).bytes)
    }

    @Test
    fun cancelledWriterLeavesNothing() = runBlocking {
        val h = Harness()
        val item = h.gateway.add("a.jpg")
        val writing = CompletableDeferred<Unit>()
        var cancelled = false
        val job = launch {
            try {
                h.changes().saveCopy(item, JPEG) {
                    it.write(1)
                    writing.complete(Unit)
                    awaitCancellation()
                }
            } catch (e: CancellationException) {
                cancelled = true
                throw e
            }
        }
        writing.await()
        job.cancelAndJoin()

        assertTrue(cancelled)
        assertEquals(setOf(item.uri), h.gateway.files.keys)
        assertTrue(h.entries().isEmpty())
    }

    @Test
    fun corruptionAndFullDiskAreCaught() {
        val h = Harness()
        val item = h.gateway.add("a.jpg")
        h.gateway.corruptWrites = true
        assertEquals(SaveResult.Failed(FailureReason.NotVerified), h.save(item))
        h.gateway.corruptWrites = false
        h.gateway.diskFullAfter = 4
        assertEquals(SaveResult.Failed(FailureReason.NoSpace), h.save(item))
        h.gateway.free[item.album.volume] = 10
        assertEquals(SaveResult.Failed(FailureReason.NoSpace), h.save(item))
        assertEquals(setOf(item.uri), h.gateway.files.keys)
    }

    @Test
    fun failureAtEveryStep() {
        val clean = Harness()
        clean.save(clean.gateway.add("a.jpg"))
        val total = clean.steps.count

        for (n in 1..total) {
            val h = Harness()
            val item = h.gateway.add("a.jpg")
            val original = h.gateway.files.getValue(item.uri).bytes.clone()
            h.steps.failAt = n
            val result = h.save(item)
            val at = "step $n ${clean.steps.names[n - 1]}"

            assertArrayEquals(at, original, h.gateway.files.getValue(item.uri).bytes)
            val known = runBlocking { h.entries() }.mapNotNull { it.destinationUri }
            h.gateway.pendingFiles().keys.forEach { assertTrue("$at left $it", it.toString() in known) }
            val copies = h.gateway.publishedCopies().values
            when (result) {
                is SaveResult.Saved -> assertArrayEquals(at, EDITED, h.saved(result).bytes)
                is SaveResult.Failed -> assertTrue(at, copies.all { it.bytes.contentEquals(EDITED) })
            }

            h.steps.revive()
            assertTrue(at, runBlocking { h.recovery().run() }.isEmpty())
            assertTrue(at, h.gateway.pendingFiles().isEmpty())
        }
    }

    @Test
    fun killAfterEveryStepThenRecoverTwice() {
        val clean = Harness()
        clean.save(clean.gateway.add("a.jpg"))

        for (n in 1..clean.steps.count) {
            val h = Harness()
            val item = h.gateway.add("a.jpg")
            val original = h.gateway.files.getValue(item.uri).bytes.clone()
            h.steps.killAfter = n
            try {
                h.save(item)
            } catch (_: Killed) {
            }
            h.steps.revive()
            val at = "killed after step $n ${clean.steps.names[n - 1]}"

            repeat(2) {
                assertTrue(at, runBlocking { h.recovery().run() }.isEmpty())
                assertArrayEquals(at, original, h.gateway.files.getValue(item.uri).bytes)
                assertTrue(at, h.gateway.pendingFiles().isEmpty())
                assertTrue(at, h.gateway.publishedCopies().values.all { it.bytes.contentEquals(EDITED) })
            }
        }
    }

    @Test
    fun writerThatSwallowsAFailedWriteIsNotTrusted() {
        val h = Harness()
        val item = h.gateway.add("a.jpg")
        h.gateway.diskFullAfter = 4

        val result = h.save(item) { stream ->
            // Bitmap.compress reports a failed write only by its return value.
            runCatching {
                stream.write(EDITED, 0, 4)
                stream.write(EDITED, 4, EDITED.size - 4)
            }
        }

        assertEquals(SaveResult.Failed(FailureReason.NoSpace), result)
        assertEquals(setOf(item.uri), h.gateway.files.keys)
    }

    @Test
    fun ioErrorFromTheWriterIsReported() {
        val h = Harness()
        val result = h.save(h.gateway.add("a.jpg")) { throw IOException("boom") }
        assertEquals(SaveResult.Failed(FailureReason.CouldNotWrite), result)
    }
}

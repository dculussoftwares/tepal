package com.dculus.tepal.core.media.changes

import com.dculus.tepal.core.media.AlbumKey
import com.dculus.tepal.core.media.FailureReason
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.media.TransferResult
import com.dculus.tepal.core.media.changes.FakeGateway.Companion.PRIMARY
import com.dculus.tepal.core.media.changes.FakeGateway.Companion.SD
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The last check before the originals of a move go in the bin. */
@RunWith(RobolectricTestRunner::class)
class MoveCompletionTest {
    private val h = Harness()
    private val changes = h.changes()
    private lateinit var item: MediaItem

    private fun move(volume: String = PRIMARY): TransferResult = runBlocking {
        item = h.gateway.add("a.jpg")
        changes.move(listOf(item), AlbumKey(volume, "Pictures/Trip/"))
        changes.result()
    }

    private fun kept(result: TransferResult) = runBlocking { changes.originalsToBinRequest(result.id) }

    private fun assertKept(result: TransferResult, reason: FailureReason) {
        val completion = kept(result)
        assertEquals(mapOf(item.uri to reason), completion.kept)
        assertNull(completion.request)
        assertTrue(h.gateway.trashed.isEmpty())
    }

    @Test
    fun unchangedOriginalWithItsCopyGoesToTheBin() {
        val result = move()
        val completion = kept(result)

        assertNotNull(completion.request)
        assertEquals(1, completion.left)
        assertEquals(listOf(listOf(item.uri)), h.gateway.trashed)
        assertTrue(completion.kept.isEmpty())
    }

    @Test
    fun copyDeletedKeepsTheOriginal() {
        val result = move()
        h.gateway.files.remove(result.copied.single())
        assertKept(result, FailureReason.NotVerified)
    }

    @Test
    fun copyBinnedKeepsTheOriginal() {
        val result = move()
        h.gateway.files.getValue(result.copied.single()).isTrashed = true
        assertKept(result, FailureReason.NotVerified)
    }

    @Test
    fun copyRewrittenKeepsTheOriginal() {
        val result = move()
        h.gateway.files.getValue(result.copied.single()).apply { bytes[0] = 0; modifiedSeconds++ }
        assertKept(result, FailureReason.NotVerified)
    }

    @Test
    fun copyOnRemovedCardKeepsTheOriginal() {
        val result = move(SD)
        h.gateway.volumes.remove(SD)
        assertKept(result, FailureReason.NotVerified)
    }

    @Test
    fun originalEditedSinceTheCopyIsKept() {
        val result = move()
        h.gateway.files.getValue(item.uri).modifiedSeconds++
        assertKept(result, FailureReason.SourceChanged)
    }

    @Test
    fun originalGrownSinceTheCopyIsKept() {
        val result = move()
        h.gateway.files.getValue(item.uri).bytes += 1
        assertKept(result, FailureReason.SourceChanged)
    }

    @Test
    fun aLargeMoveMakesOneRequestAtATime() = runBlocking {
        val small = h.changes(requestLimit = 2)
        val items = List(5) { h.gateway.add("$it.jpg") }
        small.move(items, AlbumKey(PRIMARY, "Pictures/Trip/"))
        val id = small.result().id
        val steps = List(4) {
            h.gateway.trashed.clear()
            val step = small.originalsToBinRequest(id)
            // Android cancels an earlier request when another one is made.
            assertTrue(h.gateway.trashed.size <= 1)
            h.gateway.trashed.flatten().forEach { uri -> h.gateway.files.getValue(uri).isTrashed = true }
            step.binned to step.left
        }

        assertEquals(listOf(0 to 5, 2 to 3, 4 to 1, 5 to 0), steps)
        assertNull(small.originalsToBinRequest(id).request)
    }

    @Test
    fun answeringClosesTheJournal() = runBlocking {
        val result = move()
        changes.onOriginalsHandled(result.id, binned = false)

        assertTrue(h.entries().isEmpty())
        assertNull(changes.originalsToBinRequest(result.id).request)
    }

    @Test
    fun restartAfterAndroidBinnedTheOriginalsAsksNothingMore() = runBlocking {
        move()
        h.gateway.files.getValue(item.uri).isTrashed = true
        val reported = h.recovery().run().single()

        assertTrue(reported.originalsToBin.isEmpty())
        assertEquals(1, reported.copied.size)
        assertTrue(h.entries().isEmpty())
    }
}

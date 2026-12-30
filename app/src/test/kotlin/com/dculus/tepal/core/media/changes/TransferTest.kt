package com.dculus.tepal.core.media.changes

import com.dculus.tepal.core.data.EntryState
import com.dculus.tepal.core.media.AlbumKey
import com.dculus.tepal.core.media.FailureReason
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.media.TransferResult
import com.dculus.tepal.core.media.changes.FakeGateway.Companion.PRIMARY
import com.dculus.tepal.core.media.changes.FakeGateway.Companion.SD
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

private val TRIP = AlbumKey(PRIMARY, "Pictures/Trip/")

@RunWith(RobolectricTestRunner::class)
class TransferTest {
    private fun Harness.run(items: List<MediaItem>, move: Boolean, to: AlbumKey = TRIP) = runBlocking {
        val changes = changes()
        assertTrue(if (move) changes.move(items, to) else changes.copy(items, to))
        changes.result()
    }

    private fun Harness.copyOf(result: TransferResult) = gateway.files.getValue(result.copied.single())

    @Test
    fun copyKeepsBytesNameDatesAndPublishes() {
        val h = Harness()
        val item = h.gateway.add("IMG_1.jpg")
        val result = h.run(listOf(item), move = false)

        val copy = h.copyOf(result)
        assertEquals("IMG_1.jpg", copy.name)
        assertEquals("Pictures/Trip/", copy.relativePath)
        assertArrayEquals(h.gateway.files.getValue(item.uri).bytes, copy.bytes)
        assertEquals(1_000, copy.modifiedSeconds)
        assertEquals(500_000L, copy.takenAtMillis)
        assertFalse(copy.isPending)
        assertTrue(result.originalsToBin.isEmpty())
        assertTrue(result.failures.isEmpty())
        assertFalse(result.cancelled)
        runBlocking { assertTrue(h.entries().isEmpty()) }
        assertNull(h.changes().transfer.value)
    }

    @Test
    fun moveReturnsTheOriginalsAndBinsNothingItself() {
        val h = Harness()
        val item = h.gateway.add("IMG_1.jpg")
        val result = h.run(listOf(item), move = true)

        assertEquals(listOf(item.uri), result.originalsToBin)
        assertFalse(h.gateway.files.getValue(item.uri).isTrashed)
        assertTrue(h.gateway.trashed.isEmpty())
        runBlocking { assertEquals(EntryState.DONE, h.entries().single().state) }
    }

    @Test
    fun nameClashNeverOverwrites() {
        val h = Harness()
        val there = h.gateway.add("IMG_1.jpg", "other".toByteArray(), path = "Pictures/Trip/")
        val item = h.gateway.add("IMG_1.jpg")
        val result = h.run(listOf(item), move = false)

        assertEquals("IMG_1 (1).jpg", h.copyOf(result).name)
        assertArrayEquals("other".toByteArray(), h.gateway.files.getValue(there.uri).bytes)
    }

    @Test
    fun failureAtEveryStepOfCopy() = failEveryStep(move = false)

    @Test
    fun failureAtEveryStepOfMove() = failEveryStep(move = true)

    private fun failEveryStep(move: Boolean) {
        fun setUp() = Harness().apply { gateway.readOriginal = true }
        fun item(h: Harness) = h.gateway.add("IMG_1.jpg") { isFavourite = true }

        val clean = setUp()
        clean.run(listOf(item(clean)), move)
        val total = clean.steps.count
        assertTrue(total > 15)

        for (n in 1..total) {
            val h = setUp()
            val source = item(h)
            val original = h.gateway.files.getValue(source.uri).bytes.clone()
            h.steps.failAt = n
            val result = h.run(listOf(source), move)
            val at = "step $n ${h.steps.names[n - 1]}"

            val file = h.gateway.files.getValue(source.uri)
            assertArrayEquals(at, original, file.bytes)
            assertFalse(at, file.isTrashed)
            assertTrue(at, h.gateway.trashed.isEmpty() && h.gateway.deleted.isEmpty())
            val known = runBlocking { h.entries() }.mapNotNull { it.destinationUri }
            h.gateway.pendingFiles().keys.forEach { assertTrue("$at left $it", it.toString() in known) }
            assertTrue("$at: nothing reported", result.copied.isNotEmpty() || result.failures.isNotEmpty())
            if (result.copied.isEmpty()) assertTrue(at, result.originalsToBin.isEmpty())
            result.copied.forEach {
                assertArrayEquals(at, original, h.gateway.files.getValue(it).bytes)
                assertFalse(at, h.gateway.files.getValue(it).isPending)
            }
            if (result.originalsToBin.isNotEmpty()) assertEquals(at, 1, result.copied.size)
            assertTrue(at, h.gateway.publishedCopies().values.all { it.bytes.contentEquals(original) })

            // The next start finishes any clean-up, and does not report the failure a second time.
            h.steps.revive()
            val later = runBlocking { h.recovery().run() }
            assertTrue(at, later.all { it.failures.isEmpty() })
            h.assertRecovered(mapOf(source.uri to original), at)
        }
    }

    @Test
    fun killAfterEveryStepOfCopyThenRecoverTwice() = killEveryStep(move = false)

    @Test
    fun killAfterEveryStepOfMoveThenRecoverTwice() = killEveryStep(move = true)

    private fun killEveryStep(move: Boolean) {
        val clean = Harness()
        clean.run(listOf(clean.gateway.add("IMG_1.jpg"), clean.gateway.add("IMG_2.jpg")), move)
        val total = clean.steps.count
        val states = clean.steps.names.filter { it.startsWith("journal:") }.toSet()
        assertTrue(states.containsAll(listOf("plan", "INSERTING", "COPYING", "PUBLISHING", "DONE").map { "journal:$it" }))

        for (n in 1..total) {
            val h = Harness()
            val items = listOf(h.gateway.add("IMG_1.jpg"), h.gateway.add("IMG_2.jpg"))
            val originals = items.associate { it.uri to h.gateway.files.getValue(it.uri).bytes.clone() }
            val at = "killed after step $n ${clean.steps.names[n - 1]}"
            h.killDuring(n) { if (move) it.move(items, TRIP) else it.copy(items, TRIP) }

            val first = runBlocking { h.recovery().run() }
            h.assertRecovered(originals, at)
            val second = runBlocking { h.recovery().run() }
            h.assertRecovered(originals, "$at, twice")
            if (move) {
                assertEquals(at, first.flatMap { it.originalsToBin }, second.flatMap { it.originalsToBin })
            } else {
                assertTrue(at, second.isEmpty())
            }
            first.flatMap { it.originalsToBin }.forEach { uri ->
                assertTrue(at, h.gateway.publishedCopies().values.any { it.bytes.contentEquals(originals[uri]) })
            }
        }
    }

    private fun Harness.killDuring(step: Int, start: (DefaultMediaChanges) -> Unit) = runBlocking {
        steps.killAfter = step
        val changes = changes()
        start(changes)
        changes.awaitIdle()
        assertTrue(steps.dead)
        steps.revive()
    }

    private fun Harness.assertRecovered(originals: Map<android.net.Uri, ByteArray>, at: String) {
        originals.forEach { (uri, bytes) ->
            assertArrayEquals(at, bytes, gateway.files.getValue(uri).bytes)
            assertFalse(at, gateway.files.getValue(uri).isTrashed)
        }
        assertTrue("$at: ${gateway.pendingFiles().values.map { it.name }}", gateway.pendingFiles().isEmpty())
        gateway.publishedCopies().values.forEach { copy ->
            assertTrue(at, originals.values.any { it.contentEquals(copy.bytes) })
        }
    }

    @Test
    fun recoveryThatIsItselfKilledCanRunAgain() {
        // Die while writing, then die at every step of the recovery that follows.
        fun killedMidCopy(): Pair<Harness, MediaItem> {
            val clean = Harness()
            clean.run(listOf(clean.gateway.add("IMG_1.jpg")), move = true)
            val h = Harness()
            val item = h.gateway.add("IMG_1.jpg")
            h.killDuring(clean.steps.names.indexOf("write") + 1) { it.move(listOf(item), TRIP) }
            return h to item
        }
        val (probe, _) = killedMidCopy()
        val before = probe.steps.count
        runBlocking { probe.recovery().run() }
        val length = probe.steps.count - before
        assertTrue(length > 1)

        for (n in 1..length) {
            val (h, item) = killedMidCopy()
            val original = h.gateway.files.getValue(item.uri).bytes.clone()
            h.steps.killAfter = h.steps.count + n
            runBlocking {
                try {
                    h.recovery().run()
                } catch (_: Killed) {
                }
                h.steps.revive()
                h.recovery().run()
            }
            h.assertRecovered(mapOf(item.uri to original), "recovery killed at $n")
        }
    }

    @Test
    fun recoveryRemovesOnlyItsOwnUnfinishedFiles() {
        val h = Harness()
        val published = h.gateway.add("IMG_1.jpg", path = "Pictures/Trip/") { isOwn = true }
        val othersPending = h.gateway.add("IMG_1.jpg", path = "Pictures/Trip/") { isPending = true }
        val item = h.gateway.add("IMG_1.jpg")
        val clean = Harness()
        clean.run(listOf(clean.gateway.add("IMG_1.jpg")), move = false)
        h.killDuring(clean.steps.names.indexOf("insertPending") + 1) { it.copy(listOf(item), TRIP) }
        assertEquals(1, h.gateway.pendingFiles().size)

        runBlocking { h.recovery().run() }

        assertEquals(setOf(published.uri, othersPending.uri, item.uri), h.gateway.files.keys)
    }

    @Test
    fun cleanUpThatFailsIsRememberedAndDoneLater() {
        val h = Harness()
        val item = h.gateway.add("big.mp4", path = "DCIM/Camera/")
        h.steps.hooks["sync"] = { h.gateway.volumes.remove(SD) }
        val result = h.run(listOf(item), move = true, to = AlbumKey(SD, "DCIM/Camera/"))

        assertEquals(mapOf(item.uri to FailureReason.StorageRemoved), result.failures)
        assertEquals(EntryState.CLEANUP, runBlocking { h.entries() }.single().state)
        assertEquals(1, h.gateway.pendingFiles().size)

        runBlocking { h.recovery().run() }
        assertEquals("card still out", 1, runBlocking { h.entries() }.size)

        h.gateway.volumes.add(SD)
        runBlocking { h.recovery().run() }
        assertTrue(h.gateway.pendingFiles().isEmpty())
        assertTrue(runBlocking { h.entries() }.isEmpty())
    }

    @Test
    fun fullDiskIsNoticedBeforeAnythingIsWritten() {
        val h = Harness()
        h.gateway.free[PRIMARY] = 1_000
        val item = h.gateway.add("IMG_1.jpg")
        val result = h.run(listOf(item), move = false)

        assertEquals(mapOf(item.uri to FailureReason.NoSpace), result.failures)
        assertFalse("insertPending" in h.steps.names)
    }

    @Test
    fun fullDiskInTheMiddleKeepsWhatWasDone() {
        val h = Harness()
        val small = h.gateway.add("a.jpg", ByteArray(8) { 1 })
        val big = h.gateway.add("b.jpg", ByteArray(64) { 2 })
        h.gateway.diskFullAfter = 16
        val result = h.run(listOf(small, big), move = true)

        assertEquals(listOf(small.uri), result.originalsToBin)
        assertEquals(mapOf(big.uri to FailureReason.NoSpace), result.failures)
        assertTrue(h.gateway.pendingFiles().isEmpty())
    }

    @Test
    fun removedCardAsTargetAndAsSource() {
        val h = Harness()
        val onPhone = h.gateway.add("a.jpg")
        val onCard = h.gateway.add("b.jpg", volume = SD)
        h.gateway.volumes.remove(SD)

        assertEquals(
            mapOf(onPhone.uri to FailureReason.StorageRemoved),
            h.run(listOf(onPhone), move = true, to = AlbumKey(SD, "DCIM/")).failures,
        )
        assertEquals(mapOf(onCard.uri to FailureReason.StorageRemoved), h.run(listOf(onCard), move = true).failures)
    }

    @Test
    fun cardRemovedWhileReadingFromIt() {
        val h = Harness()
        val onCard = h.gateway.add("b.jpg", volume = SD)
        h.steps.hooks["read"] = { h.gateway.volumes.remove(SD) }
        val result = h.run(listOf(onCard), move = true)

        assertEquals(mapOf(onCard.uri to FailureReason.StorageRemoved), result.failures)
        assertTrue(h.gateway.pendingFiles().isEmpty())
    }

    @Test
    fun sourceDeletedBeforeAndDuringTheCopy() {
        val h = Harness()
        val gone = h.gateway.add("a.jpg")
        h.gateway.files.remove(gone.uri)
        assertEquals(mapOf(gone.uri to FailureReason.SourceMissing), h.run(listOf(gone), move = true).failures)

        val vanishing = h.gateway.add("b.jpg")
        h.steps.hooks["sync"] = { h.gateway.files.remove(vanishing.uri) }
        val result = h.run(listOf(vanishing), move = true)
        assertEquals(mapOf(vanishing.uri to FailureReason.SourceMissing), result.failures)
        assertTrue(h.gateway.files.isEmpty())
    }

    @Test
    fun sourceChangedMidway() {
        val h = Harness()
        val item = h.gateway.add("a.jpg")
        h.steps.hooks["sync"] = {
            h.gateway.files.getValue(item.uri).apply { bytes += 1; modifiedSeconds++ }
        }
        val result = h.run(listOf(item), move = false)

        assertEquals(mapOf(item.uri to FailureReason.SourceChanged), result.failures)
        assertTrue(h.gateway.publishedCopies().isEmpty() && h.gateway.pendingFiles().isEmpty())
    }

    @Test
    fun sourceRewrittenWithoutATraceIsCaughtBeforeAMove() {
        val h = Harness()
        val item = h.gateway.add("a.jpg")
        h.steps.hooks["sync"] = { h.gateway.files.getValue(item.uri).bytes[0] = 'X'.code.toByte() }
        val result = h.run(listOf(item), move = true)

        assertEquals(mapOf(item.uri to FailureReason.SourceChanged), result.failures)
        assertTrue(result.originalsToBin.isEmpty())
    }

    @Test
    fun corruptedWriteIsCaughtByTheHash() {
        val h = Harness()
        val item = h.gateway.add("a.jpg")
        h.gateway.corruptWrites = true
        val result = h.run(listOf(item), move = true)

        assertEquals(mapOf(item.uri to FailureReason.NotVerified), result.failures)
        assertTrue(h.gateway.publishedCopies().isEmpty() && h.gateway.pendingFiles().isEmpty())
    }

    @Test
    fun formatAndroidCannotDecodeIsStillCopied() {
        val h = Harness()
        val item = h.gateway.add("raw.dng", mimeType = "image/x-adobe-dng") { decodable = false }
        h.steps.hooks["decodes"] = {
            h.gateway.pendingFiles().values.forEach { it.decodable = false }
        }
        val result = h.run(listOf(item), move = true)

        assertEquals(listOf(item.uri), result.originalsToBin)
    }

    @Test
    fun emptySourceIsRefusedAndUnknownSizeAccepted() {
        val h = Harness()
        val empty = h.gateway.add("empty.jpg", ByteArray(0))
        val result = h.run(listOf(empty), move = true)
        assertEquals(mapOf(empty.uri to FailureReason.NotReadable), result.failures)

        val unsized = h.gateway.add("b.jpg").copy(sizeBytes = 0)
        assertEquals(1, h.run(listOf(unsized), move = false).copied.size)
    }

    @Test
    fun namesWithoutExtensionAndWrongExtensionsAreCopied() {
        val h = Harness()
        val bare = h.gateway.add("noextension")
        val wrong = h.gateway.add("really_jpeg.png", mimeType = "image/jpeg")
        val result = h.run(listOf(bare, wrong), move = false)

        assertEquals(listOf("noextension", "really_jpeg.png"), result.copied.map { h.gateway.files.getValue(it).name })
    }

    @Test
    fun foldersAndroidDoesNotAllowAreRefused() {
        val h = Harness()
        val photo = h.gateway.add("a.jpg")
        val video = h.gateway.add("b.mp4")
        val movies = AlbumKey(PRIMARY, "Movies/")

        val result = h.run(listOf(photo, video), move = false, to = movies)

        assertEquals(mapOf(photo.uri to FailureReason.FolderNotAllowed), result.failures)
        assertEquals(1, result.copied.size)
        val download = h.run(listOf(video), move = true, to = AlbumKey(PRIMARY, "Download/"))
        assertEquals(mapOf(video.uri to FailureReason.FolderNotAllowed), download.failures)
    }

    @Test
    fun moveIntoItsOwnFolderDoesNothing() {
        val h = Harness()
        val item = h.gateway.add("a.jpg")
        val result = h.run(listOf(item), move = true, to = item.album)

        assertEquals(mapOf(item.uri to FailureReason.AlreadyThere), result.failures)
        assertEquals(1, h.gateway.files.size)
    }

    @Test
    fun cancelLeavesNothingHalfDoneAndKeepsFinishedCopies() = runBlocking {
        val h = Harness()
        val first = h.gateway.add("a.jpg")
        val second = h.gateway.add("b.jpg", ByteArray(64))
        val third = h.gateway.add("c.jpg")
        val changes = h.changes()
        var writes = 0
        lateinit var onWrite: () -> Unit
        onWrite = {
            // The first write of the second file is the one after all of the first file's.
            if (h.gateway.publishedCopies().isNotEmpty()) changes.cancelTransfer() else h.steps.hooks["write"] = onWrite
            writes++
        }
        h.steps.hooks["write"] = onWrite
        assertTrue(changes.move(listOf(first, second, third), TRIP))
        val result = changes.result()

        assertTrue(result.cancelled)
        assertEquals(listOf(first.uri), result.originalsToBin)
        assertTrue(result.failures.isEmpty())
        assertTrue(h.gateway.pendingFiles().isEmpty())
        assertEquals(1, h.gateway.publishedCopies().size)
        assertEquals(listOf(EntryState.DONE), h.entries().map { it.state })
    }

    @Test
    fun cancelStraightAwayStillReports() = runBlocking {
        val h = Harness()
        val changes = h.changes()
        assertTrue(changes.copy(listOf(h.gateway.add("a.jpg")), TRIP))
        changes.cancelTransfer()
        changes.result()
        assertNull(changes.transfer.value)
        assertTrue(h.gateway.pendingFiles().isEmpty())
    }

    @Test
    fun oneTransferAtATimeWithProgress() = runBlocking {
        val h = Harness()
        val item = h.gateway.add("a.jpg")
        val changes = h.changes()
        val gate = java.util.concurrent.CountDownLatch(1)
        h.steps.hooks["insertPending"] = { gate.await() }

        assertTrue(changes.copy(listOf(item), TRIP))
        assertFalse(changes.move(listOf(item), TRIP))
        val progress = changes.transfer.value!!
        assertEquals(1, progress.total)
        assertEquals(item.sizeBytes, progress.bytesTotal)
        gate.countDown()
        changes.result()
        assertNull(changes.transfer.value)
        assertTrue(changes.copy(listOf(item), TRIP))
        changes.result()
        Unit
    }

    @Test
    fun partialSuccessIsReportedItemByItem() {
        val h = Harness()
        val good = h.gateway.add("a.jpg")
        val gone = h.gateway.add("b.jpg")
        h.gateway.files.remove(gone.uri)
        val alsoGood = h.gateway.add("c.jpg")
        val result = h.run(listOf(good, gone, alsoGood), move = true)

        assertEquals(listOf(good.uri, alsoGood.uri), result.originalsToBin)
        assertEquals(setOf(gone.uri), result.failures.keys)
    }

    @Test
    fun favouriteIsKeptOrReportedAsLost() {
        val h = Harness()
        val item = h.gateway.add("a.jpg") { isFavourite = true }
        val kept = h.run(listOf(item), move = false)
        assertTrue(h.copyOf(kept).isFavourite)
        assertTrue(kept.favouritesNotKept.isEmpty())

        h.gateway.allowFavourite = false
        val lost = h.run(listOf(item), move = false)
        assertEquals(lost.copied, lost.favouritesNotKept)
    }

    @Test
    fun unavailableOriginalBytesFallBackForCopiesButNotForMoves() {
        val h = Harness()
        h.gateway.readOriginal = true
        h.gateway.originalUnavailable = true
        val item = h.gateway.add("a.jpg")

        assertEquals(1, h.run(listOf(item), move = false).copied.size)
        assertEquals(mapOf(item.uri to FailureReason.NotReadable), h.run(listOf(item), move = true).failures)

        h.gateway.hidesCleanly = false
        assertEquals(mapOf(item.uri to FailureReason.NotReadable), h.run(listOf(item), move = false).failures)
    }

    @Test
    fun fileWithAHiddenLocationIsNeverMoved() {
        val h = Harness()
        h.gateway.readOriginal = false
        val item = h.gateway.add("a.jpg") { hasLocation = true }

        val result = h.run(listOf(item), move = true)

        assertTrue(h.changes().needsLocationAccess(isMove = true))
        assertEquals(mapOf(item.uri to FailureReason.LocationHidden), result.failures)
        assertTrue(result.originalsToBin.isEmpty())
        assertEquals(setOf(item.uri), h.gateway.files.keys)
    }

    @Test
    fun fileWithAHiddenLocationIsCopiedOnlyWhereHidingDoesNoDamage() {
        val h = Harness()
        h.gateway.readOriginal = false
        val item = h.gateway.add("a.jpg") { hasLocation = true }

        assertEquals(false, h.changes().needsLocationAccess(isMove = false))
        assertEquals(1, h.run(listOf(item), move = false).copied.size)

        h.gateway.hidesCleanly = false
        val before = h.gateway.files.size
        assertTrue(h.changes().needsLocationAccess(isMove = false))
        val refused = h.run(listOf(item), move = false)
        assertEquals(mapOf(item.uri to FailureReason.LocationHidden), refused.failures)
        assertEquals(before, h.gateway.files.size)

        h.gateway.readOriginal = true
        assertEquals(false, h.changes().needsLocationAccess(isMove = false))
        val copy = h.run(listOf(item), move = false).copied.single()
        assertArrayEquals(h.gateway.files.getValue(item.uri).bytes, h.gateway.files.getValue(copy).bytes)
    }
}

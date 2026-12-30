package com.dculus.tepal.core.media.changes

import android.net.Uri
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Delete, restore and favourite: requests only, never a change of our own. */
@RunWith(RobolectricTestRunner::class)
class RequestsTest {
    private val h = Harness()
    private val changes = h.changes()

    private fun many(count: Int, binned: Boolean = false): List<Uri> =
        List(count) { h.gateway.add("IMG_$it.jpg") { isTrashed = binned }.uri }

    @Test
    fun binningSplitsLargeSelections() = runBlocking {
        val uris = many(2_001)
        assertEquals(2, changes.binRequests(uris).size)
        assertEquals(listOf(2_000, 1), h.gateway.trashed.map { it.size })

        h.gateway.trashed.clear()
        assertEquals(3, changes.binRequests(many(5_000)).size)
        assertEquals(listOf(2_000, 2_000, 1_000), h.gateway.trashed.map { it.size })
    }

    @Test
    fun otherRequestsSplitTheSameWay() = runBlocking {
        assertEquals(3, changes.restoreRequests(many(5_000, binned = true)).size)
        assertEquals(2, changes.favouriteRequests(many(2_001), true).size)
        assertEquals(3, changes.deleteForeverRequests(many(5_000, binned = true)).size)
        assertTrue(h.gateway.deleted.all { it.size <= 2_000 })
    }

    @Test
    fun itemsThatNoLongerExistAreLeftOut() = runBlocking {
        val uris = many(3)
        h.gateway.files.remove(uris[1])

        changes.binRequests(uris)
        changes.favouriteRequests(uris, true)

        assertEquals(listOf(listOf(uris[0], uris[2])), h.gateway.trashed)
        assertEquals(listOf(listOf(uris[0], uris[2])), h.gateway.favourited)
        h.gateway.files.clear()
        assertTrue(changes.binRequests(uris).isEmpty())
        assertTrue(changes.restoreRequests(uris).isEmpty())
        assertTrue(changes.binRequests(emptyList()).isEmpty())
    }

    @Test
    fun onlyBinnedItemsCanBeDeletedForever() = runBlocking {
        val binned = many(2, binned = true)
        val live = many(2)
        val restoredJustNow = many(1, binned = true)
        h.gateway.files.getValue(restoredJustNow[0]).isTrashed = false

        changes.deleteForeverRequests(binned + live + restoredJustNow)

        assertEquals(listOf(binned), h.gateway.deleted)
    }

    @Test
    fun deleteForeverOfNothingBinnedAsksNothing() = runBlocking {
        assertTrue(changes.deleteForeverRequests(many(3)).isEmpty())
        assertTrue(h.gateway.deleted.isEmpty())
    }

    @Test
    fun deleteForeverAsksNothingWhenTheStateCannotBeRead() = runBlocking {
        val uris = many(2, binned = true)
        h.steps.failAt = h.steps.count + 1

        assertTrue(changes.deleteForeverRequests(uris).isEmpty())
        assertTrue(h.gateway.deleted.isEmpty())
    }

    @Test
    fun restoreAsksToTakeThemOutOfTheBin() = runBlocking {
        val uris = many(2, binned = true)
        changes.restoreRequests(uris)

        assertEquals(listOf(uris), h.gateway.favouriteRestored)
        assertTrue(h.gateway.trashed.isEmpty())
        assertTrue(h.gateway.files.values.all { it.isTrashed })
    }

    @Test
    fun confirmationIsOursOnlyWithMediaManagement() {
        assertFalse(changes.skipsSystemConfirmation())
        h.gateway.manageMedia = true
        assertTrue(changes.skipsSystemConfirmation())
    }
}

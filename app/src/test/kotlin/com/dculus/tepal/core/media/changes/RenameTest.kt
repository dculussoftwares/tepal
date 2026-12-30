package com.dculus.tepal.core.media.changes

import com.dculus.tepal.core.media.FailureReason
import com.dculus.tepal.core.media.RenameResult
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RenameTest {
    private val h = Harness()
    private val changes = h.changes()
    private val photo = h.gateway.add("IMG_1.jpg").uri
    private val file get() = h.gateway.files.getValue(photo)

    private fun rename(to: String) = runBlocking { changes.rename(photo, to) }

    @Test
    fun changesTheNameAndNothingElse() {
        val before = file.bytes.clone()

        assertEquals(RenameResult.Renamed, rename("Trip.jpg"))

        assertEquals("Trip.jpg", file.name)
        assertArrayEquals(before, file.bytes)
        assertEquals(1, h.gateway.files.size)
    }

    @Test
    fun takenNameChangesNothingWhateverItsCase() {
        h.gateway.add("Trip.jpg")

        assertEquals(RenameResult.NameTaken, rename("TRIP.jpg"))
        assertEquals("IMG_1.jpg", file.name)
    }

    @Test
    fun onlyTheCaseCanChange() {
        assertEquals(RenameResult.Renamed, rename("img_1.jpg"))
        assertEquals("img_1.jpg", file.name)
    }

    @Test
    fun aNumberAddedByAndroidIsPutBack() {
        h.gateway.nameGiven = { if (it == "Trip.jpg") "Trip (1).jpg" else it }

        assertEquals(RenameResult.NameTaken, rename("Trip.jpg"))
        assertEquals("IMG_1.jpg", file.name)
    }

    @Test
    fun anExtensionAddedByAndroidIsPutBack() {
        h.gateway.nameGiven = { if (it == "Trip.jpg") "Trip.jpg.png" else it }

        assertEquals(RenameResult.Failed(FailureReason.CouldNotWrite), rename("Trip.jpg"))
        assertEquals("IMG_1.jpg", file.name)
    }

    @Test
    fun missingAndBinnedFilesAreNotRenamed() = runBlocking {
        file.isTrashed = true
        assertNull(changes.renameRequest(photo))
        assertEquals(RenameResult.Failed(FailureReason.SourceMissing), changes.rename(photo, "Trip.jpg"))

        file.isTrashed = false
        assertNotNull(changes.renameRequest(photo))
        h.gateway.files.remove(photo)
        assertNull(changes.renameRequest(photo))
        assertEquals(RenameResult.Failed(FailureReason.SourceMissing), changes.rename(photo, "Trip.jpg"))
    }

    @Test
    fun failureAtAnyStepNeverThrowsOrLosesTheFile() {
        for (step in 1..6) {
            val h = Harness()
            val uri = h.gateway.add("IMG_1.jpg").uri
            h.steps.failAt = step

            runBlocking { h.changes().rename(uri, "Trip.jpg") }

            assertEquals(1, h.gateway.files.size)
        }
    }
}

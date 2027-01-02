package com.dculus.tepal.feature.privateshare

import androidx.core.content.FileProvider
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ShareFolderTest {
    private val cache = app().cacheDir

    @Test
    fun `a new share has a folder of its own, and earlier copies go`() {
        val first = newShareFolder(cache).apply { resolve("photo-1.jpg").writeText("old") }

        val second = newShareFolder(cache)

        assertNotEquals(first, second)
        assertFalse(first.exists())
        assertTrue(second.isDirectory)
    }

    @Test
    fun `files another feature shares are left alone`() {
        val card = File(cache, "share/recap/card.jpg").apply {
            parentFile!!.mkdirs()
            writeText("card")
        }

        newShareFolder(cache)

        assertTrue(card.exists())
    }

    @Test
    fun `starting the app keeps what an app may still be reading`() {
        val recent = newShareFolder(cache)
        val old = File(cache, "share/private/old").apply { mkdirs() }
        old.setLastModified(System.currentTimeMillis() - 2 * 60 * 60 * 1000)

        clearOldShares(cache)

        val end = System.currentTimeMillis() + 5_000
        while (old.exists() && System.currentTimeMillis() < end) Thread.sleep(10)
        assertFalse(old.exists())
        assertTrue(recent.exists())
    }

    @Test
    fun `other apps can be given the copies and no other file`() {
        val copy = newShareFolder(cache).resolve("photo-1.jpg").apply { writeText("clean") }
        val authority = "${app().packageName}.share"

        assertEquals(authority, FileProvider.getUriForFile(app(), authority, copy).authority)
        for (other in listOf(File(cache, "editor/a.jpg"), File(app().filesDir, "a.jpg"), File(cache, "a.jpg"))) {
            assertThrows(IllegalArgumentException::class.java) { FileProvider.getUriForFile(app(), authority, other) }
        }
    }
}

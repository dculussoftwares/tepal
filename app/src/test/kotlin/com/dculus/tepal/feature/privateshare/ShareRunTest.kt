package com.dculus.tepal.feature.privateshare

import android.system.ErrnoException
import android.system.OsConstants
import com.dculus.tepal.core.faces.FaceBox
import com.dculus.tepal.core.media.item
import java.io.FileNotFoundException
import java.io.IOException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ShareRunTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val pictures = FakePictures()
    private val items = (1L..3L).map { item(it) }

    private fun run(
        options: ShareOptions = ShareOptions(),
        scans: Map<Long, FaceScan> = emptyMap(),
        free: Long = Long.MAX_VALUE,
    ) = runBlocking { makeCopies(pictures, items, options, scans, emptyMap(), folder.root, { free }) {} }

    private fun scan(vararg faces: FaceBox) = FaceScan(items[0].modifiedAtSeconds, faces.toList())

    @Test
    fun `a photo that fails is left out and named, and the numbers stay without gaps`() {
        pictures.fail[2] = NotCleanException("place")

        val result = run() as RunResult.Finished

        assertEquals(listOf("photo-1.jpg", "photo-2.jpg"), result.files.map { it.name })
        assertEquals(listOf(Failure(items[1], NotShared.NotClean)), result.failed)
    }

    @Test
    fun `a photo that has gone, or is too large, says so`() {
        pictures.fail[1] = FileNotFoundException("gone")
        pictures.fail[2] = OutOfMemoryError()
        pictures.fail[3] = IOException("broken")

        val result = run() as RunResult.Finished

        assertEquals(emptyList<Any>(), result.files)
        assertEquals(listOf(NotShared.Gone, NotShared.NoMemory, NotShared.Unreadable), result.failed.map { it.why })
    }

    @Test
    fun `a full disk stops everything`() {
        pictures.fail[2] = IOException(ErrnoException("write", OsConstants.ENOSPC))
        assertEquals(RunResult.NoSpace, run())

        pictures.fail[2] = IOException("write failed")
        assertEquals(RunResult.NoSpace, run(free = 0))
    }

    @Test
    fun `with blurring on, a photo the finder has not seen is not shared`() {
        val face = FaceBox(0.4f, 0.4f, 0.6f, 0.6f)
        val scans = mapOf(1L to scan(face), 2L to FaceScan(items[1].modifiedAtSeconds, null), 3L to FaceScan(5, emptyList()))

        val result = run(ShareOptions(blurFaces = true), scans) as RunResult.Finished

        assertEquals(listOf(1L), pictures.cleaned)
        assertEquals(1, pictures.blurred.getValue(1).size)
        assertEquals(listOf(NotShared.Faces, NotShared.Faces), result.failed.map { it.why })
    }

    @Test
    fun `with blurring off nothing is blurred`() {
        run(scans = mapOf(1L to scan(FaceBox(0f, 0f, 1f, 1f))))

        assertEquals(emptyList<Oval>(), pictures.blurred.getValue(1))
    }
}

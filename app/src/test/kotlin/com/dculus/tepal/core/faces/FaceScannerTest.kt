package com.dculus.tepal.core.faces

import com.dculus.tepal.core.data.FaceVersion
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.media.item
import com.dculus.tepal.core.faces.FaceScanner.End
import java.io.IOException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class FaceScannerTest {
    private var photos = items(1..3)
    private val saved = LinkedHashMap<Long, FaceVersion>()
    private val batches = mutableListOf<Int>()
    private val read = mutableListOf<Long>()
    private var allowed = true
    private var opened = 0
    private var closed = 0
    private var time = 0L
    private var onRead: (MediaItem) -> List<ReadFace>? = { emptyList() }
    private var onSave: () -> Unit = {}

    private fun items(ids: IntRange) = ids.map { item(it.toLong()) }

    private fun TestScope.scanner() = FaceScanner(
        photos = { photos },
        allowed = { allowed },
        known = { saved.values.toList() },
        open = {
            opened++
            object : FaceReader {
                override fun read(item: MediaItem): List<ReadFace>? {
                    read += item.id
                    return onRead(item)
                }

                override fun close() {
                    closed++
                }
            }
        },
        save = { batch ->
            onSave()
            batches += batch.size
            batch.forEach { saved[it.item.id] = FaceVersion(it.item.id, it.item.modifiedAtSeconds, FaceStore.MODEL) }
        },
        rest = {},
        cool = {},
        work = StandardTestDispatcher(testScheduler),
        now = { time },
    )

    @Test
    fun `everything is read once, newest first, and the models are closed`() = runTest {
        val scanner = scanner()

        assertEquals(End.AllChecked, scanner.run())
        assertEquals(End.AllChecked, scanner.run())

        assertEquals(listOf(1L, 2L, 3L), read)
        assertEquals(1, opened)
        assertEquals(1, closed)
        assertFalse(scanner.running.value)
    }

    @Test
    fun `a changed photo and one read by older models are read again`() = runTest {
        val scanner = scanner()
        scanner.run()
        photos = listOf(photos[0].copy(modifiedAtSeconds = 5), photos[1], photos[2])
        saved[3] = saved.getValue(3).copy(model = FaceStore.MODEL - 1)
        read.clear()
        scanner.run()

        assertEquals(listOf(1L, 3L), read)
    }

    @Test
    fun `a photo that will not open is remembered in memory only`() = runTest {
        onRead = { if (it.id == 2L) null else emptyList() }
        val scanner = scanner()
        scanner.run()
        assertEquals(End.AllChecked, scanner.run())

        assertEquals(listOf(1L, 2L, 3L), read)
        assertEquals(setOf(1L, 3L), saved.keys)
        assertEquals(setOf(FileVersion(2, photos[1].modifiedAtSeconds)), scanner.unreadable.value)
    }

    @Test
    fun `results are saved in batches`() = runTest {
        photos = items(1..120)
        onRead = {
            time += 50
            emptyList()
        }
        scanner().run()

        assertEquals(listOf(30, 50, 40), batches)
    }

    @Test
    fun `it ends when its time is up, with everything read so far saved`() = runTest {
        photos = items(1..120)
        onRead = {
            time += 100
            emptyList()
        }

        assertEquals(End.TimeUp, scanner().run(millis = 500))
        assertEquals(5, saved.size)
        assertEquals(1, closed)
    }

    @Test
    fun `pausing ends it after the photo in hand, which is kept`() = runTest {
        onRead = {
            allowed = it.id != 2L
            emptyList()
        }

        assertEquals(End.NotAllowed, scanner().run())
        assertEquals(setOf(1L, 2L), saved.keys)
        assertEquals(End.NotAllowed, scanner().run())
    }

    @Test
    fun `being cancelled keeps what was read`() = runTest {
        photos = items(1..10)
        val scanner = scanner()
        val run = launch { scanner.run() }
        onRead = {
            if (it.id == 4L) run.cancel()
            emptyList()
        }
        run.join()

        assertEquals((1L..4L).toSet(), saved.keys)
        assertEquals(1, closed)
        assertFalse(scanner.running.value)
    }

    @Test
    fun `photos that arrive meanwhile come first`() = runTest {
        onRead = {
            if (it.id == 1L) photos = listOf(item(9)) + photos
            emptyList()
        }
        scanner().run()

        assertEquals(listOf(1L, 9L, 2L, 3L), read)
    }

    @Test
    fun `two runs never overlap`() = runTest {
        val scanner = scanner()
        val first = async { scanner.run() }
        val second = async { scanner.run() }
        runCurrent()

        assertEquals(End.AllChecked, first.await())
        assertEquals(End.AllChecked, second.await())
        assertEquals(1, opened)
        assertEquals(listOf(1L, 2L, 3L), read)
    }

    @Test
    fun `a full disk ends it without a crash`() = runTest {
        onSave = { throw IOException("full") }

        assertEquals(End.Failed, scanner().run())
        assertEquals(1, closed)
        val again = launch { scanner().run() }
        runCurrent()
        again.cancelAndJoin()
        assertTrue(saved.isEmpty())
    }
}

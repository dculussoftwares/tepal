package com.dculus.tepal.core.describe

import com.dculus.tepal.core.data.MeaningVersion
import com.dculus.tepal.core.describe.PhotoScanner.End
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.media.item
import com.dculus.tepal.core.models.ScanTurn
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class PhotoScannerTest {
    private var photos = (1L..3L).map { item(it) }
    private val saved = LinkedHashMap<Long, MeaningVersion>()
    private val read = mutableListOf<Long>()
    private var allowed = true
    private var opened = 0
    private var closed = 0
    private var time = 0L
    private var onRead: (MediaItem) -> Seen = { Seen.Meaning(ByteArray(MEANING_SIZE)) }
    private var onSave: () -> Unit = {}
    private val turn = ScanTurn()

    private fun TestScope.scanner() = PhotoScanner(
        photos = { photos },
        allowed = { allowed },
        known = { saved.values.toList() },
        open = {
            opened++
            object : PhotoReader {
                override fun read(item: MediaItem): Seen {
                    read += item.id
                    return onRead(item)
                }

                override fun close() {
                    closed++
                }
            }
        },
        save = { rows ->
            onSave()
            rows.forEach { saved[it.id] = MeaningVersion(it.id, it.modifiedAtSeconds, it.volume, it.model, it.meaning != null) }
        },
        cool = {},
        work = StandardTestDispatcher(testScheduler),
        now = { time },
        turn = turn,
    )

    @Test
    fun `everything is read once, and a changed photo again`() = runTest {
        val scanner = scanner()
        assertEquals(End.AllChecked, scanner.run())
        assertEquals(End.AllChecked, scanner.run())
        assertEquals(listOf(1L, 2L, 3L), read)
        assertEquals(1, opened)

        photos = listOf(photos[0].copy(modifiedAtSeconds = 5), photos[1], photos[2])
        scanner.run()
        assertEquals(listOf(1L, 2L, 3L, 1L), read)
        assertEquals(2, closed)
        assertFalse(scanner.running.value)
    }

    @Test
    fun `a damaged photo is written down, one that will not open now is not`() = runTest {
        onRead = { if (it.id == 1L) Seen.Damaged else Seen.NotOpened }
        val scanner = scanner()
        scanner.run()
        assertEquals(End.AllChecked, scanner.run())

        assertEquals(listOf(1L, 2L, 3L), read)
        assertEquals(setOf(1L), saved.keys)
        assertFalse(saved.getValue(1).known)
    }

    @Test
    fun `it ends when its time is up or it was turned off, and keeps what it read`() = runTest {
        photos = (1L..50L).map { item(it) }
        onRead = {
            time += 100
            Seen.Meaning(ByteArray(MEANING_SIZE))
        }
        assertEquals(End.TimeUp, scanner().run(millis = 500))
        assertEquals(5, saved.size)

        onRead = {
            allowed = false
            Seen.Damaged
        }
        assertEquals(End.NotAllowed, scanner().run())
        // Turned off: nothing is written any more.
        assertEquals(5, saved.size)
        assertEquals(2, closed)
    }

    @Test
    fun `stopping it keeps what was read`() = runTest {
        photos = (1L..50L).map { item(it) }
        val scanner = scanner()
        val run = launch { scanner.run() }
        while (read.size < 3) yield()
        run.cancelAndJoin()

        assertEquals(read.toSet(), saved.keys)
        assertTrue(read.size < 50)
        assertEquals(1, closed)
        assertFalse(scanner.running.value)
    }

    @Test
    fun `a full disk ends the run, not the app`() = runTest {
        onSave = { throw IOException() }
        assertEquals(End.Failed, scanner().run())
    }

    @Test
    fun `faces go first, also when photos are being read`() = runTest {
        photos = (1L..50L).map { item(it) }
        val facesDone = CompletableDeferred<Unit>()
        val order = mutableListOf<String>()
        onRead = {
            if (it.id == 2L) {
                launch {
                    turn.first {
                        order += "faces"
                        facesDone.await()
                    }
                }
            }
            Seen.Damaged
        }
        val scanner = scanner()
        assertEquals(End.GaveWay, scanner.run())
        runCurrent()
        assertEquals(listOf("faces"), order)
        val got = read.size
        assertTrue(got < 50)

        val later = async { scanner.run() }
        runCurrent()
        assertEquals(got, read.size)
        assertFalse(scanner.running.value)

        facesDone.complete(Unit)
        assertEquals(End.AllChecked, later.await())
        assertEquals(50, saved.size)
    }

    @Test
    fun `waiting for faces uses up the time it was given`() = runTest {
        val faces = launch { turn.first { CompletableDeferred<Unit>().await() } }
        runCurrent()
        assertEquals(End.TimeUp, scanner().run(millis = 1_000))
        assertEquals(0, opened)
        faces.cancelAndJoin()
        assertEquals(End.AllChecked, scanner().run())
    }
}

package com.dculus.tepal.core.media

import com.dculus.tepal.core.data.PhotoDate
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class DateFillerTest {
    private val library = MutableStateFlow<MediaState>(MediaState.Loading)
    private val visible = MutableStateFlow(true)
    private val cache = mutableMapOf<Long, PhotoDate>()
    private val saves = mutableListOf<List<PhotoDate>>()
    private val read = mutableListOf<Long>()
    private var answer: (MediaItem) -> ExifDate = { ExifDate.Found(it.id * 1_000) }
    private var time = 0L
    private var failSaves = false

    private fun TestScope.start() {
        val filler = DateFiller(
            library = library,
            visible = visible,
            known = { cache.values.toList() },
            save = { batch ->
                if (failSaves) throw IllegalStateException("disk full")
                saves += batch.toList()
                batch.forEach { cache[it.id] = it }
            },
            read = {
                read += it.id
                answer(it)
            },
            io = StandardTestDispatcher(testScheduler),
            now = { time },
        )
        backgroundScope.launch { filler.run() }
    }

    private fun undated(id: Long, video: Boolean = false) = item(id, video = video).copy(hasDateTaken = false)

    private fun show(vararg items: MediaItem) {
        library.value = MediaState.Ready(items.toList())
    }

    @Test
    fun `reads only photos Android has no date for, and saves what it finds`() = runTest {
        show(undated(1), item(2), undated(3, video = true))
        start()
        runCurrent()

        assertEquals(listOf(1L), read)
        assertEquals(PhotoDate(1, undated(1).modifiedAtSeconds, 1_000), cache[1])
    }

    @Test
    fun `a photo already read is not read again, unless the file changed`() = runTest {
        answer = { ExifDate.Missing }
        show(undated(1))
        start()
        runCurrent()
        assertEquals(null, cache.getValue(1).takenAtMillis)

        show(undated(1), undated(2))
        runCurrent()
        assertEquals(listOf(1L, 2L), read)

        show(undated(1).copy(modifiedAtSeconds = 99), undated(2))
        runCurrent()
        assertEquals(listOf(1L, 2L, 1L), read)
        assertEquals(99, cache.getValue(1).modifiedAtSeconds)
    }

    @Test
    fun `a file that will not open is not remembered as having no date`() = runTest {
        answer = { ExifDate.Unreadable }
        show(undated(1))
        start()
        runCurrent()
        show(undated(1), item(2))
        runCurrent()

        assertEquals(emptyMap<Long, PhotoDate>(), cache)
        assertEquals("not tried over and over", listOf(1L), read)
    }

    @Test
    fun `results are saved in batches, not one by one`() = runTest {
        answer = {
            time += 100
            ExifDate.Found(it.id)
        }
        show(*(1L..100L).map { undated(it) }.toTypedArray())
        start()
        runCurrent()

        assertEquals(100, saves.sumOf { it.size })
        // A first batch after a second, then one for every five.
        assertEquals(listOf(10, 50, 40), saves.map { it.size })
    }

    @Test
    fun `nothing is read while the app is not on screen`() = runTest {
        visible.value = false
        show(undated(1))
        start()
        runCurrent()
        assertEquals(emptyList<Long>(), read)

        visible.value = true
        runCurrent()
        assertEquals(listOf(1L), read)
    }

    @Test
    fun `leaving the app stops the reading and keeps what was read`() = runTest {
        answer = {
            if (it.id == 3L) visible.value = false
            ExifDate.Found(it.id)
        }
        show(*(1L..10L).map { undated(it) }.toTypedArray())
        start()
        runCurrent()

        // The file in hand, and perhaps one more while the news travels; never the rest.
        assertTrue("$read", read.size in 3..5)
        assertEquals(read.toSet(), cache.keys)
    }

    @Test
    fun `a cache that cannot be written does not stop later tries`() = runTest {
        failSaves = true
        show(undated(1))
        start()
        runCurrent()

        failSaves = false
        show(undated(1), undated(2))
        runCurrent()

        assertEquals(setOf(1L, 2L), cache.keys)
    }
}

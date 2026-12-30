package com.dculus.tepal.core.media

import com.dculus.tepal.core.data.PhotoSpot
import com.dculus.tepal.core.places.Coordinates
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
class SpotFillerTest {
    private val library = MutableStateFlow<MediaState>(MediaState.Loading)
    private val visible = MutableStateFlow(true)
    private val allowed = MutableStateFlow(true)
    private val cache = mutableMapOf<Long, PhotoSpot>()
    private val saves = mutableListOf<Int>()
    private val read = mutableListOf<Long>()
    private val forgotten = mutableListOf<Int>()
    private var answer: (MediaItem) -> SpotRead = { SpotRead.Found(Coordinates(it.id.toDouble(), 1.0)) }
    private var time = 0L

    private fun TestScope.start() {
        val filler = SpotFiller(
            library = library,
            visible = visible,
            allowed = allowed,
            known = { cache.values.toList() },
            save = { batch ->
                saves += batch.size
                batch.forEach { cache[it.id] = it }
            },
            forget = { ids ->
                forgotten += ids.size
                cache -= ids.toSet()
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

    private fun show(vararg ids: Long) {
        library.value = MediaState.Ready(ids.map { item(it) })
    }

    @Test
    fun `without permission nothing is read or remembered, and it starts when permission comes`() = runTest {
        allowed.value = false
        answer = { SpotRead.Missing }
        show(1, 2)
        start()
        runCurrent()
        assertEquals(emptyList<Long>(), read)
        assertEquals(emptyMap<Long, PhotoSpot>(), cache)

        allowed.value = true
        runCurrent()
        assertEquals(listOf(1L, 2L), read)
    }

    @Test
    fun `photos and videos are read once, and again only when the file changed`() = runTest {
        library.value = MediaState.Ready(listOf(item(1), item(2, video = true)))
        answer = { if (it.id == 1L) SpotRead.Missing else SpotRead.Found(Coordinates(10.0, 77.0)) }
        start()
        runCurrent()
        assertEquals(PhotoSpot(1, item(1).modifiedAtSeconds, null, null), cache[1])
        assertEquals(PhotoSpot(2, item(2).modifiedAtSeconds, 10.0, 77.0), cache[2])

        library.value = MediaState.Ready(listOf(item(1).copy(modifiedAtSeconds = 99), item(2, video = true)))
        runCurrent()
        assertEquals(listOf(1L, 2L, 1L), read)
    }

    @Test
    fun `a file that will not open is not remembered and not tried again`() = runTest {
        answer = { SpotRead.Unreadable }
        show(1)
        start()
        runCurrent()
        show(1, 2)
        runCurrent()

        assertEquals(listOf(1L, 2L), read)
        assertEquals(emptyMap<Long, PhotoSpot>(), cache)
    }

    @Test
    fun `the location of a photo that is gone is forgotten, a few hundred at a time`() = runTest {
        show(*LongArray(1_201) { it + 1L })
        start()
        runCurrent()
        assertEquals(1_201, cache.size)

        show(1)
        runCurrent()
        assertEquals(setOf(1L), cache.keys)
        assertEquals(listOf(500, 500, 200), forgotten)
    }

    @Test
    fun `an unread or refused library forgets nothing`() = runTest {
        show(1, 2)
        start()
        runCurrent()
        library.value = MediaState.Loading
        runCurrent()
        library.value = MediaState.Failed
        runCurrent()

        assertEquals(setOf(1L, 2L), cache.keys)
    }

    @Test
    fun `results are saved in batches`() = runTest {
        answer = {
            time += 100
            SpotRead.Missing
        }
        show(*LongArray(100) { it + 1L })
        start()
        runCurrent()

        assertEquals(listOf(10, 50, 40), saves)
    }

    @Test
    fun `leaving the app stops the reading and keeps what was read`() = runTest {
        answer = {
            if (it.id == 3L) visible.value = false
            SpotRead.Missing
        }
        show(*LongArray(10) { it + 1L })
        start()
        runCurrent()

        assertTrue("$read", read.size in 3..5)
        assertEquals(read.toSet(), cache.keys)
    }
}

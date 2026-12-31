package com.dculus.tepal.core.media

import app.cash.turbine.test
import com.dculus.tepal.core.data.PhotoDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class MediaStoreRepositoryTest {
    private var access = PhotoAccess.All
    private var items = listOf(item(1))
    private var binned = emptyList<MediaItem>()
    private var failing = false
    private var reads = 0

    private fun TestScope.repository(
        photoDates: Flow<List<PhotoDate>> = flowOf(emptyList()),
    ) = MediaStoreRepository(
        read = { bin ->
            if (!bin) reads++
            when {
                failing -> MediaState.Failed
                bin -> MediaState.Ready(binned)
                // A fresh list each time, as a real query gives.
                else -> MediaState.Ready(items.toList())
            }
        },
        readAccess = { access },
        // Not backgroundScope: advanceUntilIdle would not wait for its delays.
        scope = CoroutineScope(StandardTestDispatcher(testScheduler)),
        io = StandardTestDispatcher(testScheduler),
        photoDates = photoDates,
    )

    @Test
    fun `reads the library and the bin once it starts`() = runTest {
        binned = listOf(item(9))
        val repository = repository()
        assertEquals(MediaState.Loading, repository.library.value)

        advanceUntilIdle()

        assertEquals(MediaState.Ready(items), repository.library.value)
        assertEquals(MediaState.Ready(binned), repository.bin.value)
        assertEquals(1, reads)
    }

    @Test
    fun `the library is read while the dates load, and shown only once they have`() = runTest {
        binned = listOf(item(9))
        val dates = MutableSharedFlow<List<PhotoDate>>()
        val repository = repository(dates)
        advanceUntilIdle()

        assertEquals(1, reads)
        assertEquals(MediaState.Loading, repository.library.value)
        assertEquals(MediaState.Loading, repository.asRead.value)
        assertEquals(MediaState.Loading, repository.bin.value)

        dates.emit(emptyList())
        advanceUntilIdle()

        assertEquals(1, reads)
        assertEquals(MediaState.Ready(items), repository.library.value)
        assertEquals(MediaState.Ready(binned), repository.bin.value)
    }

    @Test
    fun `access withdrawn while the dates load leaves nothing shown`() = runTest {
        val dates = MutableSharedFlow<List<PhotoDate>>()
        val repository = repository(dates)
        advanceUntilIdle()

        access = PhotoAccess.None
        repository.onAccessMayHaveChanged()
        dates.emit(emptyList())
        advanceUntilIdle()

        assertEquals(MediaState.Ready(emptyList()), repository.library.value)
        assertEquals(MediaState.Ready(emptyList()), repository.bin.value)
    }

    @Test
    fun `the app first coming to the front does not read a second time`() = runTest {
        val repository = repository()

        repository.onAccessMayHaveChanged()
        advanceUntilIdle()

        assertEquals(1, reads)
    }

    @Test
    fun `every later return to the front reads again`() = runTest {
        val repository = repository()
        repository.onAccessMayHaveChanged()
        advanceUntilIdle()

        repository.onAccessMayHaveChanged()
        advanceUntilIdle()

        assertEquals(2, reads)
    }

    @Test
    fun `a burst of changes is read once, after it pauses`() = runTest {
        val repository = repository()
        advanceUntilIdle()

        repeat(20) {
            repository.onMediaChanged()
            advanceTimeBy(50)
        }
        assertEquals(1, reads)
        advanceUntilIdle()

        assertEquals(2, reads)
    }

    @Test
    fun `changes that never pause are still shown`() = runTest {
        val repository = repository()
        advanceUntilIdle()

        repeat(100) {
            repository.onMediaChanged()
            advanceTimeBy(100)
        }

        // Ten seconds of changes: about one read every three.
        assertEquals(4, reads)
    }

    @Test
    fun `an explicit refresh does not wait for a burst to end`() = runTest {
        val repository = repository()
        advanceUntilIdle()

        repository.onMediaChanged()
        repository.refresh()
        runCurrent()

        assertEquals(2, reads)
    }

    @Test
    fun `an unchanged result is not emitted again`() = runTest {
        val repository = repository()
        repository.library.test {
            assertEquals(MediaState.Loading, awaitItem())
            assertEquals(MediaState.Ready(items), awaitItem())

            repository.refresh()
            advanceUntilIdle()
            expectNoEvents()

            items = listOf(item(2), item(1))
            repository.refresh()
            assertEquals(MediaState.Ready(items), awaitItem())
        }
    }

    @Test
    fun `losing and regaining access while running empties and reloads`() = runTest {
        val repository = repository()
        advanceUntilIdle()

        access = PhotoAccess.None
        repository.onAccessMayHaveChanged()
        assertEquals(PhotoAccess.None, repository.access.value)
        assertEquals(MediaState.Ready(emptyList()), repository.library.value)
        advanceUntilIdle()
        assertEquals("nothing is read without access", 1, reads)

        access = PhotoAccess.Partial
        repository.onAccessMayHaveChanged()
        assertEquals(PhotoAccess.Partial, repository.access.value)
        assertEquals("not an empty library while unread", MediaState.Loading, repository.library.value)
        advanceUntilIdle()
        assertEquals(MediaState.Ready(items), repository.library.value)
    }

    @Test
    fun `a new choice of photos with the same access is read`() = runTest {
        access = PhotoAccess.Partial
        val repository = repository()
        repository.onAccessMayHaveChanged()
        advanceUntilIdle()

        items = listOf(item(1), item(2))
        repository.onAccessMayHaveChanged()
        advanceUntilIdle()

        assertEquals(MediaState.Ready(items), repository.library.value)
    }

    @Test
    fun `without access nothing is queried`() = runTest {
        access = PhotoAccess.None
        val repository = repository()
        advanceUntilIdle()

        assertEquals(MediaState.Ready(emptyList()), repository.library.value)
        assertEquals(0, reads)
    }

    @Test
    fun `a failed read keeps what is already shown`() = runTest {
        binned = listOf(item(9))
        val repository = repository()
        advanceUntilIdle()

        failing = true
        repository.refresh()
        advanceUntilIdle()

        assertEquals(2, reads)
        assertEquals(MediaState.Ready(items), repository.library.value)
        assertEquals(MediaState.Ready(binned), repository.bin.value)
    }

    @Test
    fun `a failed read recovers on the next refresh`() = runTest {
        failing = true
        val repository = repository()
        advanceUntilIdle()
        assertEquals(MediaState.Failed, repository.library.value)

        failing = false
        repository.refresh()
        advanceUntilIdle()

        assertEquals(MediaState.Ready(items), repository.library.value)
    }

    @Test
    fun `albums follow the library`() = runTest {
        items = listOf(
            item(1, takenAt = 3000, path = "Pictures/Holiday/"),
            item(2, takenAt = 2000),
            item(3, takenAt = 1000, path = "Pictures/Holiday/"),
            item(4, takenAt = 500, path = "Pictures/Holiday/", volume = "1a2b-3c4d"),
        )
        val repository = repository()

        repository.albums.test {
            val albums = awaitItem()
            assertEquals(listOf("Holiday", "Camera", "Holiday"), albums.map { it.name })
            assertEquals(listOf(2, 1, 1), albums.map { it.count })
            assertEquals(1L, albums.first().cover?.id)
            assertEquals(3000L, albums.first().newestAtMillis)
        }
    }
}

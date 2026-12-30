package com.dculus.tepal.core.media

import com.dculus.tepal.core.data.PhotoDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class PhotoDatingTest {
    private val undated = item(1, takenAt = 9_000_000).copy(hasDateTaken = false)
    private val dated = item(2, takenAt = 5_000_000)

    private fun found(taken: Long?, modified: Long = undated.modifiedAtSeconds, id: Long = 1) =
        mapOf(id to PhotoDate(id, modified, taken))

    @Test
    fun `a found date moves the photo to its place`() {
        val result = listOf(undated, dated).dated(found(1_000_000))

        assertEquals(listOf(2L, 1L), result.map { it.id })
        assertEquals(1_000_000, result.last().takenAtMillis)
    }

    @Test
    fun `nothing changes for a changed file, a photo without a date, or one Android already dated`() {
        val items = listOf(undated, dated)

        assertSame(items, items.dated(emptyMap()))
        assertSame(items, items.dated(found(1_000_000, modified = 1)))
        assertSame(items, items.dated(found(null)))
        assertSame(items, items.dated(found(1_000_000, modified = dated.modifiedAtSeconds, id = 2)))
    }

    @Test
    fun `the library shows at once and takes on dates as they arrive`() = runTest {
        val dates = MutableSharedFlow<List<PhotoDate>>(replay = 1)
        dates.tryEmit(emptyList())
        val repository = MediaStoreRepository(
            read = { MediaState.Ready(if (it) emptyList() else listOf(undated, dated)) },
            readAccess = { PhotoAccess.All },
            scope = CoroutineScope(StandardTestDispatcher(testScheduler)),
            io = StandardTestDispatcher(testScheduler),
            photoDates = dates,
        )
        advanceUntilIdle()
        assertEquals(MediaState.Ready(listOf(undated, dated)), repository.library.value)

        dates.emit(found(1_000_000).values.toList())
        advanceUntilIdle()

        val library = repository.library.value as MediaState.Ready
        assertEquals(listOf(2L, 1L), library.items.map { it.id })
        // What the reader of dates sees is untouched, so its own results do not restart it.
        assertEquals(MediaState.Ready(listOf(undated, dated)), repository.asRead.value)

        repository.onMediaChanged()
        advanceUntilIdle()
        assertEquals(library, repository.library.value)
    }
}

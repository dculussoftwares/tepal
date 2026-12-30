package com.dculus.tepal.feature.cleanup

import com.dculus.tepal.core.data.PhotoPrint
import com.dculus.tepal.core.data.PhotoPrintDao
import com.dculus.tepal.core.media.DigestMemory
import com.dculus.tepal.core.media.item
import com.dculus.tepal.core.ui.selection.FakeMedia
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CleanUpCardTest {
    private val rows = mutableListOf<PhotoPrint>()
    private val dao = object : PhotoPrintDao {
        override suspend fun all() = rows.toList()

        override suspend fun save(prints: List<PhotoPrint>) = Unit

        override suspend fun remove(ids: List<Long>) = Unit
    }
    private val items = (1L..2L).map { item(it, takenAt = 1_700_000_000_000) }

    @Before
    fun setMain() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun resetMain() = Dispatchers.resetMain()

    private suspend fun state(media: FakeMedia) =
        CleanUpCardViewModel(media, dao, DigestMemory(), UnconfinedTestDispatcher()) { 1_800_000_000_000 }
            .state.filterNotNull().first()

    @Test
    fun `before any look there is no size`() = runTest {
        assertNull(state(FakeMedia(items)).bytes)
    }

    @Test
    fun `after a look it is the size of the extras, without the kept one`() = runTest {
        rows += items.map { PhotoPrint(it.id, it.modifiedAtSeconds, 5, 5, 0) }
        assertEquals(100L, state(FakeMedia(items)).bytes)
    }

    @Test
    fun `prints of files that have changed count for nothing`() = runTest {
        rows += items.map { PhotoPrint(it.id, it.modifiedAtSeconds - 1, 5, 5, 0) }
        assertNull(state(FakeMedia(items)).bytes)
    }
}

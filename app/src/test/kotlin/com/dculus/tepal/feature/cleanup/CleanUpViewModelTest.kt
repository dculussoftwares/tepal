package com.dculus.tepal.feature.cleanup

import com.dculus.tepal.core.data.PhotoPrint
import com.dculus.tepal.core.data.PhotoPrintDao
import com.dculus.tepal.core.media.AppVisibility
import com.dculus.tepal.core.media.DigestMemory
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.media.MediaState
import com.dculus.tepal.core.media.PhotoAccess
import com.dculus.tepal.core.media.PrintReader
import com.dculus.tepal.core.media.item
import com.dculus.tepal.core.ui.selection.FakeMedia
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

private const val NOW = 1_800_000_000_000L

private class FakeDao(vararg saved: PhotoPrint) : PhotoPrintDao {
    val rows = saved.associateBy { it.id }.toMutableMap()

    override suspend fun all() = rows.values.toList()

    override suspend fun save(prints: List<PhotoPrint>) = prints.forEach { rows[it.id] = it }

    val removals = mutableListOf<Int>()

    override suspend fun remove(ids: List<Long>) {
        removals += ids.size
        ids.forEach { rows.remove(it) }
    }
}

private class FakeReader : PrintReader {
    override var seesWholeFiles = true
    val printed = mutableListOf<Long>()
    val hashed = mutableListOf<Long>()
    val content = mutableMapOf<Long, String>()
    val closed = mutableSetOf<Long>()

    override fun print(item: MediaItem): PhotoPrint? {
        printed += item.id
        if (item.id in closed) return null
        return PhotoPrint(item.id, item.modifiedAtSeconds, 0x55L, 0x33L, 0x808080)
    }

    override suspend fun digest(item: MediaItem): String? {
        hashed += item.id
        return content[item.id].takeIf { seesWholeFiles }
    }
}

@RunWith(RobolectricTestRunner::class)
class CleanUpViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val scope = TestScope(dispatcher)
    private val visibility = AppVisibility().apply { visible.value = true }
    private val reader = FakeReader()
    private val dao = FakeDao()
    private var memory = DigestMemory()

    private fun photo(id: Long, size: Long = 100) =
        item(id, takenAt = NOW - 1_000 * id).copy(sizeBytes = size)

    private fun copies(vararg ids: Long): List<MediaItem> =
        ids.map { reader.content[it] = "same"; photo(it) }

    @Before
    fun setMain() = Dispatchers.setMain(dispatcher)

    @After
    fun resetMain() = Dispatchers.resetMain()

    private fun model(media: FakeMedia) =
        CleanUpViewModel(media, visibility, reader, dao, memory, dispatcher, { NOW }, { 0 })

    private fun CleanUpViewModel.content() = state.value as CleanUpState.Content

    private fun test(block: suspend TestScope.() -> Unit) = scope.runTest(testBody = block)

    @Test
    fun `it reads what it has not seen, saves it, and finds copies`() = test {
        val items = copies(1, 2) + photo(3, size = 7)
        dao.save(listOf(PhotoPrint(3, items[2].modifiedAtSeconds, 1, 1, 0)))
        val model = model(FakeMedia(items))
        advanceUntilIdle()

        assertEquals(listOf(1L, 2L), reader.hashed)
        assertEquals(listOf(1L, 2L), reader.printed)
        assertEquals(setOf(1L, 2L, 3L), dao.rows.keys)
        assertEquals(1, model.content().findings.exact.size)
        assertEquals(false, model.content().reading)
    }

    @Test
    fun `a changed file is read again, and one that will not open is not stored`() = test {
        val items = listOf(photo(1, size = 1), photo(2, size = 2))
        dao.save(listOf(PhotoPrint(1, items[0].modifiedAtSeconds - 1, 1, 1, 0)))
        reader.closed += 2
        model(FakeMedia(items))
        advanceUntilIdle()

        assertEquals(listOf(1L, 2L), reader.printed)
        assertEquals(items[0].modifiedAtSeconds, dao.rows.getValue(1).modifiedAtSeconds)
        assertNull(dao.rows[2])
    }

    @Test
    fun `rows of photos no longer in the library are removed, a few hundred at a time`() = test {
        dao.save((1L..1_202L).map { PhotoPrint(it, 0, 1, 1, 0) })
        model(FakeMedia(listOf(photo(1), photo(2))))
        advanceUntilIdle()

        assertEquals(setOf(1L, 2L), dao.rows.keys)
        assertEquals(listOf(500, 500, 200), dao.removals)
    }

    @Test
    fun `nothing is read while the app is away`() = test {
        visibility.visible.value = false
        model(FakeMedia(listOf(photo(1))))
        advanceUntilIdle()
        assertTrue(reader.printed.isEmpty())

        visibility.visible.value = true
        advanceUntilIdle()
        assertEquals(listOf(1L), reader.printed)
    }

    @Test
    fun `partial access is said, and none shows no results`() = test {
        val media = FakeMedia(listOf(photo(1)))
        media.access.value = PhotoAccess.Partial
        val model = model(media)
        advanceUntilIdle()
        assertTrue(model.content().partial)

        media.access.value = PhotoAccess.None
        advanceUntilIdle()
        assertEquals(CleanUpState.NoAccess, model.state.value)
    }

    @Test
    fun `an unchanged copy may go, checked again just before`() = test {
        val items = copies(1, 2)
        val model = model(FakeMedia(items))
        advanceUntilIdle()
        reader.hashed.clear()

        assertEquals(listOf(items[1]), model.verify(listOf(items[1])))
        assertEquals(setOf(1L, 2L), reader.hashed.toSet())
    }

    @Test
    fun `a copy that changed, or whose keeper changed or went, stays the first time`() = test {
        for (change in listOf<(FakeMedia) -> Unit>(
            { reader.content[2] = "other" },
            { reader.content[1] = "other" },
            { reader.content.remove(1) },
            { it.gone(1) },
        )) {
            memory = DigestMemory()
            val items = copies(1, 2)
            val media = FakeMedia(items)
            val model = model(media)
            advanceUntilIdle()
            change(media)

            assertEquals(emptyList<MediaItem>(), model.verify(listOf(items[1])))
            // Asked again, the person has seen the page as it now is.
            advanceUntilIdle()
        }
    }

    @Test
    fun `without the right to see locations nothing is called an exact copy, not even from memory`() = test {
        val items = copies(1, 2)
        items.forEach { memory.put(it, "same") }
        reader.seesWholeFiles = false
        val model = model(FakeMedia(items))
        advanceUntilIdle()

        assertTrue(model.content().findings.exact.isEmpty())
        assertEquals(false, model.content().canProveCopies)
        assertTrue(reader.hashed.isEmpty())
    }

    @Test
    fun `losing that right before deleting keeps the copy`() = test {
        val items = copies(1, 2)
        val model = model(FakeMedia(items))
        advanceUntilIdle()
        reader.seesWholeFiles = false

        assertEquals(emptyList<MediaItem>(), model.verify(listOf(items[1])))
    }

    @Test
    fun `selecting every copy is allowed, if they are still what was shown`() = test {
        val items = copies(1, 2)
        val model = model(FakeMedia(items))
        advanceUntilIdle()
        assertEquals(items, model.verify(items))
    }

    @Test
    fun `what was never called a copy is left to the ordinary bin`() = test {
        val items = listOf(photo(1, size = 1))
        val model = model(FakeMedia(items))
        advanceUntilIdle()
        assertEquals(items, model.verify(items))
    }

    @Test
    fun `a library that fails or is loading shows that`() = test {
        val media = FakeMedia()
        media.library.value = MediaState.Failed
        val model = model(media)
        advanceUntilIdle()
        assertEquals(CleanUpState.Failed, model.state.value)
    }
}

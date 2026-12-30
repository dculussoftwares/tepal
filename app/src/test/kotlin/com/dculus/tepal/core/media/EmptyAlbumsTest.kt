package com.dculus.tepal.core.media

import app.cash.turbine.test
import com.dculus.tepal.core.data.EmptyAlbum
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class EmptyAlbumsTest {
    private var items = listOf(item(1))
    private val table = MutableStateFlow(listOf<EmptyAlbum>())

    private fun TestScope.repository(scope: CoroutineScope) = MediaStoreRepository(
        read = { bin -> MediaState.Ready(if (bin) emptyList() else items.toList()) },
        readAccess = { PhotoAccess.All },
        scope = scope,
        io = StandardTestDispatcher(testScheduler),
        emptyAlbums = table,
        forgetEmptyAlbum = { gone -> table.value = table.value - gone },
    )

    private fun TestScope.scope() = CoroutineScope(StandardTestDispatcher(testScheduler) + Job())

    private fun empty(path: String, createdAt: Long = 9_000_000_000_000) =
        EmptyAlbum("external_primary", path, createdAt)

    @Test
    fun `a new album shows at once, newest first, under its folder's name`() = runTest {
        val scope = scope()
        val repository = repository(scope)

        repository.albums.test {
            advanceUntilIdle()
            assertEquals(listOf("Camera"), expectMostRecentItem().map { it.name })

            table.value = listOf(empty("Pictures/Madurai/"))
            advanceUntilIdle()

            val albums = expectMostRecentItem()
            assertEquals(listOf("Madurai", "Camera"), albums.map { it.name })
            assertEquals(0, albums.first().count)
            assertEquals(null, albums.first().cover)
        }
        scope.cancel()
    }

    @Test
    fun `once MediaStore reports the folder the row goes and the album is listed once`() = runTest {
        val scope = scope()
        table.value = listOf(empty("Pictures/Madurai/"), empty("Pictures/Other/"))
        val repository = repository(scope)
        advanceUntilIdle()
        assertEquals(2, table.value.size)

        items = listOf(item(2, path = "Pictures/madurai/"), item(1))
        repository.refresh()
        advanceUntilIdle()

        assertEquals(listOf(empty("Pictures/Other/")), table.value)
        repository.albums.test {
            advanceUntilIdle()
            assertEquals(1, expectMostRecentItem().count { it.name.equals("madurai", ignoreCase = true) })
        }
        scope.cancel()
    }
}

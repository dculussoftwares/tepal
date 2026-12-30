package com.dculus.tepal.feature.search

import android.app.Application
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import com.dculus.tepal.core.media.LocationPermission
import com.dculus.tepal.core.media.MediaState
import com.dculus.tepal.core.media.PhotoAccess
import com.dculus.tepal.core.media.item
import com.dculus.tepal.core.places.PlaceIndex
import com.dculus.tepal.core.search.SearchRepository
import com.dculus.tepal.feature.photos.FakeRepository
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class SearchViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val repository = FakeRepository()
    private val saved = SavedStateHandle()

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.model(): SearchViewModel {
        val search = SearchRepository(
            repository.library,
            MutableStateFlow(PlaceIndex(ready = true)),
            CoroutineScope(backgroundScope.coroutineContext),
            dispatcher,
            today = { LocalDate.of(2026, 12, 30) },
        )
        val application = ApplicationProvider.getApplicationContext<Application>()
        val model = SearchViewModel(repository, search, LocationPermission(application), saved, dispatcher)
        model.state.launchIn(backgroundScope)
        return model
    }

    /** The shared index runs in the background scope, which `advanceUntilIdle` does not wait for. */
    private fun TestScope.settle() {
        advanceTimeBy(2_000)
        runCurrent()
    }

    private fun SearchViewModel.answer() = (state.value as SearchUiState.Content).answer

    private fun library() {
        repository.library.value = MediaState.Ready(listOf(item(1, video = true), item(2)))
    }

    @Test
    fun `loading, no access and partial access`() = runTest(dispatcher) {
        val model = model()
        settle()
        assertEquals(SearchUiState.Loading, model.state.value)

        repository.access.value = PhotoAccess.None
        settle()
        assertEquals(SearchUiState.NoAccess, model.state.value)

        repository.access.value = PhotoAccess.Partial
        library()
        settle()
        assertTrue((model.state.value as SearchUiState.Content).partial)
    }

    @Test
    fun `the last words typed win, and nothing is only said after a pause`() = runTest(dispatcher) {
        library()
        val model = model()
        settle()
        assertTrue(model.answer() is Answer.Start)

        model.onQuery("vid")
        advanceTimeBy(TYPING_MILLIS / 2)
        model.onQuery("video")
        settle()
        assertEquals("video", (model.answer() as Answer.Found).query)

        model.onQuery("videozz")
        advanceTimeBy(TYPING_MILLIS + NOTHING_MILLIS / 2)
        runCurrent()
        // Still the last results, not an error.
        assertTrue(model.answer() is Answer.Found)
        settle()
        assertEquals(Answer.Nothing(placesUnknown = true), model.answer())

        model.onQuery("")
        settle()
        assertTrue(model.answer() is Answer.Start)
    }

    @Test
    fun `the words survive the app being killed, and results follow the library`() = runTest(dispatcher) {
        library()
        model().onQuery("video")
        val again = model()
        settle()
        assertEquals("video", again.query)
        assertEquals(listOf(1L), (again.answer() as Answer.Found).result.items.map { it.id })

        repository.library.value = MediaState.Ready(listOf(item(3, video = true)))
        settle()
        assertEquals(listOf(3L), (again.answer() as Answer.Found).result.items.map { it.id })
    }
}

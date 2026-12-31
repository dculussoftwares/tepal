package com.dculus.tepal.feature.search

import android.app.Application
import org.junit.Assert.assertNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.first
import java.io.File
import com.dculus.tepal.core.faces.person
import com.dculus.tepal.core.faces.facesOn
import com.dculus.tepal.core.faces.LinkFaceRepository
import com.dculus.tepal.core.faces.FacesState
import com.dculus.tepal.core.faces.FaceIndex
import com.dculus.tepal.core.data.SettingsStore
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
    private val faces = LinkFaceRepository()
    private val settings = SettingsStore({ File.createTempFile("search", ".preferences_pb").apply { delete() } }, CoroutineScope(Dispatchers.Unconfined))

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
            people = faces.index.map { it.named },
        )
        val application = ApplicationProvider.getApplicationContext<Application>()
        val model = SearchViewModel(
            repository, search, LocationPermission(application), saved, dispatcher, faces, settings,
        )
        model.state.launchIn(backgroundScope)
        model.facesCard.launchIn(backgroundScope)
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

    @Test
    fun `search never waits for faces, and finds a name once there is one`() = runTest(dispatcher) {
        faces.state.value = FacesState.Unknown
        faces.index.value = FaceIndex(ready = false)
        library()
        val model = model()
        model.onQuery("video")
        settle()
        assertEquals(listOf(1L), (model.answer() as Answer.Found).result.items.map { it.id })

        model.onQuery("amma")
        settle()
        assertTrue(model.answer() is Answer.Nothing)

        faces.index.value = FaceIndex(people = listOf(person(5, "Amma", item(2))), ready = true)
        settle()
        val result = (model.answer() as Answer.Found).result
        assertEquals(listOf(2L), result.items.map { it.id })
        assertEquals(listOf(5L), result.people.map { it.id })
    }

    @Test
    fun `the card offers face groups while they are off, until it is closed`() = runTest(dispatcher) {
        faces.state.value = FacesState.Unknown
        library()
        val model = model()
        settle()
        assertNull("nothing flashes before it is known", model.facesCard.value)

        faces.state.value = FacesState.Off
        settle()
        assertEquals(FacesCard.Offer, model.facesCard.value)

        model.closeFacesCard()
        settings.settings.first { it?.facesCardClosed == true }
        settle()
        assertNull(model.facesCard.value)
    }

    @Test
    fun `with face groups on the card asks for names only while nobody has one`() = runTest(dispatcher) {
        faces.state.value = facesOn()
        library()
        val model = model()
        settle()
        assertNull("nobody to name", model.facesCard.value)

        faces.index.value = FaceIndex(people = listOf(person(5, null, item(2))), ready = true)
        settle()
        assertEquals(FacesCard.NamePeople, model.facesCard.value)

        faces.index.value = FaceIndex(people = listOf(person(5, "Amma", item(2))), ready = true)
        settle()
        assertNull(model.facesCard.value)

        faces.state.value = FacesState.Getting(0, 1)
        settle()
        assertNull(model.facesCard.value)
    }
}

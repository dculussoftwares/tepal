package com.dculus.tepal.feature.search

import android.app.Application
import org.junit.Assert.assertNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.first
import java.io.File
import com.dculus.tepal.core.describe.DescribeState
import com.dculus.tepal.core.describe.Described
import com.dculus.tepal.core.describe.FakeDescribeRepository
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
    private val describe = FakeDescribeRepository()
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
            repository, search, LocationPermission(application), saved, dispatcher, faces, settings, describe,
        )
        model.state.launchIn(backgroundScope)
        model.facesCard.launchIn(backgroundScope)
        model.describeCard.launchIn(backgroundScope)
        model.examples.launchIn(backgroundScope)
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

    private fun describing(vararg found: Pair<String, Described>) {
        describe.state.value = DescribeState.On(2, 2, DescribeState.On.Activity.Done)
        describe.found.value = mapOf(*found)
    }

    @Test
    fun `sure results come first, and a description adds only other photos`() = runTest(dispatcher) {
        repository.library.value = MediaState.Ready(listOf(item(1).copy(name = "cat.jpg"), item(2), item(3)))
        describing("cat" to Described(best = listOf(item(1), item(2)), maybe = listOf(item(3))))
        val model = model()
        settle()
        model.onQuery("cat")
        advanceTimeBy(TYPING_MILLIS + 1)
        runCurrent()
        assertEquals(Answer.Found("cat", (model.answer() as Answer.Found).result), model.answer())
        assertEquals(listOf(1L), (model.answer() as Answer.Found).result.items.map { it.id })

        settle()
        assertEquals(Described(listOf(item(2)), listOf(item(3))), (model.answer() as Answer.Found).described)
    }

    @Test
    fun `words are read as a description only after a pause, and dates and types never are`() = runTest(dispatcher) {
        library()
        describing("a cat" to Described(best = listOf(item(2))))
        val model = model()
        settle()
        for (words in listOf("a", "a c", "a ca")) {
            model.onQuery(words)
            advanceTimeBy(DESCRIBE_MILLIS / 2)
        }
        model.onQuery("a cat")
        settle()
        assertEquals(listOf("find a cat"), describe.calls)
        assertEquals(listOf(2L), (model.answer() as Answer.Found).described.best.map { it.id })

        model.onQuery("videos")
        settle()
        assertEquals(listOf("find a cat"), describe.calls)
    }

    @Test
    fun `nothing is said to be missing before the description was read`() = runTest(dispatcher) {
        library()
        describing()
        val model = model()
        settle()
        model.onQuery("zebra")
        advanceTimeBy(TYPING_MILLIS + DESCRIBE_MILLIS)
        runCurrent()
        assertTrue(model.answer() is Answer.Start)
        settle()
        assertTrue(model.answer() is Answer.Nothing)

        describe.found.value = mapOf("zebra" to Described(maybe = listOf(item(2))))
        settle()
        assertEquals(listOf(2L), (model.answer() as Answer.Found).described.maybe.map { it.id })
    }

    @Test
    fun `examples are offered only while they find something`() = runTest(dispatcher) {
        library()
        val model = model()
        settle()
        assertEquals(emptyList<String>(), model.examples.value)

        describing("Cat" to Described(best = listOf(item(2))), "Food" to Described(maybe = listOf(item(2))))
        settle()
        assertEquals(listOf("Cat"), model.examples.value)
    }

    @Test
    fun `the card about descriptions shows while they are off, until it is closed`() = runTest(dispatcher) {
        library()
        val model = model()
        settle()
        assertTrue(model.describeCard.value)

        model.closeDescribeCard()
        settings.settings.first { it?.describeCardClosed == true }
        settle()
        assertEquals(false, model.describeCard.value)
    }
}

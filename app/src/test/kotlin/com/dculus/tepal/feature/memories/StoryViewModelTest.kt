package com.dculus.tepal.feature.memories

import androidx.lifecycle.SavedStateHandle
import com.dculus.tepal.core.faces.FakeFaceRepository
import com.dculus.tepal.core.faces.faceIndex
import com.dculus.tepal.core.faces.person
import com.dculus.tepal.core.media.MediaState
import com.dculus.tepal.core.memories.FakePlaces
import com.dculus.tepal.core.memories.HiddenStore
import com.dculus.tepal.core.memories.HiddenThing
import com.dculus.tepal.core.memories.MemoriesRepository
import com.dculus.tepal.core.memories.Today
import com.dculus.tepal.core.memories.taken
import com.dculus.tepal.feature.photos.FakeRepository
import com.dculus.tepal.finish
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class StoryViewModelTest {
    @get:Rule val folder = TemporaryFolder()

    private val scope = CoroutineScope(Job() + Dispatchers.Default)
    private val newer = taken(1, "2026-01-02")
    private val older = taken(2, "2024-01-02")
    private val media = FakeRepository().apply { library.value = MediaState.Ready(listOf(newer, older)) }
    private val faces = FakeFaceRepository(faceIndex(listOf(person(7, "Priya", listOf(newer)))))
    private val places = FakePlaces()
    private val store by lazy { HiddenStore({ File(folder.root, "memories.preferences_pb") }, scope) }
    private val models = mutableListOf<StoryViewModel>()

    @Before
    fun main() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun stop() {
        models.finish()
        scope.cancel()
        Dispatchers.resetMain()
    }

    private fun model(yearsAgo: Int = 0): StoryViewModel {
        val repository = MemoriesRepository(media, store, MutableStateFlow(false), places, faces, scope, Dispatchers.Default) {
            Today(LocalDate.parse("2027-01-02"), ZoneId.systemDefault())
        }
        return StoryViewModel(repository, store, faces, places, SavedStateHandle(mapOf("yearsAgo" to yearsAgo)))
            .also { models += it }
    }

    private suspend fun StoryViewModel.await(want: (StoryState) -> Boolean) = withTimeout(10_000) { state.first(want) }

    private suspend fun StoryViewModel.showing(id: Long) =
        await { it is StoryState.Showing && it.item.id == id } as StoryState.Showing

    @Test
    fun `it goes year by year and ends after the oldest`() = runBlocking {
        val model = model()
        model.showing(1)

        model.next()
        model.showing(2)
        model.previous()
        model.showing(1)
        model.next()
        model.next()

        assertEquals(StoryState.Closed, model.state.value)
    }

    @Test
    fun `it starts at the year that was tapped`() = runBlocking {
        model(yearsAgo = 3).showing(2)
        Unit
    }

    @Test
    fun `hiding a person offered by name moves the story on`() = runBlocking {
        val model = model()
        model.showing(1)

        model.openSheet()
        val choices = (model.await { it is StoryState.Showing && it.choices != null } as StoryState.Showing).choices!!
        assertEquals(
            listOf(HiddenThing.Kind.Day, HiddenThing.Kind.Person, HiddenThing.Kind.Album),
            choices.map { it.kind },
        )

        model.hide(choices[1])

        model.showing(2)
        Unit
    }

    @Test
    fun `hiding the last thing there is ends the story`() = runBlocking {
        media.library.value = MediaState.Ready(listOf(newer))
        val model = model()
        model.showing(1)

        model.hide(HiddenThing.day(LocalDate.parse("2026-01-02")))

        model.await { it == StoryState.Closed }
        Unit
    }
}

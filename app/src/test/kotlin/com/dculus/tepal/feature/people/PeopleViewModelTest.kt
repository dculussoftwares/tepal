package com.dculus.tepal.feature.people

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelStore
import com.dculus.tepal.core.data.SettingsStore
import com.dculus.tepal.core.faces.FakeFaceRepository
import com.dculus.tepal.core.faces.SamePair
import com.dculus.tepal.core.faces.faceIndex
import com.dculus.tepal.core.faces.person
import com.dculus.tepal.core.media.item
import com.dculus.tepal.feature.photos.FakeRepository
import java.io.File
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class PeopleViewModelTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)

    private val amma = person(1, "Amma", 1L..5L)
    private val appa = person(2, "Appa", 4L..6L)
    private val unnamed = person(3, null, 10L..11L)
    private val faces = FakeFaceRepository(faceIndex(listOf(amma, appa, unnamed), listOf(SamePair(amma, unnamed))))

    @Before
    fun main() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun reset() {
        scope.cancel()
        Dispatchers.resetMain()
    }

    private fun settings() = SettingsStore({ File(folder.root, "settings.preferences_pb") }, scope)

    private fun people() = PeopleViewModel(faces, FakeRepository(), settings())

    private fun TestScope.page(personId: Long = 1): PersonViewModel {
        val model = PersonViewModel(SavedStateHandle(mapOf(PERSON_ID to personId)), faces, Dispatchers.Unconfined)
        backgroundScope.launch(Dispatchers.Unconfined) { model.ui.collect() }
        return model
    }

    @Test
    fun `yes puts the second group into the first, and undo asks about them again`() = runTest {
        val model = people()
        val pair = faces.index.value.pairs.single()

        model.same(pair)
        assertEquals("join 3 1", faces.calls.last())
        assertEquals(setOf(pair.key), model.checking.value.handled)
        assertEquals(PeopleMessage.Joined("Amma"), model.edits.notice.value?.message)

        model.undo()
        assertEquals("undo", faces.calls.last())
        assertTrue(model.checking.value.handled.isEmpty())
        assertEquals(0, model.checking.value.done)
        assertNull(model.edits.notice.value)
    }

    @Test
    fun `no is remembered, skip is not`() = runTest {
        val model = people()
        val pair = faces.index.value.pairs.single()

        model.skip(pair)
        assertTrue(faces.calls.isEmpty())
        assertEquals(1, model.checking.value.done)

        model.startChecking()
        assertEquals(0, model.checking.value.done)
        assertEquals(setOf(pair.key), model.checking.value.handled)

        model.notSame(pair)
        assertEquals(listOf("notSame 1 3"), faces.calls)
    }

    @Test
    fun `a change that is not saved says so and keeps the question`() = runTest {
        faces.fails = true
        val model = people()

        model.same(faces.index.value.pairs.single())

        assertEquals(PeopleMessage.SaveFailed, model.edits.notice.value?.message)
        assertTrue(model.checking.value.handled.isEmpty())
    }

    @Test
    fun `a change finishes after its page has closed`() = runTest {
        val model = people()
        val store = ViewModelStore().apply { put("people", model) }
        val gate = CompletableDeferred<Unit>()
        faces.gate = gate

        model.rename(3, "Kavi")
        store.clear()
        gate.complete(Unit)

        assertEquals(listOf("rename 3 Kavi"), faces.calls)
    }

    @Test
    fun `a name someone has already is found, whatever its case and spaces`() {
        val everyone = faces.index.value.people

        assertEquals(1L, namesake(everyone, 3, " amma ")?.id)
        assertNull(namesake(everyone, 1, "Amma"))
        assertNull(namesake(everyone, 3, "Ammu"))
        assertNull(namesake(everyone, 3, "  "))
    }

    @Test
    fun `chips are the named people most often in the same photos`() {
        val index = faceIndex(
            listOf(
                person(1, "Amma", 1L..9L),
                person(2, "Appa", 1L..2L),
                person(3, "Kavi", 1L..5L),
                person(4, null, 1L..9L),
                person(5, "Priya", 1L..3L),
                person(6, "Arjun", 1L..1L),
                person(7, "Alone", 30L..31L),
            ),
        )

        val ui = personUi(index, 1, null, ZoneOffset.UTC)

        assertEquals(listOf("Kavi", "Priya", "Appa"), ui.chips.map { it.name })
        assertEquals(listOf(1L, 2L), personUi(index, 1, 2, ZoneOffset.UTC).items.map { it.id })
        // Someone who is never with them shows everything.
        assertNull(personUi(index, 1, 7, ZoneOffset.UTC).withId)
    }

    @Test
    fun `photos come by month, with the years they span`() {
        fun at(id: Long, year: Int, month: Int) =
            item(id, takenAt = LocalDate.of(year, month, 2).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli())
        val items = listOf(at(1, 2026, 12), at(2, 2026, 12), at(3, 2014, 3), item(4, takenAt = 0))

        val ui = personUi(faceIndex(listOf(person(1, "Amma", items))), 1, null, ZoneOffset.UTC)

        assertEquals(
            listOf(YearMonth.of(2026, 12), YearMonth.of(2014, 3), null),
            ui.rows.filterIsInstance<PersonRow.Month>().map { it.month },
        )
        assertEquals(7, ui.rows.size)
        assertEquals(2014 to 2026, ui.firstYear to ui.lastYear)
    }

    @Test
    fun `joining an unnamed page into a named person goes on with that person, and undo returns`() = runTest {
        val model = page(3)

        model.join(amma)

        assertEquals("join 3 1", faces.calls.last())
        assertEquals(1L, model.ui.value.person?.id)
        model.undo()
        assertEquals(3L, model.ui.value.person?.id)
    }

    @Test
    fun `joining someone unnamed into a named page keeps the page`() = runTest {
        val model = page(1)

        model.join(unnamed)

        assertEquals("join 3 1", faces.calls.last())
        assertEquals(1L, model.ui.value.person?.id)
    }

    @Test
    fun `a join that is not saved stays on the same person`() = runTest {
        faces.fails = true
        val model = page(3)

        model.join(amma)

        assertEquals(3L, model.ui.value.person?.id)
        assertEquals(PeopleMessage.SaveFailed, model.edits.notice.value?.message)
    }

    @Test
    fun `photos taken out can be put back`() = runTest {
        val model = page(1)

        model.takeOut(setOf(1L, 2L))
        assertEquals(3, model.ui.value.items.size)
        assertEquals(PeopleMessage.TakenOut("Amma", 2), model.edits.notice.value?.message)

        model.undo()
        assertEquals(5, model.ui.value.items.size)
    }

    @Test
    fun `turning off deletes everything, and says when something is left`() = runTest {
        val model = PeopleSettingsViewModel(faces, settings())

        faces.fails = true
        model.turnOff()
        assertFalse(model.turnedOff.value)
        assertEquals(PeopleMessage.DeleteFailed, model.edits.notice.value?.message)

        faces.fails = false
        model.turnOff()
        assertTrue(model.turnedOff.value)
    }
}

package com.dculus.tepal.feature.viewer

import kotlinx.coroutines.flow.MutableStateFlow
import com.dculus.tepal.core.places.PlaceRepository
import com.dculus.tepal.core.places.PlaceName
import com.dculus.tepal.core.places.PlaceIndex
import com.dculus.tepal.core.places.PlaceGroup
import com.dculus.tepal.core.places.Place
import androidx.lifecycle.SavedStateHandle
import com.dculus.tepal.core.faces.person
import com.dculus.tepal.core.faces.facesOn
import com.dculus.tepal.core.faces.LinkFaceRepository
import com.dculus.tepal.core.faces.FaceIndex
import com.dculus.tepal.core.media.AlbumKey
import com.dculus.tepal.core.media.FailureReason
import com.dculus.tepal.core.media.MediaRequestLauncher.Outcome
import com.dculus.tepal.core.media.MediaState
import com.dculus.tepal.core.media.RenameResult
import com.dculus.tepal.core.media.SaveResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class ViewerViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val prompts = mutableListOf<MediaPrompt>()
    private lateinit var repository: FakeRepository
    private val changes = FakeChanges()

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun viewer(
        vararg ids: Long,
        start: Long = ids.first(),
        source: ViewerSource = ViewerSource.Library,
        saved: SavedStateHandle = SavedStateHandle(),
    ): ViewerViewModel {
        if (!::repository.isInitialized) repository = FakeRepository(*ids.map { item(it) }.toTypedArray())
        val model = ViewerViewModel(repository, changes, NoDetails, FakeLocationRemover(), source, start, saved)
        model.prompts.onEach { prompts += it }.launchIn(CoroutineScope(dispatcher))
        return model
    }

    private val ViewerViewModel.shown get() = state.value.currentId
    private val ViewerViewModel.ids get() = state.value.items.map { it.id }

    private fun agree() = prompts.last().onOutcome(Outcome(approvedRequests = 1, refused = false))

    private fun refuse() = prompts.last().onOutcome(Outcome(approvedRequests = 0, refused = true))

    /** Delete, agree to Android's question and let MediaStore catch up. */
    private fun ViewerViewModel.binCurrent() {
        val id = shown
        delete()
        agree()
        repository.remove(id)
    }

    @Test
    fun `opens on the start item`() {
        val model = viewer(1, 2, 3, start = 2)

        assertEquals(2, model.shown)
        assertFalse(model.state.value.closed)
    }

    @Test
    fun `a start item that no longer exists closes rather than showing another photo`() {
        val model = viewer(1, 2, 3, start = 9)

        assertTrue(model.state.value.closed)
    }

    @Test
    fun `waits while the library is loading`() {
        repository = FakeRepository()
        repository.library.value = MediaState.Loading
        val model = viewer(start = 2)

        assertFalse(model.state.value.closed)
        repository.set(item(1), item(2))
        assertEquals(2, model.shown)
    }

    @Test
    fun `new photos arriving don't move off the current one`() {
        val model = viewer(1, 2, 3, start = 2)

        repository.set(item(7), item(1), item(2), item(3))

        assertEquals(2, model.shown)
        assertEquals(listOf<Long>(7, 1, 2, 3), model.ids)
    }

    @Test
    fun `deleting the first item shows the next one`() {
        val model = viewer(1, 2, 3)

        model.binCurrent()

        assertEquals(2, model.shown)
    }

    @Test
    fun `deleting the last item shows the one before it`() {
        val model = viewer(1, 2, 3, start = 3)

        model.binCurrent()

        assertEquals(2, model.shown)
        assertFalse(model.state.value.closed)
    }

    @Test
    fun `deleting the only item keeps Undo on screen, then closes`() {
        val model = viewer(1)

        model.binCurrent()

        assertFalse(model.state.value.closed)
        assertEquals(1L, model.state.value.undo?.id)
        model.dismissUndo()
        assertTrue(model.state.value.closed)
    }

    @Test
    fun `the only item vanishing by itself closes`() {
        val model = viewer(1)

        repository.remove(1)

        assertTrue(model.state.value.closed)
    }

    @Test
    fun `when the current item and its neighbour both vanish, the next survivor is shown`() {
        val model = viewer(1, 2, 3, 4, start = 2)

        repository.remove(2, 3)

        assertEquals(4, model.shown)
    }

    @Test
    fun `only the album's items are swiped through`() {
        val other = camera.copy(relativePath = "Pictures/Other/")
        repository = FakeRepository(item(1), item(2, album = other), item(3))

        val model = viewer(start = 1, source = ViewerSource.Album(camera))

        assertEquals(listOf<Long>(1, 3), model.ids)
    }

    @Test
    fun `an unstarred favourite stays until it is swiped away`() {
        repository = FakeRepository(item(1, favourite = true), item(2, favourite = true))
        val model = viewer(start = 1, source = ViewerSource.Favourites)

        repository.set(item(1), item(2, favourite = true))

        assertEquals(1, model.shown)
        assertEquals(listOf<Long>(1, 2), model.ids)
        model.onSettled(2)
        assertEquals(listOf<Long>(2), model.ids)
        assertEquals(2, model.shown)
    }

    @Test
    fun `actions use the item the pager settled on`() {
        val model = viewer(1, 2, 3)

        model.onSettled(3)
        model.toggleFavourite()

        assertEquals(listOf("star 3"), changes.asked)
    }

    @Test
    fun `favourite updates right away when Android needs no question, and reverts if refused`() {
        changes.skipsConfirmation = true
        val model = viewer(1)

        model.toggleFavourite()
        assertTrue(model.state.value.current!!.isFavourite)

        refuse()
        assertFalse(model.state.value.current!!.isFavourite)
    }

    @Test
    fun `favourite updates on approval and refreshes right away`() {
        val model = viewer(1)

        model.toggleFavourite()
        assertFalse(model.state.value.current!!.isFavourite)

        agree()
        assertTrue(model.state.value.current!!.isFavourite)
        assertEquals(1, repository.refreshes)

        // A stale emission does not undo it, and the confirming emission clears the override.
        repository.set(item(1, favourite = false))
        assertTrue(model.state.value.current!!.isFavourite)
        repository.set(item(1, favourite = true))
        assertTrue(model.state.value.current!!.isFavourite)
    }

    @Test
    fun `a page that is not in the list is never made current`() {
        val model = viewer(1, 2)

        model.onSettled(8)

        assertEquals(1, model.shown)
    }

    @Test
    fun `with Android asking, delete shows only Android's confirmation`() {
        val model = viewer(1, 2)

        model.delete()

        assertNull(model.state.value.sheet)
        assertEquals(1, prompts.size)
        assertEquals(listOf("bin 1"), changes.asked)
    }

    @Test
    fun `with Android silent, delete asks in the app first and only once`() {
        changes.skipsConfirmation = true
        val model = viewer(1, 2)

        model.delete()

        assertTrue(model.state.value.sheet is ViewerSheet.ConfirmBin)
        assertEquals(emptyList<String>(), changes.asked)
        model.confirmBin()
        assertNull(model.state.value.sheet)
        assertEquals(1, prompts.size)
        assertEquals(listOf("bin 1"), changes.asked)
    }

    @Test
    fun `cancelling the app's confirmation changes nothing`() {
        changes.skipsConfirmation = true
        val model = viewer(1, 2)

        model.delete()
        model.dismissSheet()
        model.confirmBin()

        assertEquals(emptyList<String>(), changes.asked)
    }

    @Test
    fun `the confirmation goes away if its item vanishes`() {
        changes.skipsConfirmation = true
        val model = viewer(1, 2)
        model.delete()

        repository.remove(1)
        model.confirmBin()

        assertNull(model.state.value.sheet)
        assertEquals(emptyList<String>(), changes.asked)
    }

    @Test
    fun `refusing Android's question keeps the item and offers no undo`() {
        val model = viewer(1, 2)

        model.delete()
        refuse()

        assertEquals(1, model.shown)
        assertNull(model.state.value.undo)
    }

    @Test
    fun `refusing after the only item was kept does not close`() {
        val model = viewer(1)

        model.delete()
        refuse()

        assertFalse(model.state.value.closed)
    }

    @Test
    fun `undo restores the item and returns to it`() {
        val model = viewer(1, 2, 3, start = 2)
        model.binCurrent()
        assertEquals(3, model.shown)

        model.undo()
        agree()
        val jumps = model.state.value.jumps
        repository.set(item(1), item(2), item(3))

        assertEquals(listOf("bin 2", "restore 2"), changes.asked)
        assertEquals(2, model.shown)
        assertEquals(jumps + 1, model.state.value.jumps)
        assertNull(model.state.value.undo)
    }

    @Test
    fun `undo of the only item brings the viewer back`() {
        val model = viewer(1)
        model.binCurrent()

        model.undo()
        agree()
        assertFalse(model.state.value.closed)
        repository.set(item(1))

        assertEquals(listOf<Long>(1), model.ids)
        assertFalse(model.state.value.closed)
    }

    @Test
    fun `refusing to restore the only item closes`() {
        val model = viewer(1)
        model.binCurrent()

        model.undo()
        refuse()

        assertTrue(model.state.value.closed)
    }

    @Test
    fun `undo is offered when the answer was lost but the item is in the bin`() {
        val model = viewer(1, 2)
        model.delete()

        repository.bin.value = MediaState.Ready(listOf(item(1)))
        repository.remove(1)

        assertEquals(1L, model.state.value.undo?.id)
        assertEquals(2, model.shown)
    }

    @Test
    fun `rename waits for permission and then changes the name`() {
        val model = viewer(1)
        model.showRename()

        model.rename("Hills.jpg")
        assertNull(changes.renamedTo)
        agree()

        assertEquals("Hills.jpg", changes.renamedTo)
        assertNull(model.state.value.message)
    }

    @Test
    fun `a refused rename changes nothing`() {
        val model = viewer(1)
        model.showRename()

        model.rename("Hills.jpg")
        refuse()

        assertNull(changes.renamedTo)
    }

    @Test
    fun `a name taken at the last moment is reported`() {
        changes.renameResult = RenameResult.NameTaken
        val model = viewer(1)
        model.showRename()

        model.rename("Hills.jpg")
        agree()

        assertEquals(ViewerMessage.NameTaken, model.state.value.message)
    }

    @Test
    fun `removing the location saves a copy in the same format`() {
        val model = viewer(1)
        model.showDetails()

        model.removeLocation()

        assertEquals(listOf("save 1 as image/jpeg jpg"), changes.asked)
        assertEquals(1, changes.saved.size())
        assertEquals(ViewerMessage.CopySaved, model.state.value.message)
    }

    @Test
    fun `a full disk is reported when saving the copy`() {
        changes.saveFailure = SaveResult.Failed(FailureReason.NoSpace)
        val model = viewer(1)
        model.showDetails()

        model.removeLocation()

        assertEquals(ViewerMessage.NoSpace, model.state.value.message)
        assertFalse(model.state.value.saving)
    }

    @Test
    fun `the shown item survives the screen being rebuilt`() {
        val saved = SavedStateHandle()
        viewer(1, 2, 3, saved = saved).onSettled(3)

        val again = viewer(1, 2, 3, saved = saved)

        assertEquals(3, again.shown)
        assertNotNull(again.state.value.current)
    }

    @Test
    fun `swiping from Photos skips WhatsApp when Photos does, but its album still has it`() {
        val whatsApp = item(2).copy(album = AlbumKey("external_primary", "WhatsApp/Media/WhatsApp Images/"))
        repository = FakeRepository(item(1), whatsApp, item(3))
        fun open(source: ViewerSource, show: Boolean) = ViewerViewModel(
            repository, changes, NoDetails, FakeLocationRemover(), source, startId = 1, SavedStateHandle(), show,
        )

        assertEquals(listOf(1L, 3L), open(ViewerSource.Library, show = false).ids)
        assertEquals(listOf(1L, 2L, 3L), open(ViewerSource.Library, show = true).ids)
        assertEquals(listOf(2L), open(ViewerSource.Album(whatsApp.album), show = false).ids)
    }

    @Test
    fun `asks the file rules whether the location permission is what is missing`() {
        val model = viewer(1)
        assertFalse(model.needsLocationAccess())

        changes.locationNeeded = true

        assertTrue(model.needsLocationAccess())
    }

    @Test
    fun `swiping from a place shows only its photos`() {
        repository = FakeRepository(item(1), item(2), item(3))
        val places = object : PlaceRepository {
            val town = PlaceName.of(Place(7, "Munnar", "Kerala", "IN", "India"), setOf("IN"))
            override val index = MutableStateFlow(PlaceIndex())

            override suspend fun nameAt(at: Coordinates) = town
        }
        val model = ViewerViewModel(
            repository, changes, NoDetails, FakeLocationRemover(), ViewerSource.Place(7), startId = 3,
            SavedStateHandle(), places = places,
        )
        assertFalse("waits until the place is known", model.state.value.loaded)

        val items = listOf(item(1), item(3))
        places.index.value = PlaceIndex(
            names = items.associate { it.id to places.town },
            places = listOf(PlaceGroup(places.town, items)),
            ready = true,
        )

        assertEquals(listOf(1L, 3L), model.ids)
        assertEquals(3, model.shown)
        assertEquals("Munnar", model.state.value.places.getValue(3).place.town)
        assertFalse(model.state.value.closed)
    }

    @Test
    fun `swiping from people shows the photos with all of them, once their groups are read`() {
        repository = FakeRepository(item(1), item(2), item(3), item(4))
        val faces = LinkFaceRepository(facesOn(), FaceIndex())
        val model = ViewerViewModel(
            repository, changes, NoDetails, FakeLocationRemover(), ViewerSource.People(listOf(8, 9)), startId = 3,
            SavedStateHandle(), faces = faces,
        )
        assertFalse("waits until the groups are read", model.state.value.loaded)

        // One of the two is hidden: their page shows their photos all the same.
        faces.index.value = FaceIndex(
            people = listOf(person(8, "Amma", item(1), item(2), item(3))),
            hidden = listOf(person(9, "Appa", item(1), item(3), item(4))),
            ready = true,
        )

        assertEquals(listOf(1L, 3L), model.ids)
        assertEquals(3, model.shown)
    }

    @Test
    fun `the people the viewer swipes through survive the route`() {
        val source = ViewerSource.People(listOf(8, 9))

        assertEquals(source, ViewerRoute.of(source, 3).source)
    }
}

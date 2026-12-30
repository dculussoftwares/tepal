package com.dculus.tepal.feature.select

import android.content.IntentSender
import androidx.lifecycle.SavedStateHandle
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.media.MediaState
import com.dculus.tepal.core.media.TransferProgress
import com.dculus.tepal.core.media.item
import com.dculus.tepal.core.ui.selection.FakeFileChanges
import com.dculus.tepal.core.ui.selection.FakeMedia
import com.dculus.tepal.core.ui.selection.id
import com.dculus.tepal.core.ui.selection.items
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class SelectionViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val prompts = mutableListOf<IntentSender>()
    private val shares = mutableListOf<List<MediaItem>>()
    private val changes = FakeFileChanges()
    private lateinit var media: FakeMedia

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun model(count: Int = 5, saved: SavedStateHandle = SavedStateHandle()): SelectionViewModel {
        if (!::media.isInitialized) media = FakeMedia(items(1L..count))
        val model = SelectionViewModel(media, changes, saved)
        model.requests.prompts.onEach { prompts += it }.launchIn(CoroutineScope(dispatcher))
        model.shares.onEach { shares += it }.launchIn(CoroutineScope(dispatcher))
        return model
    }

    private fun SelectionViewModel.select(vararg ids: Long) = selection.add(ids.toList())

    private val SelectionViewModel.undoIds get() = state.value.undo?.map { it.id }

    /** Agrees to the request on screen, [requests] times over as further ones appear. */
    private fun SelectionViewModel.agree(requests: Int = 1) = repeat(requests) { this.requests.answer(true) }

    private fun SelectionViewModel.refuse() = this.requests.answer(false)

    @Test
    fun `a check just before the bin can hold items back`() {
        val model = model()
        model.select(1, 3)

        model.delete { items -> items.filter { it.id != 3L } }

        assertEquals(listOf(1L), changes.asked.single().ids)
        assertEquals(setOf(1L), model.selection.ids)
        assertEquals(SelectMessage.Changed(1), model.state.value.message)
    }

    @Test
    fun `the check runs after our own question, not before`() {
        changes.skipsConfirmation = true
        val model = model()
        model.select(1)
        var checks = 0
        val check: suspend (List<MediaItem>) -> List<MediaItem> = { checks++; emptyList() }

        model.delete(check)
        assertEquals(0, checks)
        model.confirmDelete(check)

        assertEquals(1, checks)
        assertTrue(changes.asked.isEmpty())
    }

    @Test
    fun `without media management Android's dialog is the only question`() {
        val model = model()
        model.select(1, 3)

        model.delete()

        assertNull(model.state.value.confirm)
        assertEquals("bin", changes.asked.single().what)
        assertEquals(listOf(1L, 3L), changes.asked.single().ids)
        assertNull("nothing is undone before the person agrees", model.state.value.undo)
    }

    @Test
    fun `with media management our sheet asks first, once`() {
        changes.skipsConfirmation = true
        val model = model()
        model.select(1, 3)

        model.delete()

        assertEquals(listOf(1L, 3L), model.state.value.confirm?.map { it.id })
        assertTrue(changes.asked.isEmpty())

        model.confirmDelete()

        assertNull(model.state.value.confirm)
        assertEquals(1, prompts.size)
    }

    @Test
    fun `cancelling our sheet deletes nothing and keeps the selection`() {
        changes.skipsConfirmation = true
        val model = model()
        model.select(2)
        model.delete()

        model.dismissConfirm()
        model.confirmDelete()

        assertTrue(changes.asked.isEmpty())
        assertEquals(setOf(2L), model.selection.ids)
    }

    @Test
    fun `agreeing offers undo for exactly the binned items and deselects them`() {
        val model = model()
        model.select(1, 3)
        model.delete()

        model.agree()
        media.toBin(listOf(1, 3))

        assertEquals(listOf(1L, 3L), model.undoIds)
        assertTrue(model.selection.ids.isEmpty())
        assertTrue(model.selection.active)
    }

    @Test
    fun `refusing keeps the selection and offers nothing`() {
        val model = model()
        model.select(1, 3)
        model.delete()

        model.refuse()

        assertNull(model.state.value.undo)
        assertNull(model.state.value.message)
        assertEquals(setOf(1L, 3L), model.selection.ids)
    }

    @Test
    fun `when only the first of several requests is agreed, only its items are undone`() {
        val model = model(count = 2_500)
        model.selection.add(media.libraryIds())
        model.delete()
        model.agree()
        model.refuse()

        assertEquals(2_000, model.state.value.undo?.size)
        assertEquals(500, model.selection.count)
        val first = model.undoIds!!.toSet()
        assertTrue(model.selection.ids.none { it in first })
    }

    @Test
    fun `each request is made only once the one before is answered`() {
        // Android's requests share one PendingIntent: a second one made early cancels the first.
        val model = model(count = 4_500)
        model.selection.add(media.libraryIds())

        model.delete()
        assertEquals(listOf(2_000), changes.asked.map { it.ids.size })
        model.agree()
        assertEquals(listOf(2_000, 2_000), changes.asked.map { it.ids.size })
        model.agree()
        model.agree()

        assertEquals(listOf(2_000, 2_000, 500), changes.asked.map { it.ids.size })
        assertEquals(4_500, model.state.value.undo?.size)
        assertEquals(3, prompts.size)
    }

    @Test
    fun `a batch whose items are all gone is skipped`() {
        val model = model(count = 2_001)
        model.selection.add(media.libraryIds())
        changes.vanished += 1L..2_000L

        model.delete()
        model.agree()

        assertEquals(listOf(2_001L), model.undoIds)
    }

    @Test
    fun `undo restores exactly those items`() {
        val model = model()
        model.select(1, 3)
        model.delete()
        model.agree()
        media.toBin(listOf(1, 3))

        model.undo()

        assertEquals("restore", changes.asked.last().what)
        assertEquals(listOf(1L, 3L), changes.asked.last().ids)
        assertNull(model.state.value.undo)
        model.agree()
        assertNull(model.state.value.undo)
    }

    @Test
    fun `a refused undo can be tried again`() {
        val model = model()
        model.select(4)
        model.delete()
        model.agree()
        media.toBin(listOf(4))

        model.undo()
        model.refuse()

        assertEquals(listOf(4L), model.undoIds)
    }

    @Test
    fun `a partly agreed undo offers the rest again`() {
        val model = model(count = 2_500)
        model.selection.add(media.libraryIds())
        model.delete()
        model.agree(requests = 2)
        media.toBin(media.libraryIds())

        model.undo()
        model.agree()
        model.refuse()

        assertEquals(500, model.state.value.undo?.size)
    }

    @Test
    fun `an empty request list says that nothing changed`() {
        val model = model()
        model.select(1)
        changes.vanished += 1

        model.delete()

        assertEquals(SelectMessage.NothingChanged, model.state.value.message)
        assertNull(model.state.value.undo)
        assertTrue(prompts.isEmpty())
    }

    @Test
    fun `an undo with nothing left to restore says so`() {
        val model = model()
        model.select(1)
        model.delete()
        model.agree()
        media.toBin(listOf(1))
        changes.vanished += 1

        model.undo()

        assertEquals(SelectMessage.NothingChanged, model.state.value.message)
    }

    @Test
    fun `a failing MediaStore is a message, not a crash`() {
        val model = model()
        model.select(1)
        changes.broken = true

        model.delete()

        assertEquals(SelectMessage.Failed, model.state.value.message)
        assertEquals(setOf(1L), model.selection.ids)
    }

    @Test
    fun `if the screen is recreated while Android asks, the bin tells what happened`() {
        val model = model()
        model.select(1, 3)
        model.delete()

        // The answer is lost; MediaStore still moved the items.
        media.toBin(listOf(1, 3))

        assertEquals(listOf(1L, 3L), model.undoIds)
        assertTrue(model.selection.ids.isEmpty())
    }

    @Test
    fun `dismissing undo keeps it away`() {
        val model = model()
        model.select(1)
        model.delete()
        media.toBin(listOf(1))

        model.dismissUndo()
        media.toBin(listOf(2))

        assertNull(model.state.value.undo)
    }

    @Test
    fun `items that vanish leave the selection`() {
        val model = model()
        model.select(1, 2, 3)

        media.gone(2)

        assertEquals(setOf(1L, 3L), model.selection.ids)
    }

    @Test
    fun `a library that is still loading takes nothing away`() {
        val model = model()
        model.select(1, 2)

        media.library.value = MediaState.Loading

        assertEquals(setOf(1L, 2L), model.selection.ids)
    }

    @Test
    fun `favourite adds the star unless all selected have it`() {
        media = FakeMedia(listOf(item(1).copy(isFavourite = true), item(2)))
        val model = model()
        model.select(1, 2)

        model.toggleFavourite()
        assertEquals("star", changes.asked.last().what)
        model.agree()
        assertEquals(SelectMessage.Favourited(2), model.state.value.message)

        model.selection.clear()
        model.select(1)
        model.toggleFavourite()
        assertEquals("unstar", changes.asked.last().what)
    }

    @Test
    fun `share hands over the selected items in library order`() {
        val model = model()
        model.select(3, 1)

        model.share()

        assertEquals(listOf(listOf(1L, 3L)), shares.map { list -> list.map { it.uri.id } })
    }

    @Test
    fun `too many to share is said instead of crashing`() {
        val model = model(count = SHARE_LIMIT + 1)
        model.selection.add(media.libraryIds())

        model.share()

        assertTrue(shares.isEmpty())
        assertEquals(SelectMessage.TooManyToShare, model.state.value.message)
    }

    @Test
    fun `the selection survives the app being killed`() {
        val saved = SavedStateHandle()
        val model = model(saved = saved)
        model.select(1, 2)

        val after = SelectionViewModel(media, changes, SavedStateHandle(mapOf("selection" to model.selection.save())))

        assertTrue(after.selection.active)
        assertEquals(setOf(1L, 2L), after.selection.ids)
    }

    @Test
    fun `starting a copy or move ends the selection, and its progress leaves a new one alone`() {
        val model = model()
        model.select(1, 2)

        val progress = TransferProgress(id = 7, isMove = true, done = 0, total = 2, bytesDone = 0, bytesTotal = 10)
        changes.transfer.value = progress
        assertFalse(model.selection.active)

        model.select(3)
        changes.transfer.value = progress.copy(done = 1)
        changes.transfer.value = null
        assertEquals(setOf(3L), model.selection.ids)
    }
}

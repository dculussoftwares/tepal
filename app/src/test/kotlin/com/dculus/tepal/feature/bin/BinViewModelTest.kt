package com.dculus.tepal.feature.bin

import android.content.IntentSender
import com.dculus.tepal.core.media.MediaState
import com.dculus.tepal.core.media.PhotoAccess
import com.dculus.tepal.core.media.item
import com.dculus.tepal.core.ui.selection.FakeFileChanges
import com.dculus.tepal.core.ui.selection.FakeMedia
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class BinViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val prompts = mutableListOf<IntentSender>()
    private val changes = FakeFileChanges()
    private lateinit var media: FakeMedia

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun model(count: Int = 3): BinViewModel {
        if (!::media.isInitialized) media = FakeMedia(binned = items(1L..count))
        val model = BinViewModel(media, changes)
        model.requests.prompts.onEach { prompts += it }.launchIn(CoroutineScope(dispatcher))
        return model
    }

    /** Agrees to the request on screen, [requests] times over as further ones appear. */
    private fun BinViewModel.agree(requests: Int = 1) = repeat(requests) { this.requests.answer(true) }

    private fun BinViewModel.refuse() = this.requests.answer(false)

    private val BinViewModel.ids get() = state.value.items?.map { it.id }

    @Test
    fun `what expires first comes first, and unknown last`() {
        media = FakeMedia(
            binned = listOf(
                item(1).copy(binExpiresAtSeconds = null),
                item(2).copy(binExpiresAtSeconds = 500),
                item(3).copy(binExpiresAtSeconds = 100),
            ),
        )

        assertEquals(listOf(3L, 2L, 1L), model().ids)
    }

    @Test
    fun `restore takes the selected items only`() {
        val model = model()
        model.selection.toggle(2)

        model.restore()

        assertEquals("restore", changes.asked.single().what)
        assertEquals(listOf(2L), changes.asked.single().ids)
        model.agree()
        assertEquals(BinMessage.Restored(1), model.state.value.message)
        assertTrue(model.selection.ids.isEmpty())
    }

    @Test
    fun `with nothing selected, restore takes everything`() {
        val model = model()

        model.restore()

        assertEquals(listOf(1L, 2L, 3L), changes.asked.single().ids.sorted())
    }

    @Test
    fun `restore never asks our own question`() {
        changes.skipsConfirmation = true
        val model = model()

        model.restore()

        assertNull(model.state.value.confirm)
        assertEquals(1, prompts.size)
    }

    @Test
    fun `refusing changes nothing and keeps the selection`() {
        val model = model()
        model.selection.toggle(2)
        model.restore()

        model.refuse()

        assertEquals(setOf(2L), model.selection.ids)
        assertNull(model.state.value.message)
    }

    @Test
    fun `delete for good leaves the question to Android when it asks one`() {
        val model = model()
        model.selection.toggle(1)

        model.deleteForever()

        assertNull(model.state.value.confirm)
        assertEquals("delete", changes.asked.single().what)
        assertEquals(listOf(1L), changes.asked.single().ids)
    }

    @Test
    fun `delete for good asks our own question when Android will not`() {
        changes.skipsConfirmation = true
        val model = model()
        model.selection.toggle(1)

        model.deleteForever()

        assertTrue(changes.asked.isEmpty())
        assertEquals(1, model.state.value.confirm?.items?.size)
        assertEquals(false, model.state.value.confirm?.everything)

        model.confirmDelete()

        assertEquals(listOf(1L), changes.asked.single().ids)
        model.agree()
        assertEquals(BinMessage.Deleted(1), model.state.value.message)
    }

    @Test
    fun `cancelling our question deletes nothing`() {
        changes.skipsConfirmation = true
        val model = model()

        model.deleteForever()
        model.dismissConfirm()
        model.confirmDelete()

        assertTrue(changes.asked.isEmpty())
    }

    @Test
    fun `empty bin takes what was there when asked, not what arrived while the question was open`() {
        changes.skipsConfirmation = true
        val model = model()
        model.deleteForever()
        assertEquals(true, model.state.value.confirm?.everything)

        media.bin.value = MediaState.Ready(items(1L..5L))
        model.confirmDelete()

        assertEquals(listOf(1L, 2L, 3L), changes.asked.single().ids.sorted())
    }

    @Test
    fun `a partly agreed empty bin reports only what went`() {
        val model = model(count = 2_500)
        model.deleteForever()
        model.agree()
        model.refuse()

        assertEquals(BinMessage.Deleted(2_000), model.state.value.message)
    }

    @Test
    fun `an empty request list says that nothing changed`() {
        val model = model()
        changes.vanished += listOf(1L, 2L, 3L)

        model.deleteForever()

        assertEquals(BinMessage.NothingChanged, model.state.value.message)
        assertTrue(prompts.isEmpty())
    }

    @Test
    fun `an empty bin has nothing to do`() {
        media = FakeMedia()
        val model = model()

        model.restore()
        model.deleteForever()

        assertTrue(changes.asked.isEmpty())
        assertNull(model.state.value.confirm)
    }

    @Test
    fun `a failing MediaStore is a message, not a crash`() {
        val model = model()
        changes.broken = true

        model.restore()

        assertEquals(BinMessage.Failed, model.state.value.message)
    }

    @Test
    fun `items that vanish leave the selection`() {
        val model = model()
        model.selection.toggle(1)
        model.selection.toggle(2)

        media.gone(1)

        assertEquals(setOf(2L), model.selection.ids)
        assertEquals(listOf(2L, 3L), model.ids?.sorted())
    }

    @Test
    fun `says when access is partial`() {
        val model = model()
        assertEquals(false, model.state.value.partial)

        media.access.value = PhotoAccess.Partial

        assertEquals(true, model.state.value.partial)
    }
}

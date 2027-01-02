package com.dculus.tepal.feature.swipe

import android.content.IntentSender
import androidx.lifecycle.SavedStateHandle
import com.dculus.tepal.core.data.SwipeChoice
import com.dculus.tepal.core.data.SwipeChoiceDao
import com.dculus.tepal.core.media.MediaState
import com.dculus.tepal.core.media.PhotoAccess
import com.dculus.tepal.core.media.item
import com.dculus.tepal.core.ui.selection.FakeFileChanges
import com.dculus.tepal.core.ui.selection.FakeMedia
import com.dculus.tepal.core.ui.selection.id
import java.io.File
import java.time.ZoneOffset
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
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

private class FakeChoices : SwipeChoiceDao {
    private val rows = MutableStateFlow(emptyMap<Long, SwipeChoice>())
    var full = false

    val all get() = rows.value
    val kept get() = rows.value.values.filter { it.keep }.map { it.id }.toSet()
    val marked get() = rows.value.values.filterNot { it.keep }.map { it.id }.toSet()

    override fun choices() = rows.map { it.values.sortedBy { row -> row.atMillis } }

    override suspend fun save(choices: List<SwipeChoice>) {
        check(!full) { "disk full" }
        rows.value = rows.value + choices.associateBy { it.id }
    }

    override suspend fun remove(ids: List<Long>) {
        rows.value = rows.value - ids.toSet()
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class SwipeViewModelTest {
    @get:Rule val folder = TemporaryFolder()

    private val dispatcher = UnconfinedTestDispatcher()
    private val ratingJob = Job()
    private val prompts = mutableListOf<IntentSender>()
    private val changes = FakeFileChanges()
    private val dao = FakeChoices()
    private val media = FakeMedia((1L..12L).map { item(it, takenAt = 1_700_000_000_000 + it) })
    private var mounted = setOf("external_primary")
    private var now = 1_000L
    private val rating by lazy {
        RatingStore({ File(folder.root, "rating.preferences_pb") }, CoroutineScope(ratingJob + Dispatchers.IO)) { now }
    }
    private val month = PileKey.Month(java.time.YearMonth.of(2023, 11))

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() {
        ratingJob.cancel()
        Dispatchers.resetMain()
    }

    private fun model(saved: SavedStateHandle = SavedStateHandle()): SwipeViewModel {
        val model = SwipeViewModel(
            media, changes, dao, rating, Volumes { mounted }, saved, dispatcher, { now }, { ZoneOffset.UTC },
        )
        model.requests.prompts.onEach { prompts += it }.launchIn(CoroutineScope(dispatcher))
        return model
    }

    private val SwipeViewModel.content get() = state.value as SwipeState.Content
    private val SwipeViewModel.pile get() = content.pile!!
    private val SwipeViewModel.top get() = pile.cards.first()

    private fun SwipeViewModel.swipe(vararg keep: Boolean) = keep.forEach { decide(top, it) }

    /** The rating file is written on another thread. */
    private fun SwipeViewModel.await(page: SwipePage) = runBlocking {
        withTimeout(5_000) { state.filter { (it as? SwipeState.Content)?.page == page }.first() }
    }

    /** Lets the library and bin be still long enough for the notes to be tidied. */
    private fun settle() = dispatcher.scheduler.advanceUntilIdle()

    private fun opened() = model().also { it.open(month) }

    @Test
    fun `swiping only takes notes, and nothing is asked before the button`() {
        val model = opened()

        model.swipe(false, true, false)

        assertEquals(setOf(1L, 3L), dao.marked)
        assertEquals(setOf(2L), dao.kept)
        assertEquals(4L, model.top.id)
        assertEquals(listOf(1L, 3L), model.pile.marked.map { it.id })
        model.check()
        assertEquals(SwipePage.Review, model.content.page)
        assertTrue(changes.asked.isEmpty())
        assertTrue(prompts.isEmpty())
        assertEquals(12, media.items.size)
    }

    @Test
    fun `undo takes back one at a time, newest first`() {
        val model = opened()
        model.swipe(false, true)

        model.undo()
        assertEquals(setOf(1L), dao.all.keys)
        assertEquals(2L, model.top.id)

        model.undo()
        assertTrue(dao.all.isEmpty())
        assertFalse(model.pile.canUndo)
    }

    @Test
    fun `after the app is killed the month carries on where it was`() {
        val saved = SavedStateHandle()
        model(saved).apply { open(month); swipe(false, true) }

        val again = model(saved)

        assertEquals(SwipePage.Deck, again.content.page)
        assertEquals(3L, again.top.id)
        assertEquals(2, again.pile.decided)
        assertEquals(listOf(1L), again.pile.marked.map { it.id })
        assertEquals(PileStatus.CarryOn, again.content.piles.single().status)
        // Undo still knows the order.
        again.undo()
        assertEquals(2L, again.top.id)
    }

    @Test
    fun `a pile asked for in the route opens on its cards`() {
        val model = model(SavedStateHandle(mapOf("pile" to month.text)))
        assertEquals(SwipePage.Deck, model.content.page)
        assertTrue(model.back())
        assertEquals(SwipePage.Pick, model.content.page)
        assertFalse(model.back())
    }

    @Test
    fun `refusing Android's question keeps every mark`() {
        val model = opened()
        model.swipe(false, false)
        model.check()

        model.moveToBin(model.pile.marked)
        assertTrue(model.asking.value)
        model.requests.answer(false)

        assertFalse(model.asking.value)
        assertEquals(SwipePage.Review, model.content.page)
        assertEquals(setOf(1L, 2L), dao.marked)
        assertEquals(listOf(1L, 2L), model.pile.marked.map { it.id })
        assertTrue(media.binned.isEmpty())
    }

    @Test
    fun `the button bins exactly the listed ones, once, and keeps stay noted`() {
        val model = opened()
        model.swipe(false, true, false)
        model.check()

        model.moveToBin(model.pile.marked)
        model.moveToBin(model.pile.marked)
        assertEquals("bin", changes.asked.single().what)
        assertEquals(listOf(1L, 3L), changes.asked.single().ids)
        media.toBin(listOf(1, 3))
        model.requests.answer(true)
        model.await(SwipePage.Done)

        assertEquals(setOf(2L), dao.all.keys)
        assertEquals(Cleaned(2, 200, photosOnly = true, askRating = false), model.content.cleaned)
    }

    @Test
    fun `undo after binning restores them and brings the list back`() {
        val model = opened()
        model.swipe(false, false)
        model.moveToBin(model.pile.marked)
        media.toBin(listOf(1, 2))
        model.requests.answer(true)
        model.await(SwipePage.Done)

        model.undoBin()
        assertEquals("restore", changes.asked.last().what)
        model.requests.answer(true)
        media.fromBin(listOf(1, 2))
        settle()

        assertEquals(SwipePage.Review, model.content.page)
        assertNull(model.content.cleaned)
        assertEquals(setOf(1L, 2L), dao.marked)
        assertEquals(listOf(1L, 2L), model.pile.marked.map { it.id })
    }

    @Test
    fun `a refused undo leaves the last page as it was`() {
        val model = opened()
        model.swipe(false)
        model.moveToBin(model.pile.marked)
        media.toBin(listOf(1))
        model.requests.answer(true)
        model.await(SwipePage.Done)

        model.undoBin()
        model.requests.answer(false)

        assertEquals(SwipePage.Done, model.content.page)
        assertEquals(1, model.content.cleaned?.count)
    }

    @Test
    fun `a lost answer is read from the bin`() {
        val saved = SavedStateHandle()
        model(saved).apply {
            open(month)
            swipe(false)
            moveToBin(pile.marked)
        }

        val again = model(saved)
        media.toBin(listOf(1))
        again.await(SwipePage.Done)

        assertEquals(1, again.content.cleaned?.count)
        assertTrue(dao.all.isEmpty())
    }

    @Test
    fun `items that vanish leave the cards and the list, and their notes go`() {
        val model = opened()
        model.swipe(false, true)

        media.gone(1, 3)
        settle()

        assertEquals(4L, model.top.id)
        assertTrue(model.pile.marked.isEmpty())
        assertEquals(10, model.pile.total)
        assertEquals(setOf(2L), dao.all.keys)
    }

    @Test
    fun `one that vanishes just before the button is left out`() {
        val model = opened()
        model.swipe(false, false)
        val listed = model.pile.marked
        changes.vanished += 1L

        model.moveToBin(listed)

        assertEquals(listOf(2L), changes.asked.single().ids)
    }

    @Test
    fun `an item between the library and the bin for a moment keeps its note`() {
        val model = opened()
        model.swipe(true)
        settle()
        val all = media.items

        media.library.value = MediaState.Ready(all.drop(1))
        media.library.value = MediaState.Ready(all)
        settle()

        assertEquals(setOf(1L), dao.kept)
    }

    @Test
    fun `with partial access, none, or the card out, notes are kept`() {
        val model = opened()
        model.swipe(false, false)
        media.access.value = PhotoAccess.Partial
        media.gone(1)
        settle()
        assertEquals(setOf(1L, 2L), dao.all.keys)

        media.access.value = PhotoAccess.All
        mounted = emptySet()
        media.gone(2)
        settle()
        assertEquals(setOf(1L, 2L), dao.all.keys)

        media.access.value = PhotoAccess.None
        media.library.value = MediaState.Ready(emptyList())
        settle()
        assertEquals(setOf(1L, 2L), dao.all.keys)
        assertEquals(SwipeState.NoAccess, model.state.value)
    }

    @Test
    fun `favourite asks Android first and keeps only if agreed`() {
        val model = opened()

        model.favourite(model.top)
        assertEquals("star", changes.asked.single().what)
        model.requests.answer(false)
        assertTrue(dao.all.isEmpty())

        model.favourite(model.top)
        model.requests.answer(true)
        assertEquals(setOf(1L), dao.kept)
    }

    @Test
    fun `a full disk says so and decides nothing`() {
        val model = opened()
        dao.full = true

        model.swipe(false)

        assertEquals(SwipeMessage.Failed, model.message.value)
        assertEquals(1L, model.top.id)
    }

    @Test
    fun `ten or more, some days after the first use, asks for a rating once`() {
        val model = opened()
        runBlocking { withTimeout(5_000) { rating.used() } }
        now += RATING_WAIT_MILLIS
        repeat(10) { model.swipe(false) }
        model.moveToBin(model.pile.marked)
        media.toBin((1L..10L).toList())
        model.requests.answer(true)
        model.await(SwipePage.Done)

        assertEquals(true, model.content.cleaned?.askRating)
        model.notNow()
        assertEquals(false, model.content.cleaned?.askRating)
        assertFalse(runBlocking { rating.takeQuestion(100) })
    }
}

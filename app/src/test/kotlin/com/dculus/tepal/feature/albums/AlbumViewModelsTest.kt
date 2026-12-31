package com.dculus.tepal.feature.albums

import androidx.lifecycle.SavedStateHandle
import com.dculus.tepal.core.media.Album
import com.dculus.tepal.core.media.AlbumKey
import com.dculus.tepal.core.media.AlbumOrigin
import com.dculus.tepal.core.media.CopyMoveHandoff
import com.dculus.tepal.core.media.MediaRepository
import com.dculus.tepal.core.media.MediaState
import com.dculus.tepal.core.media.PhotoAccess
import com.dculus.tepal.core.media.TransferCenter
import com.dculus.tepal.core.media.changes.FakeGateway
import com.dculus.tepal.core.media.changes.Harness
import com.dculus.tepal.finish
import java.util.concurrent.Executors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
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
class AlbumViewModelsTest {
    private val harness = Harness()
    private val gateway get() = harness.gateway
    private val thread = Executors.newSingleThreadExecutor().asCoroutineDispatcher()
    private val trip = AlbumKey(FakeGateway.PRIMARY, "Pictures/Trip/")
    private val albums = MutableStateFlow(
        listOf(Album(trip, "Trip", null, 0, 1, AlbumOrigin.Mine)),
    )
    private val repository = object : MediaRepository {
        override val access = MutableStateFlow(PhotoAccess.All)
        override val library = MutableStateFlow<MediaState>(MediaState.Ready(emptyList()))
        override val bin = MutableStateFlow<MediaState>(MediaState.Loading)
        override val albums = this@AlbumViewModelsTest.albums

        override fun onAccessMayHaveChanged() = Unit

        override fun refresh() = Unit
    }
    private val changes by lazy { harness.changes() }
    private val center by lazy { TransferCenter(changes, CoroutineScope(SupervisorJob() + thread)) }
    private val handoff = CopyMoveHandoff()
    private val pickers = mutableListOf<CopyMoveViewModel>()

    @Before
    fun setUp() {
        Dispatchers.setMain(thread)
        gateway.readOriginal = false
    }

    @After
    fun tearDown() {
        pickers.finish()
        Dispatchers.resetMain()
        thread.close()
    }

    private fun <T> onThread(block: suspend () -> T): T = runBlocking { withContext(thread) { block() } }

    private fun picker() =
        onThread { CopyMoveViewModel(handoff, repository, changes, center, SavedStateHandle()) }.also(pickers::add)

    private fun CopyMoveViewModel.await(what: (CopyMoveState) -> Boolean): CopyMoveState =
        runBlocking { withTimeout(10_000) { state.first(what) } }

    private fun ready(isMove: Boolean): CopyMoveViewModel {
        handoff.put(listOf(gateway.add("a.jpg")), trip)
        val picker = picker()
        picker.await { it.destinations.isNotEmpty() }
        onThread { picker.setMove(isMove) }
        picker.await { it.isMove == isMove }
        return picker
    }

    private fun report() = runBlocking { withTimeout(10_000) { center.state.first { it.reports.isNotEmpty() } } }

    @Test
    fun `the picker closes when there is nothing to work with, as after the app was killed`() {
        assertTrue(picker().state.value.closed)
    }

    @Test
    fun `a move that would lose the place warns first and starts nothing`() {
        val picker = ready(isMove = true)

        onThread { picker.confirm() }

        assertEquals(Obstacle.LocationWouldBeLost, picker.await { it.obstacle != null }.obstacle)
        assertNull(changes.transfer.value)
        assertTrue(gateway.publishedCopies().isEmpty())
    }

    @Test
    fun `choosing to copy instead copies and leaves the original`() {
        val picker = ready(isMove = true)
        onThread { picker.confirm() }

        onThread { picker.copyInstead() }

        picker.await { it.closed }
        assertEquals(false, report().reports.single().isMove)
        assertTrue(gateway.trashed.isEmpty())
    }

    @Test
    fun `allowing the location goes on with the move`() {
        val picker = ready(isMove = true)
        onThread { picker.confirm() }
        gateway.readOriginal = true

        onThread { picker.onLocationAnswer() }

        picker.await { it.closed }
        runBlocking { withTimeout(10_000) { center.state.first { it.ask != null } } }
    }

    @Test
    fun `refusing the location leaves the choice open`() {
        val picker = ready(isMove = true)
        onThread { picker.confirm() }

        onThread { picker.onLocationAnswer() }

        val state = picker.await { it.locationRefused }
        assertEquals(Obstacle.LocationWouldBeLost, state.obstacle)
        assertTrue(gateway.publishedCopies().isEmpty())
    }

    @Test
    fun `a copy is never held up by the location`() {
        val picker = ready(isMove = false)
        assertEquals(false, picker.state.value.keepsLocation)

        onThread { picker.confirm() }

        picker.await { it.closed }
        assertEquals(1, report().reports.single().done)
    }

    // Android 11 damages a file read without location access: the blanked bytes run past the place they hide.
    @Test
    fun `on older Android a copy waits for the location too`() {
        gateway.hidesCleanly = false
        val picker = ready(isMove = false)

        onThread { picker.confirm() }

        val state = picker.await { it.obstacle != null }
        assertEquals(Obstacle.LocationWouldBeLost, state.obstacle)
        assertTrue(state.copyNeedsLocation)
        assertNull(changes.transfer.value)
        assertTrue(gateway.publishedCopies().isEmpty())
    }

    @Test
    fun `on older Android copying instead is no way around it`() {
        gateway.hidesCleanly = false
        val picker = ready(isMove = true)
        onThread { picker.confirm() }

        onThread { picker.copyInstead() }

        assertNull(changes.transfer.value)
        assertTrue(gateway.publishedCopies().isEmpty())
    }

    @Test
    fun `on older Android allowing the location goes on with the copy`() {
        gateway.hidesCleanly = false
        val picker = ready(isMove = false)
        onThread { picker.confirm() }
        gateway.readOriginal = true

        onThread { picker.onLocationAnswer() }

        picker.await { it.closed }
        assertEquals(1, report().reports.single().done)
    }

    @Test
    fun `while another transfer runs the picker says so and stays`() {
        gateway.readOriginal = true
        val other = gateway.add("big.jpg")
        val picker = ready(isMove = false)
        var obstacle: Obstacle? = null
        gateway.onOpenSource = {
            if (obstacle == null) {
                onThread { picker.confirm() }
                obstacle = picker.await { it.obstacle != null }.obstacle
            }
        }

        onThread { changes.copy(listOf(other), trip) }
        runBlocking { changes.awaitIdle() }

        assertEquals(Obstacle.Busy, obstacle)
        assertEquals(false, picker.state.value.closed)
    }
}

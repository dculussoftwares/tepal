package com.dculus.tepal.core.media

import com.dculus.tepal.core.media.changes.DefaultMediaChanges
import com.dculus.tepal.core.media.changes.FakeGateway
import com.dculus.tepal.core.media.changes.Harness
import com.dculus.tepal.core.media.changes.Killed
import java.util.concurrent.Executors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The copy and move flow, over the real file operations and a fake MediaStore. */
@RunWith(RobolectricTestRunner::class)
class TransferCenterTest {
    private val harness = Harness()
    private val gateway get() = harness.gateway
    private val thread = Executors.newSingleThreadExecutor().asCoroutineDispatcher()
    private val scopes = mutableListOf<CoroutineScope>()
    private val target = AlbumKey(FakeGateway.PRIMARY, "Pictures/Trip/")

    @After
    fun tearDown() = thread.close()

    private fun center(changes: DefaultMediaChanges = harness.changes()): TransferCenter {
        val scope = CoroutineScope(SupervisorJob() + thread).also(scopes::add)
        return TransferCenter(changes, scope)
    }

    private fun <T> onThread(block: suspend () -> T): T = runBlocking { withContext(thread) { block() } }

    private fun TransferCenter.await(what: (TransferState) -> Boolean): TransferState =
        runBlocking { withTimeout(10_000) { state.first(what) } }

    private fun TransferCenter.report() = await { it.reports.isNotEmpty() }.reports.first()

    private fun TransferCenter.ask() = await { it.ask != null }.ask!!

    private fun TransferCenter.start(items: List<MediaItem>, isMove: Boolean) =
        onThread { start(items, target, "Trip", isMove) }

    /** As Android does when the person agrees to move things to the bin. */
    private fun bin(items: List<MediaItem>) = items.forEach { gateway.files.getValue(it.uri).isTrashed = true }

    private fun trashedByRequest() = gateway.trashed.flatten()

    @Test
    fun `a copy ends with a report and never asks Android anything`() {
        val items = listOf(gateway.add("a.jpg"), gateway.add("b.jpg"))
        val center = center()

        assertTrue(center.start(items, isMove = false))
        val report = center.report()

        assertEquals(2, report.done)
        assertEquals("Trip", report.target)
        assertFalse(report.isMove)
        assertTrue(report.failed.isEmpty())
        assertNull(center.state.value.ask)
        assertTrue(gateway.trashed.isEmpty())
    }

    @Test
    fun `a move asks Android for the originals at once and reports them moved when agreed`() {
        val items = listOf(gateway.add("a.jpg"), gateway.add("b.jpg"))
        val center = center()

        center.start(items, isMove = true)
        center.ask()
        assertNull("no second question of our own", center.state.value.question)
        assertEquals(items.map { it.uri }, trashedByRequest())
        onThread { center.launched(Any()) }
        bin(items)
        onThread { center.answered(agreed = true) }
        val report = center.report()

        assertEquals(2, report.done)
        assertEquals(0, report.keptBoth)
        assertNull(center.state.value.ask)
        assertTrue(runBlocking { harness.entries() }.isEmpty())
    }

    @Test
    fun `refusing keeps both copies and says so`() {
        val items = listOf(gateway.add("a.jpg"), gateway.add("b.jpg"))
        val center = center()

        center.start(items, isMove = true)
        center.ask()
        onThread { center.launched(Any()) }
        onThread { center.answered(agreed = false) }
        val report = center.report()

        assertEquals(0, report.done)
        assertEquals(2, report.keptBoth)
        assertEquals(2, gateway.publishedCopies().size)
        assertTrue(items.all { gateway.files.getValue(it.uri).isTrashed.not() })
    }

    private fun largeMove(): Pair<TransferCenter, List<MediaItem>> {
        val items = List(5) { gateway.add("$it.jpg") }
        val center = center(harness.changes(requestLimit = 2))
        center.start(items, isMove = true)
        return center to items
    }

    /** Agrees to the open request, as Android does it, and returns how many items it was about. */
    private fun TransferCenter.agree(): Int {
        ask()
        val asked = gateway.trashed.single().toList()
        gateway.trashed.clear()
        asked.forEach { gateway.files.getValue(it).isTrashed = true }
        onThread { launched(Any()) }
        onThread { answered(agreed = true) }
        return asked.size
    }

    @Test
    fun `a move larger than one request asks again after each answer`() {
        val (center, items) = largeMove()

        assertEquals(listOf(2, 2, 1), List(3) { center.agree() })
        val report = center.report()

        assertEquals(5, report.done)
        assertEquals(0, report.keptBoth)
        assertTrue(items.all { gateway.files.getValue(it.uri).isTrashed })
    }

    @Test
    fun `refusing the second request of a large move reports exactly what moved`() {
        val (center, _) = largeMove()

        center.agree()
        center.ask()
        onThread { center.answered(agreed = false) }
        val report = center.report()

        assertEquals(2, report.done)
        assertEquals(3, report.keptBoth)
    }

    @Test
    fun `an answer that changed nothing is not asked about for ever`() {
        val a = gateway.add("a.jpg")
        val center = center()
        center.start(listOf(a), isMove = true)
        center.ask()

        onThread { center.answered(agreed = true) }
        val report = center.report()

        assertEquals(0, report.done)
        assertEquals(1, report.keptBoth)
        assertNull(center.state.value.ask)
    }

    @Test
    fun `items that could not be copied are reported by reason and the rest move`() {
        val good = gateway.add("a.jpg")
        val gone = gateway.add("b.jpg")
        gateway.files.remove(gone.uri)
        val center = center()

        center.start(listOf(good, gone), isMove = true)
        center.ask()
        assertEquals(listOf(good.uri), trashedByRequest())
        onThread { center.launched(Any()) }
        bin(listOf(good))
        onThread { center.answered(agreed = true) }
        val report = center.report()

        assertEquals(1, report.done)
        assertEquals(mapOf(FailureReason.SourceMissing to 1), report.failed)
    }

    @Test
    fun `an original changed after it was copied stays, and is reported`() {
        val a = gateway.add("a.jpg")
        val b = gateway.add("b.jpg")
        val center = center()
        // The first time the bin step looks, b has been edited by another app.
        gateway.steps.hooks["journal:deleteEntries"] = {
            gateway.files.getValue(b.uri).bytes = "edited".toByteArray()
        }

        center.start(listOf(a, b), isMove = true)
        center.ask()
        assertEquals(listOf(a.uri), trashedByRequest())
        onThread { center.launched(Any()) }
        bin(listOf(a))
        onThread { center.answered(agreed = true) }
        val report = center.report()

        assertEquals(1, report.done)
        assertEquals(mapOf(FailureReason.SourceChanged to 1), report.stayed)
    }

    @Test
    fun `when nothing may be binned there is no request and no claim of a move`() {
        val a = gateway.add("a.jpg")
        val center = center()
        gateway.steps.hooks["journal:deleteEntries"] = {
            gateway.files.getValue(a.uri).bytes = "edited".toByteArray()
        }

        center.start(listOf(a), isMove = true)
        val report = center.report()

        assertNull(center.state.value.ask)
        assertEquals(0, report.done)
        assertEquals(mapOf(FailureReason.SourceChanged to 1), report.stayed)
        assertTrue(gateway.trashed.isEmpty())
    }

    @Test
    fun `an empty request list with the original still there is not a move`() {
        val a = gateway.add("a.jpg")
        val changes = harness.changes()
        // Android cannot build the request, so the original stays and that is said.
        val center = center(changes)
        gateway.failTrashRequests = true

        center.start(listOf(a), isMove = true)
        val report = center.report()

        assertEquals(0, report.done)
        assertEquals(mapOf(FailureReason.CouldNotBin to 1), report.stayed)
    }

    @Test
    fun `a cancelled move asks in the app before touching what was copied`() {
        val a = gateway.add("a.jpg")
        val b = gateway.add("b.jpg")
        val changes = harness.changes()
        val center = center(changes)
        // Cancel as the second item is being read.
        var reads = 0
        gateway.onOpenSource = { if (it == b.uri && reads++ == 0) changes.cancelTransfer() }

        center.start(listOf(a, b), isMove = true)
        val question = center.await { it.question != null }.question!!

        assertTrue(question.cancelled)
        assertEquals(1, question.count)
        assertNull(center.state.value.ask)
        assertTrue(gateway.trashed.isEmpty())
        onThread { center.declineFinish() }
        val report = center.report()
        assertTrue(report.cancelled)
        assertEquals(0, report.done)
        assertEquals(1, report.keptBoth)
    }

    private fun interruptedMove(items: List<MediaItem>) {
        // The process dies once the copies are made, before anything is asked.
        val changes = harness.changes()
        gateway.steps.hooks["journal:deleteEntries"] = { throw Killed() }
        onThread { changes.move(items, target) }
        runBlocking { changes.awaitIdle() }
        gateway.steps.revive()
    }

    @Test
    fun `a move found at start is asked about first and never opens Android's dialog on its own`() {
        val items = listOf(gateway.add("a.jpg"), gateway.add("b.jpg"))
        interruptedMove(items)
        val restarted = harness.changes()
        val center = center(restarted)
        restarted.startRecovery()

        val question = center.await { it.question != null }.question!!

        assertEquals(2, question.count)
        assertFalse(question.cancelled)
        assertNull(center.state.value.ask)
        assertTrue(gateway.trashed.isEmpty())

        onThread { center.confirmFinish() }
        center.ask()
        onThread { center.launched(Any()) }
        bin(items)
        onThread { center.answered(agreed = true) }

        assertEquals(2, center.report().done)
    }

    @Test
    fun `declining a move found at start keeps both and does not ask again`() {
        val items = listOf(gateway.add("a.jpg"))
        interruptedMove(items)
        val restarted = harness.changes()
        val center = center(restarted)
        restarted.startRecovery()
        center.await { it.question != null }

        onThread { center.declineFinish() }

        assertEquals(1, center.report().keptBoth)
        assertTrue(runBlocking { harness.entries() }.isEmpty())
    }

    @Test
    fun `a second transfer is turned down while one runs`() {
        val a = gateway.add("a.jpg")
        val changes = harness.changes()
        val center = center(changes)
        var second: Boolean? = null
        gateway.onOpenSource = {
            if (second == null) {
                second = false
                second = changes.copy(listOf(a), target)
            }
        }

        center.start(listOf(a), isMove = false)
        center.report()

        assertEquals(false, second)
        assertEquals(1, center.state.value.reports.size)
    }

    @Test
    fun `when the screen is recreated with Android's dialog open, an agreed move is still recorded`() {
        val items = listOf(gateway.add("a.jpg"))
        val center = center()
        center.start(items, isMove = true)
        center.ask()
        val before = Any()
        onThread { center.launched(before) }
        // Android moves the file, but the answer never reaches the new screen.
        bin(items)

        onThread { center.answerLost(before) }
        assertTrue("its own screen is still waiting", center.state.value.ask != null)
        onThread { center.answerLost(Any()) }

        assertEquals(1, center.report().done)
        assertNull(center.state.value.ask)
    }

    @Test
    fun `when the screen is recreated and the person had refused, both are kept`() {
        val items = listOf(gateway.add("a.jpg"))
        val center = center()
        center.start(items, isMove = true)
        center.ask()
        onThread { center.launched(Any()) }

        onThread { center.answerLost(Any()) }
        val report = center.report()

        assertEquals(0, report.done)
        assertEquals(1, report.keptBoth)
    }

    @Test
    fun `favourites that Android did not keep can be marked afterwards`() {
        gateway.allowFavourite = false
        val a = gateway.add("a.jpg") { isFavourite = true }
        val center = center()
        center.start(listOf(a), isMove = false)
        val report = center.report()
        assertEquals(1, report.favouritesNotKept.size)

        onThread { center.markFavourites(report.key) }
        center.ask()
        onThread { center.launched(Any()) }
        onThread { center.answered(agreed = true) }

        assertEquals(report.favouritesNotKept, gateway.favourited.flatten())
        assertTrue(center.state.value.reports.single().favouritesNotKept.isEmpty())
    }
}

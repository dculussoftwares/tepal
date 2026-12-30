package com.dculus.tepal.core.ui.selection

import kotlin.system.measureTimeMillis
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SelectionStateTest {
    private val items = items(1L..10L)

    private fun selected(vararg ids: Long) = SelectionState().apply { add(ids.toList()) }

    @Test
    fun `starting selects nothing and stopping forgets everything`() {
        val selection = SelectionState()
        selection.start()
        assertTrue(selection.active)
        assertEquals(0, selection.count)

        selection.toggle(1)
        selection.stop()

        assertFalse(selection.active)
        assertEquals(0, selection.count)
    }

    @Test
    fun `clearing and deselecting the last item keep selecting`() {
        val selection = selected(1, 2)

        selection.clear()
        assertTrue(selection.active)

        selection.toggle(3)
        selection.toggle(3)
        assertTrue(selection.active)
    }

    @Test
    fun `a drag selects the range and takes back what it is dragged back over`() {
        val selection = SelectionState().apply { add(listOf(9)) }
        val drag = DragRange(selection, anchor = 3)

        drag.moveTo(3, items)
        drag.moveTo(6, items)
        assertEquals(setOf(3L, 4L, 5L, 6L, 9L), selection.ids)

        drag.moveTo(4, items)
        assertEquals(setOf(3L, 4L, 9L), selection.ids)

        drag.moveTo(1, items)
        assertEquals(setOf(1L, 2L, 3L, 9L), selection.ids)
    }

    @Test
    fun `dragging from a selected item deselects, and dragging back reselects`() {
        val selection = selected(2, 3, 4, 5)
        val drag = DragRange(selection, anchor = 3)

        drag.moveTo(5, items)
        assertEquals(setOf(2L), selection.ids)

        drag.moveTo(3, items)
        assertEquals(setOf(2L, 4L, 5L), selection.ids)
    }

    @Test
    fun `a drag onto an item that is gone changes nothing`() {
        val selection = SelectionState()
        val drag = DragRange(selection, anchor = 2)
        drag.moveTo(4, items)

        drag.moveTo(99, items)

        assertEquals(setOf(2L, 3L, 4L), selection.ids)
    }

    @Test
    fun `what is saved comes back`() {
        val selection = selected(4, 5)

        val after = SelectionState(selection.save())

        assertTrue(after.active)
        assertEquals(setOf(4L, 5L), after.ids)
    }

    @Test
    fun `a selection too large to save is dropped, not cut short`() {
        val selection = SelectionState().apply { add((1L..MAX_SAVED_SELECTION + 1L).toList()) }

        val after = SelectionState(selection.save())

        assertFalse(after.active)
        assertEquals(0, after.count)
    }

    @Test
    fun `twenty thousand selected stay quick`() {
        val library = items(1L..20_000L)
        val selection = SelectionState()
        val millis = measureTimeMillis {
            selection.add(library.map { it.id })
            repeat(100) { selection.toggle(it + 1L) }
            selection.retain(library.drop(1).mapTo(HashSet()) { it.id })
            val drag = DragRange(selection, anchor = 2)
            for (id in 1_000L..20_000L step 1_000) drag.moveTo(id, library)
        }
        println("select all, 100 toggles, retain and 20 drag steps over 20,000 items: $millis ms")

        // Generous for a slow build machine; a quadratic step would take minutes.
        assertTrue("$millis ms", millis < 5_000)
    }

    @Test
    fun `scrolls only near the edges, faster closer to them`() {
        assertEquals(0f, scrollSpeed(500f, height = 1_000f, edge = 100f, top = 1_000f))
        assertEquals(-500f, scrollSpeed(50f, 1_000f, 100f, 1_000f))
        assertEquals(500f, scrollSpeed(950f, 1_000f, 100f, 1_000f))
        assertEquals(1_000f, scrollSpeed(1_400f, 1_000f, 100f, 1_000f))
        assertEquals(-1_000f, scrollSpeed(-30f, 1_000f, 100f, 1_000f))
    }
}

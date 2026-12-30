package com.dculus.tepal.core.ui.selection

import com.dculus.tepal.core.media.MediaItem

/**
 * One drag across the grid. Everything from the item first pressed to the item under the finger is selected, or
 * deselected if the first item was already selected. Dragging back undoes what the drag had done.
 */
class DragRange(private val selection: SelectionState, private val anchor: Long) {
    private val before = selection.ids
    private val selecting = anchor !in before
    private var last: Long? = null

    /** [items] are in the order the grid shows them. */
    fun moveTo(id: Long, items: List<MediaItem>) {
        if (id == last) return
        val from = items.indexOfFirst { it.id == anchor }
        val to = items.indexOfFirst { it.id == id }
        if (from < 0 || to < 0) return
        last = id
        val range = items.subList(minOf(from, to), maxOf(from, to) + 1)
        val next = HashSet<Long>(before)
        if (selecting) {
            range.forEach { next.add(it.id) }
        } else {
            range.forEach { next.remove(it.id) }
        }
        selection.replace(next)
    }
}

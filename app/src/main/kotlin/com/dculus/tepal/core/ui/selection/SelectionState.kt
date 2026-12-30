package com.dculus.tepal.core.ui.selection

import android.os.Bundle
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

private const val KEY_ACTIVE = "active"
private const val KEY_IDS = "ids"

/**
 * More than this is not worth carrying through the app being killed: everything saved by the whole app must fit in
 * about 1 MB.
 */
const val MAX_SAVED_SELECTION = 5_000

/**
 * Which items are selected, by id. [active] can be true with nothing selected.
 *
 * The set is replaced on every change, never edited, so reading it is safe while it changes.
 */
@Stable
class SelectionState(saved: Bundle? = null) {
    var active by mutableStateOf(saved?.getBoolean(KEY_ACTIVE) == true)
        private set

    var ids: Set<Long> by mutableStateOf(saved?.getLongArray(KEY_IDS)?.toHashSet().orEmpty())
        private set

    val count: Int get() = ids.size

    operator fun contains(id: Long): Boolean = id in ids

    /** Starts selecting, with nothing selected. */
    fun start() {
        active = true
    }

    /** Leaves selection. */
    fun stop() {
        active = false
        ids = emptySet()
    }

    /** Deselects everything and keeps selecting. */
    fun clear() {
        ids = emptySet()
    }

    fun toggle(id: Long) {
        active = true
        ids = if (id in ids) ids - id else ids + id
    }

    fun add(more: Collection<Long>) {
        active = true
        ids = HashSet<Long>(ids).apply { addAll(more) }
    }

    fun remove(some: Collection<Long>) {
        if (ids.isEmpty() || some.isEmpty()) return
        val gone = some as? Set<Long> ?: some.toHashSet()
        ids = ids.filterTo(HashSet()) { it !in gone }
    }

    fun replace(new: Set<Long>) {
        ids = new
    }

    /** Forgets ids that are not in [existing]: those items are gone. */
    fun retain(existing: Set<Long>) {
        if (ids.any { it !in existing }) ids = ids.filterTo(HashSet()) { it in existing }
    }

    /** What to keep if the app is killed. A very large selection is dropped rather than cut short. */
    fun save(): Bundle = Bundle().apply {
        if (ids.size > MAX_SAVED_SELECTION) return@apply
        putBoolean(KEY_ACTIVE, active)
        putLongArray(KEY_IDS, ids.toLongArray())
    }
}

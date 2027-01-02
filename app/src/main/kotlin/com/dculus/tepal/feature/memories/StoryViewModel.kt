package com.dculus.tepal.feature.memories

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dculus.tepal.core.faces.FaceRepository
import com.dculus.tepal.core.faces.FacesState
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.memories.HiddenStore
import com.dculus.tepal.core.memories.HiddenThing
import com.dculus.tepal.core.memories.Memories
import com.dculus.tepal.core.memories.MemoriesRepository
import com.dculus.tepal.core.memories.Memory
import com.dculus.tepal.core.memories.dateIn
import com.dculus.tepal.core.places.PlaceRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.ZoneId
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface StoryState {
    data object Loading : StoryState

    /** Nothing is left to show, or the story has ended. */
    data object Closed : StoryState

    data class Showing(
        val week: Boolean,
        val memory: Memory,
        /** Into [Memory.shown]. */
        val index: Int,
        /** What "Show less like this" offers, while its sheet is open. */
        val choices: List<HiddenThing>? = null,
        val couldNotSave: Boolean = false,
    ) : StoryState {
        val item: MediaItem get() = memory.shown[index]
    }
}

/** A position in the story. */
internal data class Place(val yearsAgo: Int, val index: Int)

/**
 * Where to be in [new], having been at [item] of the memory [yearsAgo] years back. The same photo, else the next one
 * after it in time, else the memory of an older year. Null when there is nothing after it.
 */
internal fun locate(new: Memories, yearsAgo: Int, item: MediaItem?): Place? {
    val memory = new.list.firstOrNull { it.yearsAgo == yearsAgo }
    if (memory != null) {
        if (item == null) return Place(yearsAgo, 0)
        var index = memory.shown.indexOfFirst { it.id == item.id }
        if (index < 0) index = memory.shown.indexOfFirst { it.takenAtMillis >= item.takenAtMillis }
        if (index < 0) index = memory.shown.lastIndex
        return Place(yearsAgo, index)
    }
    val older = new.list.firstOrNull { it.yearsAgo > yearsAgo } ?: return null
    return Place(older.yearsAgo, 0)
}

@HiltViewModel
class StoryViewModel @Inject constructor(
    private val repository: MemoriesRepository,
    private val hidden: HiddenStore,
    private val faces: FaceRepository,
    private val places: PlaceRepository,
    private val saved: SavedStateHandle,
) : ViewModel() {
    private val _state = MutableStateFlow<StoryState>(StoryState.Loading)
    val state: StateFlow<StoryState> = _state.asStateFlow()

    private var memories = Memories()
    private var shown: MediaItem? = null

    init {
        viewModelScope.launch {
            repository.state.filterNotNull().collect(::onMemories)
        }
    }

    private fun onMemories(new: Memories) {
        if (_state.value == StoryState.Closed) return
        memories = new
        // The route says which year was tapped.
        val years = saved.get<Int>(AT_YEARS) ?: saved.get<Int>(ROUTE_YEARS)?.takeIf { asked ->
            new.list.any { it.yearsAgo == asked }
        } ?: new.list.firstOrNull()?.yearsAgo
        val item = shown ?: saved.get<Long>(AT_ITEM)?.let { id ->
            new.list.firstOrNull { it.yearsAgo == years }?.shown?.firstOrNull { it.id == id }
        }
        show(years?.let { locate(new, it, item) })
    }

    private fun show(place: Place?) {
        val memory = memories.list.firstOrNull { it.yearsAgo == place?.yearsAgo }
        if (memory == null || place == null) {
            _state.value = StoryState.Closed
            return
        }
        val index = place.index.coerceIn(0, memory.shown.lastIndex)
        val item = memory.shown[index]
        shown = item
        saved[AT_YEARS] = memory.yearsAgo
        saved[AT_ITEM] = item.id
        _state.update { old ->
            val same = (old as? StoryState.Showing)?.takeIf { it.item.id == item.id }
            StoryState.Showing(memories.week, memory, index, same?.choices, same?.couldNotSave == true)
        }
    }

    fun next() {
        val now = _state.value as? StoryState.Showing ?: return
        if (now.index < now.memory.shown.lastIndex) {
            show(Place(now.memory.yearsAgo, now.index + 1))
        } else {
            val older = memories.list.firstOrNull { it.yearsAgo > now.memory.yearsAgo }
            show(older?.let { Place(it.yearsAgo, 0) })
        }
    }

    fun previous() {
        val now = _state.value as? StoryState.Showing ?: return
        if (now.index > 0) {
            show(Place(now.memory.yearsAgo, now.index - 1))
        } else {
            val newer = memories.list.lastOrNull { it.yearsAgo < now.memory.yearsAgo } ?: return
            show(Place(newer.yearsAgo, newer.shown.lastIndex))
        }
    }

    fun openSheet() {
        val now = _state.value as? StoryState.Showing ?: return
        viewModelScope.launch {
            val choices = choicesFor(now.item)
            _state.update { state ->
                if (state is StoryState.Showing && state.item.id == now.item.id) {
                    state.copy(choices = choices, couldNotSave = false)
                } else {
                    state
                }
            }
        }
    }

    private suspend fun choicesFor(item: MediaItem): List<HiddenThing> {
        val found = mutableListOf(HiddenThing.day(item.dateIn(ZoneId.systemDefault())))
        // Only with face groups on, and only people who have a name.
        if (faces.state.first { it != FacesState.Unknown } is FacesState.On) {
            val index = faces.index.first { it.ready }
            val here = index.inPhoto[item.id].orEmpty()
            index.named.filter { it.id in here }.forEach { person ->
                found += HiddenThing.person(person.id, person.name.orEmpty(), person.items.mapTo(HashSet()) { it.id })
            }
        }
        val located = places.index.first { it.ready }
        located.names[item.id]?.let { name ->
            // Two towns in the list can read the same here, and are hidden as one.
            val same = HiddenThing.place(name, emptySet()).key
            val there = located.places.filter { HiddenThing.place(it.name, emptySet()).key == same }.flatMap { it.items }
            found += HiddenThing.place(name, there.mapTo(HashSet()) { it.id })
        }
        found += HiddenThing.album(item.album, item.albumName)
        return found
    }

    fun closeSheet() {
        _state.update { if (it is StoryState.Showing) it.copy(choices = null) else it }
    }

    fun hide(thing: HiddenThing) {
        closeSheet()
        viewModelScope.launch {
            // The new list of memories moves the story on.
            if (!hidden.hide(thing)) {
                _state.update { if (it is StoryState.Showing) it.copy(couldNotSave = true) else it }
            }
        }
    }

    private companion object {
        const val ROUTE_YEARS = "yearsAgo"
        const val AT_YEARS = "atYears"
        const val AT_ITEM = "atItem"
    }
}

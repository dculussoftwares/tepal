package com.dculus.tepal.feature.albums

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dculus.tepal.core.media.AlbumKey
import com.dculus.tepal.core.media.CopyMoveHandoff
import com.dculus.tepal.core.media.MediaChanges
import com.dculus.tepal.core.media.MediaRepository
import com.dculus.tepal.core.media.TransferCenter
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

enum class Obstacle {
    /** A move would lose the place stored in photos; the person has to choose what to do. */
    LocationWouldBeLost,

    /** Another copy or move is running. */
    Busy,
}

data class CopyMoveState(
    val facts: SelectionFacts,
    val isMove: Boolean,
    val destinations: List<Destination>,
    val selected: AlbumKey?,
    /** False when copies will not keep the place stored in them. */
    val keepsLocation: Boolean,
    /** A copy cannot be made without the location either: see [MediaChanges.needsLocationAccess]. */
    val copyNeedsLocation: Boolean = false,
    val obstacle: Obstacle? = null,
    /** Android was asked for the location and said no. */
    val locationRefused: Boolean = false,
    /** The picker is done: the transfer started, or there is nothing to work with. */
    val closed: Boolean = false,
) {
    val target: Destination?
        get() = destinations.firstOrNull { it.album.key == selected && it.blocked == null }
}

@HiltViewModel
class CopyMoveViewModel @Inject constructor(
    private val handoff: CopyMoveHandoff,
    repository: MediaRepository,
    private val changes: MediaChanges,
    private val transfers: TransferCenter,
    private val saved: SavedStateHandle,
) : ViewModel() {
    private val items = handoff.items
    private val facts = SelectionFacts.of(items)

    private data class Choice(
        val isMove: Boolean,
        val selected: AlbumKey?,
        val keepsLocation: Boolean,
        val obstacle: Obstacle? = null,
        val locationRefused: Boolean = false,
        val started: Boolean = false,
    )

    private val choice = MutableStateFlow(
        Choice(
            isMove = saved[IS_MOVE] ?: false,
            selected = saved.get<String>(VOLUME)?.let { AlbumKey(it, saved[PATH] ?: "") } ?: handoff.target,
            keepsLocation = changes.canKeepLocation(),
        ),
    )

    val state: StateFlow<CopyMoveState> = combine(repository.albums, choice) { albums, choice ->
        stateOf(entriesOf(albums), choice)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, stateOf(emptyList(), choice.value))

    private fun stateOf(albums: List<AlbumEntry>, choice: Choice) = CopyMoveState(
        facts = facts,
        isMove = choice.isMove,
        destinations = destinationsFor(albums, facts, choice.isMove, handoff.target),
        selected = choice.selected,
        keepsLocation = choice.keepsLocation,
        copyNeedsLocation = changes.needsLocationAccess(isMove = false),
        obstacle = choice.obstacle,
        locationRefused = choice.locationRefused,
        closed = choice.started || items.isEmpty(),
    )

    fun setMove(isMove: Boolean) {
        saved[IS_MOVE] = isMove
        change { copy(isMove = isMove, obstacle = null) }
    }

    fun select(key: AlbumKey) {
        saved[VOLUME] = key.volume
        saved[PATH] = key.relativePath
        change { copy(selected = key, obstacle = null) }
    }

    fun confirm() {
        val state = state.value
        if (state.target == null) return
        if (changes.needsLocationAccess(state.isMove)) {
            change { copy(obstacle = Obstacle.LocationWouldBeLost, keepsLocation = false) }
        } else {
            start(state.isMove)
        }
    }

    /** The person chose to copy rather than lose the place. */
    fun copyInstead() {
        if (changes.needsLocationAccess(isMove = false)) return
        setMove(false)
        start(isMove = false)
    }

    /** Android answered the location request. */
    fun onLocationAnswer() {
        val allowed = changes.canKeepLocation()
        change { copy(keepsLocation = allowed, locationRefused = !allowed) }
        if (allowed && choice.value.obstacle == Obstacle.LocationWouldBeLost) start(choice.value.isMove)
    }

    fun dismissObstacle() = change { copy(obstacle = null) }

    private fun start(isMove: Boolean) {
        if (choice.value.started) return
        val key = choice.value.selected ?: return
        // Read from the choice, not the state, which may not have caught up yet.
        val name = state.value.destinations.firstOrNull { it.album.key == key }?.album?.name ?: return
        if (transfers.start(items, key, name, isMove)) {
            change { copy(started = true, obstacle = null) }
        } else {
            change { copy(obstacle = Obstacle.Busy) }
        }
    }

    private fun change(edit: Choice.() -> Choice) {
        choice.value = choice.value.edit()
    }

    private companion object {
        const val IS_MOVE = "isMove"
        const val VOLUME = "volume"
        const val PATH = "path"
    }
}

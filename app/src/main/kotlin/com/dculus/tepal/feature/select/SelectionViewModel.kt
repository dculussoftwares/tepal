package com.dculus.tepal.feature.select

import android.content.IntentSender
import android.net.Uri
import android.os.Bundle
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dculus.tepal.core.media.MediaChangeRunner
import com.dculus.tepal.core.media.MediaChanges
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.media.MediaRepository
import com.dculus.tepal.core.media.MediaState
import com.dculus.tepal.core.stats.CountRange
import com.dculus.tepal.core.stats.Feature
import com.dculus.tepal.core.stats.Stats
import com.dculus.tepal.core.stats.StatsEvent
import com.dculus.tepal.core.ui.selection.SelectionState
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val KEY_SELECTION = "selection"

data class SelectState(
    /** Waiting for our own "move to the bin?" answer. */
    val confirm: List<MediaItem>? = null,
    /** What just went to the bin, while Undo is offered. */
    val undo: List<MediaItem>? = null,
    val message: SelectMessage? = null,
)

sealed interface SelectMessage {
    data object NothingChanged : SelectMessage

    data object Failed : SelectMessage

    data object TooManyToShare : SelectMessage

    data object NoApp : SelectMessage

    /** Left alone because a fresh look did not agree with what was shown. */
    data class Changed(val count: Int) : SelectMessage

    data class Favourited(val count: Int) : SelectMessage

    data class Unfavourited(val count: Int) : SelectMessage
}

/** The selected items and what can be done with them. Lives as long as the screens that select. */
@HiltViewModel
class SelectionViewModel @Inject constructor(
    private val repository: MediaRepository,
    private val changes: MediaChanges,
    saved: SavedStateHandle,
) : ViewModel() {
    val selection = SelectionState(saved.get<Bundle>(KEY_SELECTION))

    private val mutableState = MutableStateFlow(SelectState())
    val state = mutableState.asStateFlow()

    /** Changes when, say, a selected photo becomes a favourite. */
    val library get() = repository.library

    val requests = MediaChangeRunner(viewModelScope) {
        // A volume pulled out or the media provider dying must show a message, never crash.
        binning = null
        show(SelectMessage.Failed)
    }

    private val shareChannel = Channel<List<MediaItem>>(Channel.BUFFERED)
    val shares = shareChannel.receiveAsFlow()

    /** Sent to the bin and not yet answered. */
    private var binning: List<MediaItem>? = null

    init {
        saved.setSavedStateProvider(KEY_SELECTION) { selection.save() }
        viewModelScope.launch {
            repository.library.collect { media ->
                // Runs on the main thread, so a large library is only gone through when something is selected.
                if (media is MediaState.Ready && selection.ids.isNotEmpty()) {
                    selection.retain(media.items.mapTo(HashSet()) { it.id })
                }
            }
        }
        // Photos being copied or moved must not also be deleted from here by accident.
        viewModelScope.launch {
            changes.transfer.map { it?.id }.distinctUntilChanged().drop(1).filterNotNull().collect { selection.stop() }
        }
        // If the screen was recreated while Android's request was open, its answer is lost. The bin still tells.
        viewModelScope.launch {
            repository.bin.collect { media ->
                val asked = binning ?: return@collect
                if (media !is MediaState.Ready) return@collect
                val binned = media.items.mapTo(HashSet()) { it.id }
                val went = asked.filter { it.id in binned }
                if (went.isNotEmpty()) offerUndo(went)
            }
        }
    }

    /** The selected items, in the library's order. */
    fun selectedItems(): List<MediaItem> {
        val ids = selection.ids
        val library = (repository.library.value as? MediaState.Ready)?.items.orEmpty()
        return library.filter { it.id in ids }
    }

    private var checking: Job? = null

    /**
     * Exactly one confirmation: ours when Android shows none, otherwise only Android's.
     *
     * [check] can take items out just before Android is asked, when a screen must look at the files once more.
     */
    fun delete(check: (suspend (List<MediaItem>) -> List<MediaItem>)? = null) {
        val items = selectedItems()
        if (items.isEmpty() || checking?.isActive == true) return
        if (changes.skipsSystemConfirmation()) {
            mutableState.update { it.copy(confirm = items, message = null) }
        } else {
            checked(items, check)
        }
    }

    private fun checked(items: List<MediaItem>, check: (suspend (List<MediaItem>) -> List<MediaItem>)?) {
        if (check == null) return bin(items)
        checking = viewModelScope.launch {
            val safe = check(items)
            if (safe.isNotEmpty()) bin(safe)
            val left = items.size - safe.size
            if (left > 0) {
                selection.remove(items.map { it.id }.filterNot { id -> safe.any { it.id == id } })
                show(SelectMessage.Changed(left))
            }
        }
    }

    fun confirmDelete(check: (suspend (List<MediaItem>) -> List<MediaItem>)? = null) {
        val items = state.value.confirm ?: return
        dismissConfirm()
        checked(items, check)
    }

    fun dismissConfirm() = mutableState.update { it.copy(confirm = null) }

    private fun bin(items: List<MediaItem>) = change(items, changes::binRequests, onStart = {
        binning = items
        mutableState.update { it.copy(undo = null, message = null) }
    }) { approved, _ ->
        binning = null
        val went = items.filter { it.uri in approved }
        if (went.isNotEmpty()) {
            used(Feature.Delete, went.size)
            offerUndo(went)
        }
    }

    private fun offerUndo(went: List<MediaItem>) {
        selection.remove(went.map { it.id })
        mutableState.update { it.copy(undo = went) }
    }

    fun undo() {
        val items = state.value.undo ?: return
        binning = null
        change(items, changes::restoreRequests, onStart = {
            mutableState.update { it.copy(undo = null, message = null) }
        }) { approved, refused ->
            if (approved.isNotEmpty()) used(Feature.Restore, approved.size)
            // What Android did not restore is still in the bin: offer it again.
            val left = items.filter { it.uri !in approved }
            if (refused && left.isNotEmpty()) mutableState.update { it.copy(undo = left) }
        }
    }

    fun dismissUndo() {
        binning = null
        mutableState.update { it.copy(undo = null) }
    }

    fun toggleFavourite() {
        val items = selectedItems()
        if (items.isEmpty()) return
        val favourite = !items.all { it.isFavourite }
        change(items, { changes.favouriteRequests(it, favourite) }) { approved, _ ->
            val count = items.count { it.uri in approved }
            if (count > 0) {
                used(Feature.Favourite, count)
                show(if (favourite) SelectMessage.Favourited(count) else SelectMessage.Unfavourited(count))
                repository.refresh()
            }
        }
    }

    fun share() {
        val items = selectedItems()
        when {
            items.isEmpty() -> Unit
            items.size > SHARE_LIMIT -> show(SelectMessage.TooManyToShare)
            else -> {
                used(Feature.Share, items.size)
                shareChannel.trySend(items)
            }
        }
    }

    fun show(message: SelectMessage) = mutableState.update { it.copy(message = message) }

    fun dismissMessage() = mutableState.update { it.copy(message = null) }

    private fun used(feature: Feature, count: Int) =
        Stats.log(StatsEvent.FeatureUsed(feature, CountRange.of(count)))

    /** Asks Android to change [items] and reports which ones the person agreed to. */
    private fun change(
        items: List<MediaItem>,
        request: suspend (List<Uri>) -> List<IntentSender>,
        onStart: () -> Unit = {},
        onAnswer: (approved: Set<Uri>, refused: Boolean) -> Unit,
    ) {
        onStart()
        requests.start(
            items.map { it.uri },
            request,
            onNothing = {
                binning = null
                show(SelectMessage.NothingChanged)
            },
            onDone = onAnswer,
        )
    }
}

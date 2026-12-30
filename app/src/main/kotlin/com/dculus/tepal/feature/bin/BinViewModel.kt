package com.dculus.tepal.feature.bin

import android.content.IntentSender
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dculus.tepal.core.media.MediaChangeRunner
import com.dculus.tepal.core.media.MediaChanges
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.media.MediaRepository
import com.dculus.tepal.core.media.MediaState
import com.dculus.tepal.core.media.PhotoAccess
import com.dculus.tepal.core.stats.CountRange
import com.dculus.tepal.core.stats.Feature
import com.dculus.tepal.core.stats.Stats
import com.dculus.tepal.core.stats.StatsEvent
import com.dculus.tepal.core.ui.selection.SelectionState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class BinState(
    /** Soonest to expire first. Null while the bin has not been read. */
    val items: List<MediaItem>? = null,
    val totalBytes: Long = 0,
    val failed: Boolean = false,
    /** Only what the person shared with the app can be seen, in the bin too. */
    val partial: Boolean = false,
    /** Waiting for our own "delete for good?" answer. */
    val confirm: BinConfirm? = null,
    val message: BinMessage? = null,
)

data class BinConfirm(val items: List<MediaItem>, val everything: Boolean)

sealed interface BinMessage {
    data class Restored(val count: Int) : BinMessage

    data class Deleted(val count: Int) : BinMessage

    data object NothingChanged : BinMessage

    data object Failed : BinMessage
}

class BinViewModel(
    private val repository: MediaRepository,
    private val changes: MediaChanges,
) : ViewModel() {
    val selection = SelectionState()

    private val mutableState = MutableStateFlow(BinState())
    val state = mutableState.asStateFlow()

    val requests = MediaChangeRunner(viewModelScope) { show(BinMessage.Failed) }

    init {
        viewModelScope.launch {
            repository.bin.combine(repository.access, ::Pair).collect { (media, access) ->
                val partial = access == PhotoAccess.Partial
                when (media) {
                    is MediaState.Ready -> {
                        val items = media.items.sortedWith(
                            compareBy(nullsLast()) { it.binExpiresAtSeconds },
                        )
                        selection.retain(items.mapTo(HashSet()) { it.id })
                        if (items.isEmpty()) selection.stop()
                        val bytes = items.sumOf { it.sizeBytes }
                        mutableState.update {
                            it.copy(items = items, totalBytes = bytes, failed = false, partial = partial)
                        }
                    }
                    MediaState.Failed -> mutableState.update { it.copy(failed = it.items == null, partial = partial) }
                    MediaState.Loading -> mutableState.update { it.copy(partial = partial) }
                }
            }
        }
    }

    fun retry() = repository.refresh()

    /** The selected items, or everything when nothing is selected: what the two buttons act on. */
    private fun targets(): List<MediaItem> {
        val items = state.value.items.orEmpty()
        val ids = selection.ids
        return if (ids.isEmpty()) items else items.filter { it.id in ids }
    }

    fun restore() {
        val items = targets()
        if (items.isEmpty()) return
        change(items, changes::restoreRequests) {
            Stats.log(StatsEvent.FeatureUsed(Feature.Restore, CountRange.of(it)))
            BinMessage.Restored(it)
        }
    }

    /** Exactly one confirmation: ours when Android shows none, otherwise only Android's. */
    fun deleteForever() {
        val items = targets()
        if (items.isEmpty()) return
        if (changes.skipsSystemConfirmation()) {
            val everything = selection.ids.isEmpty()
            mutableState.update { it.copy(confirm = BinConfirm(items, everything), message = null) }
        } else {
            delete(items)
        }
    }

    fun confirmDelete() {
        val confirm = state.value.confirm ?: return
        dismissConfirm()
        delete(confirm.items)
    }

    fun dismissConfirm() = mutableState.update { it.copy(confirm = null) }

    fun dismissMessage() = mutableState.update { it.copy(message = null) }

    private fun delete(items: List<MediaItem>) =
        change(items, changes::deleteForeverRequests) { BinMessage.Deleted(it) }

    private fun change(
        items: List<MediaItem>,
        request: suspend (List<Uri>) -> List<IntentSender>,
        done: (count: Int) -> BinMessage,
    ) {
        dismissMessage()
        requests.start(items.map { it.uri }, request, onNothing = { show(BinMessage.NothingChanged) }) { approved, _ ->
            val went = items.filter { it.uri in approved }
            if (went.isNotEmpty()) {
                selection.remove(went.map { it.id })
                if (selection.ids.isEmpty()) selection.stop()
                show(done(went.size))
            }
        }
    }

    private fun show(message: BinMessage) = mutableState.update { it.copy(message = message) }
}

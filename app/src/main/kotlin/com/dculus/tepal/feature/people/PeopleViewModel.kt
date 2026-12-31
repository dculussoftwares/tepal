package com.dculus.tepal.feature.people

import android.app.Activity
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import com.dculus.tepal.core.data.SettingsStore
import com.dculus.tepal.core.faces.FaceRepository
import com.dculus.tepal.core.faces.Person
import com.dculus.tepal.core.faces.SamePair
import com.dculus.tepal.core.media.MediaRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/** The two ids of a pair, whichever way round. */
internal data class PairKey(val low: Long, val high: Long)

internal val SamePair.key: PairKey get() = PairKey(minOf(first.id, second.id), maxOf(first.id, second.id))

/** Where the person is in "Same person?": which pairs are dealt with, and how many since they started. */
@Immutable
internal data class Checking(val handled: Set<PairKey> = emptySet(), val done: Int = 0)

/** The People page, its progress page and "Same person?". */
@HiltViewModel
internal class PeopleViewModel @Inject constructor(
    private val faces: FaceRepository,
    media: MediaRepository,
    settings: SettingsStore,
) : ViewModel() {
    val state = faces.state
    val index = faces.index
    val access = media.access
    val onlyWhileCharging: Flow<Boolean> = settings.settings.map { it?.facesOnlyWhileCharging != false }

    val edits = FaceEdits(this)

    private val progress = MutableStateFlow(Checking())

    /** Skipped pairs are remembered only as long as this visit to People. */
    val checking: StateFlow<Checking> = progress.asStateFlow()

    fun turnOn() = faces.turnOn()

    fun confirmDownload(activity: Activity) = faces.confirmDownload(activity)

    fun setPaused(paused: Boolean) = faces.setPaused(paused)

    fun setWatched(watched: Boolean) = faces.setWatched(watched)

    fun rename(personId: Long, name: String) = edits.run {
        if (!faces.rename(personId, name)) edits.failed()
    }

    /** Naming someone with a name that is taken: they are the same person. */
    fun joinNamesake(from: Long, into: Person) = edits.run {
        val undo = faces.join(from, into.id)
        if (undo == null) edits.failed() else edits.show(PeopleNotice(PeopleMessage.Joined(into.name), undo))
    }

    fun startChecking() = progress.update { it.copy(done = 0) }

    fun skip(pair: SamePair) = handle(pair.key)

    fun same(pair: SamePair) {
        if (edits.busy.value) return
        edits.run {
            val undo = faces.join(pair.second.id, pair.first.id)
            if (undo == null) {
                edits.failed()
            } else {
                handle(pair.key)
                edits.show(PeopleNotice(PeopleMessage.Joined(pair.first.name), undo) { unhandle(pair.key) })
            }
        }
    }

    fun notSame(pair: SamePair) {
        if (edits.busy.value) return
        // An undo left from the pair before would seem to be about this one.
        edits.dismiss()
        edits.run {
            if (faces.notSame(pair.first.id, pair.second.id)) handle(pair.key) else edits.failed()
        }
    }

    fun undo() {
        val notice = edits.notice.value ?: return
        val change = notice.undo ?: return
        edits.dismiss()
        edits.run {
            if (faces.undo(change)) notice.undone() else edits.failed()
        }
    }

    private fun handle(key: PairKey) = progress.update {
        if (key in it.handled) it else Checking(it.handled + key, it.done + 1)
    }

    private fun unhandle(key: PairKey) = progress.update {
        Checking(it.handled - key, (it.done - 1).coerceAtLeast(0))
    }
}

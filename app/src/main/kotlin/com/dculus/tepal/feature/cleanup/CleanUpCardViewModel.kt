package com.dculus.tepal.feature.cleanup

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dculus.tepal.core.data.PhotoPrintDao
import com.dculus.tepal.core.media.DigestMemory
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.media.MediaRepository
import com.dculus.tepal.core.media.MediaState
import com.dculus.tepal.core.media.PhotoAccess
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn

/** [bytes] is null until something has been found by looking, so no size is ever made up. */
data class CleanUpCardState(val bytes: Long?)

/** The number on the Albums card, from what earlier looks saved. It reads no photo itself. */
@HiltViewModel
class CleanUpCardViewModel(
    repository: MediaRepository,
    private val dao: PhotoPrintDao,
    private val memory: DigestMemory,
    dispatcher: CoroutineDispatcher,
    private val now: () -> Long,
) : ViewModel() {
    @Inject constructor(repository: MediaRepository, dao: PhotoPrintDao, memory: DigestMemory) :
        this(repository, dao, memory, Dispatchers.Default, System::currentTimeMillis)

    /** Null hides the card. */
    val state: StateFlow<CleanUpCardState?> = combine(repository.access, repository.library) { access, library ->
        val items = (library as? MediaState.Ready)?.items.orEmpty()
        if (access == PhotoAccess.None || items.isEmpty()) null else CleanUpCardState(suggestedBytes(items))
    }
        .flowOn(dispatcher)
        // Restarted on every return to Albums, to pick up what a look has found since.
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), null)

    private suspend fun suggestedBytes(items: List<MediaItem>): Long? {
        val saved = try {
            dao.all()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("CleanUp", "Could not load prints", e)
            emptyList()
        }
        val versions = items.associate { it.id to it.modifiedAtSeconds }
        val prints = saved.filter { versions[it.id] == it.modifiedAtSeconds }.associateBy { it.id }
        if (prints.isEmpty()) return null
        val digests = HashMap<Long, String>()
        for (item in items) memory.get(item)?.let { digests[item.id] = it }
        return findings(items.map { it.toShot() }, prints, digests, now())
            .suggested()
            .sumOf { it.sizeBytes }
            .takeIf { it > 0 }
    }
}

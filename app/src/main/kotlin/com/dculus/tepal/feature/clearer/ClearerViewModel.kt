package com.dculus.tepal.feature.clearer

import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.dculus.tepal.core.clearer.Clearer
import com.dculus.tepal.core.clearer.ClearerError
import com.dculus.tepal.core.clearer.ClearerPhoto
import com.dculus.tepal.core.clearer.ClearerPreview
import com.dculus.tepal.core.clearer.ClearerProgress
import com.dculus.tepal.core.clearer.ClearerResult
import com.dculus.tepal.core.clearer.OpenedPhoto
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.media.MediaRepository
import com.dculus.tepal.core.media.MediaState
import com.dculus.tepal.core.stats.ErrorType
import com.dculus.tepal.core.stats.Stats
import com.dculus.tepal.core.stats.StatsEvent
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class ClearerProblem { Gone, Unreadable, Kind, SeeThrough, NoMemory, LibraryFailed }

data class ClearerState(
    val photo: ClearerPhoto? = null,
    val problem: ClearerProblem? = null,
    /** The last part that was looked at. It stays while the next is being made. */
    val preview: ClearerPreview? = null,
    val isLooking: Boolean = false,
    val previewFailed: Boolean = false,
    /** Not null while a copy is being saved. */
    val saving: ClearerProgress? = null,
    val error: ClearerError? = null,
    /** Set once the copy exists. The screen reports it and closes. */
    val saved: Uri? = null,
)

@HiltViewModel
class ClearerViewModel @Inject constructor(
    handle: SavedStateHandle,
    private val repository: MediaRepository,
    private val clearer: Clearer,
) : ViewModel() {
    private val id = handle.toRoute<ClearerRoute>().id
    private var item: MediaItem? = null
    private var opening: Job? = null
    private var looking: Job? = null
    private var saveJob: Job? = null
    private var aspect = 1f

    private val mutable = MutableStateFlow(ClearerState())
    val state: StateFlow<ClearerState> = mutable.asStateFlow()

    /** Opens the photo and looks at its middle. [aspect]: the shape of the place a look is shown in. Only once. */
    fun open(screenPixels: Long, aspect: Float) {
        if (opening != null) return
        this.aspect = aspect
        opening = viewModelScope.launch {
            val found = findItem() ?: return@launch
            item = found
            when (val opened = clearer.open(found, screenPixels)) {
                is OpenedPhoto.Ready -> {
                    mutable.update { it.copy(photo = opened.photo) }
                    if (!opened.photo.isLarge) lookAt(0.5f, 0.5f)
                }
                is OpenedPhoto.Refused -> show(
                    when (opened.why) {
                        OpenedPhoto.Why.Gone -> ClearerProblem.Gone
                        OpenedPhoto.Why.Unreadable -> ClearerProblem.Unreadable
                        OpenedPhoto.Why.Kind -> ClearerProblem.Kind
                        OpenedPhoto.Why.SeeThrough -> ClearerProblem.SeeThrough
                        OpenedPhoto.Why.NoMemory -> ClearerProblem.NoMemory
                    },
                )
            }
        }
    }

    private suspend fun findItem(): MediaItem? {
        val library = repository.library.first { it !is MediaState.Loading }
        if (library !is MediaState.Ready) return show(ClearerProblem.LibraryFailed)
        val found = library.items.firstOrNull { it.id == id } ?: return show(ClearerProblem.Gone)
        return if (found.isVideo) show(ClearerProblem.Kind) else found
    }

    private fun show(problem: ClearerProblem): Nothing? {
        mutable.update { it.copy(problem = problem) }
        return null
    }

    fun retry(screenPixels: Long) {
        repository.refresh()
        opening?.cancel()
        opening = null
        mutable.value = ClearerState()
        open(screenPixels, aspect)
    }

    /** ([x], [y]) are fractions of the photo. A new place replaces the one that is still being made. */
    fun lookAt(x: Float, y: Float) {
        val current = mutable.value
        val photo = current.photo ?: return
        if (current.saving != null || photo.isLarge) return
        looking?.cancel()
        mutable.update { it.copy(isLooking = true, previewFailed = false) }
        looking = viewModelScope.launch {
            val preview = clearer.preview(photo, x.coerceIn(0f, 1f), y.coerceIn(0f, 1f), aspect)
            mutable.update {
                it.copy(preview = preview ?: it.preview, previewFailed = preview == null, isLooking = false)
            }
        }
    }

    fun save() {
        val current = mutable.value
        val photo = current.photo ?: return
        val source = item ?: return
        if (current.saving != null || current.saved != null || current.preview == null) return
        // Whatever is still being looked at would only make the save wait.
        looking?.cancel()
        mutable.update { it.copy(saving = ClearerProgress(0f, null, false), isLooking = false) }
        saveJob = viewModelScope.launch {
            val result = clearer.saveCopy(source, photo) { progress ->
                mutable.update { if (it.saving == null) it else it.copy(saving = progress) }
            }
            if (result is ClearerResult.Failed) Stats.log(StatsEvent.ErrorSeen(result.error.type))
            mutable.update {
                when (result) {
                    is ClearerResult.Saved -> it.copy(saving = null, saved = result.uri)
                    is ClearerResult.Failed -> it.copy(saving = null, error = result.error)
                }
            }
        }.also { job -> job.invokeOnCompletion { mutable.update { it.copy(saving = null) } } }
    }

    fun cancelSave() {
        saveJob?.cancel()
    }

    fun dismissError() = mutable.update { it.copy(error = null) }
}

private val ClearerError.type: ErrorType
    get() = when (this) {
        ClearerError.NoSpace -> ErrorType.NoSpace
        ClearerError.NoMemory -> ErrorType.NoMemory
        ClearerError.Gone -> ErrorType.SourceMissing
        ClearerError.Changed -> ErrorType.SourceChanged
        ClearerError.Unreadable -> ErrorType.Unreadable
        ClearerError.Failed -> ErrorType.Other
    }

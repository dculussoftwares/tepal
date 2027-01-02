package com.dculus.tepal.feature.phototext

import android.app.Activity
import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.media.MediaRepository
import com.dculus.tepal.core.media.MediaState
import com.dculus.tepal.core.models.PackState
import com.dculus.tepal.core.text.PhotoText
import com.dculus.tepal.core.text.TextInPhotos
import com.dculus.tepal.core.text.TextLine
import com.dculus.tepal.core.text.TextResult
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What the lower part of the screen shows. */
sealed interface PhotoTextStep {
    data object Loading : PhotoTextStep

    /** The download needs the person's yes. */
    data object Ask : PhotoTextStep

    data class Getting(val pack: PackState.Getting) : PhotoTextStep

    data class GetFailed(val reason: PackState.Failed.Reason) : PhotoTextStep

    data object Reading : PhotoTextStep

    data object NoText : PhotoTextStep

    data class Found(val text: FoundText) : PhotoTextStep

    data class Problem(val kind: PhotoTextProblem) : PhotoTextStep
}

enum class PhotoTextProblem { Gone, Video, Unreadable, NoMemory, LibraryFailed }

/** The text, ready to show. */
@Immutable
class FoundText(text: PhotoText) {
    val lines: List<TextLine> = text.lines

    /** One row of the photo on each line. */
    val whole: String = text.rows.joinToString("\n") { row -> row.joinToString(" ") { it.text } }

    val finds: List<Find> = findsIn(whole.lines())

    private val rowOf: List<Int> = text.rows.flatMapIndexed { index, row -> row.map { index } }

    /** What is copied for [chosen], numbers of [lines]: in reading order, whatever order they were tapped in. */
    fun only(chosen: Set<Int>): String = chosen.filter { it in lines.indices }.sorted()
        .groupBy { rowOf[it] }.values.joinToString("\n") { row -> row.joinToString(" ") { lines[it].text } }
}

data class PhotoTextUi(
    val item: MediaItem? = null,
    val step: PhotoTextStep = PhotoTextStep.Loading,
    /** The lines picked so far, or null while nobody is picking. */
    val chosen: Set<Int>? = null,
)

@HiltViewModel
class PhotoTextViewModel @Inject constructor(
    handle: SavedStateHandle,
    private val repository: MediaRepository,
    private val text: TextInPhotos,
) : ViewModel() {
    private val id = handle.toRoute<PhotoTextRoute>().id
    private val mutable = MutableStateFlow(PhotoTextUi())
    val ui: StateFlow<PhotoTextUi> = mutable.asStateFlow()

    private var work: Job? = null

    init {
        start()
    }

    private fun start() {
        work?.cancel()
        work = viewModelScope.launch {
            mutable.value = PhotoTextUi()
            val item = findItem() ?: return@launch
            mutable.update { it.copy(item = item) }
            withContext(Dispatchers.IO) { text.models.check() }
            // The first state that is ready ends this, so that the text is read once.
            text.models.state.first { pack ->
                when (pack) {
                    PackState.Missing -> show(PhotoTextStep.Ask)
                    is PackState.Getting -> show(PhotoTextStep.Getting(pack))
                    is PackState.Failed -> show(PhotoTextStep.GetFailed(pack.reason))
                    PackState.Ready -> Unit
                }
                pack == PackState.Ready
            }
            read(item)
        }
    }

    private suspend fun read(item: MediaItem) {
        show(PhotoTextStep.Reading)
        when (val result = text.read(item)) {
            is TextResult.Read -> {
                val found = withContext(Dispatchers.Default) { FoundText(result.text) }
                show(if (found.lines.isEmpty()) PhotoTextStep.NoText else PhotoTextStep.Found(found))
            }
            TextResult.Unreadable -> problem(PhotoTextProblem.Unreadable)
            TextResult.NoMemory -> problem(PhotoTextProblem.NoMemory)
            TextResult.NoModel -> show(PhotoTextStep.GetFailed(PackState.Failed.Reason.Other))
        }
    }

    private suspend fun findItem(): MediaItem? {
        val library = repository.library.first { it !is MediaState.Loading }
        if (library !is MediaState.Ready) return problem(PhotoTextProblem.LibraryFailed)
        val found = library.items.firstOrNull { it.id == id } ?: return problem(PhotoTextProblem.Gone)
        return if (found.isVideo) problem(PhotoTextProblem.Video) else found
    }

    private fun problem(kind: PhotoTextProblem): Nothing? {
        show(PhotoTextStep.Problem(kind))
        return null
    }

    private fun show(step: PhotoTextStep) = mutable.update { it.copy(step = step) }

    fun download() = text.models.get()

    fun confirm(activity: Activity) = text.models.confirm(activity)

    fun retry() {
        when (mutable.value.step) {
            is PhotoTextStep.GetFailed -> {
                // Also when the files went away after they were ready, and nobody waits for them any more.
                if (work?.isActive != true) start()
                text.models.get()
            }
            is PhotoTextStep.Problem -> {
                repository.refresh()
                start()
            }
            else -> Unit
        }
    }

    /** Starts picking lines, with [first] if that one was tapped in the photo. */
    fun choose(first: Int? = null) {
        if (mutable.value.step is PhotoTextStep.Found) mutable.update { it.copy(chosen = setOfNotNull(first)) }
    }

    fun toggle(line: Int) = mutable.update { now ->
        val chosen = now.chosen.orEmpty()
        now.copy(chosen = if (line in chosen) chosen - line else chosen + line)
    }

    fun stopChoosing() = mutable.update { it.copy(chosen = null) }
}

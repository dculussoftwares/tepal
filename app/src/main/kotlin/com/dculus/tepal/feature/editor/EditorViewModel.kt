package com.dculus.tepal.feature.editor

import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.media.MediaRepository
import com.dculus.tepal.core.media.MediaState
import com.dculus.tepal.core.stats.ErrorType
import com.dculus.tepal.core.stats.Stats
import com.dculus.tepal.core.stats.StatsEvent
import com.dculus.tepal.feature.editor.edit.AdjustTool
import com.dculus.tepal.feature.editor.edit.CropHandle
import com.dculus.tepal.feature.editor.edit.CropMath
import com.dculus.tepal.feature.editor.edit.CropRect
import com.dculus.tepal.feature.editor.edit.CropShape
import com.dculus.tepal.feature.editor.edit.EditParams
import com.dculus.tepal.feature.editor.edit.EditorImages
import com.dculus.tepal.feature.editor.edit.LoadResult
import com.dculus.tepal.feature.editor.edit.LoadedPhoto
import com.dculus.tepal.feature.editor.edit.Orientation
import com.dculus.tepal.feature.editor.edit.SaveError
import com.dculus.tepal.feature.editor.edit.SaveOutcome
import com.dculus.tepal.feature.editor.edit.SavePlan
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class EditorTab { Crop, Adjust }

enum class EditorProblem { Video, Gone, Unsupported, Unreadable, LibraryFailed }

data class EditorState(
    val photo: LoadedPhoto? = null,
    val problem: EditorProblem? = null,
    val params: EditParams = EditParams(),
    val canUndo: Boolean = false,
    val tab: EditorTab = EditorTab.Crop,
    val tool: AdjustTool = AdjustTool.Brightness,
    /** 0..1 while a copy is being saved, otherwise null. */
    val saving: Float? = null,
    val askToLeave: Boolean = false,
    /** A save waiting for the person to agree to what it will lose. */
    val notice: SavePlan? = null,
    val saveError: SaveError? = null,
    /** Set once the copy exists. The screen reports it and closes. */
    val saved: Uri? = null,
) {
    val hasChanges: Boolean get() = photo != null && saved == null && params.changesPicture
}

private const val PARAMS = "params"
private const val HISTORY = "history"
private const val TAB = "tab"
private const val TOOL = "tool"
private const val LEAVING = "leaving"
private const val HISTORY_LIMIT = 40

@HiltViewModel
class EditorViewModel @Inject constructor(
    private val handle: SavedStateHandle,
    private val repository: MediaRepository,
    private val images: EditorImages,
) : ViewModel() {
    private val id: Long = handle.toRoute<EditorRoute>().id
    private var item: MediaItem? = null
    private var history: List<EditParams> = restoreHistory()
    private var changing = false
    private var loading: Job? = null
    private var saveJob: Job? = null

    private val mutable = MutableStateFlow(
        EditorState(
            params = handle.get<FloatArray>(PARAMS)?.let { EditParams.fromFloats(it) } ?: EditParams(),
            canUndo = history.isNotEmpty(),
            tab = EditorTab.entries[handle[TAB] ?: 0],
            tool = AdjustTool.entries[handle[TOOL] ?: 0],
            askToLeave = handle[LEAVING] ?: false,
        ),
    )
    val state: StateFlow<EditorState> = mutable.asStateFlow()

    /** Reads the photo, sized for a screen of [screenPixels]. Does nothing if that already happened. */
    fun load(screenPixels: Long) {
        if (loading != null) return
        loading = viewModelScope.launch {
            val found = findItem() ?: return@launch
            item = found
            when (val result = images.load(found, screenPixels)) {
                is LoadResult.Loaded -> mutable.update { it.copy(photo = result.photo) }
                LoadResult.Unsupported -> show(EditorProblem.Unsupported)
                LoadResult.Unreadable -> show(EditorProblem.Unreadable)
            }
        }
    }

    private suspend fun findItem(): MediaItem? {
        val state = repository.library.first { it !is MediaState.Loading }
        if (state !is MediaState.Ready) return show(EditorProblem.LibraryFailed)
        val found = state.items.firstOrNull { it.id == id } ?: return show(EditorProblem.Gone)
        return if (found.isVideo) show(EditorProblem.Video) else found
    }

    private fun show(problem: EditorProblem): Nothing? {
        mutable.update { it.copy(problem = problem) }
        return null
    }

    fun retry(screenPixels: Long) {
        repository.refresh()
        loading?.cancel()
        loading = null
        mutable.update { it.copy(problem = null) }
        load(screenPixels)
    }

    fun selectTab(tab: EditorTab) {
        handle[TAB] = tab.ordinal
        mutable.update { it.copy(tab = tab) }
    }

    fun selectTool(tool: AdjustTool) {
        handle[TOOL] = tool.ordinal
        mutable.update { it.copy(tool = tool) }
    }

    fun rotate() = change { rotatedAnticlockwise() }

    fun pickShape(shape: CropShape) {
        val image = mutable.value.photo?.image ?: return
        change { withShape(shape, image.shownWidth, image.shownHeight) }
    }

    fun resetCrop() = change { copy(turns = 0, crop = CropRect.Full, shape = CropShape.Original, shapeTurned = false) }

    /** One finger movement or one slider slide is one step for undo, however many values pass by. */
    fun setAdjustment(tool: AdjustTool, value: Int) =
        continueChange { copy(adjustments = adjustments.with(tool, value)) }

    fun resetAdjustment(tool: AdjustTool) = change { copy(adjustments = adjustments.with(tool, 0)) }

    /** [start] is the frame when the finger went down and ([dx], [dy]) how far it has moved since. */
    fun dragCrop(start: CropRect, handle: CropHandle, dx: Float, dy: Float) {
        val image = mutable.value.photo?.image ?: return
        continueChange {
            val (width, height) = Orientation(turns = turns).size(image.shownWidth, image.shownHeight)
            val ratio = shape.lockedRatio(shapeTurned, width, height)
            copy(crop = CropMath.drag(start, handle, dx, dy, ratio, width, height))
        }
    }

    fun endChange() {
        if (!changing) return
        changing = false
        // A movement that ended where it began is not a step.
        if (history.lastOrNull() == mutable.value.params) remember(history.dropLast(1), mutable.value.params)
    }

    fun undo() {
        if (mutable.value.saving != null) return
        val previous = history.lastOrNull() ?: return
        remember(history.dropLast(1), previous)
    }

    private fun change(edit: EditParams.() -> EditParams) {
        endChange()
        continueChange(edit)
        endChange()
    }

    private fun continueChange(edit: EditParams.() -> EditParams) {
        val current = mutable.value
        if (current.photo == null || current.saving != null) return
        val next = current.params.edit()
        if (next == current.params) return
        val past = if (changing) history else (history + current.params).takeLast(HISTORY_LIMIT)
        changing = true
        remember(past, next)
    }

    private fun remember(past: List<EditParams>, params: EditParams) {
        history = past
        handle[PARAMS] = params.toFloats()
        handle[HISTORY] = past.flatMap { it.toFloats().asList() }.toFloatArray()
        mutable.update { it.copy(params = params, canUndo = past.isNotEmpty()) }
    }

    private fun restoreHistory(): List<EditParams> {
        val saved = handle.get<FloatArray>(HISTORY) ?: return emptyList()
        return (saved.indices step EditParams.FLOATS).map { EditParams.fromFloats(saved, it) }
    }

    fun askToLeave(ask: Boolean) {
        handle[LEAVING] = ask
        mutable.update { it.copy(askToLeave = ask) }
    }

    fun save() {
        val current = mutable.value
        val photo = current.photo ?: return
        if (current.saving != null || current.saved != null || !current.hasChanges) return
        endChange()
        val plan = images.plan(photo, current.params)
        if (plan.needsTelling) mutable.update { it.copy(notice = plan) } else startSave(plan)
    }

    fun confirmSave() {
        val plan = mutable.value.notice ?: return
        mutable.update { it.copy(notice = null) }
        startSave(plan)
    }

    fun dismissNotice() = mutable.update { it.copy(notice = null) }

    fun dismissError() = mutable.update { it.copy(saveError = null) }

    fun cancelSave() {
        saveJob?.cancel()
    }

    private fun startSave(plan: SavePlan) {
        val source = item ?: return
        val params = mutable.value.params
        mutable.update { it.copy(saving = 0f) }
        saveJob = viewModelScope.launch {
            val outcome = images.save(source, params, plan) { progress ->
                mutable.update { if (it.saving == null) it else it.copy(saving = progress) }
            }
            if (outcome is SaveOutcome.Failed) Stats.log(StatsEvent.ErrorSeen(outcome.error.errorType))
            mutable.update {
                when (outcome) {
                    is SaveOutcome.Saved -> it.copy(saving = null, saved = outcome.uri)
                    is SaveOutcome.Failed -> it.copy(saving = null, saveError = outcome.error)
                }
            }
        }.also { job -> job.invokeOnCompletion { mutable.update { it.copy(saving = null) } } }
    }
}

private val SaveError.errorType: ErrorType
    get() = when (this) {
        SaveError.NoSpace -> ErrorType.NoSpace
        SaveError.NoMemory -> ErrorType.NoMemory
        SaveError.Gone -> ErrorType.SourceMissing
        SaveError.Unreadable -> ErrorType.Unreadable
        SaveError.Failed -> ErrorType.Other
    }

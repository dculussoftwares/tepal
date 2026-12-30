package com.dculus.tepal.feature.video

import android.content.IntentSender
import android.graphics.Bitmap
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dculus.tepal.core.media.MediaChanges
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.media.MediaRepository
import com.dculus.tepal.core.media.MediaState
import com.dculus.tepal.core.stats.ErrorType
import com.dculus.tepal.core.stats.Feature
import com.dculus.tepal.core.stats.Stats
import com.dculus.tepal.core.stats.StatsEvent
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class VideoState(
    val item: MediaItem? = null,
    val info: VideoInfo? = null,
    /** Why the video cannot be worked on at all. */
    val problem: VideoError? = null,
    val range: TrimRange = TrimRange(0, 0),
    val frames: List<Bitmap> = emptyList(),
    val choices: List<SmallerChoice> = emptyList(),
    val choice: SmallerChoice? = null,
    /** 0..1 while a new video is being made. */
    val progress: Float? = null,
    /** Why the last try failed. */
    val error: VideoError? = null,
    val saved: VideoOutcome.Saved? = null,
    /** False when the copy cannot keep where the video was filmed. */
    val keepsLocation: Boolean = true,
    val confirmBin: Boolean = false,
    /** Nothing more to do here: leave the page. */
    val done: Boolean = false,
)

/** Android's request for the screen to show, and what to do with the answer. */
class VideoPrompt(val requests: List<IntentSender>, val onOutcome: (approved: Boolean) -> Unit)

private const val START = "start"
private const val END = "end"
private const val SIDE = "side"
private const val STRIP_FRAMES = 8

/** One video being trimmed or made smaller. The work runs here, so it goes on while the phone is turned. */
@HiltViewModel
class VideoViewModel @Inject constructor(
    private val handle: SavedStateHandle,
    private val repository: MediaRepository,
    private val saver: VideoSaver,
    private val changes: MediaChanges,
    private val frames: VideoFrames,
) : ViewModel() {
    private val id: Long = checkNotNull(handle["id"])
    private val mutable = MutableStateFlow(VideoState(keepsLocation = changes.canKeepLocation()))
    val state = mutable.asStateFlow()

    private val promptChannel = Channel<VideoPrompt>(Channel.BUFFERED)
    val prompts = promptChannel.receiveAsFlow()

    private var work: Job? = null

    init {
        load()
    }

    private fun load() {
        viewModelScope.launch {
            val library = repository.library.first { it !is MediaState.Loading }
            val item = (library as? MediaState.Ready)?.items?.firstOrNull { it.id == id && it.isVideo }
            if (item == null) return@launch mutable.update { it.copy(problem = VideoError.Gone) }
            val info = try {
                saver.info(item)
            } catch (e: VideoFailure) {
                Stats.log(StatsEvent.ErrorSeen(e.error.errorType))
                return@launch mutable.update { it.copy(item = item, problem = e.error) }
            }
            val duration = info.durationMillis
            val range = TrimRange(0, duration)
                .withEnd(handle[END] ?: duration, duration)
                .withStart(handle[START] ?: 0)
            val choices = smallerChoices(info, item.sizeBytes)
            val choice = choices.firstOrNull { it.shortSide == handle.get<Int>(SIDE) } ?: choices.firstOrNull()
            mutable.update { it.copy(item = item, info = info, range = range, choices = choices, choice = choice) }
        }
    }

    /** The pictures of the trim strip, read only by the page that shows them. */
    fun loadFrames() {
        viewModelScope.launch {
            val ready = state.first { it.info != null || it.problem != null }
            val item = ready.item ?: return@launch
            val info = ready.info ?: return@launch
            if (ready.frames.isNotEmpty()) return@launch
            frames.strip(item.uri, info.durationMillis, STRIP_FRAMES)
                .collect { strip -> mutable.update { it.copy(frames = strip) } }
        }
    }

    fun setStart(millis: Long) = setRange { range, _ -> range.withStart(millis) }

    fun setEnd(millis: Long) = setRange { range, duration -> range.withEnd(millis, duration) }

    private fun setRange(change: (TrimRange, Long) -> TrimRange) {
        val now = mutable.value
        val duration = now.info?.durationMillis ?: return
        if (now.progress != null) return
        val range = change(now.range, duration)
        handle[START] = range.startMillis
        handle[END] = range.endMillis
        mutable.update { it.copy(range = range, error = null, saved = null) }
    }

    fun choose(choice: SmallerChoice) {
        if (mutable.value.progress != null) return
        handle[SIDE] = choice.shortSide
        mutable.update { it.copy(choice = choice, error = null) }
    }

    fun trim() = start(Feature.VideoTrimmed) { item, now, progress ->
        if (now.range.canSave(now.info!!.durationMillis)) saver.trim(item, now.range, progress) else null
    }

    fun makeSmaller() = start(Feature.VideoMadeSmaller) { item, now, progress ->
        now.choice?.let { saver.makeSmaller(item, it, progress) }
    }

    private fun start(
        feature: Feature,
        make: suspend (MediaItem, VideoState, (Float) -> Unit) -> VideoOutcome?,
    ) {
        val now = mutable.value
        val item = now.item ?: return
        if (now.info == null || work?.isActive == true) return
        mutable.update { it.copy(progress = 0f, error = null, saved = null) }
        work = viewModelScope.launch {
            val outcome = make(item, now) { progress ->
                mutable.update { if (it.progress == null) it else it.copy(progress = progress) }
            }
            when (outcome) {
                is VideoOutcome.Saved -> {
                    Stats.log(StatsEvent.FeatureUsed(feature))
                    repository.refresh()
                    mutable.update { it.copy(saved = outcome) }
                }
                is VideoOutcome.Failed -> {
                    Stats.log(StatsEvent.ErrorSeen(outcome.error.errorType))
                    mutable.update { it.copy(error = outcome.error) }
                }
                null -> Unit
            }
        }.also { job -> job.invokeOnCompletion { mutable.update { it.copy(progress = null) } } }
    }

    fun cancel() {
        work?.cancel()
    }

    /** Only ever asked for by the person, after a copy is saved. Exactly one confirmation, as everywhere. */
    fun binOriginal() {
        if (mutable.value.saved == null) return
        if (changes.skipsSystemConfirmation()) mutable.update { it.copy(confirmBin = true) } else bin()
    }

    fun confirmBin() {
        mutable.update { it.copy(confirmBin = false) }
        bin()
    }

    fun dismissBin() = mutable.update { it.copy(confirmBin = false) }

    private fun bin() {
        val item = mutable.value.item ?: return
        val copy = mutable.value.saved ?: return
        viewModelScope.launch {
            // Looked at again just before: the copy may have been deleted or damaged since it was saved.
            if (!saver.opens(copy.uri)) {
                Stats.log(StatsEvent.ErrorSeen(VideoError.CopyGone.errorType))
                return@launch mutable.update { it.copy(saved = null, error = VideoError.CopyGone) }
            }
            val requests = changes.binRequests(listOf(item.uri))
            // Nothing to ask for means the original is already gone.
            if (requests.isEmpty()) return@launch mutable.update { it.copy(done = true) }
            promptChannel.send(
                VideoPrompt(requests) { approved ->
                    if (!approved) return@VideoPrompt
                    Stats.log(StatsEvent.FeatureUsed(Feature.Delete))
                    mutable.update { it.copy(done = true) }
                },
            )
        }
    }
}

internal val VideoError.errorType: ErrorType
    get() = when (this) {
        VideoError.NoSpace -> ErrorType.NoSpace
        VideoError.Gone, VideoError.CopyGone -> ErrorType.SourceMissing
        VideoError.Damaged -> ErrorType.Unreadable
        VideoError.NotVerified, VideoError.NotSmaller -> ErrorType.NotVerified
        else -> ErrorType.Other
    }

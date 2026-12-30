package com.dculus.tepal.feature.video

import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dculus.tepal.R
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.media.MediaRepository
import com.dculus.tepal.core.stats.Feature
import com.dculus.tepal.core.stats.Stats
import com.dculus.tepal.core.stats.StatsEvent
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

@HiltViewModel
class FrameViewModel @Inject constructor(
    private val saver: FrameSaver,
    private val repository: MediaRepository,
) : ViewModel() {
    private val channel = Channel<Int>(Channel.BUFFERED)
    val messages = channel.receiveAsFlow()
    private var job: Job? = null

    fun save(item: MediaItem, positionMicros: Long) {
        // A second tap while the first frame is being saved would only save it twice.
        if (job?.isActive == true) return
        job = viewModelScope.launch {
            val message = when (val outcome = saver.save(item, positionMicros)) {
                is VideoOutcome.Saved -> {
                    Stats.log(StatsEvent.FeatureUsed(Feature.FrameSaved))
                    repository.refresh()
                    R.string.video_frame_saved
                }
                is VideoOutcome.Failed -> {
                    Stats.log(StatsEvent.ErrorSeen(outcome.error.errorType))
                    outcome.error.message
                }
            }
            channel.send(message)
        }
    }
}

/** Saves the frame at a time of a video, and says how it went. */
@Composable
fun rememberSaveFrame(): (MediaItem, Long) -> Unit {
    val model = hiltViewModel<FrameViewModel>()
    val context = LocalContext.current.applicationContext
    LaunchedEffect(model) {
        model.messages.collect { Toast.makeText(context, it, Toast.LENGTH_LONG).show() }
    }
    return model::save
}

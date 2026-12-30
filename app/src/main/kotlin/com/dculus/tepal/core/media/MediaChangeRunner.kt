package com.dculus.tepal.core.media

import android.app.Activity
import android.content.IntentSender
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

/** As many items as Android accepts in one request. */
private const val BATCH_LIMIT = 2_000

/**
 * Asks Android to change any number of items, one request at a time.
 *
 * The next request is made only when the one before it has been answered: Android's requests share one
 * `PendingIntent`, so making a second cancels the first, which then fails without ever being shown. For the same
 * reason [requests] is only ever given as many items as fit one request.
 *
 * It belongs to a view model and hears the answers there, so turning the phone while Android asks loses nothing.
 * [RunMediaRequests] shows the requests.
 */
class MediaChangeRunner(
    private val scope: CoroutineScope,
    /** Making a request failed: a volume pulled out, or the media provider dying. */
    private val onError: () -> Unit,
) {
    private class Change(
        val left: ArrayDeque<List<Uri>>,
        val requests: suspend (List<Uri>) -> List<IntentSender>,
        val onNothing: () -> Unit,
        val onDone: (approved: Set<Uri>, refused: Boolean) -> Unit,
    ) {
        val approved = HashSet<Uri>()
        var asking: List<Uri>? = null
        var asked = false
    }

    private val channel = Channel<IntentSender>(Channel.BUFFERED)
    val prompts = channel.receiveAsFlow()

    private var change: Change? = null
    private var preparing: Job? = null

    /**
     * [onDone] gets the items the person agreed to; [onNothing] is called instead if there was nothing to ask.
     * Ignored, returning false, while a request is still being made.
     */
    fun start(
        items: List<Uri>,
        requests: suspend (List<Uri>) -> List<IntentSender>,
        onNothing: () -> Unit,
        onDone: (approved: Set<Uri>, refused: Boolean) -> Unit,
    ): Boolean {
        if (preparing?.isActive == true) return false
        val next = Change(ArrayDeque(items.chunked(BATCH_LIMIT)), requests, onNothing, onDone)
        change = next
        advance(next)
        return true
    }

    /** The person's answer to the request on screen. */
    fun answer(agreed: Boolean) {
        val current = change ?: return
        val items = current.asking ?: return
        current.asking = null
        if (agreed) {
            current.approved += items
            advance(current)
        } else {
            finish(current, refused = true)
        }
    }

    private fun advance(current: Change) {
        preparing = scope.launch {
            try {
                while (true) {
                    val items = current.left.removeFirstOrNull() ?: return@launch finish(current, refused = false)
                    // Items that are gone are left out, so a batch can have nothing to ask.
                    val request = current.requests(items).firstOrNull() ?: continue
                    current.asking = items
                    current.asked = true
                    channel.send(request)
                    return@launch
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                change = null
                if (current.approved.isNotEmpty()) current.onDone(current.approved, false)
                onError()
            }
        }
    }

    private fun finish(current: Change, refused: Boolean) {
        change = null
        if (current.asked) current.onDone(current.approved, refused) else current.onNothing()
    }
}

/** Shows the runner's requests. Put it on every screen that uses one. */
@Composable
fun RunMediaRequests(runner: MediaChangeRunner) {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) {
        runner.answer(it.resultCode == Activity.RESULT_OK)
    }
    LaunchedEffect(runner, launcher) {
        runner.prompts.collect { launcher.launch(IntentSenderRequest.Builder(it).build()) }
    }
}

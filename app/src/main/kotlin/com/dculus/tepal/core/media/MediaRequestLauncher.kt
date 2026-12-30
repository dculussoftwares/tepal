package com.dculus.tepal.core.media

import android.app.Activity
import android.content.IntentSender
import androidx.activity.compose.ManagedActivityResultLauncher
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.ActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember

/**
 * Shows Android's requests one after another and stops at the first refusal.
 *
 * If the activity is recreated while a request is open, Android still carries it out, but [launch]'s callback is lost.
 * Screens must therefore show what MediaStore says, not what the callback says.
 */
@Stable
class MediaRequestLauncher internal constructor() {
    internal var launcher: ManagedActivityResultLauncher<IntentSenderRequest, ActivityResult>? = null
    private var waiting = ArrayDeque<IntentSender>()
    private var approved = 0
    private var onDone: ((Outcome) -> Unit)? = null

    /** Ignored while another set of requests is open. */
    fun launch(requests: List<IntentSender>, onDone: (Outcome) -> Unit) {
        if (this.onDone != null) return
        this.onDone = onDone
        waiting = ArrayDeque(requests)
        approved = 0
        next()
    }

    internal fun onResult(agreed: Boolean) {
        if (agreed) {
            approved++
            next()
        } else {
            finish(refused = true)
        }
    }

    private fun next() {
        val request = waiting.removeFirstOrNull() ?: return finish(refused = false)
        launcher?.launch(IntentSenderRequest.Builder(request).build()) ?: finish(refused = true)
    }

    private fun finish(refused: Boolean) {
        val callback = onDone
        onDone = null
        waiting.clear()
        callback?.invoke(Outcome(approved, refused))
    }

    data class Outcome(val approvedRequests: Int, val refused: Boolean)
}

@Composable
fun rememberMediaRequestLauncher(): MediaRequestLauncher {
    val state = remember { MediaRequestLauncher() }
    state.launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        state.onResult(result.resultCode == Activity.RESULT_OK)
    }
    return state
}

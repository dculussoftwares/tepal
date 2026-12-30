package com.dculus.tepal.feature.photos

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.dculus.tepal.core.media.PhotoPermissions

internal class AccessRequest(
    /** Android will still show its dialog after a refusal. False before the first ask too. */
    val canAskAgain: Boolean,
    /** Shows Android's dialog, once. Never called without a tap. */
    val ask: () -> Unit,
)

/**
 * @param onAnswer after the dialog closes, unless it was dismissed without any answer.
 * @param onBlocked when Android refused without asking: only its settings can change that now.
 */
@Composable
internal fun rememberAccessRequest(onAnswer: () -> Unit, onBlocked: () -> Unit = {}): AccessRequest {
    val activity = LocalActivity.current
    val primary = PhotoPermissions.primary(Build.VERSION.SDK_INT)
    fun rationale() = activity?.shouldShowRequestPermissionRationale(primary) == true

    var canAskAgain by remember { mutableStateOf(rationale()) }
    var couldAskBefore by rememberSaveable { mutableStateOf(false) }
    val answer by rememberUpdatedState(onAnswer)
    val blocked by rememberUpdatedState(onBlocked)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        canAskAgain = rationale()
        if (result.isEmpty()) return@rememberLauncherForActivityResult
        answer()
        // A refusal Android would have let us explain was a dialog the person just saw.
        if (result.values.none { it } && !couldAskBefore && !canAskAgain) blocked()
    }
    LifecycleResumeEffect(primary) {
        canAskAgain = rationale()
        onPauseOrDispose {}
    }
    return AccessRequest(canAskAgain) {
        couldAskBefore = rationale()
        launcher.launch(PhotoPermissions.toRequest(Build.VERSION.SDK_INT).toTypedArray())
    }
}

internal fun Context.openAppSettings() {
    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))
    try {
        startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        // A device without the app's settings page leaves nothing else to offer.
    }
}

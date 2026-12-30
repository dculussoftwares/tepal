package com.dculus.tepal.feature.viewer

import android.Manifest.permission.ACCESS_MEDIA_LOCATION
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.dculus.tepal.core.ui.openAppSettings

/**
 * Without permission to see where photos were taken, Android 11 hands out a broken file for some of them.
 *
 * @property needed true when a photo that will not open may be one of those.
 */
class LocationAccess(val needed: Boolean, val ask: () -> Unit)

/** @param isNeeded asks `MediaChanges.needsLocationAccess`; read again after the dialog and on return. */
@Composable
fun rememberLocationAccess(isNeeded: () -> Boolean): LocationAccess {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val check by rememberUpdatedState(isNeeded)
    var needed by remember { mutableStateOf(isNeeded()) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        needed = check()
        // Refused for good: Android shows no dialog any more, so only its settings can change this.
        if (!granted && activity?.shouldShowRequestPermissionRationale(ACCESS_MEDIA_LOCATION) == false) {
            context.openAppSettings()
        }
    }
    LifecycleResumeEffect(Unit) {
        needed = check()
        onPauseOrDispose {}
    }
    return LocationAccess(needed) { launcher.launch(ACCESS_MEDIA_LOCATION) }
}

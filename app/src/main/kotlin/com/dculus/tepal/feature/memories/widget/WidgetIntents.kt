package com.dculus.tepal.feature.memories.widget

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.dculus.tepal.core.media.AlbumKey
import com.dculus.tepal.core.memories.OpenRequest
import androidx.core.net.toUri

private const val YEARS = "tepal.widget.years"
private const val PHOTO = "tepal.widget.photo"
private const val VOLUME = "tepal.widget.volume"
private const val PATH = "tepal.widget.path"

/** Opens the app, and then [request]'s page. */
internal fun Context.openApp(widgetId: Int, request: OpenRequest?): PendingIntent {
    val intent = checkNotNull(packageManager.getLaunchIntentForPackage(packageName))
        .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        // Each widget's intent must differ, or Android gives them all the same one.
        .setData("tepal://widget/$widgetId".toUri())
    when (request) {
        is OpenRequest.Memory -> intent.putExtra(YEARS, request.yearsAgo)
        is OpenRequest.Photo -> intent.putExtra(PHOTO, request.id)
            .putExtra(VOLUME, request.album.volume)
            .putExtra(PATH, request.album.relativePath)
        null -> Unit
    }
    return PendingIntent.getActivity(
        this,
        widgetId,
        intent,
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
}

/** The page a widget asked for, if this start of the app came from one. */
fun openRequestOf(intent: Intent?): OpenRequest? {
    // Android gives the old intent again when the app is opened from the recent apps.
    if (intent == null || intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return null
    if (intent.hasExtra(YEARS)) return OpenRequest.Memory(intent.getIntExtra(YEARS, 0))
    if (!intent.hasExtra(PHOTO)) return null
    val volume = intent.getStringExtra(VOLUME) ?: return null
    val path = intent.getStringExtra(PATH) ?: return null
    return OpenRequest.Photo(intent.getLongExtra(PHOTO, 0), AlbumKey(volume, path))
}

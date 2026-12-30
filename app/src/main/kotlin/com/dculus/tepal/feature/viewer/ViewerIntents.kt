package com.dculus.tepal.feature.viewer

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import androidx.print.PrintHelper
import com.dculus.tepal.core.media.MediaItem

fun shareIntent(item: MediaItem): Intent {
    val send = Intent(Intent.ACTION_SEND)
        .setType(item.mimeType)
        .putExtra(Intent.EXTRA_STREAM, item.uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    // The clip is what carries the read permission through the chooser.
    send.clipData = ClipData.newRawUri(null, item.uri)
    return Intent.createChooser(send, null)
}

/** Android's one list for wallpaper, contact photo and whatever else can take a picture. */
fun useAsIntent(item: MediaItem): Intent {
    val attach = Intent(Intent.ACTION_ATTACH_DATA)
        .addCategory(Intent.CATEGORY_DEFAULT)
        .setDataAndType(item.uri, item.mimeType)
        .putExtra("mimeType", item.mimeType)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    attach.clipData = ClipData.newRawUri(null, item.uri)
    return Intent.createChooser(attach, null)
}

/** False when nothing on the phone can do it. */
fun Context.tryStart(intent: Intent): Boolean = try {
    startActivity(intent)
    true
} catch (e: ActivityNotFoundException) {
    false
} catch (e: SecurityException) {
    false
}

/** False when the photo can't be read. Needs an activity context. */
fun Context.printPhoto(item: MediaItem): Boolean = runCatching {
    PrintHelper(this).apply { scaleMode = PrintHelper.SCALE_MODE_FIT }.printBitmap(item.name, item.uri)
}.isSuccess

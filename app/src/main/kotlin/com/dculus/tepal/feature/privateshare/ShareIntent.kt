package com.dculus.tepal.feature.privateshare

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File

/** Gives other apps the clean copies, and nothing else: its paths are only `cache/share/`. */
class ShareProvider : FileProvider()

/** A chooser for the copies, which must not be empty. The read permission ends with the app that gets it. */
fun Context.cleanShareIntent(files: List<File>): Intent {
    val uris = files.map { FileProvider.getUriForFile(this, "$packageName.share", it) }
    val types = files.mapTo(HashSet()) { if (it.extension.equals("png", true)) "image/png" else mimeOf(it.extension) }
    val send = if (uris.size == 1) {
        Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris.single())
    } else {
        Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList<Uri>(uris))
    }
    send.type = types.singleOrNull() ?: "image/*"
    // The clip is what carries the read permission through the chooser.
    send.clipData = ClipData.newRawUri(null, uris.first()).apply {
        uris.drop(1).forEach { addItem(ClipData.Item(it)) }
    }
    send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    return Intent.createChooser(send, null)
}

private fun mimeOf(extension: String) = when (extension.lowercase()) {
    "jpg", "jpeg" -> "image/jpeg"
    else -> "image/*"
}

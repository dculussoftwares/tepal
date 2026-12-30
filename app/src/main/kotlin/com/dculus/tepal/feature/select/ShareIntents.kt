package com.dculus.tepal.feature.select

import android.content.ClipData
import android.content.Intent
import com.dculus.tepal.core.media.MediaItem

/**
 * The most that can be shared at once. Every item travels twice in the intent (as a stream and in the clip that
 * carries the permission). Tried on an Android 17 emulator: 1,500 items open the chooser, while 2,000 (about 640 kB)
 * fail inside Android without telling the app, so the limit is the only guard. 500 leaves room for other apps.
 */
const val SHARE_LIMIT = 500

/** The narrowest type that fits everything: `image/jpeg`, else `image/`*, else anything. */
fun commonMimeType(types: Collection<String>): String {
    val distinct = types.toSet()
    distinct.singleOrNull()?.let { return it }
    val kind = distinct.mapTo(HashSet()) { it.substringBefore('/') }.singleOrNull()
    return if (kind == null) "*/*" else "$kind/*"
}

/** A chooser for [items], which must not be empty. */
fun shareIntent(items: List<MediaItem>): Intent {
    val send = if (items.size == 1) {
        Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, items.single().uri)
    } else {
        Intent(Intent.ACTION_SEND_MULTIPLE)
            .putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(items.map { it.uri }))
    }
    send.type = commonMimeType(items.map { it.mimeType })
    // The clip is what carries the read permission through the chooser.
    send.clipData = ClipData.newRawUri(null, items.first().uri).apply {
        items.drop(1).forEach { addItem(ClipData.Item(it.uri)) }
    }
    send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    return Intent.createChooser(send, null)
}

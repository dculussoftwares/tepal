package com.dculus.tepal.core.media

import android.util.Log
import com.dculus.tepal.core.data.PhotoPrint
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield

private const val BATCH = 50
private const val BATCH_MILLIS = 2_000L

/**
 * Looks at photos one at a time and saves what it saw in batches, so that stopping loses almost nothing. Run it off
 * the main thread, and cancel it to stop.
 */
class PrintFiller(
    private val reader: PrintReader,
    private val save: suspend (List<PhotoPrint>) -> Unit,
    private val now: () -> Long,
) {
    /** [onRead] is told after each photo, with null when it could not be opened. */
    suspend fun fill(items: List<MediaItem>, onRead: suspend (MediaItem, PhotoPrint?) -> Unit) {
        val batch = ArrayList<PhotoPrint>()
        var due = now() + BATCH_MILLIS
        try {
            for (item in items) {
                yield()
                val print = reader.print(item)
                print?.let(batch::add)
                if (batch.size >= BATCH || (batch.isNotEmpty() && now() >= due)) {
                    keep(batch)
                    due = now() + BATCH_MILLIS
                }
                onRead(item, print)
            }
        } finally {
            if (batch.isNotEmpty()) withContext(NonCancellable) { keep(batch) }
        }
    }

    private suspend fun keep(batch: MutableList<PhotoPrint>) {
        try {
            save(batch.toList())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // A full disk: the prints are only a cache, and will be read again.
            Log.w("PrintFiller", "Could not save prints", e)
        }
        batch.clear()
    }
}

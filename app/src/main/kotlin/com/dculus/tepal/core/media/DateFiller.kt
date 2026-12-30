package com.dculus.tepal.core.media

import android.util.Log
import com.dculus.tepal.core.data.PhotoDate
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield

/**
 * Android ignores a date without a time zone when it is more than a day from the file's own date, as on photos
 * copied from a computer. This reads those dates itself, one file at a time and only while the app is on screen, and
 * saves them in batches so the list moves seldom.
 *
 * @param library as MediaStore describes it, without any dates found here.
 */
internal class DateFiller(
    private val library: Flow<MediaState>,
    private val visible: Flow<Boolean>,
    private val known: suspend () -> List<PhotoDate>,
    private val save: suspend (List<PhotoDate>) -> Unit,
    private val read: (MediaItem) -> ExifDate,
    private val io: CoroutineDispatcher,
    private val now: () -> Long,
) {
    /** Files that would not open, not tried again until the app starts anew or they change. */
    private val unreadable = HashSet<Pair<Long, Long>>()

    suspend fun run() {
        combine(library, visible) { state, visible ->
            if (visible && state is MediaState.Ready) state.items else emptyList()
        }.distinctUntilChanged().collectLatest { items ->
            try {
                fill(items)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // A full disk or a failing database: the dates stay as Android has them until the next change.
                Log.w("DateFiller", "Could not save dates", e)
            }
        }
    }

    private suspend fun fill(items: List<MediaItem>) = withContext(io) {
        val undated = items.filter { !it.isVideo && !it.hasDateTaken }
        if (undated.isEmpty()) return@withContext
        val cached = known().associate { it.id to it.modifiedAtSeconds }
        val batch = ArrayList<PhotoDate>()
        var due = now() + FIRST_BATCH_MILLIS
        try {
            for (item in undated) {
                // Lets leaving the app, or a changed library, stop the run between two files.
                yield()
                val version = item.id to item.modifiedAtSeconds
                if (cached[item.id] == item.modifiedAtSeconds || version in unreadable) continue
                when (val date = read(item)) {
                    is ExifDate.Found -> batch += PhotoDate(item.id, item.modifiedAtSeconds, date.millis)
                    ExifDate.Missing -> batch += PhotoDate(item.id, item.modifiedAtSeconds, null)
                    ExifDate.Unreadable -> unreadable += version
                }
                if (now() >= due && batch.isNotEmpty()) {
                    save(batch.toList())
                    batch.clear()
                    due = now() + BATCH_MILLIS
                }
            }
        } finally {
            // Work already done is kept even when the app goes to the back or the library changes.
            if (batch.isNotEmpty()) withContext(NonCancellable) { save(batch) }
        }
    }

    companion object {
        const val FIRST_BATCH_MILLIS = 1_000L
        const val BATCH_MILLIS = 5_000L
    }
}

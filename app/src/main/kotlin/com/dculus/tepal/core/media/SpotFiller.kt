package com.dculus.tepal.core.media

import android.util.Log
import com.dculus.tepal.core.data.PhotoSpot
import com.dculus.tepal.core.places.Coordinates
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield

/** What reading one file's location found. */
internal sealed interface SpotRead {
    data class Found(val at: Coordinates) : SpotRead

    /** The file was read and holds no location. */
    data object Missing : SpotRead

    /** The file, or its untouched original, would not open. Nothing is learnt. */
    data object Unreadable : SpotRead
}

/**
 * Reads where photos and videos were taken into the cache, one file at a time, only while the app is on screen and
 * only with permission: without it Android blanks locations, and a blanked file must not be remembered as having none.
 */
internal class SpotFiller(
    private val library: Flow<MediaState>,
    private val visible: Flow<Boolean>,
    private val allowed: Flow<Boolean>,
    private val known: suspend () -> List<PhotoSpot>,
    private val save: suspend (List<PhotoSpot>) -> Unit,
    private val forget: suspend (List<Long>) -> Unit,
    private val read: (MediaItem) -> SpotRead,
    private val io: CoroutineDispatcher,
    private val now: () -> Long,
) {
    /** Files that would not open, not tried again until the app starts anew or they change. */
    private val unreadable = HashSet<Pair<Long, Long>>()

    suspend fun run() {
        combine(library, visible, allowed) { state, visible, allowed ->
            if (visible && allowed && state is MediaState.Ready) state.items else emptyList()
        }.distinctUntilChanged().collectLatest { items ->
            try {
                fill(items)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // A full disk or a failing database. The exception stays out of the log: it could quote a location.
                Log.w("SpotFiller", "Could not save locations")
            }
        }
    }

    private suspend fun fill(items: List<MediaItem>) = withContext(io) {
        if (items.isEmpty()) return@withContext
        val cached = known().associate { it.id to it.modifiedAtSeconds }
        // Where a deleted photo was taken is nobody's business any more. One that comes back is read again.
        val present = items.mapTo(HashSet()) { it.id }
        cached.keys.filter { it !in present }.chunked(FORGET_AT_ONCE).forEach { forget(it) }
        val batch = ArrayList<PhotoSpot>()
        var due = now() + DateFiller.FIRST_BATCH_MILLIS
        try {
            for (item in items) {
                // Lets leaving the app, or a changed library, stop the run between two files.
                yield()
                val version = item.id to item.modifiedAtSeconds
                if (cached[item.id] == item.modifiedAtSeconds || version in unreadable) continue
                when (val spot = read(item)) {
                    is SpotRead.Found ->
                        batch += PhotoSpot(item.id, item.modifiedAtSeconds, spot.at.latitude, spot.at.longitude)
                    SpotRead.Missing -> batch += PhotoSpot(item.id, item.modifiedAtSeconds, null, null)
                    SpotRead.Unreadable -> unreadable += version
                }
                if (now() >= due && batch.isNotEmpty()) {
                    save(batch.toList())
                    batch.clear()
                    due = now() + DateFiller.BATCH_MILLIS
                }
            }
        } finally {
            // Work already done is kept even when the app goes to the back or the library changes.
            if (batch.isNotEmpty()) withContext(NonCancellable) { save(batch) }
        }
    }

    private companion object {
        /** SQLite takes at most 999 values in one statement on older phones. */
        const val FORGET_AT_ONCE = 500
    }
}

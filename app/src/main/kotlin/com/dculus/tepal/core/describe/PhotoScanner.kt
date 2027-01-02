package com.dculus.tepal.core.describe

import android.util.Log
import com.dculus.tepal.core.data.MeaningVersion
import com.dculus.tepal.core.data.PhotoMeaning
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.models.ScanTurn
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.yield

/**
 * Looks at photos one after the other, as `FaceScanner` does for faces. Cancel it to stop: that takes effect between two
 * photos, and what was read by then is kept.
 *
 * @param photos the library's photos as they are now, newest first. The same list as long as nothing changes.
 */
internal class PhotoScanner(
    private val photos: () -> List<MediaItem>,
    /** False once the person has turned this off. */
    private val allowed: () -> Boolean,
    private val known: suspend () -> List<MeaningVersion>,
    private val open: () -> PhotoReader?,
    private val save: suspend (List<PhotoMeaning>) -> Unit,
    /** Waits while the phone is hot. */
    private val cool: suspend () -> Unit,
    private val work: CoroutineDispatcher,
    private val now: () -> Long,
    private val turn: ScanTurn,
) {
    enum class End { AllChecked, TimeUp, NotAllowed, Failed, Busy, GaveWay }

    private val lock = Mutex()
    private val busy = MutableStateFlow(false)
    val running: StateFlow<Boolean> = busy.asStateFlow()

    private val notOpened = MutableStateFlow(emptySet<FileVersion>())

    /** Files that would not open. Not tried again until they change or the app starts anew, and never written down. */
    val unreadable: StateFlow<Set<FileVersion>> = notOpened.asStateFlow()

    /** Checks what is left, for [millis] at most. With [wait] false it gives up at once if another run is going on. */
    suspend fun run(millis: Long = Long.MAX_VALUE, wait: Boolean = true): End {
        if (wait) lock.lock() else if (!lock.tryLock()) return End.Busy
        return try {
            val until = if (millis == Long.MAX_VALUE) millis else now() + millis
            withTimeoutOrNull(millis) { turn.after { checkAlone(until) } } ?: End.TimeUp
        } finally {
            lock.unlock()
        }
    }

    private suspend fun checkAlone(until: Long): End {
        busy.value = true
        return try {
            withContext(work) { check(until) }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // A full disk or a failing database. The exception stays out of the log: it could quote a name.
            Log.w("PhotoScanner", "Could not go on")
            End.Failed
        } finally {
            busy.value = false
        }
    }

    private suspend fun check(until: Long): End {
        var reader: PhotoReader? = null
        val batch = ArrayList<PhotoMeaning>()
        suspend fun saveBatch() {
            if (batch.isEmpty()) return
            save(batch.toList())
            batch.clear()
        }
        try {
            while (true) {
                if (!allowed()) return End.NotAllowed
                val all = photos()
                val done = known().associateBy { it.id }
                val left = all.filter { !isChecked(it, done[it.id], notOpened.value) }
                if (left.isEmpty()) return End.AllChecked
                val eyes = reader ?: (open() ?: return End.Failed).also { reader = it }
                var due = now() + BATCH_MILLIS
                for (item in left) {
                    yield()
                    cool()
                    if (!allowed()) return End.NotAllowed
                    if (turn.isWanted) return End.GaveWay
                    when (val seen = eyes.read(item)) {
                        is Seen.Meaning -> batch += row(item, seen.numbers)
                        Seen.Damaged -> batch += row(item, null)
                        Seen.NotOpened -> notOpened.update { it + item.version }
                    }
                    if (batch.size >= BATCH || now() >= due) {
                        saveBatch()
                        due = now() + BATCH_MILLIS
                    }
                    if (now() >= until) return End.TimeUp
                    // Something was added, removed or changed: start again from the newest.
                    if (photos() !== all) break
                }
                saveBatch()
            }
        } finally {
            reader?.close()
            // Not after it was turned off: everything known is being deleted then.
            if (batch.isNotEmpty() && allowed()) withContext(NonCancellable) { saveBatch() }
        }
    }

    private fun row(item: MediaItem, meaning: ByteArray?) =
        PhotoMeaning(item.id, item.modifiedAtSeconds, item.album.volume, MODEL, meaning)

    companion object {
        /** Goes up with every change of model: then every photo is read again. */
        const val MODEL = 1

        const val BATCH = 20
        const val BATCH_MILLIS = 4_000L

        fun isChecked(item: MediaItem, row: MeaningVersion?, unreadable: Set<FileVersion>): Boolean =
            (row != null && row.modifiedAtSeconds == item.modifiedAtSeconds && row.model == MODEL) ||
                (unreadable.isNotEmpty() && item.version in unreadable)
    }
}

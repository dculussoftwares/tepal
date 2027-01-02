package com.dculus.tepal.core.faces

import android.util.Log
import com.dculus.tepal.core.data.FaceVersion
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
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield

/** A file as it was when it was tried. */
internal data class FileVersion(val id: Long, val modifiedAtSeconds: Long)

/**
 * Looks at photos one after the other. Cancel it to stop: that takes effect between two photos, and what was read by
 * then is kept.
 *
 * @param photos the library's photos as they are now, newest first.
 */
internal class FaceScanner(
    private val photos: () -> List<MediaItem>,
    /** False once the person has paused this or turned it off. */
    private val allowed: () -> Boolean,
    private val known: suspend () -> List<FaceVersion>,
    private val open: () -> FaceReader?,
    private val save: suspend (List<ReadPhoto>) -> Unit,
    private val rest: suspend () -> Unit,
    /** Waits while the phone is hot. */
    private val cool: suspend () -> Unit,
    private val work: CoroutineDispatcher,
    private val now: () -> Long,
    private val turn: ScanTurn = ScanTurn(),
) {
    enum class End { AllChecked, TimeUp, NotAllowed, Failed, Busy }

    private val lock = Mutex()
    private val busy = MutableStateFlow(false)
    val running: StateFlow<Boolean> = busy.asStateFlow()

    private val notOpened = MutableStateFlow(emptySet<FileVersion>())

    /** Files that would not open. Not tried again until they change or the app starts anew, and never written down. */
    val unreadable: StateFlow<Set<FileVersion>> = notOpened.asStateFlow()

    /**
     * Checks what is left, for [millis] at most. A second call waits until the first has ended, or with [wait] false
     * gives up at once.
     */
    suspend fun run(millis: Long = Long.MAX_VALUE, wait: Boolean = true): End {
        if (wait) lock.lock() else if (!lock.tryLock()) return End.Busy
        return try {
            turn.first { checkAlone(millis) }
        } finally {
            lock.unlock()
        }
    }

    private suspend fun checkAlone(millis: Long): End {
        busy.value = true
        return try {
            withContext(work) { check(if (millis == Long.MAX_VALUE) millis else now() + millis) }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // A full disk or a failing database. The exception stays out of the log: it could quote a name.
            Log.w("FaceScanner", "Could not save faces")
            End.Failed
        } finally {
            withContext(NonCancellable) { rest() }
            busy.value = false
        }
    }

    private suspend fun check(until: Long): End {
        var reader: FaceReader? = null
        val batch = ArrayList<ReadPhoto>()
        try {
            while (true) {
                if (!allowed()) return End.NotAllowed
                val all = photos()
                val done = known().associateBy { it.id }
                val left = all.filter { item -> !isChecked(item, done[item.id], notOpened.value) }
                if (left.isEmpty()) return End.AllChecked
                val eyes = reader ?: (open() ?: return End.Failed).also { reader = it }
                var due = now() + FIRST_BATCH_MILLIS
                for (item in left) {
                    yield()
                    cool()
                    if (!allowed()) return End.NotAllowed
                    val faces = eyes.read(item)
                    if (faces == null) notOpened.update { it + FileVersion(item.id, item.modifiedAtSeconds) }
                    else batch += ReadPhoto(item, faces)
                    if (batch.size >= BATCH || (batch.isNotEmpty() && now() >= due)) {
                        save(batch.toList())
                        batch.clear()
                        due = now() + BATCH_MILLIS
                    }
                    if (now() >= until) return End.TimeUp
                    // Something was added, removed or changed: start again from the newest.
                    if (photos() !== all) break
                }
                if (batch.isNotEmpty()) save(batch.toList())
                batch.clear()
            }
        } finally {
            reader?.close()
            if (batch.isNotEmpty()) withContext(NonCancellable) { save(batch.toList()) }
        }
    }

    companion object {
        const val BATCH = 50
        const val BATCH_MILLIS = 4_000L

        /** The person watching sees the first faces soon. */
        const val FIRST_BATCH_MILLIS = 1_500L

        fun isChecked(item: MediaItem, version: FaceVersion?, unreadable: Set<FileVersion>): Boolean =
            (version != null && version.modifiedAtSeconds == item.modifiedAtSeconds && version.model == FaceStore.MODEL) ||
                (unreadable.isNotEmpty() && FileVersion(item.id, item.modifiedAtSeconds) in unreadable)
    }
}

package com.dculus.tepal.core.media.changes

import android.database.sqlite.SQLiteFullException
import android.net.Uri
import com.dculus.tepal.core.data.EntryState
import com.dculus.tepal.core.data.JournalDao
import com.dculus.tepal.core.data.JournalEntry
import com.dculus.tepal.core.media.FailureReason
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.FileNotFoundException
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest

internal const val BUFFER_BYTES = 128 * 1024

internal class TransferException(val reason: FailureReason, val keepEntry: Boolean = false) : Exception(reason.name)

/** Marks a failure of the source, as opposed to one of the file being written. */
internal class ReadFailure(cause: Exception) : Exception(cause)

/** What went through a stream. */
internal data class Content(val bytes: Long, val sha256: String)

internal class Created(val entry: JournalEntry, val uri: Uri, val recorded: Boolean)

/** Catches what a step may throw, never an [Error] and never a cancellation. */
internal inline fun <T> attempt(block: () -> T): T? = try {
    block()
} catch (e: CancellationException) {
    throw e
} catch (_: Exception) {
    null
}

private class Hasher {
    private val digest = MessageDigest.getInstance("SHA-256")
    var bytes = 0L
        private set

    fun add(buffer: ByteArray, offset: Int, length: Int) {
        digest.update(buffer, offset, length)
        bytes += length
    }

    fun content() = Content(bytes, digest.digest().joinToString("") { "%02x".format(it) })
}

/** Reads all of [input], hashing it, and hands each piece to [each]. Stops between pieces when cancelled. */
internal suspend fun consume(input: InputStream, each: (ByteArray, Int) -> Unit = { _, _ -> }): Content {
    val context = currentCoroutineContext()
    val hasher = Hasher()
    val buffer = ByteArray(BUFFER_BYTES)
    while (true) {
        context.ensureActive()
        val length = try {
            input.read(buffer, 0, buffer.size)
        } catch (e: Exception) {
            throw ReadFailure(e)
        }
        if (length < 0) break
        hasher.add(buffer, 0, length)
        each(buffer, length)
    }
    return hasher.content()
}

/** Hashes what a writer produces, and remembers a failed write even if the writer swallows it. */
private class HashingOutput(
    private val target: OutputStream,
    private val checkActive: () -> Unit,
) : OutputStream() {
    private val hasher = Hasher()
    private var failure: Exception? = null

    override fun write(b: Int) = write(byteArrayOf(b.toByte()), 0, 1)

    override fun write(b: ByteArray, off: Int, len: Int) {
        failure?.let { throw it }
        checkActive()
        try {
            target.write(b, off, len)
        } catch (e: Exception) {
            failure = e
            throw e
        }
        hasher.add(b, off, len)
    }

    // The real stream stays open until it has been synced.
    override fun close() = Unit

    fun finish(): Content {
        failure?.let { throw it }
        return hasher.content()
    }
}

/** The one way a new file is made: pending, written, synced, read back, opened, and only then published. */
internal class SafeWrite(private val gateway: MediaGateway, private val journal: JournalDao) {
    suspend fun create(
        planned: JournalEntry,
        file: NewFile,
        modifiedSeconds: Long?,
        emptyReason: FailureReason,
        fill: suspend (OutputStream) -> Unit,
        /** Called when the copy cannot be decoded; true accepts it anyway. */
        acceptUndecodable: () -> Boolean,
        checkSource: suspend (Content) -> Unit,
        onPublished: (Created) -> Unit,
    ) {
        var entry = planned.copy(state = EntryState.INSERTING)
        journal.update(entry)
        val uri = try {
            gateway.insertPending(file)
        } catch (e: Exception) {
            // Reported now; recovery only has to make sure nothing was left.
            attempt { journal.update(entry.copy(state = EntryState.CLEANUP)) }
            throw e
        }
        try {
            entry = entry.copy(state = EntryState.COPYING, destinationUri = uri.toString())
            journal.update(entry)

            val written = write(uri, fill)
            if (written.bytes == 0L) throw TransferException(emptyReason)
            if (modifiedSeconds != null) attempt { gateway.setModified(uri, modifiedSeconds) }
            verify(uri, written)
            if (!gateway.decodes(uri, file.isVideo) && !acceptUndecodable()) {
                throw TransferException(FailureReason.NotVerified)
            }
            checkSource(written)

            entry = entry.copy(state = EntryState.PUBLISHING, copySize = written.bytes, sha256 = written.sha256)
            journal.update(entry)
            // Once publishing starts, finish and record it: a cancel must not leave the outcome unknown.
            withContext(NonCancellable) { onPublished(publish(entry, uri)) }
        } catch (e: TransferException) {
            if (!e.keepEntry) discard(entry, uri)
            throw e
        } catch (e: Throwable) {
            discard(entry, uri)
            throw e
        }
    }

    private suspend fun write(uri: Uri, fill: suspend (OutputStream) -> Unit): Content {
        val context = currentCoroutineContext()
        return gateway.openDestination(uri).use { destination ->
            val output = HashingOutput(destination) { context.ensureActive() }
            fill(output)
            val content = output.finish()
            destination.sync()
            content
        }
    }

    private suspend fun verify(uri: Uri, expected: Content) {
        val actual = try {
            gateway.openSource(uri, original = false).use { consume(it) }
        } catch (e: ReadFailure) {
            throw TransferException(FailureReason.NotVerified).apply { initCause(e) }
        }
        if (actual != expected) throw TransferException(FailureReason.NotVerified)
    }

    private suspend fun publish(entry: JournalEntry, uri: Uri): Created {
        // Whatever publishing said, what MediaStore holds now is the truth.
        attempt { gateway.publish(uri) }
        val info = try {
            gateway.find(uri)
        } catch (_: Exception) {
            // Unknown: leave the entry, and let recovery look again.
            throw TransferException(FailureReason.NotVerified, keepEntry = true)
        }
        if (info == null || info.isPending) throw TransferException(FailureReason.CouldNotWrite)
        if (info.sizeBytes != entry.copySize) throw TransferException(FailureReason.NotVerified)

        var lost = false
        if (entry.sourceFavourite) {
            attempt { gateway.setFavourite(uri) }
            lost = attempt { gateway.find(uri) }?.isFavourite != true
        }
        // Read again: marking a favourite may change the modified time.
        val latest = attempt { gateway.find(uri) } ?: info
        val done = entry.copy(state = EntryState.DONE, copyModified = latest.modifiedSeconds, favouriteLost = lost)
        val recorded = attempt { journal.update(done) } != null
        return Created(done, uri, recorded)
    }

    /** Removes the unfinished file this attempt made. A published file is never touched. */
    private suspend fun discard(entry: JournalEntry, uri: Uri) = withContext(NonCancellable) {
        val removed = removeIfOurPending(gateway, uri)
        attempt { journal.update(entry.copy(state = if (removed) EntryState.FAILED else EntryState.CLEANUP)) }
        Unit
    }
}

/** True when nothing pending is left at [uri]. */
internal fun removeIfOurPending(gateway: MediaGateway, uri: Uri): Boolean = attempt {
    // Look first: Android throws when asked to delete something that is gone or no longer pending.
    if (gateway.find(uri)?.isPending != true) {
        true
    } else {
        gateway.deleteOwnPending(uri)
        gateway.find(uri)?.isPending != true
    }
} == true

internal fun reasonFor(
    error: Exception,
    fallback: FailureReason,
    gateway: MediaGateway,
    vararg volumes: String,
): FailureReason = when {
    error is TransferException && error.reason == FailureReason.FolderNotAllowed -> error.reason
    volumes.any { volume -> attempt { gateway.isVolumeAvailable(volume) } == false } -> FailureReason.StorageRemoved
    error is TransferException -> error.reason
    error.isDiskFull() -> FailureReason.NoSpace
    error is ReadFailure ->
        if (error.cause is FileNotFoundException) FailureReason.SourceMissing else FailureReason.NotReadable
    else -> fallback
}

private fun Throwable.isDiskFull(): Boolean = generateSequence(this) { it.cause }
    .any { it is SQLiteFullException || it.message.orEmpty().contains("ENOSPC") }

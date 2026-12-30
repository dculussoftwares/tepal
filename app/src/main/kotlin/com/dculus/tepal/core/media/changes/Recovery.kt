package com.dculus.tepal.core.media.changes

import android.net.Uri
import androidx.core.net.toUri
import com.dculus.tepal.core.data.EntryState
import com.dculus.tepal.core.data.JournalDao
import com.dculus.tepal.core.data.JournalEntry
import com.dculus.tepal.core.data.JournalTransfer
import com.dculus.tepal.core.data.TransferKind
import com.dculus.tepal.core.media.FailureReason
import com.dculus.tepal.core.media.TransferResult

/**
 * Deals with what the journal still holds after the app stopped. It removes unfinished files of our own and reports
 * finished ones; it never touches an original. Every step can be repeated, so it may itself be stopped at any point.
 */
internal class Recovery(private val gateway: MediaGateway, private val journal: JournalDao) {
    suspend fun run(): List<TransferResult> = journal.transfers().mapNotNull { transfer ->
        // One broken transfer must not stop the others.
        attempt { recover(transfer) }
    }

    private suspend fun recover(transfer: JournalTransfer): TransferResult? {
        val copied = mutableListOf<Uri>()
        val originals = mutableListOf<Uri>()
        val lost = mutableListOf<Uri>()
        val failures = linkedMapOf<Uri, FailureReason>()
        val isMove = transfer.kind == TransferKind.MOVE

        for (entry in journal.entries(transfer.id)) {
            val source = entry.sourceUri.toUri()
            val destination = entry.destinationUri?.toUri()
            val settled = when (entry.state) {
                EntryState.PLANNED -> entry.copy(state = EntryState.FAILED)
                EntryState.INSERTING -> entry.copy(state = EntryState.FAILED).takeIf { sweep(entry) }
                EntryState.COPYING ->
                    entry.copy(state = EntryState.FAILED)
                        .takeIf { destination == null || removeIfOurPending(gateway, destination) }
                EntryState.PUBLISHING -> destination?.let { settlePublishing(entry, it) }
                EntryState.CLEANUP -> {
                    // Already reported when it failed.
                    val removed = destination?.let { removeIfOurPending(gateway, it) } ?: sweep(entry)
                    if (removed) journal.deleteEntry(entry.id)
                    null
                }
                EntryState.DONE, EntryState.FAILED -> entry
            } ?: continue
            if (settled != entry) journal.update(settled)

            if (settled.state == EntryState.DONE && destination != null) {
                copied += destination
                if (settled.favouriteLost) lost += destination
                if (isMove) {
                    if (stillThere(source)) originals += source else journal.deleteEntry(settled.id)
                }
            } else if (entry.state != EntryState.FAILED) {
                failures[source] = FailureReason.Interrupted
            }
        }

        val result = TransferResult(transfer.id, isMove, copied, originals, failures, false, lost)
        close(journal, transfer.id, transfer.kind)
        val nothingToSay = copied.isEmpty() && failures.isEmpty()
        return result.takeUnless { transfer.kind == TransferKind.SAVE || nothingToSay }
    }

    /** Removes what an insert may have left when its address was never recorded. */
    private fun sweep(entry: JournalEntry): Boolean = attempt {
        gateway.findOwnPending(entry.volume, entry.relativePath)
            .filter { isVariantName(it.name, entry.name) }
            .map { removeIfOurPending(gateway, it.uri) }
            .all { it }
    } == true

    /** Null when it cannot be told yet. */
    private fun settlePublishing(entry: JournalEntry, destination: Uri): JournalEntry? = attempt {
        val info = gateway.find(destination)
        when {
            info == null -> entry.copy(state = EntryState.FAILED)
            info.isPending ->
                entry.copy(state = EntryState.FAILED).takeIf { removeIfOurPending(gateway, destination) }
            info.sizeBytes == entry.copySize -> entry.copy(
                state = EntryState.DONE,
                copyModified = info.modifiedSeconds,
                favouriteLost = entry.sourceFavourite && !info.isFavourite,
            )
            // Published but not as it was verified: leave the file, keep the original.
            else -> entry.copy(state = EntryState.FAILED)
        }
    }

    private fun stillThere(source: Uri): Boolean = try {
        gateway.find(source)?.isTrashed == false
    } catch (_: Exception) {
        // Perhaps on a card that is out: ask again another time.
        true
    }
}

/** Forgets every entry with nothing left to do. */
internal suspend fun close(journal: JournalDao, transferId: Long, kind: TransferKind) {
    val finished = listOfNotNull(
        EntryState.PLANNED,
        EntryState.FAILED,
        EntryState.DONE.takeIf { kind != TransferKind.MOVE },
    )
    journal.deleteEntries(transferId, finished)
    if (journal.entries(transferId).isEmpty()) journal.deleteTransfer(transferId)
}

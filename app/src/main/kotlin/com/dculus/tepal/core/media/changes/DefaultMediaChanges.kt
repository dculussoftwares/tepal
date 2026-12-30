package com.dculus.tepal.core.media.changes

import android.content.IntentSender
import android.net.Uri
import android.webkit.MimeTypeMap
import androidx.core.net.toUri
import com.dculus.tepal.core.data.EntryState
import com.dculus.tepal.core.data.JournalDao
import com.dculus.tepal.core.data.JournalEntry
import com.dculus.tepal.core.data.JournalTransfer
import com.dculus.tepal.core.data.TransferKind
import com.dculus.tepal.core.media.AlbumKey
import com.dculus.tepal.core.media.BinOriginals
import com.dculus.tepal.core.media.CopyFormat
import com.dculus.tepal.core.media.FailureReason
import com.dculus.tepal.core.media.MediaChanges
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.media.RenameResult
import com.dculus.tepal.core.media.SaveResult
import com.dculus.tepal.core.media.TransferProgress
import com.dculus.tepal.core.media.TransferResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.OutputStream
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/** Android accepts no more in one request. */
private const val REQUEST_LIMIT = 2_000

/** Left free on the target beyond the file itself, so the phone is not filled to the last byte. */
private const val FREE_SPACE_MARGIN = 64L * 1024 * 1024

private const val PROGRESS_INTERVAL_MILLIS = 100L
private const val MAX_NAME_ATTEMPTS = 10_000

class DefaultMediaChanges internal constructor(
    private val gateway: MediaGateway,
    private val journal: JournalDao,
    private val scope: CoroutineScope,
    private val io: CoroutineDispatcher,
    private val clock: () -> Long,
    private val requestLimit: Int = REQUEST_LIMIT,
) : MediaChanges {
    private val safeWrite = SafeWrite(gateway, journal)
    private val resultChannel = Channel<TransferResult>(Channel.UNLIMITED)
    private val progress = MutableStateFlow<TransferProgress?>(null)
    private val busy = AtomicBoolean()
    private val lastId = AtomicLong()

    @Volatile
    private var job: Job? = null

    // Everything that writes waits for this, so recovery only ever sees what an earlier run of the app left.
    private val recovered = scope.async(io, CoroutineStart.LAZY) {
        attempt { Recovery(gateway, journal).run().forEach { resultChannel.trySend(it) } }
        Unit
    }

    override val transfer: StateFlow<TransferProgress?> = progress.asStateFlow()
    override val results: Flow<TransferResult> = resultChannel.receiveAsFlow()

    fun startRecovery() {
        recovered.start()
    }

    override fun skipsSystemConfirmation() = gateway.canManageMedia()

    override fun canKeepLocation() = gateway.canReadOriginal()

    override fun needsLocationAccess(isMove: Boolean) =
        (isMove || !gateway.hidesLocationCleanly()) && !gateway.canReadOriginal()

    override suspend fun binRequests(items: Collection<Uri>) =
        requests(items, { !it.isPending }) { gateway.trashRequest(it, trashed = true) }

    override suspend fun restoreRequests(items: Collection<Uri>) =
        requests(items, { !it.isPending }) { gateway.trashRequest(it, trashed = false) }

    override suspend fun favouriteRequests(items: Collection<Uri>, favourite: Boolean) =
        requests(items, { !it.isPending }) { gateway.favouriteRequest(it, favourite) }

    override suspend fun deleteForeverRequests(items: Collection<Uri>) =
        requests(items, { it.isTrashed && !it.isPending }) { gateway.deleteRequest(it) }

    override suspend fun renameRequest(item: Uri): IntentSender? = withContext(io) {
        attempt { gateway.find(item)?.takeUnless { it.isPending || it.isTrashed }?.let { gateway.writeRequest(item) } }
    }

    override suspend fun rename(item: Uri, newName: String): RenameResult = withContext(io) {
        try {
            val before = source(item)
            val taken = !before.name.equals(newName, ignoreCase = true) &&
                gateway.nameExists(before.volume, before.relativePath, newName)
            when {
                before.name == newName -> RenameResult.Renamed
                taken -> RenameResult.NameTaken
                // Not cancellable: a name Android changed must be put back.
                else -> withContext(NonCancellable) { renameOrPutBack(item, before.name, newName) }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            RenameResult.Failed(reasonFor(e, FailureReason.CouldNotWrite, gateway, item.pathSegments.first()))
        }
    }

    private fun renameOrPutBack(item: Uri, oldName: String, newName: String): RenameResult {
        gateway.rename(item, newName)
        val name = gateway.find(item)?.name
        if (name == newName) return RenameResult.Renamed
        if (name == null || name == oldName) return RenameResult.Failed(FailureReason.CouldNotWrite)
        gateway.rename(item, oldName)
        // A number was added because the name was used after all; a second extension means Android refused the name.
        val sameExtension = name.substringAfterLast('.') == newName.substringAfterLast('.')
        return if (sameExtension) RenameResult.NameTaken else RenameResult.Failed(FailureReason.CouldNotWrite)
    }

    private suspend fun requests(
        items: Collection<Uri>,
        include: (FileInfo) -> Boolean,
        build: (List<Uri>) -> IntentSender,
    ): List<IntentSender> = withContext(io) {
        val uris = items.distinct()
        // If the current state cannot be read, ask for nothing.
        val found = if (uris.isEmpty()) emptyMap() else attempt { gateway.findAll(uris) }.orEmpty()
        uris.filter { uri -> found[uri]?.let(include) == true }
            .chunked(requestLimit)
            .mapNotNull { attempt { build(it) } }
    }

    override fun copy(items: List<MediaItem>, to: AlbumKey) = start(items, to, TransferKind.COPY)

    override fun move(items: List<MediaItem>, to: AlbumKey) = start(items, to, TransferKind.MOVE)

    override fun cancelTransfer() {
        job?.cancel()
    }

    internal suspend fun awaitIdle() {
        job?.join()
    }

    private fun nextId(): Long = lastId.updateAndGet { maxOf(clock(), it + 1) }

    // ATOMIC: even a transfer cancelled before it starts must report and release the lock.
    @OptIn(DelicateCoroutinesApi::class)
    private fun start(items: List<MediaItem>, to: AlbumKey, kind: TransferKind): Boolean {
        if (!busy.compareAndSet(false, true)) return false
        val id = nextId()
        val distinct = items.distinctBy { it.uri }
        progress.value = TransferProgress(
            id, kind == TransferKind.MOVE, 0, distinct.size, 0, distinct.sumOf { it.sizeBytes },
        )
        job = scope.launch(io, CoroutineStart.ATOMIC) { run(id, distinct, to, kind) }
        return true
    }

    private suspend fun run(id: Long, items: List<MediaItem>, to: AlbumKey, kind: TransferKind) {
        val isMove = kind == TransferKind.MOVE
        val copied = mutableListOf<Uri>()
        val originals = mutableListOf<Uri>()
        val lost = mutableListOf<Uri>()
        val failures = linkedMapOf<Uri, FailureReason>()
        var cancelled = false
        try {
            recovered.await()
            val entries = try {
                journal.plan(JournalTransfer(id, kind), items.map { entry(id, it, to, it.name) })
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val reason = reasonFor(e, FailureReason.CouldNotWrite, gateway, to.volume)
                items.forEach { failures[it.uri] = reason }
                return
            }
            val meter = Meter(progress.value!!)
            items.zip(entries).forEachIndexed { index, (item, entry) ->
                currentCoroutineContext().ensureActive()
                meter.startItem(index)
                try {
                    copyOne(entry, item, to, isMove, meter::add) { created ->
                        copied += created.uri
                        if (created.entry.favouriteLost) lost += created.uri
                        // Without a journal record the original cannot be checked later, so it stays.
                        if (isMove && created.recorded) originals += item.uri
                        if (isMove && !created.recorded) failures[item.uri] = FailureReason.CouldNotWrite
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    failures[item.uri] =
                        reasonFor(e, FailureReason.CouldNotWrite, gateway, item.album.volume, to.volume)
                }
            }
        } catch (_: CancellationException) {
            cancelled = true
        } finally {
            withContext(NonCancellable) { attempt { close(journal, id, kind) } }
            progress.value = null
            busy.set(false)
            resultChannel.trySend(TransferResult(id, isMove, copied, originals, failures, cancelled, lost))
        }
    }

    private fun entry(transferId: Long, source: MediaItem, to: AlbumKey, name: String) = JournalEntry(
        transferId = transferId,
        sourceUri = source.uri.toString(),
        volume = to.volume,
        relativePath = to.relativePath.removeSuffix("/") + "/",
        name = name,
    )

    private suspend fun copyOne(
        planned: JournalEntry,
        item: MediaItem,
        to: AlbumKey,
        isMove: Boolean,
        onBytes: (Int) -> Unit,
        onPublished: (Created) -> Unit,
    ) {
        requireVolume(item.album.volume)
        val info = source(item.uri)
        requireVolume(to.volume)
        if (!isAllowedFolder(planned.relativePath, item.isVideo)) {
            throw TransferException(FailureReason.FolderNotAllowed)
        }
        if (isMove && info.volume == to.volume && info.relativePath.equals(planned.relativePath, ignoreCase = true)) {
            throw TransferException(FailureReason.AlreadyThere)
        }
        requireSpace(to.volume, maxOf(info.sizeBytes, item.sizeBytes))

        var original = gateway.canReadOriginal()
        // Checking the copy cannot find this: it would be compared with the same damaged bytes.
        val mustBeOriginal = isMove || !gateway.hidesLocationCleanly()
        if (mustBeOriginal && !original) throw TransferException(FailureReason.LocationHidden)
        val name = info.name.ifEmpty { item.name }
        val entry = planned.copy(
            name = name,
            sourceSize = info.sizeBytes,
            sourceModified = info.modifiedSeconds,
            sourceFavourite = info.isFavourite,
        )
        val file = NewFile(
            volume = entry.volume,
            relativePath = entry.relativePath,
            name = name,
            mimeType = mimeFor(name, info.mimeType, item.isVideo) {
                MimeTypeMap.getSingleton().getMimeTypeFromExtension(it)
            },
            isVideo = item.isVideo,
            takenAtMillis = info.takenAtMillis,
        )

        safeWrite.create(
            planned = entry,
            file = file,
            modifiedSeconds = info.modifiedSeconds.takeIf { it > 0 },
            emptyReason = FailureReason.NotReadable,
            fill = { output ->
                val input = try {
                    gateway.openSource(item.uri, original)
                } catch (e: Exception) {
                    if (!original || mustBeOriginal) throw ReadFailure(e)
                    original = false
                    try {
                        gateway.openSource(item.uri, original = false)
                    } catch (second: Exception) {
                        throw ReadFailure(second)
                    }
                }
                input.use { stream ->
                    consume(stream) { buffer, length ->
                        output.write(buffer, 0, length)
                        onBytes(length)
                    }
                }
            },
            // Byte for byte the same: a format Android cannot read is only a problem if it could read the source.
            acceptUndecodable = { !gateway.decodes(item.uri, item.isVideo) },
            checkSource = { written ->
                val now = source(item.uri)
                val changed = now.sizeBytes != info.sizeBytes ||
                    now.modifiedSeconds != info.modifiedSeconds ||
                    (info.sizeBytes > 0 && written.bytes != info.sizeBytes)
                if (changed) throw TransferException(FailureReason.SourceChanged)
                // The original is about to be binned: read it once more, in case it changed without saying so.
                if (isMove && hash(item.uri, original) != written) {
                    throw TransferException(FailureReason.SourceChanged)
                }
            },
            onPublished = onPublished,
        )
    }

    private fun source(uri: Uri): FileInfo {
        val info = try {
            gateway.find(uri)
        } catch (e: Exception) {
            throw ReadFailure(e)
        }
        if (info == null || info.isTrashed || info.isPending) throw TransferException(FailureReason.SourceMissing)
        return info
    }

    private suspend fun hash(uri: Uri, original: Boolean): Content = try {
        gateway.openSource(uri, original).use { consume(it) }
    } catch (e: CancellationException) {
        throw e
    } catch (e: ReadFailure) {
        throw e
    } catch (e: Exception) {
        throw ReadFailure(e)
    }

    private fun requireVolume(volume: String) {
        if (!gateway.isVolumeAvailable(volume)) throw TransferException(FailureReason.StorageRemoved)
    }

    private fun requireSpace(volume: String, bytes: Long) {
        val free = gateway.freeBytes(volume) ?: return
        if (free < bytes + FREE_SPACE_MARGIN) throw TransferException(FailureReason.NoSpace)
    }

    override suspend fun originalsToBinRequest(transferId: Long): BinOriginals = withContext(io) {
        recovered.await()
        val kept = linkedMapOf<Uri, FailureReason>()
        val verified = mutableListOf<Uri>()
        var binned = 0
        val isMove = journal.transfers().any { it.id == transferId && it.kind == TransferKind.MOVE }
        val entries = if (isMove) journal.entries(transferId) else emptyList()
        for (entry in entries.filter { it.state == EntryState.DONE }) {
            val uri = entry.sourceUri.toUri()
            val info = try {
                gateway.find(uri)
            } catch (_: Exception) {
                kept[uri] = FailureReason.NotReadable
                continue
            }
            when {
                info == null -> kept[uri] = FailureReason.SourceMissing
                info.isTrashed -> binned++
                info.sizeBytes != entry.sourceSize || info.modifiedSeconds != entry.sourceModified ->
                    kept[uri] = FailureReason.SourceChanged
                !copyStillThere(entry) -> kept[uri] = FailureReason.NotVerified
                else -> verified += uri
            }
        }
        var request: IntentSender? = null
        for (uris in verified.chunked(requestLimit)) {
            request = attempt { gateway.trashRequest(uris, true) }
            if (request != null) break
            uris.forEach { kept[it] = FailureReason.CouldNotBin }
        }
        BinOriginals(request, binned, left = verified.count { it !in kept }, kept)
    }

    private suspend fun copyStillThere(entry: JournalEntry): Boolean {
        val uri = entry.destinationUri?.toUri() ?: return false
        return attempt {
            val info = gateway.find(uri)
            when {
                info == null || info.isPending || info.isTrashed || info.sizeBytes != entry.copySize -> false
                info.modifiedSeconds == entry.copyModified -> true
                // Touched since: only the same bytes will do.
                else -> hash(uri, original = false).sha256 == entry.sha256
            }
        } == true
    }

    override suspend fun onOriginalsHandled(transferId: Long, binned: Boolean) = withContext(io) {
        recovered.await()
        // Binned or refused, the move is over: what MediaStore holds now is what the person has.
        journal.deleteEntries(transferId, listOf(EntryState.DONE))
        if (journal.entries(transferId).isEmpty()) journal.deleteTransfer(transferId)
    }

    override suspend fun saveCopy(
        source: MediaItem,
        output: CopyFormat,
        write: suspend (OutputStream) -> Unit,
    ): SaveResult = withContext(io) {
        recovered.await()
        val id = nextId()
        val volume = source.album.volume
        var saved: Uri? = null
        try {
            requireVolume(volume)
            val isVideo = output.mimeType.startsWith("video/")
            val folder = source.album.relativePath.takeIf { isAllowedFolder(it, isVideo) } ?: "Pictures/"
            requireSpace(volume, source.sizeBytes)
            val name = (1..MAX_NAME_ATTEMPTS).asSequence()
                .map { editedName(source.name, output.extension, it) }
                .first { !gateway.nameExists(volume, folder, it) }
            val entry = journal.plan(
                JournalTransfer(id, TransferKind.SAVE),
                listOf(entry(id, source, AlbumKey(volume, folder), name)),
            ).single()
            safeWrite.create(
                planned = entry,
                file = NewFile(volume, entry.relativePath, name, output.mimeType, isVideo, source.takenAtMillis),
                modifiedSeconds = null,
                emptyReason = FailureReason.CouldNotWrite,
                fill = write,
                acceptUndecodable = { false },
                checkSource = {},
                onPublished = { saved = it.uri },
            )
            SaveResult.Saved(saved!!)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            SaveResult.Failed(reasonFor(e, FailureReason.CouldNotWrite, gateway, volume))
        } finally {
            withContext(NonCancellable) { attempt { close(journal, id, TransferKind.SAVE) } }
        }
    }

    /** Publishes progress, at most ten times a second while bytes flow. */
    private inner class Meter(private var current: TransferProgress) {
        private var publishedAt = 0L

        fun startItem(index: Int) = update(current.copy(done = index))

        fun add(bytes: Int) {
            val done = current.bytesDone + bytes
            // Sizes MediaStore did not know make the total grow as we go.
            update(current.copy(bytesDone = done, bytesTotal = maxOf(current.bytesTotal, done)))
        }

        private fun update(next: TransferProgress) {
            val itemChanged = next.done != current.done
            current = next
            val now = clock()
            if (itemChanged || now - publishedAt >= PROGRESS_INTERVAL_MILLIS) {
                publishedAt = now
                progress.value = next
            }
        }
    }
}

package com.dculus.tepal.core.media

import android.content.IntentSender
import android.net.Uri
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/**
 * The only way the app changes files. See docs/ARCHITECTURE.md, "Changing files".
 *
 * The functions that return requests change nothing themselves. The screen launches each request with
 * [MediaRequestLauncher], and Android makes the change once the person agrees. Large selections are split into several
 * requests; items that no longer exist are left out, so the list can be empty.
 */
interface MediaChanges {
    /** True when Android will not ask for confirmation, so the app must. */
    fun skipsSystemConfirmation(): Boolean

    /** True when copies can keep the location stored inside a photo. */
    fun canKeepLocation(): Boolean

    /**
     * True when a transfer must wait for ACCESS_MEDIA_LOCATION; without it every item fails with
     * [FailureReason.LocationHidden]. A move always needs it, or the only copy left would have no location. A copy
     * needs it before Android 14, where hiding the location can damage the file (seen on Android 11).
     */
    fun needsLocationAccess(isMove: Boolean): Boolean

    suspend fun binRequests(items: Collection<Uri>): List<IntentSender>

    suspend fun restoreRequests(items: Collection<Uri>): List<IntentSender>

    suspend fun favouriteRequests(items: Collection<Uri>, favourite: Boolean): List<IntentSender>

    /** Items that are not in the bin are left out: nothing outside the bin is ever deleted for good. */
    suspend fun deleteForeverRequests(items: Collection<Uri>): List<IntentSender>

    /**
     * Asks for write access to one file before [rename]. Null when the file is gone. Changes nothing: launch it with
     * [MediaRequestLauncher], and call [rename] only if the person agreed.
     */
    suspend fun renameRequest(item: Uri): IntentSender?

    /**
     * Changes the file name (`DISPLAY_NAME`) and nothing else: the content, folder and dates stay. [newName] is the
     * whole name including the unchanged extension. Never replaces another file, and never accepts a different name
     * from the one asked for: if Android would add " (1)", nothing changes and the result is [RenameResult.NameTaken].
     */
    suspend fun rename(item: Uri, newName: String): RenameResult

    /** The copy or move that is running, or null. One runs at a time; it outlives the screen. */
    val transfer: StateFlow<TransferProgress?>

    /**
     * How finished transfers ended, including ones that were interrupted when the app was killed. Each result is
     * delivered once, to one collector, and waits until somebody collects.
     */
    val results: Flow<TransferResult>

    /** Starts copying. Returns false if another transfer is running. */
    fun copy(items: List<MediaItem>, to: AlbumKey): Boolean

    /**
     * Copies and verifies. The originals are untouched when this finishes: launch
     * [originalsToBinRequest] to complete the move. Never pass [TransferResult.originalsToBin] to [binRequests],
     * which checks nothing about the copies.
     */
    fun move(items: List<MediaItem>, to: AlbumKey): Boolean

    fun cancelTransfer()

    /**
     * The last step of a move. Checks again, right now, that every verified copy still exists and that every original
     * is unchanged since it was copied. Only originals that pass are asked for, as many as Android takes at once: call this
     * again after each answer, until there is no request.
     */
    suspend fun originalsToBinRequest(transferId: Long): BinOriginals

    /** Tell the journal how the last step of a move ended, once the person answered Android's request. */
    suspend fun onOriginalsHandled(transferId: Long, binned: Boolean)

    /**
     * Saves new content beside [source] without touching it. [write] receives the output stream and may throw; nothing
     * is left behind if it does.
     */
    suspend fun saveCopy(source: MediaItem, output: CopyFormat, write: suspend (java.io.OutputStream) -> Unit): SaveResult
}

data class CopyFormat(val mimeType: String, val extension: String)

sealed interface SaveResult {
    data class Saved(val uri: Uri) : SaveResult

    data class Failed(val reason: FailureReason) : SaveResult
}

sealed interface RenameResult {
    data object Renamed : RenameResult

    data object NameTaken : RenameResult

    data class Failed(val reason: FailureReason) : RenameResult
}

data class TransferProgress(
    val id: Long,
    val isMove: Boolean,
    val done: Int,
    val total: Int,
    val bytesDone: Long,
    val bytesTotal: Long,
)

data class TransferResult(
    val id: Long,
    val isMove: Boolean,
    val copied: List<Uri>,
    /** Originals of a move whose copies were verified. Empty for a copy. */
    val originalsToBin: List<Uri>,
    val failures: Map<Uri, FailureReason>,
    val cancelled: Boolean,
    /** Copies of favourites that Android did not let us mark. Offer [MediaChanges.favouriteRequests] for them. */
    val favouritesNotKept: List<Uri> = emptyList(),
)

/**
 * Where the last step of a move stands, as MediaStore tells it.
 *
 * There is only ever one [request], because making a second one cancels the first.
 */
data class BinOriginals(
    /** Null when there is nothing left to ask. */
    val request: IntentSender?,
    /** Originals already in the bin. */
    val binned: Int,
    /** Originals that may go to the bin and are not there yet, including the ones in [request]. */
    val left: Int,
    /** Originals that must stay where they are, and why. */
    val kept: Map<Uri, FailureReason>,
)

enum class FailureReason {
    NoSpace,
    StorageRemoved,
    SourceMissing,
    SourceChanged,
    NotReadable,
    CouldNotWrite,
    NotVerified,

    /** Android hides where this was taken, so the file cannot be copied faithfully. */
    LocationHidden,

    /** The copy is fine, but Android could not be asked to bin the original. */
    CouldNotBin,

    /** Android does not let apps create this kind of file in that folder. */
    FolderNotAllowed,

    /** A move into the folder the item is already in. */
    AlreadyThere,

    /** The app was stopped before this item was finished. */
    Interrupted,
}

package com.dculus.tepal.core.media.changes

import android.content.IntentSender
import android.net.Uri
import java.io.InputStream
import java.io.OutputStream

/**
 * Everything the file operations need from Android: MediaStore, streams and storage facts. Kept small and free of
 * decisions, so tests can make any single step fail.
 */
interface MediaGateway {
    fun canManageMedia(): Boolean

    /** True when the location stored inside photos may be read. */
    fun canReadOriginal(): Boolean

    fun isVolumeAvailable(volume: String): Boolean

    /** Null when unknown. */
    fun freeBytes(volume: String): Long?

    /** Also finds pending and binned items. Null when the item is gone. Throws when it cannot be read. */
    fun find(uri: Uri): FileInfo?

    /** As [find] for many items. Items that are gone or cannot be read are left out. */
    fun findAll(uris: Collection<Uri>): Map<Uri, FileInfo>

    /** Unfinished files that Tepal created in this folder. */
    fun findOwnPending(volume: String, relativePath: String): List<FileInfo>

    fun nameExists(volume: String, relativePath: String, name: String): Boolean

    fun insertPending(file: NewFile): Uri

    /** With [original], the bytes keep the location; that throws if Android will not give them. */
    fun openSource(uri: Uri, original: Boolean): InputStream

    fun openDestination(uri: Uri): DurableOutput

    /**
     * False when a file read without its location may be damaged. Android 11 blanks one byte too many, which can
     * destroy the marker after the EXIF block. Android 14 was checked and is right; 12 and 13 were not checked.
     */
    fun hidesLocationCleanly(): Boolean

    /** True when Android can decode the whole image, or finds a video. */
    fun decodes(uri: Uri, isVideo: Boolean): Boolean

    /** Best effort. */
    fun setModified(uri: Uri, seconds: Long)

    fun publish(uri: Uri)

    /** Android may choose another name than [name]; look afterwards. */
    fun rename(uri: Uri, name: String)

    /** Best effort: Android may refuse without asking the person. */
    fun setFavourite(uri: Uri)

    /**
     * The only direct delete in the app. It must remove the item only if it is still pending and was created by Tepal;
     * it may throw when there is no such item.
     */
    fun deleteOwnPending(uri: Uri)

    fun trashRequest(uris: List<Uri>, trashed: Boolean): IntentSender

    fun favouriteRequest(uris: List<Uri>, favourite: Boolean): IntentSender

    fun deleteRequest(uris: List<Uri>): IntentSender

    fun writeRequest(uri: Uri): IntentSender
}

abstract class DurableOutput : OutputStream() {
    /** Returns once the bytes are on the storage device. */
    abstract fun sync()
}

data class FileInfo(
    val uri: Uri,
    val name: String,
    val volume: String,
    val relativePath: String,
    val mimeType: String,
    val sizeBytes: Long,
    val modifiedSeconds: Long,
    val takenAtMillis: Long?,
    val isPending: Boolean,
    val isTrashed: Boolean,
    val isFavourite: Boolean,
)

data class NewFile(
    val volume: String,
    val relativePath: String,
    val name: String,
    val mimeType: String,
    val isVideo: Boolean,
    val takenAtMillis: Long?,
)

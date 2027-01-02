package com.dculus.tepal.feature.recap

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.dculus.tepal.core.media.AlbumKey
import com.dculus.tepal.core.media.CopyFormat
import com.dculus.tepal.core.media.MediaChanges
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.media.SaveResult
import java.io.File
import java.io.IOException
import java.io.OutputStream
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

private const val QUALITY = 95
private const val MIME = "image/jpeg"
private const val FOLDER = "Pictures/Tepal/"

/** More than a card takes, so that saving to a nearly full phone is refused before it starts. */
private const val ROOM_NEEDED = 2L * 1024 * 1024

private fun shareFolder(cache: File) = File(File(cache, "share"), "recap")

/** Call when the app starts: a shared card is not kept. Only our own files in the cache are removed. */
fun clearRecapShares(cache: File) {
    shareFolder(cache).listFiles()?.forEach { it.delete() }
}

/** Puts a card's picture where it is wanted. A new picture made here carries no location or camera details. */
internal class CardExport(
    private val cache: File,
    private val changes: MediaChanges,
    private val io: CoroutineDispatcher,
) {
    /** A new photo in Pictures/Tepal, written and checked the same way as every copy. */
    suspend fun save(picture: Bitmap, period: Period, nowMillis: Long): SaveResult {
        val name = "${fileName(period)}.jpg"
        // Nothing is copied: this only says where the new file goes and what it is called.
        val place = MediaItem(
            id = 0,
            uri = Uri.EMPTY,
            isVideo = false,
            name = name,
            mimeType = MIME,
            album = AlbumKey(MediaStore.VOLUME_EXTERNAL_PRIMARY, FOLDER),
            albumName = "Tepal",
            takenAtMillis = nowMillis,
            modifiedAtSeconds = nowMillis / 1000,
            sizeBytes = ROOM_NEEDED,
            width = picture.width,
            height = picture.height,
            durationMillis = 0,
            isFavourite = false,
        )
        return changes.saveCopy(place, CopyFormat(MIME, "jpg")) { write(picture, it) }
    }

    /** The card as a file for another app to read. Older ones are removed first. */
    suspend fun shareFile(picture: Bitmap, period: Period): File = withContext(io) {
        clearRecapShares(cache)
        val folder = shareFolder(cache)
        if (!folder.isDirectory && !folder.mkdirs()) throw IOException("No folder to share from")
        val file = File(folder, "${fileName(period)}.jpg")
        try {
            file.outputStream().use { write(picture, it) }
        } catch (e: Exception) {
            file.delete()
            throw e
        }
        file
    }

    private fun write(picture: Bitmap, output: OutputStream) {
        if (!picture.compress(Bitmap.CompressFormat.JPEG, QUALITY, output)) throw IOException("Could not write")
    }

    private fun fileName(period: Period): String =
        CARD_NAME + period.year + period.month?.let { "_%02d".format(java.util.Locale.ROOT, it) }.orEmpty()
}

/** A chooser that may read this one file and nothing else. */
internal fun shareCardIntent(context: Context, file: File): Intent {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.share", file)
    val send = Intent(Intent.ACTION_SEND).setType(MIME).putExtra(Intent.EXTRA_STREAM, uri)
    // The clip is what carries the read permission through the chooser.
    send.clipData = ClipData.newRawUri(null, uri)
    send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    return Intent.createChooser(send, null)
}

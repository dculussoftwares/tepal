package com.dculus.tepal.feature.viewer

import android.app.PendingIntent
import android.content.Intent
import android.content.IntentSender
import android.net.Uri
import com.dculus.tepal.core.media.Album
import com.dculus.tepal.core.media.AlbumKey
import com.dculus.tepal.core.media.BinOriginals
import com.dculus.tepal.core.media.CopyFormat
import com.dculus.tepal.core.media.MediaChanges
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.media.MediaRepository
import com.dculus.tepal.core.media.MediaState
import com.dculus.tepal.core.media.PhotoAccess
import com.dculus.tepal.core.media.RenameResult
import com.dculus.tepal.core.media.SaveResult
import com.dculus.tepal.core.media.TransferProgress
import com.dculus.tepal.core.media.TransferResult
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import org.robolectric.RuntimeEnvironment

val camera = AlbumKey("external_primary", "DCIM/Camera/")

fun item(
    id: Long,
    name: String = "IMG_$id.jpg",
    album: AlbumKey = camera,
    video: Boolean = false,
    favourite: Boolean = false,
    mimeType: String = if (video) "video/mp4" else "image/jpeg",
) = MediaItem(
    id = id,
    uri = Uri.parse("content://media/external/file/$id"),
    isVideo = video,
    name = name,
    mimeType = mimeType,
    album = album,
    albumName = "Camera",
    takenAtMillis = 1_798_463_439_000,
    modifiedAtSeconds = 1,
    sizeBytes = 5_750_000,
    width = 3456,
    height = 4608,
    durationMillis = if (video) 23_000 else 0,
    isFavourite = favourite,
)

class FakeRepository(vararg items: MediaItem) : MediaRepository {
    override val access = MutableStateFlow(PhotoAccess.All)
    override val library = MutableStateFlow<MediaState>(MediaState.Ready(items.toList()))
    override val bin = MutableStateFlow<MediaState>(MediaState.Ready(emptyList()))
    override val albums = emptyFlow<List<Album>>()

    var refreshes = 0

    override fun onAccessMayHaveChanged() = Unit

    override fun refresh() {
        refreshes++
    }

    val items get() = (library.value as MediaState.Ready).items

    fun set(vararg items: MediaItem) {
        library.value = MediaState.Ready(items.toList())
    }

    fun remove(vararg ids: Long) {
        library.value = MediaState.Ready(items.filter { it.id !in ids })
    }
}

private fun sender(): IntentSender =
    PendingIntent.getActivity(RuntimeEnvironment.getApplication(), 0, Intent(), PendingIntent.FLAG_IMMUTABLE)
        .intentSender

class FakeChanges(var skipsConfirmation: Boolean = false) : MediaChanges {
    var locationNeeded = false

    /** Every request made, as "operation id". */
    val asked = mutableListOf<String>()
    var renameResult: RenameResult = RenameResult.Renamed
    var renamedTo: String? = null
    var saveFailure: SaveResult.Failed? = null
    val saved = ByteArrayOutputStream()

    private fun request(what: String, items: Collection<Uri>): List<IntentSender> {
        asked += "$what ${items.joinToString { it.lastPathSegment.orEmpty() }}"
        return listOf(sender())
    }

    override fun skipsSystemConfirmation() = skipsConfirmation

    override fun canKeepLocation() = true
    override fun needsLocationAccess(isMove: Boolean) = locationNeeded

    override suspend fun binRequests(items: Collection<Uri>) = request("bin", items)

    override suspend fun restoreRequests(items: Collection<Uri>) = request("restore", items)

    override suspend fun favouriteRequests(items: Collection<Uri>, favourite: Boolean) =
        request(if (favourite) "star" else "unstar", items)

    override suspend fun deleteForeverRequests(items: Collection<Uri>): List<IntentSender> =
        error("The viewer never deletes for good")

    override suspend fun renameRequest(item: Uri) = request("write", listOf(item)).single()

    override suspend fun rename(item: Uri, newName: String): RenameResult {
        renamedTo = newName
        return renameResult
    }

    override val transfer = MutableStateFlow<TransferProgress?>(null)
    override val results = emptyFlow<TransferResult>()

    override fun copy(items: List<MediaItem>, to: AlbumKey) = false

    override fun move(items: List<MediaItem>, to: AlbumKey) = false

    override fun cancelTransfer() = Unit

    override suspend fun originalsToBinRequest(transferId: Long): BinOriginals = error("The viewer never moves files")

    override suspend fun onOriginalsHandled(transferId: Long, binned: Boolean) = Unit

    override suspend fun saveCopy(
        source: MediaItem,
        output: CopyFormat,
        write: suspend (OutputStream) -> Unit,
    ): SaveResult {
        asked += "save ${source.id} as ${output.mimeType} ${output.extension}"
        saveFailure?.let { return it }
        write(saved)
        return SaveResult.Saved(Uri.parse("content://media/external/file/999"))
    }
}

object NoDetails : DetailsReader {
    override suspend fun read(item: MediaItem) = MediaDetails()
}

class FakeLocationRemover : LocationRemover {
    override fun supports(mimeType: String) = mimeType == "image/jpeg"

    override suspend fun writeWithoutLocation(item: MediaItem, out: OutputStream) = out.write(1)
}

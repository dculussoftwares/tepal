package com.dculus.tepal.core.ui.selection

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
import com.dculus.tepal.core.media.item
import java.io.OutputStream
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import org.robolectric.RuntimeEnvironment

fun items(ids: LongRange): List<MediaItem> = ids.map { item(it) }

/** A library and a bin that the test moves items between, as MediaStore would after a request. */
class FakeMedia(items: List<MediaItem> = emptyList(), binned: List<MediaItem> = emptyList()) : MediaRepository {
    override val access = MutableStateFlow(PhotoAccess.All)
    override val library = MutableStateFlow<MediaState>(MediaState.Ready(items))
    override val bin = MutableStateFlow<MediaState>(MediaState.Ready(binned))
    override val albums = emptyFlow<List<Album>>()

    override fun onAccessMayHaveChanged() = Unit

    override fun refresh() = Unit

    val items get() = (library.value as MediaState.Ready).items
    val binned get() = (bin.value as MediaState.Ready).items

    fun binIds() = binned.map { it.id }.toSet()

    fun libraryIds() = items.map { it.id }.toSet()

    fun toBin(ids: Collection<Long>) {
        val moving = items.filter { it.id in ids }
        library.value = MediaState.Ready(items - moving.toSet())
        bin.value = MediaState.Ready(binned + moving)
    }

    fun fromBin(ids: Collection<Long>) {
        val moving = binned.filter { it.id in ids }
        bin.value = MediaState.Ready(binned - moving.toSet())
        library.value = MediaState.Ready(items + moving)
    }

    fun gone(vararg ids: Long) {
        library.value = MediaState.Ready(items.filter { it.id !in ids })
        bin.value = MediaState.Ready(binned.filter { it.id !in ids })
    }
}

val Uri.id: Long get() = lastPathSegment!!.toLong()

private fun sender(): IntentSender =
    PendingIntent.getActivity(RuntimeEnvironment.getApplication(), 0, Intent(), PendingIntent.FLAG_IMMUTABLE)
        .intentSender

class Asked(val what: String, val ids: List<Long>)

class FakeFileChanges(var skipsConfirmation: Boolean = false) : MediaChanges {
    val asked = mutableListOf<Asked>()

    /** MediaStore leaves these out: they no longer exist. */
    val vanished = mutableSetOf<Long>()
    var broken = false

    private fun request(what: String, uris: Collection<Uri>): List<IntentSender> {
        check(!broken) { "MediaStore is gone" }
        val left = uris.map { it.id }.filter { it !in vanished }
        if (left.isEmpty()) return emptyList()
        asked += Asked(what, left)
        return left.chunked(2_000).map { sender() }
    }

    override fun skipsSystemConfirmation() = skipsConfirmation

    override fun canKeepLocation() = true

    override fun needsLocationAccess(isMove: Boolean) = false

    override suspend fun binRequests(items: Collection<Uri>) = request("bin", items)

    override suspend fun restoreRequests(items: Collection<Uri>) = request("restore", items)

    override suspend fun favouriteRequests(items: Collection<Uri>, favourite: Boolean) =
        request(if (favourite) "star" else "unstar", items)

    override suspend fun deleteForeverRequests(items: Collection<Uri>) = request("delete", items)

    override suspend fun renameRequest(item: Uri): IntentSender? = error("not used")

    override suspend fun rename(item: Uri, newName: String): RenameResult = error("not used")

    override val transfer = MutableStateFlow<TransferProgress?>(null)
    override val results = emptyFlow<TransferResult>()

    override fun copy(items: List<MediaItem>, to: AlbumKey) = error("not used")

    override fun move(items: List<MediaItem>, to: AlbumKey) = error("not used")

    override fun cancelTransfer() = Unit

    override suspend fun originalsToBinRequest(transferId: Long): BinOriginals = error("not used")

    override suspend fun onOriginalsHandled(transferId: Long, binned: Boolean) = Unit

    override suspend fun saveCopy(
        source: MediaItem,
        output: CopyFormat,
        write: suspend (OutputStream) -> Unit,
    ): SaveResult = error("not used")
}

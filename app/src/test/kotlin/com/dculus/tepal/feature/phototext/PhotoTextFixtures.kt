package com.dculus.tepal.feature.phototext

import android.app.Activity
import android.net.Uri
import com.dculus.tepal.core.media.Album
import com.dculus.tepal.core.media.AlbumKey
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.media.MediaRepository
import com.dculus.tepal.core.media.MediaState
import com.dculus.tepal.core.media.PhotoAccess
import com.dculus.tepal.core.models.ModelPack
import com.dculus.tepal.core.models.PackState
import com.dculus.tepal.core.text.PhotoText
import com.dculus.tepal.core.text.Quad
import com.dculus.tepal.core.text.Spot
import com.dculus.tepal.core.text.TextInPhotos
import com.dculus.tepal.core.text.TextLine
import com.dculus.tepal.core.text.TextResult
import java.nio.ByteBuffer
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow

fun photo(id: Long = 1, isVideo: Boolean = false) = MediaItem(
    id = id,
    uri = Uri.parse("content://media/external/images/media/$id"),
    isVideo = isVideo,
    name = "IMG.jpg",
    mimeType = "image/jpeg",
    album = AlbumKey("external_primary", "DCIM/Camera/"),
    albumName = "Camera",
    takenAtMillis = 1_700_000_000_000,
    modifiedAtSeconds = 1_700_000_000,
    sizeBytes = 1000,
    width = 300,
    height = 400,
    durationMillis = 0,
    isFavourite = false,
)

/** One line on row [row] of ten, from [left] to [right], in fractions of the photo. */
fun line(text: String, row: Int, left: Float = 0.1f, right: Float = 0.9f): TextLine {
    val top = row / 10f
    val bottom = top + 0.05f
    return TextLine(text, Quad(Spot(left, top), Spot(right, top), Spot(right, bottom), Spot(left, bottom)), 0.95f)
}

val bill = PhotoText(
    listOf(
        listOf(line("Tea House", 0)),
        listOf(line("Ph: 98400 12345", 1)),
        listOf(line("Total", 2, 0.1f, 0.4f), line("₹240.00", 2, 0.6f, 0.9f)),
    ),
)

class FakeLibrary(vararg items: MediaItem) : MediaRepository {
    override val access = MutableStateFlow(PhotoAccess.All)
    override val library = MutableStateFlow<MediaState>(MediaState.Ready(items.toList()))
    override val bin = MutableStateFlow<MediaState>(MediaState.Ready(emptyList()))
    override val albums: Flow<List<Album>> = emptyFlow()
    var refreshes = 0
    override fun onAccessMayHaveChanged() = Unit
    override fun refresh() {
        refreshes++
    }
}

class FakeModels(start: PackState = PackState.Ready) : ModelPack {
    override val state = MutableStateFlow(start)
    var gets = 0
    var confirms = 0
    override fun check() = Unit
    override fun get() {
        gets++
        state.value = PackState.Getting(0, 0)
    }
    override fun confirm(activity: Activity) {
        confirms++
    }
    override fun open(file: String): ByteBuffer? = ByteBuffer.wrap("a\n".toByteArray())
    override suspend fun bytes() = 0L
    override suspend fun remove() = true
}

class FakeText(override val models: FakeModels = FakeModels()) : TextInPhotos {
    var result = CompletableDeferred<TextResult>()
    var reads = 0
    override suspend fun read(item: MediaItem): TextResult {
        reads++
        return result.await()
    }
}

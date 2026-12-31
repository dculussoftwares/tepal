package com.dculus.tepal.core.ui

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.os.CancellationSignal
import android.util.Size
import coil3.ImageLoader
import coil3.asImage
import coil3.decode.DataSource
import coil3.fetch.FetchResult
import coil3.fetch.Fetcher
import coil3.fetch.ImageFetchResult
import coil3.key.Keyer
import coil3.request.ImageRequest
import coil3.request.Options
import com.dculus.tepal.core.media.MediaItem
import coil3.size.pxOrElse
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asExecutor
import kotlinx.coroutines.suspendCancellableCoroutine

/** What Coil is asked to show: Android's own thumbnail of a photo or video. */
data class Thumbnail(val uri: Uri, val modifiedAtSeconds: Long)

/** For pictures drawn at a fixed size, whatever space they get. */
fun thumbnailRequest(context: Context, item: MediaItem, sizePx: Int): ImageRequest =
    ImageRequest.Builder(context).data(Thumbnail(item.uri, item.modifiedAtSeconds)).size(sizePx).build()

/** Rounds thumbnail requests up to shared pixel buckets so nearby column counts reuse cached bitmaps. */
internal fun thumbnailBucket(px: Int): Int = when {
    px <= 192 -> 192
    px <= 256 -> 256
    px <= 384 -> 384
    px <= 512 -> 512
    px <= 768 -> 768
    else -> px
}

/** The size is part of the key: a small tile's bitmap must not be stretched over a large one. */
class ThumbnailKeyer : Keyer<Thumbnail> {
    override fun key(data: Thumbnail, options: Options): String {
        val width = options.size.width.pxOrElse { ThumbnailFetcher.FALLBACK_PX }
        val height = options.size.height.pxOrElse { ThumbnailFetcher.FALLBACK_PX }
        return "thumbnail:${data.uri}:${data.modifiedAtSeconds}:${thumbnailBucket(width)}x${thumbnailBucket(height)}"
    }
}

class ThumbnailFetcher(
    private val data: Thumbnail,
    private val options: Options,
    private val resolver: ContentResolver,
) : Fetcher {
    override suspend fun fetch(): FetchResult {
        val size = Size(
            thumbnailBucket(options.size.width.pxOrElse { FALLBACK_PX }),
            thumbnailBucket(options.size.height.pxOrElse { FALLBACK_PX }),
        )
        val signal = CancellationSignal()
        val bitmap = suspendCancellableCoroutine { continuation ->
            continuation.invokeOnCancellation { signal.cancel() }
            loading.execute {
                // A tile that scrolled away while queued costs nothing.
                if (!continuation.isActive) return@execute
                try {
                    continuation.resume(resolver.loadThumbnail(data.uri, size, signal))
                } catch (e: Exception) {
                    continuation.resumeWithException(e)
                }
            }
        }
        return ImageFetchResult(image = bitmap.asImage(), isSampled = true, dataSource = DataSource.DISK)
    }

    class Factory(private val resolver: ContentResolver) : Fetcher.Factory<Thumbnail> {
        override fun create(data: Thumbnail, options: Options, imageLoader: ImageLoader): Fetcher =
            ThumbnailFetcher(data, options, resolver)
    }

    internal companion object {
        const val FALLBACK_PX = 320

        /** Few at a time: a fling must not leave dozens of decodes running behind it. */
        val loading = Dispatchers.IO.limitedParallelism(4).asExecutor()
    }
}

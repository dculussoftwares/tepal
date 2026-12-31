package com.dculus.tepal.core.ui

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.graphics.Rect
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import coil3.ImageLoader
import coil3.asImage
import coil3.compose.AsyncImage
import coil3.decode.DataSource
import coil3.fetch.FetchResult
import coil3.fetch.Fetcher
import coil3.fetch.ImageFetchResult
import coil3.key.Keyer
import coil3.request.Options
import coil3.size.pxOrElse
import com.dculus.tepal.core.faces.FaceCrop
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** A round picture of one face, cut from its photo. The caller gives the size and says who it is. */
@Composable
fun FaceImage(face: FaceCrop, modifier: Modifier = Modifier) {
    // A new date or favourite mark on the photo is no reason to cut the face out again.
    val model = remember(face.item.uri, face.item.modifiedAtSeconds, face.left, face.top, face.right, face.bottom) { face }
    Box(modifier.clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHigh)) {
        // The plain circle stays while loading, and when the photo is gone.
        AsyncImage(
            model = model,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

class FaceKeyer : Keyer<FaceCrop> {
    override fun key(data: FaceCrop, options: Options): String = with(data) {
        "face:${item.uri}:${item.modifiedAtSeconds}:$left,$top,$right,$bottom:${facePx(options)}"
    }
}

private fun facePx(options: Options): Int = thumbnailBucket(
    max(
        options.size.width.pxOrElse { ThumbnailFetcher.FALLBACK_PX },
        options.size.height.pxOrElse { ThumbnailFetcher.FALLBACK_PX },
    ),
)

/** Cuts the face out of the photo. Held in memory only: a file with someone's face must not lie around. */
class FaceFetcher(
    private val data: FaceCrop,
    private val options: Options,
    private val resolver: ContentResolver,
) : Fetcher {
    override suspend fun fetch(): FetchResult {
        val bitmap = withContext(loading) { cut(facePx(options)) }
        return ImageFetchResult(image = bitmap.asImage(), isSampled = true, dataSource = DataSource.DISK)
    }

    private fun cut(px: Int): Bitmap =
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, data.item.uri)) { decoder, info, _ ->
            val face = max((data.right - data.left) * info.size.width, (data.bottom - data.top) * info.size.height)
            // The photo is only made smaller, never larger, so that the face comes out at the size it is drawn.
            val scale = min(1f, px / max(face, 1f))
            val width = max(1, (info.size.width * scale).roundToInt())
            val height = max(1, (info.size.height * scale).roundToInt())
            decoder.setTargetSize(width, height)
            val left = (data.left * width).roundToInt().coerceIn(0, width - 1)
            val top = (data.top * height).roundToInt().coerceIn(0, height - 1)
            decoder.crop = Rect(
                left,
                top,
                (data.right * width).roundToInt().coerceIn(left + 1, width),
                (data.bottom * height).roundToInt().coerceIn(top + 1, height),
            )
        }

    class Factory(private val resolver: ContentResolver) : Fetcher.Factory<FaceCrop> {
        override fun create(data: FaceCrop, options: Options, imageLoader: ImageLoader): Fetcher =
            FaceFetcher(data, options, resolver)
    }

    private companion object {
        /** Each one opens a whole photo, so only a few at a time. */
        val loading = Dispatchers.IO.limitedParallelism(3)
    }
}

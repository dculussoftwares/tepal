package com.dculus.tepal.feature.recap

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ColorSpace
import android.graphics.ImageDecoder
import android.util.Log
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.toBitmap
import com.dculus.tepal.core.faces.FaceCrop
import com.dculus.tepal.core.media.MediaItem
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Loads what goes into a card's picture spaces, sharp enough for the saved picture. */
internal fun interface CardPictures {
    /** Null when the photo is gone or cannot be read. */
    suspend fun load(picture: Picture): Bitmap?
}

internal class AndroidCardPictures @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : CardPictures {
    override suspend fun load(picture: Picture): Bitmap? = try {
        val scale = PICTURE_WIDTH / CARD_WIDTH
        val width = (picture.width * scale).roundToInt()
        val height = (picture.height * scale).roundToInt()
        when (val source = picture.source) {
            is Source.Photo -> photo(source.item, width, height)
            is Source.Face -> face(source.crop, max(width, height))
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w("Recap", "Could not load a picture: ${e.javaClass.simpleName}")
        null
    }

    private suspend fun photo(item: MediaItem, width: Int, height: Int): Bitmap = withContext(loading) {
        val source = ImageDecoder.createSource(context.contentResolver, item.uri)
        ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            // Just large enough to cover the space, never larger than the file.
            val scale = min(1f, max(width.toFloat() / info.size.width, height.toFloat() / info.size.height))
            decoder.setTargetSize(
                max(1, (info.size.width * scale).roundToInt()),
                max(1, (info.size.height * scale).roundToInt()),
            )
            // Drawn onto a picture in memory, which a bitmap of the graphics chip cannot be.
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            decoder.setTargetColorSpace(ColorSpace.get(ColorSpace.Named.SRGB))
        }
    }

    private suspend fun face(crop: FaceCrop, size: Int): Bitmap? {
        val request = ImageRequest.Builder(context).data(crop).size(size).build()
        val result = SingletonImageLoader.get(context).execute(request) as? SuccessResult ?: return null
        val bitmap = result.image.toBitmap()
        return if (bitmap.config == Bitmap.Config.HARDWARE) bitmap.copy(Bitmap.Config.ARGB_8888, false) else bitmap
    }

    private companion object {
        val loading = Dispatchers.IO.limitedParallelism(3)
    }
}

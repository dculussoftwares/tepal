package com.dculus.tepal.core.clearer

import android.graphics.Bitmap
import android.graphics.Rect
import android.net.Uri
import com.dculus.tepal.core.media.MediaItem

/**
 * Photos with more pixels than this already fill a phone's screen and gain nothing there: measured, the gain is large
 * when the photo is smaller than what it is shown on, and gone when it is not. 1920 x 1080 still fits.
 */
const val LARGE_PHOTO = 2_100_000L

/** A photo on screen: upright, in its own colours. */
class ClearerPhoto internal constructor(
    /** The whole photo, or one sized for the screen when [isLarge]. */
    val picture: Bitmap,
    val width: Int,
    val height: Int,
    /** True when Android hides where it was taken, so that the copy cannot say it. */
    val losesPlace: Boolean,
) {
    val isLarge: Boolean get() = width.toLong() * height > LARGE_PHOTO

    /** Found once, the first time they are needed. */
    internal var faces: Faces? = null
}

/** Null [areas]: they could not be looked for. */
internal class Faces(val areas: List<FaceArea>?)

sealed interface OpenedPhoto {
    data class Ready(val photo: ClearerPhoto) : OpenedPhoto

    data class Refused(val why: Why) : OpenedPhoto

    /** [Kind]: animated, raw or another kind nobody can save faithfully. [SeeThrough]: parts of it are transparent. */
    enum class Why { Gone, Unreadable, Kind, SeeThrough, NoMemory }
}

/** The same small part of a photo, as it is and made clearer, and how long the whole photo may take. */
class ClearerPreview(val area: Rect, val before: Bitmap, val after: Bitmap, val wholeMillis: Long)

/** [leftMillis] is null until it can be told. [isResting]: waiting for the phone to cool down. */
data class ClearerProgress(val part: Float, val leftMillis: Long?, val isResting: Boolean)

enum class ClearerError { NoSpace, NoMemory, Gone, Changed, Unreadable, Failed }

sealed interface ClearerResult {
    data class Saved(val uri: Uri) : ClearerResult

    data class Failed(val error: ClearerError) : ClearerResult
}

/**
 * Makes small photos twice as wide and high, and sharper, on the phone itself. One at a time: a second call waits for
 * the first to end. Nothing is kept or counted, and the original is only read.
 */
interface Clearer {
    /** [screenPixels]: how large a photo that is too large for this may be shown. */
    suspend fun open(item: MediaItem, screenPixels: Long): OpenedPhoto

    /** The part of [photo] around [x], [y] (0 to 1), with the shape [aspect] (width by height). Null when it fails. */
    suspend fun preview(photo: ClearerPhoto, x: Float, y: Float, aspect: Float): ClearerPreview?

    /** Cancelling leaves nothing behind. */
    suspend fun saveCopy(item: MediaItem, photo: ClearerPhoto, onProgress: (ClearerProgress) -> Unit): ClearerResult
}

package com.dculus.tepal.core.text

import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.models.ModelPack

/**
 * One line of text in a photo. [place] is in fractions of the upright photo's width and height, so that it fits the
 * photo at any size. [confidence] is from 0 to 1.
 */
data class TextLine(val text: String, val place: Quad, val confidence: Float)

/** What was read. [rows] are in reading order; a row is what stands beside each other, such as an item and its price. */
data class PhotoText(val rows: List<List<TextLine>>) {
    val lines: List<TextLine> get() = rows.flatten()

    override fun toString() = "PhotoText(${lines.size} lines)"
}

sealed interface TextResult {
    data class Read(val text: PhotoText) : TextResult

    /** The photo is gone, damaged or of a kind Android cannot open. */
    data object Unreadable : TextResult

    data object NoMemory : TextResult

    /** The model files are not on the phone. */
    data object NoModel : TextResult
}

/**
 * Reads the text of one photo when somebody asks for it. Nothing is read by itself, and what was read is neither kept
 * nor logged nor sent.
 */
interface TextInPhotos {
    /** The model files. Ask the person before [ModelPack.get]. */
    val models: ModelPack

    /** Takes some seconds. One photo at a time: a second call waits. Cancelling ends it between two lines. */
    suspend fun read(item: MediaItem): TextResult
}

/** What Google Play downloads, for asking beforehand. The sizes of the files in `textmodel`. */
const val TEXT_MODELS_BYTES = 9_744_601L

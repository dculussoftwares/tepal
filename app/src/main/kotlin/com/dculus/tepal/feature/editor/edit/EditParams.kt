package com.dculus.tepal.feature.editor.edit

import android.graphics.ColorMatrix
import kotlin.math.abs
import kotlin.math.min

/** Everything the person has chosen. Small on purpose: it is what survives rotation and the app being killed. */
data class EditParams(
    /** Quarter turns clockwise, 0..3. */
    val turns: Int = 0,
    val crop: CropRect = CropRect.Full,
    val shape: CropShape = CropShape.Original,
    val shapeTurned: Boolean = false,
    val adjustments: Adjustments = Adjustments.None,
    val filter: Filter = Filter.None,
    /** 0..100. Means nothing while the filter is None. */
    val strength: Int = Filter.MAX_STRENGTH,
    val texts: List<TextItem> = emptyList(),
) {
    /** True when saving would give a different picture. Picking a shape alone changes nothing. */
    val changesPicture: Boolean get() = turns != 0 || !crop.isFull || changesColours || texts.isNotEmpty()

    private val changesColours: Boolean get() = !adjustments.isNone || filter.colorMatrix(strength) != null

    /**
     * The one colour matrix the preview, the filter tiles and the saved file all use: Adjust first, then the filter
     * on its result. Text is drawn afterwards and keeps its own colour. Null when nothing changes.
     */
    fun colorMatrix(): FloatArray? {
        val adjusted = adjustments.colorMatrix()
        val look = filter.colorMatrix(strength) ?: return adjusted
        if (adjusted == null) return look
        return ColorMatrix(adjusted).apply { postConcat(ColorMatrix(look)) }.array
    }

    fun rotatedAnticlockwise() = copy(
        turns = Math.floorMod(turns - 1, 4),
        crop = crop.rotatedAnticlockwise(),
        // The frame turns with the picture, so 4:3 becomes 3:4.
        shapeTurned = if (shape.canTurn && shape.ratioWidth > 0) !shapeTurned else false,
    )

    /** [imageWidth] and [imageHeight] are of the picture before the person's rotation. */
    fun withShape(picked: CropShape, imageWidth: Int, imageHeight: Int): EditParams {
        // Picking the same ratio again turns it on its side.
        val turned = picked == shape && picked.canTurn && picked.ratioWidth > 0 && !shapeTurned
        val (width, height) = Orientation(turns = turns).size(imageWidth, imageHeight)
        val frame = if (picked == CropShape.Free) crop else CropMath.largest(picked.lockedRatio(turned, width, height))
        return copy(shape = picked, shapeTurned = turned, crop = frame)
    }

    /**
     * New words go level in the middle of what is now kept, sized to it, and a little lower for each item already
     * there. [imageWidth] and [imageHeight] are of the picture before the person's rotation.
     */
    fun withText(id: Int, words: String, imageWidth: Int, imageHeight: Int): EditParams {
        val (width, height) = Orientation(turns = turns).size(imageWidth, imageHeight)
        val kept = min(crop.width * width, crop.height * height)
        val (x, y) = uprightPoint((crop.left + crop.right) / 2, (crop.top + crop.bottom) / 2, turns)
        var item = TextItem(
            id = id,
            words = TextItem.limit(words),
            x = x,
            y = y,
            size = TextItem.START_SIZE * kept / min(imageWidth, imageHeight),
            angle = TextItem.normal(-90f * turns),
        ).scaled(1f)
        while (texts.any { abs(it.x - item.x) < 0.01f && abs(it.y - item.y) < 0.01f }) {
            val moved = item.movedBy(0f, crop.height * 0.12f, turns)
            if (moved == item) break
            item = moved
        }
        return copy(texts = texts + item)
    }

    fun withChangedText(id: Int, change: TextItem.() -> TextItem) =
        copy(texts = texts.map { if (it.id == id) it.change() else it })

    fun withoutText(id: Int) = copy(texts = texts.filter { it.id != id })

    /** False when the middle of the words has been cropped away. */
    fun shows(item: TextItem): Boolean {
        val (x, y) = turnedPoint(item.x, item.y, turns)
        return x in crop.left..crop.right && y in crop.top..crop.bottom
    }

    /** Puts words that were cropped away back in the middle. */
    fun withTextInView(id: Int) = withChangedText(id) {
        val (x, y) = uprightPoint((crop.left + crop.right) / 2, (crop.top + crop.bottom) / 2, turns)
        copy(x = x, y = y)
    }
}

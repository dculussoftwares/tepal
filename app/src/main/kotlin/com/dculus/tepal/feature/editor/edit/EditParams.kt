package com.dculus.tepal.feature.editor.edit

/** Everything the person has chosen. Small on purpose: it is what survives rotation and the app being killed. */
data class EditParams(
    /** Quarter turns clockwise, 0..3. */
    val turns: Int = 0,
    val crop: CropRect = CropRect.Full,
    val shape: CropShape = CropShape.Original,
    val shapeTurned: Boolean = false,
    val adjustments: Adjustments = Adjustments.None,
) {
    /** True when saving would give a different picture. Picking a shape alone changes nothing. */
    val changesPicture: Boolean get() = turns != 0 || !crop.isFull || !adjustments.isNone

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

    fun toFloats(): FloatArray = floatArrayOf(
        turns.toFloat(), crop.left, crop.top, crop.right, crop.bottom, shape.ordinal.toFloat(),
        if (shapeTurned) 1f else 0f,
        adjustments.brightness.toFloat(), adjustments.contrast.toFloat(),
        adjustments.warmth.toFloat(), adjustments.colour.toFloat(),
    )

    companion object {
        const val FLOATS = 11

        fun fromFloats(v: FloatArray, at: Int = 0) = EditParams(
            turns = v[at].toInt(),
            crop = CropRect(v[at + 1], v[at + 2], v[at + 3], v[at + 4]),
            shape = CropShape.entries[v[at + 5].toInt()],
            shapeTurned = v[at + 6] != 0f,
            adjustments = Adjustments(v[at + 7].toInt(), v[at + 8].toInt(), v[at + 9].toInt(), v[at + 10].toInt()),
        )
    }
}

package com.dculus.tepal.feature.editor.edit

import android.graphics.Matrix
import android.graphics.Rect

/**
 * One of the eight ways a picture can be turned: mirrored left to right first (or not), then rotated clockwise by
 * [turns] quarter turns. Covers both the EXIF orientation tag and the person's own rotation.
 */
data class Orientation(val mirrored: Boolean = false, val turns: Int = 0) {
    val swapsSides: Boolean get() = turns % 2 != 0

    /** This orientation followed by a further clockwise rotation. */
    fun rotated(quarterTurns: Int) = copy(turns = Math.floorMod(turns + quarterTurns, 4))

    /** The size of a [width] x [height] picture once turned. */
    fun size(width: Int, height: Int): Pair<Int, Int> =
        if (swapsSides) height to width else width to height

    /** Maps pixel coordinates of a [width] x [height] picture onto the turned picture, which starts at 0, 0. */
    fun matrix(width: Int, height: Int): Matrix = Matrix().apply {
        if (mirrored) {
            postScale(-1f, 1f)
            postTranslate(width.toFloat(), 0f)
        }
        postRotate(90f * turns)
        when (turns) {
            1 -> postTranslate(height.toFloat(), 0f)
            2 -> postTranslate(width.toFloat(), height.toFloat())
            3 -> postTranslate(0f, width.toFloat())
        }
    }

    /** The part of the unturned [width] x [height] picture that ends up in [turned]. */
    fun sourceRect(turned: Rect, width: Int, height: Int): Rect {
        // Exact integer maths: rotations by quarter turns never need rounding.
        val rect = when (turns) {
            1 -> Rect(turned.top, height - turned.right, turned.bottom, height - turned.left)
            2 -> Rect(width - turned.right, height - turned.bottom, width - turned.left, height - turned.top)
            3 -> Rect(width - turned.bottom, turned.left, width - turned.top, turned.right)
            else -> Rect(turned)
        }
        return if (mirrored) Rect(width - rect.right, rect.top, width - rect.left, rect.bottom) else rect
    }

    companion object {
        val Normal = Orientation()

        /** From the EXIF orientation tag, 1 to 8. Anything else means unturned. */
        fun fromExif(value: Int) = when (value) {
            2 -> Orientation(mirrored = true)
            3 -> Orientation(turns = 2)
            4 -> Orientation(mirrored = true, turns = 2)
            5 -> Orientation(mirrored = true, turns = 3)
            6 -> Orientation(turns = 1)
            7 -> Orientation(mirrored = true, turns = 1)
            8 -> Orientation(turns = 3)
            else -> Normal
        }
    }
}

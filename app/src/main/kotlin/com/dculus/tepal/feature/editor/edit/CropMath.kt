package com.dculus.tepal.feature.editor.edit

import android.graphics.Rect
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** A crop as fractions of the picture as the person sees it, after rotation. Always inside 0..1 and never empty. */
data class CropRect(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top
    val isFull: Boolean get() = left <= EDGE && top <= EDGE && right >= 1 - EDGE && bottom >= 1 - EDGE

    /** The same pixels after the picture is turned a quarter turn anticlockwise. */
    fun rotatedAnticlockwise() = CropRect(left = top, top = 1 - right, right = bottom, bottom = 1 - left)

    /** Whole pixels of a [imageWidth] x [imageHeight] picture: at least one each way and never outside it. */
    fun toPixels(imageWidth: Int, imageHeight: Int): Rect {
        val x = (left * imageWidth).roundToInt().coerceIn(0, imageWidth - 1)
        val y = (top * imageHeight).roundToInt().coerceIn(0, imageHeight - 1)
        return Rect(
            x,
            y,
            (right * imageWidth).roundToInt().coerceIn(x + 1, imageWidth),
            (bottom * imageHeight).roundToInt().coerceIn(y + 1, imageHeight),
        )
    }

    companion object {
        val Full = CropRect(0f, 0f, 1f, 1f)
        private const val EDGE = 0.0005f
    }
}

/** Ratios are width to height. [turned] swaps a ratio, so 4:3 becomes 3:4. */
enum class CropShape(val ratioWidth: Int, val ratioHeight: Int) {
    Original(0, 0),
    Free(0, 0),
    Square(1, 1),
    FourThree(4, 3),
    SixteenNine(16, 9),
    ;

    val canTurn: Boolean get() = ratioWidth != ratioHeight

    /**
     * The width to height ratio the frame must keep, as fractions of the picture (not pixels), or null when any
     * shape is allowed.
     */
    fun lockedRatio(turned: Boolean, imageWidth: Int, imageHeight: Int): Float? = when (this) {
        Free -> null
        // The picture's own shape is one to one when measured in fractions of it.
        Original -> 1f
        else -> {
            val pixels = if (turned) ratioHeight.toFloat() / ratioWidth else ratioWidth.toFloat() / ratioHeight
            pixels * imageHeight / imageWidth
        }
    }
}

/** What the finger picked up. */
enum class CropHandle(val x: Int, val y: Int) {
    TopLeft(-1, -1),
    Top(0, -1),
    TopRight(1, -1),
    Left(-1, 0),
    Move(0, 0),
    Right(1, 0),
    BottomLeft(-1, 1),
    Bottom(0, 1),
    BottomRight(1, 1),
}

object CropMath {
    /** The frame cannot be made smaller than this part of the picture, so its handles stay usable. */
    private const val SMALLEST = 0.08f

    /** The largest centred frame with [ratio] (in fractions of the picture). Null keeps the whole picture. */
    fun largest(ratio: Float?): CropRect {
        if (ratio == null) return CropRect.Full
        val width = min(1f, ratio)
        val height = min(1f, 1f / ratio)
        return CropRect((1 - width) / 2, (1 - height) / 2, (1 + width) / 2, (1 + height) / 2)
    }

    /**
     * Moves [handle] by ([dx], [dy]) from [start]. The result stays inside the picture, keeps [ratio] when there is
     * one, and is never smaller than a small part of the picture or one pixel.
     */
    fun drag(
        start: CropRect,
        handle: CropHandle,
        dx: Float,
        dy: Float,
        ratio: Float?,
        imageWidth: Int,
        imageHeight: Int,
    ): CropRect {
        if (handle == CropHandle.Move) {
            val x = dx.coerceIn(-start.left, max(-start.left, 1 - start.right))
            val y = dy.coerceIn(-start.top, max(-start.top, 1 - start.bottom))
            return CropRect(start.left + x, start.top + y, start.right + x, start.bottom + y)
        }
        val minWidth = max(SMALLEST, 1f / imageWidth).coerceAtMost(start.width)
        val minHeight = max(SMALLEST, 1f / imageHeight).coerceAtMost(start.height)
        // The edge or centre that must not move, and how much room there is from it.
        val anchorX = if (handle.x < 0) start.right else if (handle.x > 0) start.left else start.left + start.width / 2
        val anchorY = if (handle.y < 0) start.bottom else if (handle.y > 0) start.top else start.top + start.height / 2
        val roomX = room(handle.x, anchorX)
        val roomY = room(handle.y, anchorY)

        var width = start.width + handle.x * dx
        var height = start.height + handle.y * dy
        if (ratio == null) {
            width = width.coerceIn(minWidth, max(minWidth, roomX))
            height = height.coerceIn(minHeight, max(minHeight, roomY))
        } else {
            // Follow whichever direction the finger moved further, then fit both sides into the room.
            val byWidth = handle.y == 0 || (handle.x != 0 && abs(width - start.width) >= abs(height - start.height) * ratio)
            if (byWidth) height = width / ratio else width = height * ratio
            val largest = min(roomX, roomY * ratio)
            val smallest = min(largest, max(minWidth, minHeight * ratio))
            width = width.coerceIn(smallest, largest)
            height = width / ratio
        }
        val left = place(handle.x, anchorX, width)
        val top = place(handle.y, anchorY, height)
        return CropRect(
            left.coerceIn(0f, 1f),
            top.coerceIn(0f, 1f),
            (left + width).coerceIn(0f, 1f),
            (top + height).coerceIn(0f, 1f),
        )
    }

    private fun room(direction: Int, anchor: Float) = when {
        direction < 0 -> anchor
        direction > 0 -> 1 - anchor
        else -> 2 * min(anchor, 1 - anchor)
    }

    private fun place(direction: Int, anchor: Float, size: Float) = when {
        direction < 0 -> anchor - size
        direction > 0 -> anchor
        else -> anchor - size / 2
    }
}

package com.dculus.tepal.core.media

import kotlin.math.max

private const val LONG = 9
private const val SHORT = 8

/** Cells this close in brightness, from the darkest to the lightest, are a picture with nothing to compare. */
private const val FLAT_RANGE = 10

internal data class Look(val across: Long, val down: Long, val colour: Int)

/**
 * A difference hash in both directions, and the average colour, of 0xAARRGGBB [pixels] row by row. A flat picture
 * gets 0 for both hashes, which never counts as looking like anything.
 */
internal fun lookOf(pixels: IntArray, width: Int, height: Int): Look {
    require(width > 0 && height > 0 && pixels.size >= width * height)
    var red = 0L
    var green = 0L
    var blue = 0L
    for (i in 0 until width * height) {
        red += pixels[i] shr 16 and 0xFF
        green += pixels[i] shr 8 and 0xFF
        blue += pixels[i] and 0xFF
    }
    val count = width * height
    val colour = ((red / count).toInt() shl 16) or ((green / count).toInt() shl 8) or (blue / count).toInt()

    val wide = cells(pixels, width, height, LONG, SHORT)
    val tall = cells(pixels, width, height, SHORT, LONG)
    val range = max(wide.max() - wide.min(), tall.max() - tall.min())
    if (range < FLAT_RANGE) return Look(0, 0, colour)

    var across = 0L
    var down = 0L
    for (y in 0 until SHORT) {
        for (x in 0 until SHORT) {
            val bit = 1L shl (y * SHORT + x)
            if (wide[y * LONG + x + 1] > wide[y * LONG + x]) across = across or bit
            if (tall[(y + 1) * SHORT + x] > tall[y * SHORT + x]) down = down or bit
        }
    }
    return Look(across, down, colour)
}

/** The average brightness of each cell of a [columns] by [rows] grid laid over the picture. */
private fun cells(pixels: IntArray, width: Int, height: Int, columns: Int, rows: Int): IntArray {
    val result = IntArray(columns * rows)
    for (row in 0 until rows) {
        val top = row * height / rows
        val bottom = max(top + 1, (row + 1) * height / rows)
        for (column in 0 until columns) {
            val left = column * width / columns
            val right = max(left + 1, (column + 1) * width / columns)
            var sum = 0L
            for (y in top until bottom) {
                for (x in left until right) {
                    val pixel = pixels[y * width + x]
                    sum += ((pixel shr 16 and 0xFF) * 299 + (pixel shr 8 and 0xFF) * 587 + (pixel and 0xFF) * 114) / 1000
                }
            }
            result[row * columns + column] = (sum / ((bottom - top) * (right - left))).toInt()
        }
    }
    return result
}

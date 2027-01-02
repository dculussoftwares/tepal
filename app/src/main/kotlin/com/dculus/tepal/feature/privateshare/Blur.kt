package com.dculus.tepal.feature.privateshare

import android.graphics.Bitmap
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max

/** How many blocks go across an oval. Fewer than a face needs to be known by. */
private const val BLOCKS = 6

/**
 * Hides what is inside [oval]. The area is reduced to at most [BLOCKS] x [BLOCKS] average colours, and drawn again
 * as a soft picture of only those. Nothing finer is left in the pixels, so it cannot be undone.
 */
fun Bitmap.hide(oval: Oval) {
    val centreX = oval.centreX * width
    val centreY = oval.centreY * height
    val radiusX = oval.radiusX * width
    val radiusY = oval.radiusY * height
    if (!(radiusX > 0f && radiusY > 0f)) return
    val left = floor(centreX - radiusX).toInt().coerceIn(0, width)
    val top = floor(centreY - radiusY).toInt().coerceIn(0, height)
    val across = ceil(centreX + radiusX).toInt().coerceIn(0, width) - left
    val down = ceil(centreY + radiusY).toInt().coerceIn(0, height) - top
    if (across <= 0 || down <= 0) return

    // From the whole oval, also when the edge of the picture cuts part of it off.
    val block = max(1, ceil(2 * max(radiusX, radiusY) / BLOCKS).toInt())
    val columns = (across + block - 1) / block
    val rows = (down + block - 1) / block
    val sums = Array(CHANNELS) { LongArray(columns * rows) }
    val counts = IntArray(columns * rows)
    val line = IntArray(across)
    // One line at a time: a face can fill a large photo.
    for (y in 0 until down) {
        getPixels(line, 0, across, left, top + y, across, 1)
        for (x in 0 until across) {
            val at = y / block * columns + x / block
            for (channel in 0 until CHANNELS) sums[channel][at] += (line[x] ushr (8 * channel) and 0xFF).toLong()
            counts[at]++
        }
    }
    val means = Array(CHANNELS) { channel -> FloatArray(columns * rows) { sums[channel][it].toFloat() / counts[it] } }

    for (y in 0 until down) {
        getPixels(line, 0, across, left, top + y, across, 1)
        val fromMiddle = (top + y + 0.5f - centreY) / radiusY
        val row = ((y + 0.5f) / block - 0.5f).coerceIn(0f, rows - 1f)
        val above = row.toInt()
        val below = minOf(above + 1, rows - 1)
        val downShare = row - above
        for (x in 0 until across) {
            val aside = (left + x + 0.5f - centreX) / radiusX
            if (aside * aside + fromMiddle * fromMiddle > 1f) continue
            val column = ((x + 0.5f) / block - 0.5f).coerceIn(0f, columns - 1f)
            val before = column.toInt()
            val after = minOf(before + 1, columns - 1)
            val share = column - before
            var pixel = 0
            for (channel in 0 until CHANNELS) {
                val mean = means[channel]
                val upper = mean[above * columns + before] * (1 - share) + mean[above * columns + after] * share
                val lower = mean[below * columns + before] * (1 - share) + mean[below * columns + after] * share
                val value = (upper * (1 - downShare) + lower * downShare + 0.5f).toInt().coerceIn(0, 255)
                pixel = pixel or (value shl (8 * channel))
            }
            line[x] = pixel
        }
        setPixels(line, 0, across, left, top + y, across, 1)
    }
}

private const val CHANNELS = 4

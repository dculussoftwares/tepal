package com.dculus.tepal.feature.editor.edit

private const val LEAST_BYTES = 48L * 1024 * 1024
private const val MOST_BYTES = 1_900L * 1024 * 1024

/**
 * How many pixels a saved picture may have on this device right now. Bitmaps live outside the Java heap, so what
 * matters is free memory: most of what is free, and never more than a quarter of all of it.
 */
fun maxOutputPixels(available: Long, lowThreshold: Long, total: Long): Long =
    minOf((available - lowThreshold) * 6 / 10, total / 4).coerceIn(LEAST_BYTES, MOST_BYTES) / 4

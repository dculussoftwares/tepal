package com.dculus.tepal.feature.photos

/** The design shows the large tile on a day with enough left over for full rows under it. */
private const val MOSAIC_MIN_ITEMS = 7

const val MOSAIC_KEY = "mosaic"

/** How many of a day's items go into the mosaic: one large tile and two beside it. */
const val MOSAIC_ITEMS = 3

/**
 * Where each day sits in the Days grid: an optional banner, then for every day a header and its
 * tiles. On the newest day with enough items the first three tiles are one mosaic block.
 */
class DaysIndex(private val days: List<DayGroup>, columns: Int, leading: Int) {
    /** The day that gets the mosaic, or -1. */
    val mosaicDay = if (columns == 3) days.indexOfFirst { it.items.size >= MOSAIC_MIN_ITEMS } else -1

    /** The grid index of each day's header. */
    private val starts = IntArray(days.size).also { starts ->
        var next = leading
        days.forEachIndexed { i, day ->
            starts[i] = next
            next += 1 + day.items.size - if (i == mosaicDay) MOSAIC_ITEMS - 1 else 0
        }
    }

    fun headerOfDay(day: Int): Int = starts.getOrElse(day) { 0 }

    /** The day shown at this grid index, or null above the first day. */
    fun dayAt(index: Int): DayGroup? {
        var found = starts.binarySearch(index)
        if (found < 0) found = -found - 2
        return days.getOrNull(found)
    }
}

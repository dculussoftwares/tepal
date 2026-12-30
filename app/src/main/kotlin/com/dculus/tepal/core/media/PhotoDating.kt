package com.dculus.tepal.core.media

import com.dculus.tepal.core.data.PhotoDate

/**
 * These items with the dates Tepal read itself, newest first. Returns this very list when nothing applies, so an
 * unchanged library stays unchanged.
 */
internal fun List<MediaItem>.dated(dates: Map<Long, PhotoDate>): List<MediaItem> {
    if (dates.isEmpty()) return this
    var changed = false
    val result = map { item ->
        val found = if (item.hasDateTaken) null else dates[item.id]
        val taken = found?.takeIf { it.modifiedAtSeconds == item.modifiedAtSeconds }?.takenAtMillis
        if (taken == null || taken == item.takenAtMillis) {
            item
        } else {
            changed = true
            item.copy(takenAtMillis = taken)
        }
    }
    return if (changed) result.sortedWith(MediaRows.newestFirst) else this
}

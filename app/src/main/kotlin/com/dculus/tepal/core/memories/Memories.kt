package com.dculus.tepal.core.memories

import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.places.PlaceName
import com.dculus.tepal.core.places.commonPlace
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.math.abs

/** The date and time zone memories are worked out for. */
data class Today(val date: LocalDate, val zone: ZoneId)

/** What was taken on one day, or one week, of an earlier year. Never empty. */
data class Memory(
    val yearsAgo: Int,
    /** Oldest first. */
    val items: List<MediaItem>,
    /** What the story shows, oldest first: [items] without the quick repeats, and not too many. */
    val shown: List<MediaItem>,
    /** The picture on the card and the widget. */
    val cover: MediaItem,
    /** The town or state most of them were taken in, if known. */
    val place: String?,
)

data class Memories(
    /** True when nothing is from today's date, and these are from the days around it. */
    val week: Boolean = false,
    /** The newest year first. */
    val list: List<Memory> = emptyList(),
)

/** "This week" takes days this far before and after today. */
internal const val WEEK_DAYS = 3

/** Photos taken closer together than this are shown as one. */
internal const val BURST_MILLIS = 30_000L
internal const val MOST_SHOWN = 15

internal fun MediaItem.dateIn(zone: ZoneId): LocalDate =
    Instant.ofEpochMilli(takenAtMillis).atZone(zone).toLocalDate()

internal fun MediaItem.isScreenshot(): Boolean =
    name.startsWith("screenshot", ignoreCase = true) ||
        album.relativePath.split('/').any { it.equals("screenshots", ignoreCase = true) }

/**
 * How many years ago [date] was, if it is today's date in an earlier year. Photos of 29 February also come on
 * 28 February of a year that has no 29th.
 */
internal fun yearsSinceSameDay(date: LocalDate, today: LocalDate): Int? {
    val years = today.year - date.year
    if (years < 1) return null
    val same = date.monthValue == today.monthValue && date.dayOfMonth == today.dayOfMonth
    val leapDay = date.monthValue == 2 && date.dayOfMonth == 29 &&
        today.monthValue == 2 && today.dayOfMonth == 28 && !today.isLeapYear
    return years.takeIf { same || leapDay }
}

/** How many years ago [date] was, if it is within [WEEK_DAYS] of today's date in an earlier year. */
internal fun yearsSinceSameWeek(date: LocalDate, today: LocalDate): Int? {
    // The year before and after, so that the days around New Year work.
    for (year in today.year - 1..today.year + 1) {
        if (date.year >= year) continue
        if (abs(ChronoUnit.DAYS.between(today, date.withYear(year))) <= WEEK_DAYS) return year - date.year
    }
    return null
}

/** [items] that may be memories at all: with a real date taken, and not a screenshot. */
internal fun memoriesOf(items: List<MediaItem>, today: Today, names: Map<Long, PlaceName>): Memories {
    val dated = items.filter { it.hasDateTaken && !it.isScreenshot() }
        .map { it to it.dateIn(today.zone) }
    fun grouped(years: (LocalDate) -> Int?): List<Memory> = dated
        .mapNotNull { (item, date) -> years(date)?.let { it to item } }
        .groupBy({ it.first }, { it.second })
        .toSortedMap()
        .map { (yearsAgo, found) -> memory(yearsAgo, found, names) }

    val sameDay = grouped { yearsSinceSameDay(it, today.date) }
    if (sameDay.isNotEmpty()) return Memories(week = false, sameDay)
    val sameWeek = grouped { yearsSinceSameWeek(it, today.date) }
    return Memories(week = sameWeek.isNotEmpty(), sameWeek)
}

private fun memory(yearsAgo: Int, found: List<MediaItem>, names: Map<Long, PlaceName>): Memory {
    val items = found.sortedWith(compareBy<MediaItem> { it.takenAtMillis }.thenBy { it.id })
    val shown = spaced(items)
    return Memory(
        yearsAgo = yearsAgo,
        items = items,
        shown = shown,
        cover = shown.firstOrNull { it.isFavourite } ?: shown[shown.size / 2],
        place = placeOf(items, names),
    )
}

/** One of each burst, and at most [MOST_SHOWN], taken evenly from the whole time. */
internal fun spaced(items: List<MediaItem>): List<MediaItem> {
    val apart = ArrayList<MediaItem>()
    for (item in items) {
        val last = apart.lastOrNull()
        if (last == null || item.takenAtMillis - last.takenAtMillis >= BURST_MILLIS) apart += item
    }
    if (apart.size <= MOST_SHOWN) return apart
    return List(MOST_SHOWN) { apart[it * (apart.size - 1) / (MOST_SHOWN - 1)] }
}

/** A name only when it is known for most of [items]: the town, else the state. */
private fun placeOf(items: List<MediaItem>, names: Map<Long, PlaceName>): String? {
    val known = items.mapNotNull { names[it.id] }
    if (known.size * 2 <= items.size) return null
    val town = known.groupBy { it.place.id }.values.maxBy { it.size }
    if (town.size * 2 > items.size) return town.first().place.town
    return commonPlace(items.asSequence().map { it.id }, names)
}

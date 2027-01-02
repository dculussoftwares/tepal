package com.dculus.tepal.feature.recap

import com.dculus.tepal.core.faces.FaceCrop
import com.dculus.tepal.core.faces.Person
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.places.PlaceName
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.min

/** A year, or one month of it, with fewer photos than this is not offered. */
internal const val ENOUGH_PHOTOS = 30

/** Two pictures taken closer than this are taken to be of the same thing. */
internal const val NEAR_MILLIS = 5L * 60 * 1000

/** The name saved cards start with, so that a card is never chosen as a picture for a later one. */
internal const val CARD_NAME = "Tepal_recap_"

private const val TOP_PLACES = 4
private const val TOP_PEOPLE = 4
private const val YEAR_PICTURES = 3
private const val FAVOURITE_PICTURES = 4

private val documentFolders = setOf("documents", "scans", "scanner", "adobe scan", "camscanner")

internal data class Period(val year: Int, val month: Int? = null)

/** An item with the day it was taken on, where the phone is now. */
internal data class Dated(val item: MediaItem, val date: LocalDate)

internal data class TopPlace(val label: String, val count: Int, val picture: MediaItem?)

internal data class TopPerson(val name: String, val count: Int, val face: FaceCrop)

internal data class BusiestMonth(val month: Int, val count: Int, val pictures: List<MediaItem>)

/** Everything the cards of one period say. A list or number that is empty has no card. */
internal data class Recap(
    val period: Period,
    val count: Int,
    val days: Int,
    val placeCount: Int = 0,
    val places: List<TopPlace> = emptyList(),
    val favourites: Int = 0,
    val favouritePictures: List<MediaItem> = emptyList(),
    val people: List<TopPerson> = emptyList(),
    /** Only for a whole year with photos in two months or more. */
    val busiest: BusiestMonth? = null,
    val pictures: List<MediaItem> = emptyList(),
)

internal fun dated(items: List<MediaItem>, zone: ZoneId, today: LocalDate): List<Dated> = items.mapNotNull { item ->
    if (item.takenAtMillis <= 0) return@mapNotNull null
    val date = Instant.ofEpochMilli(item.takenAtMillis).atZone(zone).toLocalDate()
    // A camera with a wrong clock must not make a year that has not happened.
    if (date.isAfter(today.plusDays(1))) null else Dated(item, date)
}

/** The years with enough photos, newest first. */
internal fun yearsWithEnough(all: List<Dated>): List<Int> = all.asSequence()
    .filter { !it.item.isVideo }
    .groupingBy { it.date.year }
    .eachCount()
    .filterValues { it >= ENOUGH_PHOTOS }
    .keys.sortedDescending()

internal fun monthsWithEnough(all: List<Dated>, year: Int): List<Int> = all.asSequence()
    .filter { !it.item.isVideo && it.date.year == year }
    .groupingBy { it.date.monthValue }
    .eachCount()
    .filterValues { it >= ENOUGH_PHOTOS }
    .keys.sortedDescending()

/** In January the year before, otherwise this year. When that one has too little, the latest that has enough. */
internal fun offeredYear(years: List<Int>, today: LocalDate): Int? {
    val first = if (today.monthValue == 1) today.year - 1 else today.year
    return if (first in years) first else years.maxOrNull()
}

/**
 * @param places by item id; empty without the location permission.
 * @param people the named ones who are not hidden; empty when face groups are off.
 */
internal fun recap(
    all: List<Dated>,
    period: Period,
    places: Map<Long, PlaceName>,
    people: List<Person>,
): Recap {
    val inPeriod = all.filter { it.date.year == period.year && (period.month == null || it.date.monthValue == period.month) }
    val ids = inPeriod.mapTo(HashSet()) { it.item.id }
    val byPlace = inPeriod.mapNotNull { dated -> places[dated.item.id]?.let { it to dated } }
        .groupBy({ it.first.label }, { it.second })
    val topPlaces = byPlace.entries
        .sortedWith(compareByDescending<Map.Entry<String, List<Dated>>> { it.value.size }.thenBy { it.key })
        .take(TOP_PLACES)
        .map { (label, there) -> TopPlace(label, there.size, choose(there, 1, places).firstOrNull()) }
    val favourites = inPeriod.filter { it.item.isFavourite }
    val topPeople = people.mapNotNull { person ->
        val name = person.name?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
        val count = person.items.count { it.id in ids }
        if (count == 0) null else TopPerson(name, count, person.face)
    }.sortedWith(compareByDescending<TopPerson> { it.count }.thenBy { it.name }).take(TOP_PEOPLE)
    val months = inPeriod.groupBy { it.date.monthValue }
    val busiest = if (period.month != null || months.size < 2) {
        null
    } else {
        // The earlier month of two with as many.
        val (month, there) = months.entries.sortedBy { it.key }.maxBy { it.value.size }
        BusiestMonth(month, there.size, choose(there, YEAR_PICTURES, places))
    }
    return Recap(
        period = period,
        count = inPeriod.size,
        days = inPeriod.mapTo(HashSet()) { it.date }.size,
        placeCount = byPlace.size,
        places = topPlaces,
        favourites = favourites.size,
        favouritePictures = choose(favourites, FAVOURITE_PICTURES, places),
        people = topPeople,
        busiest = busiest,
        pictures = choose(inPeriod, YEAR_PICTURES, places),
    )
}

/** A photo that looks like a memory: no video, screenshot, scanned page or card made here. */
internal fun isPictureFor(item: MediaItem): Boolean {
    if (item.isVideo || item.mimeType == "image/gif") return false
    if (item.name.startsWith("screenshot", ignoreCase = true) || item.name.startsWith(CARD_NAME)) return false
    return item.album.relativePath.split('/').none {
        it.equals("screenshots", ignoreCase = true) || it.lowercase() in documentFolders
    }
}

private class Candidate(val item: MediaItem, val bucket: Int, val place: String?) {
    /** How far in time the nearest chosen picture is. */
    var apart = Long.MAX_VALUE
    var taken = false
}

/**
 * Up to [count] pictures: favourites first, then from the months (or days of a single month) and places that have the
 * fewest so far, then as far apart in time as can be. Never two taken within minutes of each other.
 */
internal fun choose(from: List<Dated>, count: Int, places: Map<Long, PlaceName>): List<MediaItem> {
    val oneMonth = from.isNotEmpty() &&
        from.all { it.date.monthValue == from[0].date.monthValue && it.date.year == from[0].date.year }
    val candidates = from.filter { isPictureFor(it.item) }.map {
        Candidate(it.item, if (oneMonth) it.date.dayOfMonth else it.date.monthValue, places[it.item.id]?.label)
    }
    val buckets = HashMap<Int, Int>()
    val used = HashMap<String?, Int>()
    val order = compareBy<Candidate> { it.item.isFavourite }
        .thenByDescending { buckets[it.bucket] ?: 0 }
        .thenByDescending { used[it.place] ?: 0 }
        .thenBy { it.apart }
        .thenBy { it.item.width.toLong() * it.item.height }
        .thenByDescending { it.item.id }
    val chosen = mutableListOf<MediaItem>()
    while (chosen.size < count) {
        var next: Candidate? = null
        for (candidate in candidates) {
            if (candidate.taken || candidate.apart < NEAR_MILLIS) continue
            if (next == null || order.compare(candidate, next) > 0) next = candidate
        }
        if (next == null) break
        next.taken = true
        chosen += next.item
        buckets.merge(next.bucket, 1, Int::plus)
        used.merge(next.place, 1, Int::plus)
        for (candidate in candidates) {
            candidate.apart = min(candidate.apart, abs(candidate.item.takenAtMillis - next.item.takenAtMillis))
        }
    }
    return chosen
}

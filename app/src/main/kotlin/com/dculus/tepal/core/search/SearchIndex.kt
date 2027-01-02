package com.dculus.tepal.core.search

import com.dculus.tepal.core.faces.Person
import com.dculus.tepal.core.media.Album
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.media.albumsOf
import com.dculus.tepal.core.places.PlaceGroup
import com.dculus.tepal.core.places.PlaceIndex
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

/** What was found. [items] are newest first; [places], [albums] and [people] are those the words name. */
data class SearchResult(
    val items: List<MediaItem>,
    val places: List<PlaceGroup> = emptyList(),
    val albums: List<Album> = emptyList(),
    val people: List<Person> = emptyList(),
)

/** Words worth offering before anything is typed. Each one finds something. */
data class Suggestions(
    val places: List<PlaceGroup> = emptyList(),
    val years: List<Int> = emptyList(),
    val videos: Boolean = false,
    val favourites: Boolean = false,
    val screenshots: Boolean = false,
    /** Named people, those in the most photos first. */
    val people: List<Person> = emptyList(),
)

/**
 * One reading of the library made ready to search: built once, then only read.
 *
 * Every name is kept as `" word word"`, so that "a word starts with this" is one `contains`. Items of one album or
 * one town share its text.
 *
 * @param items newest first.
 * @param people whoever has a name and is not hidden.
 */
class SearchIndex(
    private val items: List<MediaItem>,
    places: PlaceIndex = PlaceIndex(),
    locale: Locale = Locale.getDefault(),
    zone: ZoneId = ZoneId.systemDefault(),
    people: List<Person> = emptyList(),
) {
    private val parser = QueryParser(locale)

    private val albums = albumsOf(items)
    private val albumTexts: List<String> = albums.map { textOf(it.name) }
    private val placeGroups = places.places
    private val placeTexts: List<String> = placeGroups.map { group ->
        val place = group.name.place
        textOf(listOfNotNull(place.town, place.region, place.country).joinToString(" "))
    }

    // A name with no words in it (only signs or emoji) cannot be typed, so it is left out.
    private val persons: List<Pair<Person, String>> =
        people.mapNotNull { person -> person.name?.let { person to textOf(it) } }.filter { it.second.isNotEmpty() }

    private val names = Array(items.size) { textOf(items[it].name) }
    private val albumOf: Array<String>
    private val placeOf: Array<String>
    private val peopleOf: Array<String>

    /** `year * 10000 + month * 100 + day`, or 0 for an item with no date. */
    private val dates = IntArray(items.size)
    private val epochDays = IntArray(items.size)
    private val kinds = ByteArray(items.size)

    init {
        val byAlbum = albums.indices.associate { albums[it].key to albumTexts[it] }
        albumOf = Array(items.size) { byAlbum.getValue(items[it].album) }
        val byItem = HashMap<Long, String>()
        placeGroups.forEachIndexed { i, group -> group.items.forEach { byItem[it.id] = placeTexts[i] } }
        placeOf = Array(items.size) { byItem[items[it].id].orEmpty() }
        val inPhoto = HashMap<Long, String>()
        persons.forEach { (person, text) -> person.items.forEach { inPhoto[it.id] = inPhoto[it.id].orEmpty() + text } }
        peopleOf = Array(items.size) { inPhoto[items[it].id].orEmpty() }
        val rules = zone.rules
        items.forEachIndexed { i, item ->
            kinds[i] = kindOf(item).toByte()
            if (item.takenAtMillis <= 0) return@forEachIndexed
            val instant = Instant.ofEpochMilli(item.takenAtMillis)
            val seconds = instant.epochSecond + rules.getOffset(instant).totalSeconds
            val date = LocalDate.ofEpochDay(Math.floorDiv(seconds, SECONDS_IN_DAY))
            dates[i] = date.year * 10_000 + date.monthValue * 100 + date.dayOfMonth
            epochDays[i] = date.toEpochDay().toInt()
        }
    }

    /** Null when [query] has nothing to search for. */
    fun search(query: String, today: LocalDate = LocalDate.now()): SearchResult? {
        val words = wordsOf(query.take(MAX_QUERY))
        if (words.isEmpty()) return null
        val clauses = parser.parse(words, today).map { clause -> clause to clause.words.map { " $it" } }
        val found = items.filterIndexed { i, _ ->
            clauses.all { (clause, needles) ->
                clause.filter != null && matches(clause.filter, i) || needles.all { has(i, it) }
            }
        }
        val needles = words.map { " $it" }
        fun named(text: String) = needles.all { it in text }
        return SearchResult(
            items = found,
            places = placeGroups.filterIndexed { i, _ -> named(placeTexts[i]) },
            albums = albums.filterIndexed { i, _ -> named(albumTexts[i]) },
            people = persons.filter { named(it.second) }.map { it.first },
        )
    }

    /**
     * Whether [query] may describe what a photo shows: not when it is only a date, a type or somebody's name, which
     * are found for sure. "Sun" is the start of Sunday, and also something to see.
     */
    fun mayDescribe(query: String, today: LocalDate = LocalDate.now()): Boolean {
        val words = wordsOf(query.take(MAX_QUERY))
        if (words.isEmpty()) return false
        if (words == listOf("sun")) return true
        val open = parser.parse(words, today).filter { it.filter == null }.flatMap { it.words }.map { " $it" }
        return open.isNotEmpty() && persons.none { (_, text) -> open.all { it in text } }
    }

    private fun has(i: Int, needle: String) =
        needle in names[i] || needle in albumOf[i] || needle in placeOf[i] || needle in peopleOf[i]

    private fun matches(filter: Filter, i: Int): Boolean {
        if (filter is Filter.OfKind) return kinds[i].toInt() and filter.bits != 0
        val date = dates[i]
        if (date == 0) return false
        return when (filter) {
            is Filter.OnDate -> (filter.months == null || date / 100 % 100 in filter.months) &&
                (filter.day == null || date % 100 == filter.day)
            is Filter.InYear -> (date / 10_000).toString().startsWith(filter.prefix)
            // Day 0, 1 January 1970, was a Thursday.
            is Filter.OnWeekday -> DayOfWeek.THURSDAY.plus(Math.floorMod(epochDays[i], 7).toLong()) in filter.days
            is Filter.Between -> epochDays[i] >= filter.first && epochDays[i] <= filter.last
            is Filter.OfKind -> false
        }
    }

    /** Built when first asked for. */
    val suggestions: Suggestions by lazy {
        Suggestions(
            places = placeGroups.sortedByDescending { it.items.size }.take(SUGGESTED),
            years = dates.asSequence().filter { it != 0 }.map { it / 10_000 }.distinct().sortedDescending()
                .take(SUGGESTED).toList(),
            videos = kinds.any { it.toInt() and Kind.VIDEO != 0 },
            favourites = kinds.any { it.toInt() and Kind.FAVOURITE != 0 },
            screenshots = kinds.any { it.toInt() and Kind.SCREENSHOT != 0 },
            people = persons.map { it.first }.sortedByDescending { it.items.size }.take(SUGGESTED_PEOPLE),
        )
    }

    private fun textOf(name: String): String = wordsOf(name).joinToString("") { " $it" }

    private fun kindOf(item: MediaItem): Int {
        var bits = if (item.isVideo) Kind.VIDEO else Kind.PHOTO
        if (item.isFavourite) bits = bits or Kind.FAVOURITE
        if (item.mimeType == "image/gif") bits = bits or Kind.GIF
        if (!item.isVideo && isScreenshot(item)) bits = bits or Kind.SCREENSHOT
        return bits
    }

    private fun isScreenshot(item: MediaItem): Boolean =
        item.name.startsWith("screenshot", ignoreCase = true) ||
            item.album.relativePath.split('/').any { it.equals("screenshots", ignoreCase = true) }

    private companion object {
        const val SECONDS_IN_DAY = 86_400L
        const val SUGGESTED = 4

        /** Faces scroll sideways, so there is room for more of them. */
        const val SUGGESTED_PEOPLE = 12
    }
}

/** More than anyone types; a pasted page must not slow the search. */
const val MAX_QUERY = 100

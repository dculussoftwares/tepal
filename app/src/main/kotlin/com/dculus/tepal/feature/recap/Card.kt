package com.dculus.tepal.feature.recap

import android.content.res.Resources
import com.dculus.tepal.R
import com.dculus.tepal.core.faces.FaceCrop
import com.dculus.tepal.core.media.MediaItem
import java.text.NumberFormat
import java.time.Month
import java.time.format.TextStyle
import java.util.Locale

/** What fills one picture space on a card. */
internal sealed interface Source {
    data class Photo(val item: MediaItem) : Source

    data class Face(val crop: FaceCrop) : Source
}

/** One picture space, with its size in the card's own units (see [CARD_WIDTH]). */
internal data class Picture(val source: Source, val width: Float, val height: Float)

internal data class Line(val picture: Picture?, val title: String, val detail: String)

internal enum class CardKind { Year, Places, People, Favourites, BusiestMonth }

/** One card, in words and pictures. The screen and the saved picture are both drawn from this. */
internal data class Card(
    val kind: CardKind,
    val title: String,
    /** Across the top. */
    val top: List<Picture> = emptyList(),
    val big: String? = null,
    val bigLabel: String? = null,
    /** Small numbers beside each other. */
    val stats: List<Pair<String, String>> = emptyList(),
    val faces: List<Picture> = emptyList(),
    val lines: List<Line> = emptyList(),
    /** Under the words, two across. */
    val grid: List<Picture> = emptyList(),
    val note: String? = null,
    val madeWith: String? = null,
    /** The card can show people, whether or not it does now. */
    val hasPeople: Boolean = false,
) {
    val pictures: List<Picture> get() = top + faces + lines.mapNotNull { it.picture } + grid

    /** Everything written on the card, for TalkBack. */
    val spoken: String
        get() = (
            listOfNotNull(title, listOfNotNull(big, bigLabel).joinToString(" ").ifEmpty { null }) +
                stats.map { "${it.first} ${it.second}" } +
                lines.map { "${it.title}, ${it.detail}" } +
                listOfNotNull(note, madeWith)
            ).joinToString(". ")
}

internal data class CardChoices(
    val showPeople: Boolean = true,
    val madeWith: Boolean = true,
    /** The app sees only some photos. */
    val partial: Boolean = false,
    /** The period has not ended. */
    val soFar: Boolean = false,
)

private const val LEFT = (CARD_WIDTH - TOP_GAP) * 2 / 3
private const val RIGHT = CARD_WIDTH - TOP_GAP - LEFT

internal fun monthName(month: Int): String = Month.of(month).getDisplayName(TextStyle.FULL_STANDALONE, Locale.getDefault())

/** "2026", or "December". */
internal fun periodName(period: Period): String = period.month?.let(::monthName) ?: period.year.toString()

/** At most five cards, each only when it has something to say. */
internal fun cards(recap: Recap, choices: CardChoices, resources: Resources): List<Card> {
    val numbers = NumberFormat.getIntegerInstance()
    fun words(id: Int, count: Int) = resources.getQuantityString(id, count)
    val period = recap.period
    val name = period.month?.let { "${monthName(it)} ${period.year}" } ?: period.year.toString()
    val mine = if (choices.soFar) resources.getString(R.string.recap_so_far, name) else name
    val year = Card(
        kind = CardKind.Year,
        title = resources.getString(R.string.recap_card_year, mine),
        top = collage(recap.pictures),
        big = numbers.format(recap.count),
        bigLabel = words(R.plurals.recap_items, recap.count),
        stats = listOfNotNull(
            recap.placeCount.takeIf { it > 0 }?.let { numbers.format(it) to words(R.plurals.recap_places, it) },
            numbers.format(recap.days) to words(R.plurals.recap_days, recap.days),
            recap.favourites.takeIf { it > 0 }?.let { numbers.format(it) to words(R.plurals.recap_favourites, it) },
        ),
        faces = if (choices.showPeople) {
            recap.people.map { Picture(Source.Face(it.face), FACE, FACE) }
        } else {
            emptyList()
        },
        hasPeople = recap.people.isNotEmpty(),
    )
    val places = recap.places.takeIf { it.isNotEmpty() }?.let { top ->
        Card(
            kind = CardKind.Places,
            title = resources.getString(R.string.recap_card_places, mine),
            big = numbers.format(recap.placeCount),
            bigLabel = words(R.plurals.recap_places, recap.placeCount),
            lines = top.map { place ->
                Line(
                    place.picture?.let { Picture(Source.Photo(it), LINE_PICTURE, LINE_PICTURE) },
                    place.label,
                    resources.getQuantityString(R.plurals.recap_count_items, place.count, numbers.format(place.count)),
                )
            },
        )
    }
    val people = recap.people.takeIf { it.isNotEmpty() }?.let { top ->
        Card(
            kind = CardKind.People,
            title = resources.getString(R.string.recap_card_people, mine),
            lines = if (choices.showPeople) {
                top.map { person ->
                    Line(
                        Picture(Source.Face(person.face), LINE_PICTURE, LINE_PICTURE),
                        person.name,
                        resources.getQuantityString(R.plurals.recap_count_items, person.count, numbers.format(person.count)),
                    )
                }
            } else {
                emptyList()
            },
            hasPeople = true,
        )
    }
    val favourites = recap.favourites.takeIf { it > 0 }?.let { count ->
        Card(
            kind = CardKind.Favourites,
            title = resources.getString(R.string.recap_card_favourites, mine),
            big = numbers.format(count),
            bigLabel = words(R.plurals.recap_favourites, count),
            grid = grid(recap.favouritePictures),
        )
    }
    val busiest = recap.busiest?.let { busy ->
        Card(
            kind = CardKind.BusiestMonth,
            title = resources.getString(R.string.recap_card_busiest, mine),
            top = collage(busy.pictures),
            big = monthName(busy.month),
            bigLabel = resources.getQuantityString(R.plurals.recap_count_items, busy.count, numbers.format(busy.count)),
        )
    }
    val note = if (choices.partial) resources.getString(R.string.recap_card_partial) else null
    val madeWith = if (choices.madeWith) resources.getString(R.string.recap_made_with) else null
    return listOfNotNull(year, places, people, favourites, busiest).map { it.copy(note = note, madeWith = madeWith) }
}

/** One picture large, and up to two small ones stacked beside it. */
private fun collage(items: List<MediaItem>): List<Picture> {
    val sizes = when (items.size) {
        0 -> emptyList()
        1 -> listOf(CARD_WIDTH to TOP_HEIGHT)
        2 -> listOf(LEFT to TOP_HEIGHT, RIGHT to TOP_HEIGHT)
        else -> listOf(LEFT to TOP_HEIGHT, RIGHT to (TOP_HEIGHT - TOP_GAP) / 2, RIGHT to (TOP_HEIGHT - TOP_GAP) / 2)
    }
    return sizes.mapIndexed { i, (width, height) -> Picture(Source.Photo(items[i]), width, height) }
}

/** One or two pictures fill the row; four make two rows. A third without a partner gets a row of its own. */
private fun grid(items: List<MediaItem>): List<Picture> = items.mapIndexed { i, item ->
    val alone = items.size % 2 == 1 && i == items.lastIndex
    val width = if (alone) GRID_WIDTH else (GRID_WIDTH - GRID_GAP) / 2
    val height = if (items.size <= 2) GRID_TALL else (GRID_TALL - GRID_GAP) / 2
    Picture(Source.Photo(item), width, height)
}

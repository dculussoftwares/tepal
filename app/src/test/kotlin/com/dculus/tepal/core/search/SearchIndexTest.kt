package com.dculus.tepal.core.search

import com.dculus.tepal.core.faces.person
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.media.item
import com.dculus.tepal.core.places.Place
import com.dculus.tepal.core.places.PlaceGroup
import com.dculus.tepal.core.places.PlaceIndex
import com.dculus.tepal.core.places.PlaceName
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SearchIndexTest {
    private val zone = ZoneId.of("Asia/Kolkata")

    /** A Wednesday. */
    private val today = LocalDate.of(2026, 12, 30)

    private fun taken(year: Int, month: Int, day: Int, hour: Int = 12) =
        LocalDate.of(year, month, day).atTime(hour, 0).atZone(zone).toInstant().toEpochMilli()

    private val items = listOf(
        item(1, taken(2026, 12, 30, 0)),
        item(2, taken(2026, 12, 29, 23), video = true),
        item(3, taken(2026, 12, 28), path = "Pictures/Kerala trip/").copy(isFavourite = true),
        item(4, taken(2026, 12, 23), path = "Pictures/Screenshots/").copy(name = "Screenshot_1.png"),
        item(5, taken(2026, 11, 15), path = "Pictures/Café Müller/").copy(mimeType = "image/gif", name = "party.gif"),
        item(6, taken(2025, 12, 28), path = "Pictures/குடும்பம்/").copy(name = "பொங்கல் 2025.jpg"),
        item(7, taken(2025, 6, 1), path = "Download/").copy(name = "December plan.jpg"),
        item(8, 0).copy(name = "undated.jpg"),
    )

    private val munnar = PlaceName.of(Place(1, "Munnar", "Kerala", "IN", "India"), setOf("IN"))
    private val galle = PlaceName.of(Place(2, "Galle", "Southern", "LK", "Sri Lanka"), setOf("IN"))
    private val places = PlaceIndex(
        names = mapOf(1L to munnar, 3L to munnar, 6L to galle),
        places = listOf(PlaceGroup(munnar, listOf(items[0], items[2])), PlaceGroup(galle, listOf(items[5]))),
        ready = true,
    )

    private val index = SearchIndex(items, places, Locale.US, zone)

    private val amma = person(10, "Amma", items[0], items[2], items[6])
    private val appa = person(11, "Appa Kumar", items[2], items[5])
    private val stranger = person(12, null, items[4])
    private val known = SearchIndex(items, places, Locale.US, zone, people = listOf(amma, appa, stranger))

    private fun find(query: String, on: SearchIndex = index) = on.search(query, today)?.items.orEmpty().map { it.id }

    private fun assertFinds(query: String, vararg ids: Long) = assertEquals(query, ids.toList(), find(query))

    @Test
    fun `nothing to search for is not a search`() {
        assertNull(index.search("", today))
        assertNull(index.search("  ?! ", today))
    }

    @Test
    fun `places by town, state and country`() {
        assertFinds("munn", 1, 3)
        assertFinds("Kerala", 1, 3)
        assertFinds("sri lanka", 6)
        assertEquals(listOf("Munnar"), index.search("mun", today)!!.places.map { it.name.place.town })
    }

    @Test
    fun `albums and files by the start of any word, ignoring case and accents`() {
        assertFinds("kerala TRIP", 3)
        assertFinds("cafe muller", 5)
        assertFinds("Café", 5)
        assertFinds("party", 5)
        assertFinds("erala")
        assertEquals(listOf("Café Müller"), index.search("cafe", today)!!.albums.map { it.name })
    }

    @Test
    fun `Tamil names, whole and part typed`() {
        assertFinds("குடும்பம்", 6)
        assertFinds("குடு", 6)
        assertFinds("பொங்கல்", 6)
    }

    @Test
    fun `several words narrow`() {
        assertFinds("munnar favourite", 3)
        assertFinds("kerala video")
        assertFinds("munnar 28 dec", 3)
    }

    @Test
    fun `type words`() {
        assertFinds("video", 2)
        assertFinds("Videos", 2)
        assertFinds("screenshot", 4)
        assertFinds("fav", 3)
        assertFinds("favorite", 3)
        assertFinds("gif", 5)
        assertFinds("photos", 1, 3, 4, 5, 6, 7, 8)
    }

    @Test
    fun `today, yesterday and weekdays`() {
        assertFinds("today", 1)
        assertFinds("yesterday", 2)
        assertFinds("yest", 2)
        assertFinds("monday", 3)
        assertFinds("Wed", 1, 4)
    }

    @Test
    fun `months, years and days`() {
        assertFinds("December", 1, 2, 3, 4, 6, 7)
        assertFinds("dec", 1, 2, 3, 4, 6, 7)
        assertFinds("2025", 6, 7)
        assertFinds("202", 1, 2, 3, 4, 5, 6, 7)
        assertFinds("December 2026", 1, 2, 3, 4)
        assertFinds("28 December", 3, 6)
        assertFinds("December 28th", 3, 6)
        assertFinds("28 December 2025", 6)
        assertFinds("november", 5)
    }

    @Test
    fun `last week, month and year are the calendar ones before this`() {
        // In the United States weeks start on Sunday: 20 to 26 December.
        assertFinds("last week", 4)
        assertFinds("last w", 4)
        assertFinds("last month", 5)
        assertFinds("last year", 6, 7)
    }

    @Test
    fun `month and weekday names of the phone's language, and English`() {
        val tamil = SearchIndex(items, places, Locale.forLanguageTag("ta-IN"), zone)
        assertEquals(listOf(5L), find("நவம்பர்", tamil))
        assertEquals(listOf(3L), find("திங்கள்", tamil))
        assertEquals(listOf(5L), find("november", tamil))
        val french = SearchIndex(items, places, Locale.FRANCE, zone)
        assertEquals(listOf(3L, 6L), find("28 décembre", french))
        assertEquals(listOf(3L), find("lundi", french))
    }

    @Test
    fun `suggestions are things the library has`() {
        val suggested = index.suggestions
        assertEquals(listOf("Munnar", "Galle"), suggested.places.map { it.name.place.town })
        assertEquals(listOf(2026, 2025), suggested.years)
        assertTrue(suggested.videos && suggested.favourites && suggested.screenshots)
        (suggested.places.map { it.name.place.town } + suggested.years.map { "$it" })
            .forEach { assertTrue(it, find(it).isNotEmpty()) }
        assertEquals(Suggestions(), SearchIndex(emptyList()).suggestions)
    }

    @Test
    fun `people by the start of any word of their name, alone or with other words`() {
        assertEquals(listOf(1L, 3L, 7L), find("amm", known))
        assertEquals(listOf(3L, 6L), find("kumar", known))
        assertEquals(listOf(3L), find("amma appa", known))
        assertEquals(listOf(1L, 3L), find("amma 2026", known))
        assertEquals(listOf(1L, 3L), find("Amma munnar", known))
        assertEquals(emptyList<Long>(), find("mma", known))
        assertEquals(listOf(amma), known.search("am", today)!!.people)
        assertEquals(emptyList<Any>(), known.search("amma 2026", today)!!.people)
        assertEquals("nobody without a list of people", emptyList<Long>(), find("amma"))
    }

    @Test
    fun `named people are suggested, those in the most photos first`() {
        assertEquals(listOf(amma, appa), known.suggestions.people)
        assertEquals(emptyList<Any>(), index.suggestions.people)
        val signs = SearchIndex(items, places, Locale.US, zone, listOf(person(1, "\u2764", items[0])))
        assertEquals(emptyList<Any>(), signs.suggestions.people)
    }

    @Test
    fun `dates, types and names of people are not descriptions`() {
        for (words in listOf("2026", "may", "12 may 2026", "videos", "screenshots 2025", "amma", "Amma 2026", "sunday", "", "?!")) {
            assertEquals(words, false, known.mayDescribe(words, today))
        }
        for (words in listOf("cat", "cat 2026", "sun", "munnar", "cat at the window")) {
            assertEquals(words, true, known.mayDescribe(words, today))
        }
    }

    @Test
    fun `20,000 items answer quickly`() {
        val many: List<MediaItem> = List(20_000) {
            item(it.toLong(), taken(2026, 12, 30) - it * 3_600_000L, path = "Pictures/Album ${it % 50}/")
                .copy(name = "IMG_20261230_$it.jpg")
        }
        val group = PlaceGroup(munnar, many.filter { it.id % 3 == 0L })
        // Six people in a third of the photos each, so most photos show two of them.
        val people = List(6) { who ->
            person(who.toLong(), "Person $who", *many.filter { (it.id + who) % 3 == 0L }.toTypedArray())
        }
        val placed = PlaceIndex(places = listOf(group), ready = true)
        repeat(3) { SearchIndex(many, placed, Locale.US, zone, people) }
        val buildStart = System.nanoTime()
        val big = SearchIndex(many, placed, Locale.US, zone, people)
        val buildMillis = (System.nanoTime() - buildStart) / 1_000_000
        println("index with people: $buildMillis ms")
        assertTrue("building took $buildMillis ms", buildMillis < 2_000)
        val queries = listOf(
            "img", "munnar december 2026", "album 7", "zzzz", "last week video", "28 dec", "person 2", "person munnar",
        )
        repeat(5) { queries.forEach { big.search(it, today) } }
        for (query in queries) {
            val millis = (1..5).minOf {
                val start = System.nanoTime()
                big.search(query, today)
                (System.nanoTime() - start) / 1_000_000
            }
            println("search '$query': $millis ms")
            assertTrue("$query took $millis ms", millis < 100)
        }
    }
}

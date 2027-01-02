package com.dculus.tepal.feature.recap

import com.dculus.tepal.core.faces.FaceCrop
import com.dculus.tepal.core.faces.Person
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.media.MediaState
import com.dculus.tepal.core.media.item
import com.dculus.tepal.core.places.Place
import com.dculus.tepal.core.places.PlaceName
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

private fun at(year: Int, month: Int, day: Int, hour: Int = 12, minute: Int = 0) =
    LocalDateTime.of(year, month, day, hour, minute).toInstant(ZoneOffset.UTC).toEpochMilli()

private fun photos(count: Int, year: Int, month: Int = 6, firstId: Long = year * 10_000L + month * 100L) =
    List(count) { item(firstId + it, at(year, month, 1 + it % 28, it % 24)) }

@RunWith(RobolectricTestRunner::class)
class RulesTest {
    private val today = LocalDate.of(2027, 6, 15)

    private fun dated(items: List<MediaItem>, today: LocalDate = this.today) = dated(items, ZoneOffset.UTC, today)

    private fun place(id: Int, town: String) =
        PlaceName(Place(id, town, null, "India", "IN"), town, null)

    @Test
    fun `a year needs thirty photos, and videos do not count towards them`() {
        val videos = List(5) { item(900L + it, at(2025, 3, 3), video = true) }
        assertEquals(listOf(2026), yearsWithEnough(dated(photos(30, 2026) + photos(29, 2025) + videos)))
    }

    @Test
    fun `in January the year before is offered, and later this year`() {
        val years = listOf(2027, 2026)
        assertEquals(2026, offeredYear(years, LocalDate.of(2027, 1, 1)))
        assertEquals(2026, offeredYear(years, LocalDate.of(2027, 1, 31)))
        assertEquals(2027, offeredYear(years, LocalDate.of(2027, 2, 1)))
        assertEquals(2026, offeredYear(listOf(2026), LocalDate.of(2027, 12, 31)))
        assertEquals(2027, offeredYear(listOf(2027), LocalDate.of(2027, 1, 5)))
        assertEquals(2021, offeredYear(listOf(2021), LocalDate.of(2027, 5, 5)))
        assertNull(offeredYear(emptyList(), LocalDate.of(2027, 5, 5)))
    }

    @Test
    fun `the year of a photo is the one where the phone is`() {
        val items = listOf(item(1, at(2026, 12, 31, 20)))
        assertEquals(2026, dated(items, ZoneOffset.UTC, today)[0].date.year)
        assertEquals(2027, dated(items, ZoneId.of("Asia/Kolkata"), today)[0].date.year)
        assertEquals(2026, dated(items, ZoneId.of("America/New_York"), today)[0].date.year)
    }

    @Test
    fun `the card on Tools has a picture of its year, and there is none without enough photos`() {
        val now = at(2027, 1, 2)
        fun offeredFor(items: List<MediaItem>) =
            offered(count(MediaState.Ready(items), showWhatsApp = false, ZoneOffset.UTC, now))

        val offer = offeredFor(photos(30, 2026))!!
        assertEquals(2026, offer.year)
        assertEquals(2026, LocalDate.ofEpochDay(offer.picture!!.takenAtMillis / 86_400_000).year)
        assertNull(offeredFor(photos(29, 2026)))
    }

    @Test
    fun `a photo without a date or from the future is left out`() {
        assertTrue(dated(listOf(item(1, 0), item(2, at(2031, 1, 1)))).isEmpty())
    }

    @Test
    fun `the WhatsApp setting decides what is counted`() {
        val library = MediaState.Ready(
            photos(30, 2026) + List(3) { item(700L + it, at(2026, 2, 2), path = "Pictures/WhatsApp Images/") },
        )
        val now = at(2027, 1, 3)
        val without = count(library, showWhatsApp = false, ZoneOffset.UTC, now)
        assertEquals(30, without.all.size)
        assertTrue(without.whatsAppLeftOut)
        val with = count(library, showWhatsApp = true, ZoneOffset.UTC, now)
        assertEquals(33, with.all.size)
        assertFalse(with.whatsAppLeftOut)
    }

    @Test
    fun `the numbers of a year`() {
        val june = List(3) { item(10L + it, at(2026, 6, 1, it)) }
        val may = listOf(item(20, at(2026, 5, 5)).copy(isFavourite = true), item(21, at(2026, 5, 6), video = true))
        val other = photos(4, 2025)
        val places = mapOf(10L to place(1, "Munnar"), 11L to place(1, "Munnar"), 20L to place(2, "Madurai"))
        val recap = recap(dated(june + may + other), Period(2026), places, emptyList())

        assertEquals(5, recap.count)
        assertEquals(3, recap.days)
        assertEquals(2, recap.placeCount)
        assertEquals(listOf("Munnar" to 2, "Madurai" to 1), recap.places.map { it.label to it.count })
        assertEquals(1, recap.favourites)
        assertEquals(6, recap.busiest!!.month)
        assertEquals(3, recap.busiest.count)
    }

    @Test
    fun `a month has its own numbers and no busiest month`() {
        val all = dated(photos(40, 2026, 12) + photos(40, 2026, 11))
        val december = recap(all, Period(2026, 12), emptyMap(), emptyList())
        assertEquals(40, december.count)
        assertNull(december.busiest)
        assertEquals(listOf(12, 11), monthsWithEnough(all, 2026))
        assertTrue(december.pictures.all { it.takenAtMillis >= at(2026, 12, 1, 0) })
    }

    @Test
    fun `only named people with photos in the period are counted`() {
        val items = photos(3, 2026)
        val face = FaceCrop(items[0], 0f, 0f, 1f, 1f)
        val people = listOf(
            Person(1, "Amma", face, items),
            Person(2, null, face, items),
            Person(3, "Appa", face, photos(2, 2024)),
            Person(4, "Priya", face, items.take(1)),
        )
        val recap = recap(dated(items), Period(2026), emptyMap(), people)
        assertEquals(listOf("Amma" to 3, "Priya" to 1), recap.people.map { it.name to it.count })
    }

    @Test
    fun `screenshots, scans, videos and saved cards are never pictures`() {
        val base = item(1, at(2026, 1, 1))
        assertTrue(isPictureFor(base))
        assertFalse(isPictureFor(item(2, path = "Pictures/Screenshots/")))
        assertFalse(isPictureFor(base.copy(name = "Screenshot_1.png")))
        assertFalse(isPictureFor(item(3, path = "Documents/")))
        assertFalse(isPictureFor(item(4, video = true)))
        assertFalse(isPictureFor(base.copy(name = "Tepal_recap_2026_edited.jpg")))
    }

    @Test
    fun `favourites come first, then the other months`() {
        val items = photos(10, 2026, 1) + photos(10, 2026, 5) + photos(10, 2026, 9) +
            item(5, at(2026, 1, 20)).copy(isFavourite = true)
        val chosen = choose(dated(items), 3, emptyMap())
        assertEquals(5L, chosen[0].id)
        assertEquals(setOf(1, 5, 9), chosen.map { LocalDate.ofEpochDay(it.takenAtMillis / 86_400_000).monthValue }.toSet())
    }

    @Test
    fun `pictures are spread over places`() {
        val items = List(6) { item(it + 1L, at(2026, 3, it + 1)) }
        val places = items.associate { it.id to place(if (it.id == 6L) 2 else 1, if (it.id == 6L) "Goa" else "Munnar") }
        assertTrue(6L in choose(dated(items), 2, places).map { it.id })
    }

    @Test
    fun `two taken within minutes are never both chosen`() {
        val burst = List(20) { item(it + 1L, at(2026, 3, 3, 10, it)) }
        val chosen = choose(dated(burst), 10, emptyMap())
        assertTrue(chosen.size in 1..4)
        chosen.forEach { a ->
            chosen.filter { it !== a }.forEach { assertTrue(abs(a.takenAtMillis - it.takenAtMillis) >= NEAR_MILLIS) }
        }
    }

    @Test
    fun `twenty thousand items take little time`() {
        val items = List(20_000) { item(it + 1L, at(2026, 1, 1) + it * 1_500_000L) }
        val places = items.associate { it.id to place((it.id % 50).toInt(), "Town ${it.id % 50}") }
        val started = System.nanoTime()
        val all = dated(items)
        recap(all, Period(yearsWithEnough(all).first()), places, emptyList())
        assertTrue((System.nanoTime() - started) / 1_000_000 < 3_000)
    }
}

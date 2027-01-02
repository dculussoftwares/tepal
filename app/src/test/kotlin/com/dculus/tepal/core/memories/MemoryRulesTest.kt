package com.dculus.tepal.core.memories

import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.media.item
import com.dculus.tepal.core.places.Place
import com.dculus.tepal.core.places.PlaceName
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

private val zone: ZoneId = ZoneOffset.UTC

/** A photo taken on [date] at noon, [second] seconds later. */
internal fun taken(id: Long, date: String, second: Long = 0, path: String = "DCIM/Camera/"): MediaItem = item(
    id,
    takenAt = LocalDate.parse(date).atTime(LocalTime.NOON).atZone(zone).toInstant().toEpochMilli() + second * 1_000,
    path = path,
)

internal fun town(name: String, id: Int = name.hashCode()) =
    PlaceName.of(Place(id, name, "Kerala", "IN", "India"), setOf("IN"))

private fun on(date: String, vararg items: MediaItem, names: Map<Long, PlaceName> = emptyMap()) =
    memoriesOf(items.toList(), Today(LocalDate.parse(date), zone), names)

private fun Memories.ids() = list.map { memory -> memory.items.map { it.id } }

@RunWith(RobolectricTestRunner::class)
class MemoryRulesTest {
    @Test
    fun `today's date in earlier years, one memory a year, the newest year first`() {
        val memories = on(
            "2027-01-02",
            taken(1, "2027-01-02"),
            taken(2, "2026-01-02", 60),
            taken(3, "2026-01-02"),
            taken(4, "2022-01-02"),
            taken(5, "2026-01-03"),
            taken(6, "2026-02-02"),
        )

        assertFalse(memories.week)
        assertEquals(listOf(1, 5), memories.list.map { it.yearsAgo })
        assertEquals(listOf(listOf(3L, 2L), listOf(4L)), memories.ids())
    }

    @Test
    fun `without a real date taken, and screenshots, are left out`() {
        val memories = on(
            "2027-01-02",
            taken(1, "2026-01-02").copy(hasDateTaken = false),
            taken(2, "2026-01-02", path = "Pictures/Screenshots/"),
            taken(3, "2026-01-02").copy(name = "Screenshot_1.png"),
        )

        assertEquals(Memories(), memories)
    }

    @Test
    fun `a photo copied from an old phone counts once its date was read from the file`() {
        val copied = taken(1, "2026-01-02").copy(hasDateTaken = false, dateFromFile = true)

        assertEquals(listOf(listOf(1L)), on("2027-01-02", copied).ids())
    }

    @Test
    fun `29 February comes on 29 February, and on the 28th of a year without one`() {
        val leap = arrayOf(taken(1, "2024-02-29"))

        assertEquals(listOf(listOf(1L)), on("2028-02-29", *leap).ids())
        assertEquals(listOf(listOf(1L)), on("2027-02-28", *leap).ids())
        // In a year with a 29th, the 28th is not yet the day: only the week around it finds it.
        assertTrue(on("2028-02-28", *leap).week)
        // On 29 February itself, the 28th of earlier years does not count as today.
        assertTrue(on("2028-02-29", taken(2, "2026-02-28")).week)
    }

    @Test
    fun `the time zone decides which day a photo was taken on`() {
        // 2 January, 20:00 in UTC is already 3 January in India.
        val late = item(1, takenAt = java.time.Instant.parse("2026-01-02T20:00:00Z").toEpochMilli())
        fun memories(zone: String, date: String) =
            memoriesOf(listOf(late), Today(LocalDate.parse(date), ZoneId.of(zone)), emptyMap())

        assertFalse(memories("UTC", "2027-01-02").week)
        assertFalse(memories("Asia/Kolkata", "2027-01-03").week)
        assertTrue(memories("Asia/Kolkata", "2027-01-02").week)
    }

    @Test
    fun `with nothing today, three days either side make This week, over New Year too`() {
        val memories = on(
            "2027-01-02",
            taken(1, "2025-12-30"),
            taken(2, "2026-01-05"),
            taken(3, "2026-01-06"),
            taken(4, "2025-12-29"),
            // Last week, not a year ago.
            taken(5, "2026-12-31"),
        )

        assertTrue(memories.week)
        assertEquals(listOf(listOf(1L, 2L)), memories.ids())
        assertEquals(1, memories.list.single().yearsAgo)
    }

    @Test
    fun `nothing near today gives nothing`() {
        assertEquals(Memories(), on("2027-01-02", taken(1, "2025-06-01")))
    }

    @Test
    fun `a burst is shown once, and a long day in part`() {
        assertEquals(listOf(0L, 40L), spaced(listOf(0L, 5L, 29L, 40L).map { taken(it, "2026-01-02", it) }).map { it.id })

        val many = (0L..99L).map { taken(it, "2026-01-02", it * 60) }
        val shown = spaced(many).map { it.id }
        assertEquals(MOST_SHOWN, shown.size)
        assertEquals(0L, shown.first())
        assertEquals(99L, shown.last())
    }

    @Test
    fun `a favourite is the picture of its memory`() {
        val memories = on(
            "2027-01-02",
            taken(1, "2026-01-02"),
            taken(2, "2026-01-02", 60).copy(isFavourite = true),
            taken(3, "2026-01-02", 120),
        )

        assertEquals(2L, memories.list.single().cover.id)
    }

    @Test
    fun `a place is named only when most of the photos have it`() {
        val photos = arrayOf(taken(1, "2026-01-02"), taken(2, "2026-01-02", 60), taken(3, "2026-01-02", 120))
        fun place(vararg names: Pair<Long, PlaceName>) = on("2027-01-02", *photos, names = mapOf(*names)).list.single().place

        assertEquals("Munnar", place(1L to town("Munnar"), 2L to town("Munnar")))
        assertEquals("Kerala", place(1L to town("Munnar"), 2L to town("Kochi")))
        assertEquals(null, place(1L to town("Munnar")))
    }
}

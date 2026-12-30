package com.dculus.tepal.feature.photos

import com.dculus.tepal.core.media.item
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TimelineTest {
    private fun utc(text: String) = LocalDateTime.parse(text).toInstant(ZoneOffset.UTC).toEpochMilli()

    private fun timeline(zone: String, vararg times: String) =
        Timeline.of(times.mapIndexed { i, t -> item(i + 1L, takenAt = utc(t)) }, ZoneId.of(zone))

    private fun Timeline.dayCounts() = days.map { it.date to it.items.size }

    @Test
    fun `days are the days of the device's time zone`() {
        val times = arrayOf("2025-03-10T20:00:00", "2025-03-10T17:00:00")

        assertEquals(listOf(LocalDate.of(2025, 3, 10) to 2), timeline("UTC", *times).dayCounts())
        // 01:30 and 22:30 in India.
        assertEquals(
            listOf(LocalDate.of(2025, 3, 11) to 1, LocalDate.of(2025, 3, 10) to 1),
            timeline("Asia/Kolkata", *times).dayCounts(),
        )
    }

    @Test
    fun `the short day when clocks go forward keeps its limits`() {
        // Berlin, 30 March 2025 is 23 hours: from 23:00 UTC on the 29th to 22:00 UTC on the 30th.
        val timeline = timeline(
            "Europe/Berlin",
            "2025-03-30T22:00:00",
            "2025-03-30T21:59:59",
            "2025-03-29T23:00:00",
            "2025-03-29T22:59:59",
        )

        assertEquals(
            listOf(
                LocalDate.of(2025, 3, 31) to 1,
                LocalDate.of(2025, 3, 30) to 2,
                LocalDate.of(2025, 3, 29) to 1,
            ),
            timeline.dayCounts(),
        )
    }

    @Test
    fun `the long day when clocks go back keeps its limits`() {
        // Berlin, 26 October 2025 is 25 hours: from 22:00 UTC on the 25th to 23:00 UTC on the 26th.
        val timeline = timeline(
            "Europe/Berlin",
            "2025-10-26T23:00:00",
            "2025-10-26T22:59:59",
            "2025-10-25T22:00:00",
            "2025-10-25T21:59:59",
        )

        assertEquals(
            listOf(
                LocalDate.of(2025, 10, 27) to 1,
                LocalDate.of(2025, 10, 26) to 2,
                LocalDate.of(2025, 10, 25) to 1,
            ),
            timeline.dayCounts(),
        )
    }

    @Test
    fun `a day that has no midnight is still one day`() {
        // Santiago skips from 00:00 to 01:00 on 7 September 2025.
        val timeline = timeline("America/Santiago", "2025-09-07T12:00:00", "2025-09-07T04:00:00", "2025-09-07T03:59:59")

        assertEquals(
            listOf(LocalDate.of(2025, 9, 7) to 2, LocalDate.of(2025, 9, 6) to 1),
            timeline.dayCounts(),
        )
    }

    @Test
    fun `a date never appears twice when clocks go back across midnight`() {
        // Newfoundland, 7 November 2010: 00:01 became 23:01 on the 6th, at 02:31 UTC.
        val timeline = timeline(
            "America/St_Johns",
            "2010-11-07T02:40:00", // 23:10 on the 6th, after the change
            "2010-11-07T02:35:00", // 23:05 on the 6th
            "2010-11-07T02:30:30", // 00:00 on the 7th, before the change
            "2010-11-07T01:00:00", // 22:30 on the 6th
        )

        // Without care this would read 6th, 7th, 6th, and two headers would share a key.
        assertEquals(listOf(LocalDate.of(2010, 11, 6) to 4), timeline.dayCounts())
    }

    @Test
    fun `months and years gather their days, and the same month of two years stays apart`() {
        val timeline = timeline(
            "UTC",
            "2026-01-02T10:00:00",
            "2026-01-01T10:00:00",
            "2025-12-31T10:00:00",
            "2025-01-01T10:00:00",
        )

        assertEquals(
            listOf(YearMonth.of(2026, 1) to 2, YearMonth.of(2025, 12) to 1, YearMonth.of(2025, 1) to 1),
            timeline.months.map { it.month to it.items.size },
        )
        assertEquals(listOf(2026 to 2, 2025 to 2), timeline.years.map { it.year to it.items.size })
        assertEquals(1, timeline.firstMonthOf(2025))
        assertEquals(2, timeline.firstDayOf(YearMonth.of(2025, 12)))
    }

    @Test
    fun `items without a date are grouped last, not in 1970`() {
        val items = listOf(item(1, takenAt = utc("2025-05-05T05:00:00")), item(2, takenAt = 0), item(3, takenAt = 0))

        val timeline = Timeline.of(items, ZoneOffset.UTC)

        assertEquals(listOf(1, 2), timeline.days.map { it.items.size })
        assertNull(timeline.days.last().date)
        assertNull(timeline.months.last().month)
        assertNull(timeline.years.last().year)
    }

    @Test
    fun `the grid index knows each day's header and the mosaic block`() {
        // Ten items on the newest day, two on the one before.
        val items = (1L..10L).map { item(it, utc("2025-05-05T12:00:00") - it) } +
            listOf(item(11, utc("2025-05-01T12:00:00")), item(12, utc("2025-05-01T11:00:00")))
        val days = Timeline.of(items, ZoneOffset.UTC).days

        // Banner, header, mosaic (3 items), 7 tiles; then header, 2 tiles.
        val index = DaysIndex(days, columns = 3, leading = 1)
        assertEquals(0, index.mosaicDay)
        assertEquals(1, index.headerOfDay(0))
        assertEquals(10, index.headerOfDay(1))
        assertNull(index.dayAt(0))
        assertEquals(days[0], index.dayAt(9))
        assertEquals(days[1], index.dayAt(12))

        // Wider screens have no mosaic, so every item takes its own cell.
        val wide = DaysIndex(days, columns = 5, leading = 0)
        assertEquals(-1, wide.mosaicDay)
        assertEquals(11, wide.headerOfDay(1))
    }

    @Test
    fun `a newest day with few items leaves the mosaic to the next day that has enough`() {
        val items = listOf(item(1, utc("2025-05-09T12:00:00")), item(2, utc("2025-05-09T11:00:00"))) +
            (3L..12L).map { item(it, utc("2025-05-05T12:00:00") - it) } +
            item(13, utc("2025-05-01T12:00:00"))
        val index = DaysIndex(Timeline.of(items, ZoneOffset.UTC).days, columns = 3, leading = 0)

        assertEquals(1, index.mosaicDay)
        // Header, 2 tiles; header, mosaic (3 items), 7 tiles.
        assertEquals(3, index.headerOfDay(1))
        assertEquals(12, index.headerOfDay(2))
    }

    @Test
    fun `covers come from across the month`() {
        val items = (1L..100L).map { item(it) }

        assertEquals(listOf(1L, 26L, 51L, 76L), coversOf(items).map { it.id })
        assertEquals(2, coversOf(items.take(2)).size)
    }
}

package com.dculus.tepal.feature.photos

import com.dculus.tepal.core.media.MediaItem
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/** A null date means Android has none for these items. */
data class DayGroup(val date: LocalDate?, val items: List<MediaItem>)

data class MonthGroup(val month: YearMonth?, val items: List<MediaItem>)

data class YearGroup(val year: Int?, val items: List<MediaItem>)

/** The library by day, month and year, newest first. Compared by identity: it can be very large. */
class Timeline(
    /** Newest first: the order the Days grid shows them in. */
    val items: List<MediaItem>,
    val days: List<DayGroup>,
    val months: List<MonthGroup>,
    val years: List<YearGroup>,
    val count: Int,
) {
    /** Where a month's newest day is in [days]. */
    fun firstDayOf(month: YearMonth?): Int =
        days.indexOfFirst { it.date?.let(YearMonth::from) == month }.coerceAtLeast(0)

    /** Where a year's newest month is in [months]. */
    fun firstMonthOf(year: Int?): Int = months.indexOfFirst { it.month?.year == year }.coerceAtLeast(0)

    companion object {
        /** [items] must be newest first. The groups are views of it, not copies. */
        fun of(items: List<MediaItem>, zone: ZoneId): Timeline {
            val days = daysOf(items, zone)
            val months = merge(items, days, { it.date?.let(YearMonth::from) }, ::MonthGroup)
            val years = merge(items, days, { it.date?.year }, ::YearGroup)
            return Timeline(items, days, months, years, items.size)
        }

        private fun daysOf(items: List<MediaItem>, zone: ZoneId): List<DayGroup> {
            val days = ArrayList<DayGroup>()
            var start = 0
            var date: LocalDate? = null
            // The current day's limits, so most items need no calendar arithmetic. Days are not
            // always 24 hours long, so both ends come from the zone.
            var from = 0L
            var until = 0L
            items.forEachIndexed { i, item ->
                val at = item.takenAtMillis
                val same = if (at <= 0) i > 0 && date == null else at >= from && at < until
                // Where clocks went back across midnight, a day can seem to come back. It stays with
                // the day already open, so that no date appears twice.
                val day = if (same || at <= 0) null else Instant.ofEpochMilli(at).atZone(zone).toLocalDate()
                val open = date
                if (!same && (day == null || open == null || day < open)) {
                    if (i > start) days += DayGroup(date, items.subList(start, i))
                    start = i
                    if (day == null) {
                        date = null
                        from = 0
                        until = 0
                    } else {
                        date = day
                        from = day.atStartOfDay(zone).toInstant().toEpochMilli()
                        until = day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
                    }
                }
            }
            if (items.size > start) days += DayGroup(date, items.subList(start, items.size))
            return days
        }

        private fun <K, G> merge(
            items: List<MediaItem>,
            days: List<DayGroup>,
            key: (DayGroup) -> K,
            group: (K, List<MediaItem>) -> G,
        ): List<G> {
            val groups = ArrayList<G>()
            var start = 0
            var end = 0
            days.forEachIndexed { i, day ->
                end += day.items.size
                val current = key(day)
                if (i == days.lastIndex || key(days[i + 1]) != current) {
                    groups += group(current, items.subList(start, end))
                    start = end
                }
            }
            return groups
        }
    }
}

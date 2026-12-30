package com.dculus.tepal.feature.bin

import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DaysLeftTest {
    private val kolkata = ZoneId.of("Asia/Kolkata")

    private fun at(text: String, zone: ZoneId) = LocalDateTime.parse(text).atZone(zone).toInstant()

    private fun days(now: String, expires: String, zone: ZoneId = kolkata) =
        daysLeft(at(expires, zone).epochSecond, at(now, zone).toEpochMilli(), zone)

    @Test
    fun `just binned has thirty days`() {
        assertEquals(30, days("2026-12-01T10:00", "2026-12-31T10:00"))
    }

    @Test
    fun `counts dates, not spans of 24 hours`() {
        assertEquals(1, days("2026-12-30T23:59", "2026-12-31T00:01"))
        assertEquals(1, days("2026-12-30T00:01", "2026-12-31T23:59"))
    }

    @Test
    fun `the last day is zero, and so is one that is overdue`() {
        assertEquals(0, days("2026-12-31T00:00", "2026-12-31T23:00"))
        assertEquals(0, days("2027-01-03T12:00", "2026-12-31T23:00"))
    }

    @Test
    fun `follows the date where the person is`() {
        val expires = at("2026-12-31T02:00", ZoneOffset.UTC).epochSecond
        val now = at("2026-12-30T20:00", ZoneOffset.UTC).toEpochMilli()

        assertEquals(1, daysLeft(expires, now, ZoneOffset.UTC))
        // Already the 31st there, and it still is when the item goes.
        assertEquals(0, daysLeft(expires, now, kolkata))
        // Still the 30th there for both.
        assertEquals(0, daysLeft(expires, now, ZoneId.of("America/Los_Angeles")))
    }

    @Test
    fun `a day of 23 hours is still one day`() {
        assertEquals(1, days("2026-03-07T12:00", "2026-03-08T12:00", ZoneId.of("America/New_York")))
    }

    @Test
    fun `nothing is said when Android gives no time`() {
        assertNull(daysLeft(null, 0, kolkata))
    }
}

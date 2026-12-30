package com.dculus.tepal.feature.viewer

import java.util.GregorianCalendar
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
class ViewerFormatsTest {
    private fun at(year: Int) = GregorianCalendar(year, 11, 28, 12, 40).timeInMillis

    @Test
    fun `durations`() {
        assertEquals("0:00", formatDuration(-5, Locale.UK))
        assertEquals("0:09", formatDuration(9_999, Locale.UK))
        assertEquals("12:05", formatDuration(725_000, Locale.UK))
        assertEquals("1:02:03", formatDuration(3_723_000, Locale.UK))
    }

    @Test
    fun `the year appears only for other years`() {
        assertFalse("2026" in dayTitle(at(2026), Locale.UK, nowMillis = at(2026)))
        assertTrue("2025" in dayTitle(at(2025), Locale.UK, nowMillis = at(2026)))
    }

    @Test
    @Config(qualifiers = "fr")
    fun `the day is written in the person's language`() {
        val title = dayTitle(at(2026), Locale.FRANCE, nowMillis = at(2026))

        assertTrue(title, "lundi" in title && "décembre" in title)
    }
}

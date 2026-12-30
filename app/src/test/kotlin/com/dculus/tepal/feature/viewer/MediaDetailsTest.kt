package com.dculus.tepal.feature.viewer

import androidx.exifinterface.media.ExifInterface
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaDetailsTest {
    private fun details(vararg tags: Pair<String, String>) = cameraDetails(mapOf(*tags)::get)

    @Test
    fun `reads fractions and decimals`() {
        assertEquals(1.79, parseExifNumber("179/100")!!, 1e-9)
        assertEquals(0.03, parseExifNumber("0.03")!!, 1e-9)
        assertEquals(1284.0, parseExifNumber("1284, 1284")!!, 1e-9)
    }

    @Test
    fun `zero denominators and nonsense give nothing`() {
        for (bad in listOf("1/0", "0/0", "", "abc", "1/x", "NaN", "Infinity", "1e999", null)) {
            assertNull("$bad", parseExifNumber(bad))
        }
    }

    @Test
    fun `missing tags leave every field empty`() {
        assertTrue(details().isEmpty)
    }

    @Test
    fun `huge, negative and zero values are dropped`() {
        val result = details(
            ExifInterface.TAG_FOCAL_LENGTH to "999999999/1",
            ExifInterface.TAG_F_NUMBER to "0/1",
            ExifInterface.TAG_EXPOSURE_TIME to "-1",
            ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY to "99999999999999999999",
            ExifInterface.TAG_EXPOSURE_BIAS_VALUE to "5000/1",
            ExifInterface.TAG_FLASH to "junk",
            ExifInterface.TAG_MAKE to "   ",
        )

        assertTrue("$result", result.isEmpty)
    }

    @Test
    fun `does not repeat the maker in the camera name`() {
        assertEquals(
            "Canon EOS 80D",
            details(ExifInterface.TAG_MAKE to "Canon", ExifInterface.TAG_MODEL to "Canon EOS 80D").name,
        )
        assertEquals(
            "Google Pixel 10",
            details(ExifInterface.TAG_MAKE to "Google", ExifInterface.TAG_MODEL to "Pixel 10").name,
        )
    }

    @Test
    fun `an absurdly long camera name is cut`() {
        assertEquals(60, details(ExifInterface.TAG_MODEL to "x".repeat(100_000)).name!!.length)
    }

    @Test
    fun `flash is read from the lowest bit`() {
        assertEquals(false, details(ExifInterface.TAG_FLASH to "16").flashFired)
        assertEquals(true, details(ExifInterface.TAG_FLASH to "25").flashFired)
    }

    @Test
    fun `exposure reads as a fraction when short and as seconds when long`() {
        assertEquals(true to "33", formatExposure(0.0303, Locale.UK))
        assertEquals(false to "2.5", formatExposure(2.5, Locale.UK))
    }

    @Test
    fun `exposure bias keeps its sign and never shows minus zero`() {
        assertEquals("0", formatExposureBias(-0.01, Locale.UK))
        assertEquals("+0.3", formatExposureBias(0.333, Locale.UK))
        assertEquals("−1", formatExposureBias(-1.0, Locale.UK))
    }

    @Test
    fun `numbers follow the person's language`() {
        assertEquals("1,79", formatAperture(1.79, Locale.GERMANY))
    }

    @Test
    fun `megapixels don't overflow and are left out when meaningless`() {
        assertEquals("16", megapixels(3456, 4608, Locale.UK))
        assertEquals("4611686", megapixels(Int.MAX_VALUE, Int.MAX_VALUE, Locale.UK)?.take(7))
        assertNull(megapixels(0, 4608, Locale.UK))
        assertNull(megapixels(32, 32, Locale.UK))
    }

    @Test
    fun `type names`() {
        assertEquals("JPEG", typeName("image/jpeg"))
        assertEquals("MOV", typeName("video/quicktime"))
        assertNull(typeName("image/*"))
        assertNull(typeName(""))
    }

    @Test
    fun `coordinates out of range or zero are not a place`() {
        assertNull(Coordinates.of(0.0, 0.0))
        assertNull(Coordinates.of(91.0, 10.0))
        assertNull(Coordinates.of(Double.NaN, 10.0))
        assertEquals(Coordinates(10.0889, 77.0595), Coordinates.parseIso6709("+10.0889+077.0595/"))
        assertNull(Coordinates.parseIso6709("somewhere"))
    }

    @Test
    fun `the histogram puts dark pixels on the left and bright on the right`() {
        val bars = histogramOf(IntArray(10) { 0xFF000000.toInt() } + IntArray(5) { -1 })!!

        assertEquals(1f, bars.first())
        assertTrue(bars.last() > 0.4f)
        assertEquals(0f, bars[bars.size / 2])
        assertNull(histogramOf(IntArray(0)))
    }
}

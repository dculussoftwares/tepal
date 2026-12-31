package com.dculus.tepal.core.places

import java.io.EOFException
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class PlaceLookupTest {
    private fun PlaceLookup.town(latitude: Double, longitude: Double) =
        nearest(Coordinates(latitude, longitude))?.town

    @Test
    fun `the bundled list names Indian towns as people write them`() {
        val places = bundledPlaces()
        fun name(latitude: Double, longitude: Double) =
            places.nearest(Coordinates(latitude, longitude))?.let { PlaceName.of(it, setOf("IN")).label }

        assertEquals("Munnar, Kerala", name(10.0889, 77.0595))
        assertEquals("Madurai, Tamil Nadu", name(9.9252, 78.1198))
        assertEquals("Kodaikanal, Tamil Nadu", name(10.2381, 77.4892))
        assertEquals("Alappuzha, Kerala", name(9.4981, 76.3388))
        assertEquals("Bengaluru, Karnataka", name(12.9716, 77.5946))
    }

    @Test
    fun `the bundled list works abroad and says nothing far from any town`() {
        val places = bundledPlaces()

        assertEquals("Paris", places.town(48.8566, 2.3522))
        assertNull("the middle of the Indian Ocean", places.town(-30.0, 80.0))
        assertNull("the South Pole", places.town(-90.0, 0.0))
        assertNull("the North Pole", places.town(90.0, 180.0))
    }

    @Test
    fun `a town across the antimeridian is found from either side`() {
        val places = placesOf(Town("East", 0.0, 179.9), Town("West", 40.0, -179.9))

        assertEquals("East", places.town(0.0, -179.9))
        assertEquals("West", places.town(40.0, 179.9))
        assertEquals("West", places.town(40.0, 180.0))
        assertEquals("West", places.town(40.0, -180.0))
    }

    @Test
    fun `near a pole every longitude is close`() {
        val places = placesOf(Town("North", 89.9, 0.0), Town("South", -89.9, 90.0))

        assertEquals("North", places.town(89.9, 180.0))
        assertEquals("North", places.town(90.0, -97.0))
        assertEquals("South", places.town(-89.9, -90.0))
    }

    @Test
    fun `nothing is named beyond the limit`() {
        val places = placesOf(Town("Only", 0.0, 10.0, people = 20_000_000))

        assertEquals("Only", places.town(0.35, 10.0))
        assertNull(places.town(0.37, 10.0))
    }

    @Test
    fun `a notable town wins over a hamlet that is only a little nearer`() {
        val places = placesOf(Town("Hamlet", 10.0, 77.0, people = 1_000), Town("Town", 10.03, 77.0, people = 70_000))

        assertEquals("Town", places.town(10.01, 77.0))
    }

    @Test
    fun `a small place the photo is in wins over a city some way off`() {
        val places = placesOf(Town("Village", 10.0, 77.0, people = 2_000), Town("City", 10.15, 77.0, people = 9_000_000))

        assertEquals("Village", places.town(10.0, 77.0))
    }

    @Test
    fun `positions that are no position are refused before any search`() {
        assertNull(Coordinates.of(0.0, 0.0))
        assertNull(Coordinates.of(91.0, 0.0))
        assertNull(Coordinates.of(0.0, 181.0))
        assertNull(Coordinates.of(Double.NaN, 10.0))
        assertNull(Coordinates.of(10.0, Double.POSITIVE_INFINITY))
    }

    @Test
    fun `a cut-off list is an end of file error`() {
        val whole = File("src/main/assets/places.bin").readBytes()

        for (length in listOf(0, 3, 4, 10, whole.size / 2, whole.size - 1)) {
            assertThrows("cut at $length bytes", EOFException::class.java) {
                PlaceLookup.read(whole.copyOf(length).inputStream())
            }
        }
    }
}

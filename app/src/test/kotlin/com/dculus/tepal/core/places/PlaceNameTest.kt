package com.dculus.tepal.core.places

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlaceNameTest {
    private fun place(id: Int, town: String, region: String? = "Kerala", country: String = "India", code: String = "IN") =
        Place(id, town, region, code, country)

    private val home = setOf("IN")
    private val munnar = PlaceName.of(place(1, "Munnar"), home)
    private val kochi = PlaceName.of(place(2, "Kochi"), home)
    private val madurai = PlaceName.of(place(3, "Madurai", "Tamil Nadu"), home)

    @Test
    fun `the state at home, the country abroad`() {
        assertEquals("Munnar, Kerala", munnar.label)
        assertEquals("Munnar, India", PlaceName.of(place(1, "Munnar"), setOf("GB")).label)
        assertEquals("Kerala, India", PlaceName.of(place(1, "Munnar"), setOf("GB")).regionLabel)
        assertEquals("Delhi", PlaceName.of(place(4, "Delhi", "Delhi"), home).label)
        assertEquals("Town", PlaceName.of(place(5, "Town", null), home).label)
        assertEquals("Singapore", PlaceName.of(place(6, "Singapore", null, "Singapore", "SG"), home).label)
    }

    private fun common(vararg names: PlaceName) =
        commonPlace(
            names.indices.map { it.toLong() }.asSequence() + 99L,
            names.withIndex().associate { it.index.toLong() to it.value },
        )

    @Test
    fun `the town most located photos share, else their state, else nothing`() {
        assertEquals("Munnar, Kerala", common(munnar, munnar, kochi))
        assertEquals("unlocated photos do not count", "Munnar, Kerala", common(munnar))
        assertEquals("half is not most", "Kerala", common(munnar, kochi))
        assertEquals("Kerala", common(munnar, kochi, madurai))
        assertNull(common(munnar, madurai))
        assertNull(common())
    }
}

package com.dculus.tepal.feature.viewer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ViewerItemsTest {
    private val old = listOf(item(1), item(2), item(3))

    @Test
    fun `nothing left means close`() {
        assertNull(nextCurrent(old, emptyList(), currentId = 2))
    }

    @Test
    fun `a completely different list keeps the same position`() {
        assertEquals(8L, nextCurrent(old, listOf(item(7), item(8)), currentId = 2))
    }

    @Test
    fun `a large library keeps its place`() {
        val large = (1L..20_000L).map { item(it) }

        assertEquals(10_001L, nextCurrent(large, large.filter { it.id != 10_000L }, currentId = 10_000))
    }

    @Test
    fun `the viewer route keeps its source`() {
        val source = ViewerSource.Album(camera)

        assertEquals(source, ViewerRoute.of(source, startId = 4).source)
        assertEquals(ViewerSource.Place(9), ViewerRoute.of(ViewerSource.Place(9), 1).source)
        assertEquals(ViewerSource.Favourites, ViewerRoute.of(ViewerSource.Favourites, 1).source)
    }
}

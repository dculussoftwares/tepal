package com.dculus.tepal.core.clearer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TilesTest {
    @Test
    fun `tiles cover every pixel, and no tile is wasted`() {
        for (width in listOf(1, 100, CORE, CORE + 1, 408, 409, 640, 1920)) for (height in listOf(1, 208, 800)) {
            val tiles = tilesFor(width, height)
            assertEquals(0, tiles.first().left)
            assertTrue("$width", tiles.maxOf { it.left } + CORE >= width && tiles.maxOf { it.top } + CORE >= height)
            assertTrue("$width", tiles.all { (it.left == 0 || it.left + FADE < width) && (it.top == 0 || it.top + FADE < height) })
            val lefts = tiles.map { it.left }.distinct()
            assertTrue(lefts.zipWithNext().all { (a, b) -> a + CORE - b == FADE })
            // What a tile fades into was made before it.
            assertEquals(tiles.sortedWith(compareBy(Tile::top, Tile::left)), tiles)
        }
    }

    @Test
    fun `small faces are treated most gently`() {
        assertEquals(GENTLE_STRENGTH, strengthFor(12f), 0f)
        assertEquals(GENTLE_STRENGTH, strengthFor(56f), 0f)
        assertTrue(strengthFor(70f) > GENTLE_STRENGTH)
        assertEquals(strengthFor(96f), strengthFor(400f), 0f)
        assertTrue(strengthFor(400f) < FULL_STRENGTH)
    }

    @Test
    fun `the strength is low on the whole face and rises smoothly around it`() {
        val into = FloatArray(TILE * TILE)
        strengths(listOf(FaceArea(100f, 90f, 30f, 40f)), 0, 0, into)
        fun at(x: Int, y: Int) = into[y * TILE + x]

        for ((x, y) in listOf(115 to 110, 101 to 110, 115 to 91, 115 to 129, 103 to 95, 127 to 125)) {
            assertEquals("$x $y", GENTLE_STRENGTH, at(x, y), 0.01f)
        }
        assertEquals(FULL_STRENGTH, at(180, 110), 0f)
        assertEquals(FULL_STRENGTH, at(0, 0), 0f)
        val steps = (115..160).map { at(it, 110) }
        assertTrue(steps.zipWithNext().all { (a, b) -> b >= a && b - a < 0.11f })
    }

    @Test
    fun `a face counts in every tile it reaches, and the gentler of two wins`() {
        val into = FloatArray(TILE * TILE)
        strengths(listOf(FaceArea(290f, 290f, 20f, 20f)), 280, 280, into)
        assertEquals(GENTLE_STRENGTH, into[20 * TILE + 20], 0.01f)
        strengths(listOf(FaceArea(290f, 290f, 20f, 20f)), 24, 24, into)
        assertTrue(into.all { it == FULL_STRENGTH })

        strengths(listOf(FaceArea(50f, 50f, 120f, 120f), FaceArea(100f, 100f, 20f, 20f)), 0, 0, into)
        assertEquals(GENTLE_STRENGTH, into[110 * TILE + 110], 0.01f)
    }

    @Test
    fun `when nobody could look for faces, everything is treated gently`() {
        val into = FloatArray(TILE * TILE)
        strengths(null, 0, 0, into)
        assertTrue(into.all { it == GENTLE_STRENGTH })
    }

    @Test
    fun `half the cores work, and one on a phone with little memory`() {
        assertEquals(listOf(1, 1, 2, 4, 4), listOf(1, 2, 4, 8, 12).map { atOnce(it, false) })
        assertEquals(1, atOnce(8, true))
    }
}

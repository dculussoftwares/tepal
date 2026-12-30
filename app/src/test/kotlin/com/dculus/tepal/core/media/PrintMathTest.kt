package com.dculus.tepal.core.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class PrintMathTest {
    private fun picture(width: Int = 90, height: Int = 90, grey: (x: Int, y: Int) -> Int): IntArray =
        IntArray(width * height) { i ->
            val g = grey(i % width, i / width).coerceIn(0, 255)
            (0xFF shl 24) or (g shl 16) or (g shl 8) or g
        }

    private fun look(width: Int = 90, height: Int = 90, grey: (Int, Int) -> Int) =
        lookOf(picture(width, height, grey), width, height)

    @Test
    fun `a flat picture has no hashes, whatever its colour`() {
        for (level in listOf(0, 128, 255)) {
            val look = look { _, _ -> level }
            assertEquals(0L, look.across)
            assertEquals(0L, look.down)
            assertEquals(level * 0x010101, look.colour)
        }
        // Sensor noise on a black frame is not detail.
        assertEquals(0L, look { x, y -> (x * 7 + y * 13) % 5 }.across)
    }

    @Test
    fun `brightening to the right sets every across bit and no down bit`() {
        val look = look { x, _ -> x * 2 }
        assertEquals(-1L, look.across)
        assertEquals(0L, look.down)
    }

    @Test
    fun `the same picture at another size hashes the same`() {
        val small = look(90, 90) { x, y -> if ((x / 30 + y / 30) % 2 == 0) 40 else 200 }
        val large = look(360, 360) { x, y -> if ((x / 120 + y / 120) % 2 == 0) 40 else 200 }
        assertEquals(small, large)
        assertNotEquals(small, look { x, y -> if ((x / 45 + y / 15) % 2 == 0) 40 else 200 })
    }

    @Test
    fun `a picture smaller than the grid is still read`() {
        assertNotEquals(0L, look(3, 2) { x, _ -> x * 100 }.across)
    }
}

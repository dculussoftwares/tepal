package com.dculus.tepal.core.faces

import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.sin
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FaceMathTest {
    private val output = FloatArray(FINDER_ROWS * FINDER_COLUMNS)

    /** Writes what the finder says when cell [column], [line] of the grid with [stride] sees a face. */
    private fun report(stride: Int, column: Int, line: Int, surely: Float, across: Float, down: Float) {
        val before = listOf(8, 16, 32).takeWhile { it != stride }.sumOf { (640 / it) * (640 / it) }
        val at = (before + line * (640 / stride) + column) * FINDER_COLUMNS
        output[at] = surely
        output[at + 1] = surely
        output[at + 2] = 0.5f
        output[at + 3] = 0.25f
        output[at + 4] = ln(across / stride)
        output[at + 5] = ln(down / stride)
        for (i in 0 until 10) output[at + 6 + i] = i.toFloat() / 10
    }

    @Test
    fun `a face is where its grid cell says`() {
        report(stride = 16, column = 10, line = 20, surely = 0.9f, across = 80f, down = 100f)

        val face = facesIn(output, 0.7f).single()

        assertEquals(10.5f * 16 - 40, face.x, 0.01f)
        assertEquals(20.25f * 16 - 50, face.y, 0.01f)
        assertEquals(80f, face.width, 0.01f)
        assertEquals(100f, face.height, 0.01f)
        assertEquals(0.9f, face.score, 0.001f)
        assertEquals(10f * 16, face.points[0], 0.01f)
        assertEquals(20.1f * 16, face.points[1], 0.01f)
        assertEquals(10.8f * 16, face.points[8], 0.01f)
    }

    @Test
    fun `of several reports of one face the surest stays, and a neighbour is another face`() {
        report(8, 40, 40, surely = 0.8f, across = 100f, down = 100f)
        report(8, 41, 40, surely = 0.95f, across = 100f, down = 100f)
        report(16, 20, 21, surely = 0.75f, across = 110f, down = 100f)
        report(32, 14, 10, surely = 0.9f, across = 100f, down = 100f)

        assertEquals(listOf(0.95f, 0.9f), facesIn(output, 0.7f).map { it.score })
    }

    @Test
    fun `unsure and broken reports are left out`() {
        report(8, 1, 1, surely = 0.6f, across = 50f, down = 50f)
        report(8, 40, 1, surely = Float.NaN, across = 50f, down = 50f)
        report(8, 60, 1, surely = 0.9f, across = Float.POSITIVE_INFINITY, down = 50f)

        assertEquals(0, facesIn(output, 0.7f).size)
    }

    @Test
    fun `a face cut by the edge of a tile gives way to the whole one`() {
        val whole = FoundFace(100f, 100f, 60f, 60f, 0.9f, FloatArray(10))
        val part = FoundFace(100f, 100f, 15f, 60f, 0.8f, FloatArray(10))

        assertEquals(listOf(whole), withoutRepeats(listOf(part, whole)))
    }

    private val expected = floatArrayOf(
        38.2946f, 51.6963f, 73.5318f, 51.5014f, 56.0252f, 71.7366f, 41.5493f, 92.3655f, 70.7299f, 92.2041f,
    )

    private fun Turn.on(x: Float, y: Float) = floatArrayOf(a * x - b * y + left, b * x + a * y + top)

    @Test
    fun `a turned, scaled and shifted face is brought back exactly`() {
        val angle = 0.6f
        val points = FloatArray(10)
        for (i in 0 until 5) {
            val x = expected[2 * i]
            val y = expected[2 * i + 1]
            points[2 * i] = 3 * (cos(angle) * x - sin(angle) * y) + 500
            points[2 * i + 1] = 3 * (sin(angle) * x + cos(angle) * y) + 90
        }

        val turn = checkNotNull(alignment(points))

        assertEquals(1f / 3, turn.scale, 0.0001f)
        for (i in 0 until 5) {
            assertArrayEquals(
                floatArrayOf(expected[2 * i], expected[2 * i + 1]),
                turn.on(points[2 * i], points[2 * i + 1]),
                0.01f,
            )
        }
    }

    @Test
    fun `points that fall together, or are no numbers, cannot be aligned`() {
        assertNull(alignment(FloatArray(10) { 5f }))
        assertNull(alignment(FloatArray(10) { Float.NaN }))
        assertEquals(Float.MAX_VALUE, sideways(FloatArray(10) { 5f }))
    }

    @Test
    fun `a face from the side has its nose away from the middle`() {
        assertTrue(sideways(expected) < 0.05f)
        val side = expected.copyOf().also { it[4] = 80f }
        assertTrue(sideways(side) > 0.5f)
    }

    @Test
    fun `the room around a face is square, and moves inwards at the edge`() {
        val middle = roomAround(FoundFace(400f, 300f, 80f, 100f, 1f, FloatArray(10)), 1000, 800)
        assertEquals(160f, (middle.right - middle.left) * 1000, 0.01f)
        assertEquals(160f, (middle.bottom - middle.top) * 800, 0.01f)
        assertEquals(440f, (middle.left + middle.right) / 2 * 1000, 0.01f)

        val corner = roomAround(FoundFace(-10f, 0f, 80f, 100f, 1f, FloatArray(10)), 1000, 800)
        assertEquals(0f, corner.left, 0f)
        assertEquals(0f, corner.top, 0f)
        assertEquals(160f, corner.right * 1000, 0.01f)
    }

    @Test
    fun `tiles cover the picture to its edges and overlap`() {
        val tiles = tiles(2000, 1500, 1000)

        assertEquals(0 to 0, tiles.first())
        assertEquals(1000 to 500, tiles.last())
        for (starts in listOf(tiles.map { it.first }, tiles.map { it.second })) {
            assertTrue(starts.distinct().sorted().zipWithNext().all { (a, b) -> b - a <= 750 })
        }
        assertEquals(listOf(0 to 0), tiles(600, 400, 640))
    }

    @Test
    fun `a print survives being stored in bytes, and one that is no print is refused`() {
        val people = Lookalikes()
        val one = people.someone()
        val print = checkNotNull(Print.of(one))
        assertEquals(1f, print likeness print, 0.001f)
        assertEquals(0.6f, print likeness checkNotNull(Print.of(people.like(one, 0.6f))), 0.01f)
        assertEquals(1f, checkNotNull(Print.of(FloatArray(PRINT_SIZE) { one[it] * 25 })) likeness print, 0.001f)

        assertNotNull(Print.of(one))
        assertNull(Print.of(FloatArray(PRINT_SIZE)))
        assertNull(Print.of(FloatArray(PRINT_SIZE) { Float.NaN }))
        assertNull(Print.of(FloatArray(3) { 1f }))
    }
}

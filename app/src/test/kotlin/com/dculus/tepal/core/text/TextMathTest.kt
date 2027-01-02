package com.dculus.tepal.core.text

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

internal fun box(left: Number, top: Number, right: Number, bottom: Number) = Quad(
    Spot(left.toFloat(), top.toFloat()), Spot(right.toFloat(), top.toFloat()),
    Spot(right.toFloat(), bottom.toFloat()), Spot(left.toFloat(), bottom.toFloat()),
)

class TextMathTest {
    private val width = 200
    private val height = 160

    /** A finder's answer with a bar [long] by [high] around the middle, turned by [degrees]. */
    private fun bar(long: Float, high: Float, degrees: Double, sure: Float = 0.9f) = FloatArray(width * height) { at ->
        val x = at % width - 100
        val y = at / width - 80
        val turn = Math.toRadians(degrees)
        val along = x * cos(turn) + y * sin(turn)
        val across = y * cos(turn) - x * sin(turn)
        if (abs(along) <= long / 2 && abs(across) <= high / 2) sure else 0f
    }

    private fun near(expected: Float, actual: Float, by: Float = 2f) =
        assertTrue("$actual should be about $expected", abs(expected - actual) <= by)

    @Test
    fun `a level bar becomes a box let out on every side`() {
        val line = textBoxes(bar(100f, 10f, 0.0), width, height).single()
        // 1.4 times the area, shared out over the edge: 101 * 11 * 1.4 / 224 on each side.
        near(101 + 2 * 6.9f, line.length)
        near(11 + 2 * 6.9f, line.height)
        near(100f, line.middle.x, 1f)
        near(80f, line.middle.y, 1f)
        assertTrue(line.topLeft.x < line.topRight.x && line.topLeft.y < line.bottomLeft.y)
    }

    @Test
    fun `a slanting bar keeps its angle and size`() {
        for (degrees in listOf(-60.0, -30.0, 15.0, 40.0)) {
            val line = textBoxes(bar(100f, 12f, degrees), width, height).single()
            val angle = Math.toDegrees(
                kotlin.math.atan2((line.topRight.y - line.topLeft.y).toDouble(), (line.topRight.x - line.topLeft.x).toDouble()),
            )
            near(degrees.toFloat(), angle.toFloat(), 3f)
            near(115f, line.length, 5f)
            near(28f, line.height, 4f)
        }
    }

    @Test
    fun `a bar standing on end is read downwards`() {
        val line = textBoxes(bar(100f, 12f, 90.0), width, height).single()
        assertTrue(line.topRight.y > line.topLeft.y)
        // Its letters' tops are then on the right.
        assertTrue(line.topLeft.x > line.bottomLeft.x)
    }

    @Test
    fun `specks, thin lines and unsure places are no text`() {
        assertEquals(emptyList<Quad>(), textBoxes(bar(2f, 1f, 0.0), width, height))
        assertEquals(emptyList<Quad>(), textBoxes(bar(100f, 1f, 0.0), width, height))
        assertEquals(emptyList<Quad>(), textBoxes(bar(100f, 10f, 0.0, sure = 0.3f), width, height))
        assertEquals(emptyList<Quad>(), textBoxes(FloatArray(width * height) { Float.NaN }, width, height))
    }

    @Test
    fun `two bars are two boxes, and one that fills everything is fine`() {
        val two = FloatArray(width * height) { at -> if (at / width in 20..30 || at / width in 50..60) 0.9f else 0f }
        assertEquals(2, textBoxes(two, width, height).size)
        assertEquals(1, textBoxes(FloatArray(width * height) { 1f }, width, height).size)
    }

    @Test
    fun `a box that is nearly square is read along its level side`() {
        val line = Quad(Spot(40f, 0f), Spot(40f, 50f), Spot(0f, 50f), Spot(0f, 0f)).asLine()
        assertEquals(box(0, 0, 40, 50), line)
    }

    @Test
    fun `a box knows what is inside it, at any angle`() {
        val slanting = Quad(Spot(0f, 10f), Spot(10f, 0f), Spot(20f, 10f), Spot(10f, 20f))
        assertTrue(slanting.contains(10f, 10f))
        assertFalse(slanting.contains(1f, 1f))
        assertTrue(slanting.turned().contains(10f, 10f))
    }

    @Test
    fun `pieces cover everything and overlap by a quarter`() {
        assertEquals(listOf(0), pieces(900, 960))
        for (length in listOf(961, 1500, 1920, 5000)) {
            val starts = pieces(length, 960)
            assertEquals(0, starts.first())
            assertEquals(length - 960, starts.last())
            starts.zipWithNext { a, b -> assertTrue("$length: $a $b", b - a in 1..721) }
        }
    }

    private val letters = listOf("", "a", "b", " ")

    private fun answer(vararg steps: Pair<Int, Float>) = FloatArray(steps.size * letters.size).also { all ->
        steps.forEachIndexed { step, (letter, sure) -> all[step * letters.size + letter] = sure }
    }

    @Test
    fun `a letter over several steps is one letter, and a gap makes it two`() {
        val reading = spell(answer(1 to 0.9f, 1 to 0.5f, 0 to 1f, 1 to 0.7f, 3 to 0.8f, 2 to 0.6f), 6, letters)
        assertEquals("aa b", reading.text)
        assertEquals((0.9f + 0.7f + 0.8f + 0.6f) / 4, reading.confidence, 1e-5f)
    }

    @Test
    fun `nothing read is no text with no confidence`() {
        val reading = spell(answer(0 to 1f, 0 to 1f), 2, letters)
        assertEquals("", reading.text)
        assertEquals(0f, reading.confidence, 0f)
    }

    private fun ordered(vararg boxes: Pair<String, Quad>) =
        inReadingOrder(boxes.toList()) { it.second }.map { row -> row.map { it.first } }

    @Test
    fun `rows go down the page and across it`() {
        assertEquals(
            listOf(listOf("Tea", "20.00"), listOf("Total", "20.00 in all")),
            ordered(
                "20.00 in all" to box(300, 52, 400, 72),
                "Tea" to box(0, 0, 50, 20),
                "Total" to box(0, 50, 60, 70),
                "20.00" to box(300, 3, 350, 23),
            ),
        )
        assertEquals(emptyList<List<String>>(), ordered())
    }

    @Test
    fun `a page lying on its side or upside down is read as its words run`() {
        // Words run downwards, so the first row is the one furthest right.
        fun down(x: Int, from: Int, to: Int) =
            Quad(Spot(x + 20f, from.toFloat()), Spot(x + 20f, to.toFloat()), Spot(x.toFloat(), to.toFloat()), Spot(x.toFloat(), from.toFloat()))
        assertEquals(
            listOf(listOf("one", "two"), listOf("three")),
            ordered("three" to down(0, 0, 100), "two" to down(51, 200, 260), "one" to down(50, 0, 100)),
        )
        assertEquals(
            listOf(listOf("one"), listOf("two")),
            ordered("two" to box(0, 0, 100, 20).turned(), "one" to box(0, 50, 100, 70).turned()),
        )
    }
}

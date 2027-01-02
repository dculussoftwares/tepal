package com.dculus.tepal.core.describe

import java.io.File
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The numbers in `pieces_reference.txt` were made by Meta's own code for the model. */
@RunWith(RobolectricTestRunner::class)
class PiecesTest {
    private val pieces = Pieces(File("../describemodel/src/main/assets/describe/pieces.txt").readText())

    @Test
    fun `words are cut exactly as the model learnt them`() {
        val lines = checkNotNull(javaClass.getResource("/describe/pieces_reference.txt")).readText().trim().lines()
        assertTrue(lines.size > 50)
        for (line in lines) {
            val (text, numbers) = line.split('\t')
            val words = JSONArray("[$text]").getString(0)
            val expected = numbers.split(' ').map(String::toInt)
            assertEquals(words, expected + List(Pieces.LENGTH - expected.size) { 0 }, pieces.of(words).toList())
        }
    }

    @Test
    fun `anything can be typed`() {
        for (text in listOf("\uD83D", "\u0000", "a\uDC00b", "\u200B", "🏳️‍🌈".repeat(50), "'".repeat(200))) {
            assertEquals(Pieces.LENGTH, pieces.of(text).size)
        }
    }

    @Test(expected = IllegalStateException::class)
    fun `half a file is refused`() {
        Pieces("i n\nt h")
    }
}

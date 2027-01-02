package com.dculus.tepal.core.text

import kotlin.math.abs
import kotlin.math.max
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PageReaderTest {
    /** A line that is really on the page: what each script's reader makes of it, held the right way. */
    private class Real(val box: Quad, val readings: Map<Script, Reading>, val upsideDown: Boolean = false)

    private fun latin(box: Quad, text: String, sure: Float = 0.97f) = Real(box, mapOf(Script.Latin to Reading(text, sure)))

    private class FakePage(override val width: Int, override val height: Int, private val lines: List<Real>) : Page {
        val looks = mutableListOf<Triple<Float, Float, Float>>()
        val reads = mutableListOf<Script>()

        override fun look(left: Float, top: Float, side: Float): FloatArray {
            looks += Triple(left, top, side)
            val scale = FINDER_SIZE / side
            val map = FloatArray(FINDER_SIZE * FINDER_SIZE)
            for (line in lines) {
                // As a finder marks it: thinner than the line, and not at all when it is tiny or fills everything.
                val high = (line.box.bottomLeft.y - line.box.topLeft.y) * scale
                if (high < 6 || high > 600) continue
                val thin = high * 0.3f
                val x0 = ((line.box.topLeft.x - left) * scale + thin).toInt().coerceAtLeast(0)
                val x1 = ((line.box.topRight.x - left) * scale - thin).toInt().coerceAtMost(FINDER_SIZE - 1)
                val y0 = ((line.box.topLeft.y - top) * scale + thin).toInt().coerceAtLeast(0)
                val y1 = ((line.box.bottomLeft.y - top) * scale - thin).toInt().coerceAtMost(FINDER_SIZE - 1)
                for (y in y0..y1) for (x in x0..x1) map[y * FINDER_SIZE + x] = 0.9f
            }
            return map
        }

        override fun read(line: Quad, script: Script): Reading {
            reads += script
            val real = lines.firstOrNull { it.box.contains(line.middle.x, line.middle.y) } ?: return Reading("?", 0.3f)
            val turned = line.topRight.x < line.topLeft.x
            if (turned != real.upsideDown) return Reading("x", 0.4f)
            return real.readings[script] ?: Reading("~", 0.5f)
        }
    }

    private fun FakePage.text() = PageReader(this).read().map { row -> row.map { it.text } }

    @Test
    fun `lines are found, read and put in order`() {
        val page = FakePage(900, 700, listOf(latin(box(50, 200, 400, 240), "second"), latin(box(50, 50, 400, 90), "first")))
        assertEquals(listOf(listOf("first"), listOf("second")), page.text())
        assertEquals("one look is enough for a small photo", 1, page.looks.size)
    }

    @Test
    fun `boxes are in pixels of the photo, whatever size the finder saw`() {
        val at = box(1000, 1500, 2600, 1700)
        val line = PageReader(FakePage(3000, 2000, listOf(latin(at, "wide")))).read().single().single()
        assertTrue(abs(line.quad.middle.x - 1800) < 10 && abs(line.quad.middle.y - 1600) < 10)
    }

    @Test
    fun `small text in a large photo is found by looking closer, each line once`() {
        // 14 pixels high: gone when 3000 pixels become 960, and it crosses from one square into the next.
        val small = listOf(latin(box(1200, 1000, 1800, 1014), "small print"), latin(box(100, 2900, 500, 2914), "foot"))
        val page = FakePage(3000, 3000, small)
        assertEquals(listOf(listOf("small print"), listOf("foot")), page.text())
        assertTrue(page.looks.size > 4)
    }

    @Test
    fun `a large headline next to small print is not read twice`() {
        val page = FakePage(3000, 3000, listOf(latin(box(100, 100, 2900, 700), "HEADLINE"), latin(box(100, 1000, 700, 1040), "small")))
        assertEquals(listOf(listOf("HEADLINE"), listOf("small")), page.text())
    }

    @Test
    fun `letters that fill a small picture are found by stepping back`() {
        val page = FakePage(700, 500, listOf(latin(box(10, 10, 690, 490), "STOP")))
        assertEquals(listOf(listOf("STOP")), page.text())
        assertEquals(2, page.looks.size)
    }

    @Test
    fun `an upside down page is read, and the next lines are tried that way first`() {
        val words = listOf("one", "two", "three", "four", "five")
        val lines = words.mapIndexed { i, word ->
            Real(box(50, 50 + i * 80, 500, 90 + i * 80), mapOf(Script.Latin to Reading(word, 0.97f)), upsideDown = true)
        }
        val page = FakePage(900, 700, lines)
        assertEquals(words.reversed(), page.text().flatten())
        // All four readers for the first line, then only what worked.
        assertEquals(4 + 1 + 4, page.reads.size)
    }

    @Test
    fun `a line that looks fine from the wrong end follows the rest of the page`() {
        val lines = listOf("House of tea and cakes" to 700, "tea" to 300, "cake" to 300).mapIndexed { i, (word, right) ->
            Real(box(50, 50 + i * 80, right, 90 + i * 80), mapOf(Script.Latin to Reading(word, 0.97f)), upsideDown = true)
        }
        // The longest line is read first and is taken for good; the next ones are less lucky.
        val page = object : Page by FakePage(900, 700, lines) {
            val real = FakePage(900, 700, lines)
            override fun read(line: Quad, script: Script): Reading {
                val reading = real.read(line, script)
                return if (reading.text == "x" && line.length > 500) Reading("sesnoH", 0.84f) else reading
            }
        }
        assertEquals(listOf("cake", "tea", "House of tea and cakes"), PageReader(page).read().flatten().map { it.text })
    }

    @Test
    fun `another script gets its own reader, and stays with it`() {
        val tamil = List(4) { Real(box(50, 50 + it * 80, 500, 90 + it * 80), mapOf(Script.Tamil to Reading("தமிழ் $it", 0.96f))) }
        assertEquals(4, FakePage(900, 700, tamil).text().size)
    }

    @Test
    fun `where a page has Hindi, a line half in Latin is read with both`() {
        val hindi = mapOf(Script.Devanagari to Reading("नमस्ते दुनिया", 0.96f))
        val mixed = mapOf(Script.Latin to Reading("GST:", 0.95f), Script.Devanagari to Reading("कर GST:", 0.9f))
        val english = mapOf(Script.Latin to Reading("Thank you", 0.95f), Script.Devanagari to Reading("Thank you", 0.94f))
        val page = FakePage(
            900, 700,
            listOf(Real(box(50, 50, 600, 90), hindi), Real(box(50, 150, 500, 190), mixed), Real(box(50, 250, 500, 290), english)),
        )
        assertEquals(listOf("नमस्ते दुनिया", "कर GST:", "Thank you"), page.text().flatten())
    }

    @Test
    fun `patterns and unsure lines are left out, and cost less and less`() {
        val noise = List(60) { Real(box(20 + it % 6 * 150, 20 + it / 6 * 60, 130 + it % 6 * 150, 50 + it / 6 * 60), emptyMap()) }
        val page = FakePage(960, 700, noise)
        assertEquals(emptyList<List<String>>(), page.text())
        assertTrue("${page.reads.size}", page.reads.size <= 10 * 8 + 50)
    }

    @Test
    fun `a photo without text asks no reader`() {
        val page = FakePage(4000, 3000, emptyList())
        assertEquals(emptyList<List<String>>(), page.text())
        assertEquals(0, page.reads.size)
    }

    @Test
    fun `a very long screenshot and a thin strip are covered`() {
        val long = FakePage(1000, 8000, listOf(latin(box(100, 7800, 800, 7830), "the end")))
        assertEquals(listOf(listOf("the end")), long.text())
        assertEquals(8000f, long.looks.maxOf { max(it.second, 0f) + it.third }, 10f)
        assertEquals(emptyList<List<String>>(), FakePage(3000, 1, emptyList()).text())
    }

    @Test
    fun `it stops when it is told to`() {
        var checks = 0
        val page = FakePage(900, 700, List(5) { latin(box(50, 50 + it * 80, 500, 90 + it * 80), "line $it") })
        val stopped = runCatching { PageReader(page) { if (++checks == 3) error("stop") }.read() }
        assertEquals("stop", stopped.exceptionOrNull()?.message)
        assertEquals(1, page.reads.size)
    }

    @Test
    fun `short lines need more certainty, and signs alone are no text`() {
        assertTrue(worthShowing("Total", 0.81f))
        assertFalse(worthShowing("Total", 0.79f))
        assertFalse(worthShowing("I", 0.89f))
        assertTrue(worthShowing("42", 0.9f))
        assertFalse(worthShowing("—.", 0.99f))
    }

    @Test
    fun `Kannada that looks like Telugu is left out, Telugu is not`() {
        fun line(text: String, sure: Float) = ReadLine(box(0, 0, 10, 10), text, sure)
        val name = line("BMTC", 0.95f)
        val kannada = listOf(line("తెలుగు", 0.84f), line("తెలు", 0.82f), line("తె", 0.91f), name)
        assertEquals(listOf(name), withoutKannada(kannada))
        val telugu = listOf(line("తెలుగు", 0.95f), line("తెలు", 0.82f), line("తె", 0.94f), name)
        assertEquals(telugu, withoutKannada(telugu))
        assertEquals(listOf(name), withoutKannada(listOf(name)))
    }

    @Test
    fun `the rupee sign is put back where the Telugu reader sees it`() {
        assertEquals("Tea ₹80.00", withRupees("Tea 80.00", "Tea ₹80.00"))
        assertEquals("₹80.00", withRupees("780.00", "₹80.00"))
        assertEquals("कुल ₹1,240.00", withRupees("कुल र1,240.00", "PT ₹1,240.00"))
        assertEquals("₹ stays away from", "2 450", withRupees("2 450", "2 450"))
        // Amounts that do not agree stay as they were.
        assertEquals("1,234.00", withRupees("1,234.00", "₹1,284.00"))
        assertEquals("No. 1800", withRupees("No. 1800", "₹80"))
        assertEquals("Rice 5 ₹10 ₹50", withRupees("Rice 5 10 50", "Rice 5 ₹10 ₹50"))
    }

    @Test
    fun `only lines with a number and no sign are read again for it`() {
        fun real(text: String, telugu: String, row: Int) = Real(
            box(50, 50 + row * 80, 500, 90 + row * 80),
            mapOf(Script.Latin to Reading(text, 0.97f), Script.Telugu to Reading(telugu, 0.97f)),
        )
        val page = FakePage(900, 700, listOf(real("Tea", "Tea", 0), real("780.00", "₹80.00", 1), real("$5", "₹5", 2)))
        assertEquals(listOf("Tea", "₹80.00", "$5"), page.text().flatten())
        assertEquals(1, page.reads.count { it == Script.Telugu })
    }
}

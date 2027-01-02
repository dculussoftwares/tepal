package com.dculus.tepal.core.text

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** The writing each reader knows. All of them read English and numbers as well. */
internal enum class Script(val file: String, private val letters: CharRange?) {
    Latin("read_latin", null),
    Devanagari("read_devanagari", '\u0900'..'\u097F'),
    Tamil("read_tamil", '\u0B80'..'\u0BFF'),
    Telugu("read_telugu", '\u0C00'..'\u0C7F'),
    ;

    /** How many letters of [text] only this reader knows. */
    fun own(text: String): Int = if (letters == null) 0 else text.count { it in letters }
}

/** One photo, as the two kinds of model see it. Units are pixels of a picture of [width] by [height]. */
internal interface Page {
    val width: Int
    val height: Int

    /**
     * How surely each pixel belongs to a line of text, in the square of [side] from [left], [top], which may reach
     * beyond the photo. [FINDER_SIZE] rows of as many numbers. The next call may write over them.
     */
    fun look(left: Float, top: Float, side: Float): FloatArray

    fun read(line: Quad, script: Script): Reading
}

internal class ReadLine(val quad: Quad, val text: String, val confidence: Float)

/** Finds and reads the lines of a [page]. Calls [check] often, which may throw to end it. */
internal class PageReader(private val page: Page, private val check: () -> Unit = {}) {
    private class Try(val quad: Quad, val script: Script, val reading: Reading)

    private val scripts = Script.entries.toMutableList()
    private var upsideDown = false

    /** Rows of lines in reading order. */
    fun read(): List<List<ReadLine>> {
        val found = find().sortedByDescending { it.length }.take(MOST_LINES)
        var good = 0
        var poor = 0
        val first = found.map { box ->
            // Patterns, and writing no reader knows, look like text to the finder. They are not worth every attempt.
            val best = best(box, thorough = poor < 10 + 2 * good)
            if (best.reading.confidence >= FAIR) good++ else poor++
            best
        }
        val lines = withSecondScript(theSameWayUp(first)).map(::withRupees)
            .map { ReadLine(it.quad, it.reading.text, it.reading.confidence) }
            .filter { worthShowing(it.text, it.confidence) }
        return inReadingOrder(withoutKannada(lines), ReadLine::quad)
    }

    /** Reads [box] until a reader is sure of it: the one that did well last, the others, then from the other end. */
    private fun best(box: Quad, thorough: Boolean): Try {
        val ways = buildList {
            add(if (upsideDown) box.turned() else box)
            if (thorough) {
                add(if (upsideDown) box else box.turned())
                // A single tall letter is not a line standing on end.
                if (box.length < box.height * SHORT) add(box.quarter().asUpright())
            }
        }
        var best: Try? = null
        for (way in ways) {
            for (script in if (thorough) scripts.toList() else scripts.take(1)) {
                check()
                val reading = page.read(way, script)
                if (best == null || reading.confidence > best.reading.confidence) best = Try(way, script, reading)
                if (reading.confidence >= CERTAIN) break
            }
            if (best!!.reading.confidence >= FAIR) break
        }
        val sure = checkNotNull(best)
        if (sure.reading.confidence >= CERTAIN && sure.reading.text.length >= 3 && sure.quad != ways.getOrNull(2)) {
            upsideDown = sure.quad != box
        }
        return sure
    }

    /**
     * Letters such as o, s and n can make a line look well read from the wrong end. The other lines of the page know
     * better: one that runs against them is read again the other way.
     */
    private fun theSameWayUp(lines: List<Try>): List<Try> {
        val sure = lines.filter { it.reading.confidence >= CERTAIN }
        val x = sure.map { it.quad.topRight.x - it.quad.topLeft.x }.sum()
        val y = sure.map { it.quad.topRight.y - it.quad.topLeft.y }.sum()
        return lines.map { line ->
            val against = with(line.quad) { (topRight.x - topLeft.x) * x + (topRight.y - topLeft.y) * y } < 0
            if (!against) return@map line
            check()
            val other = page.read(line.quad.turned(), line.script)
            if (other.confidence > line.reading.confidence) Try(line.quad.turned(), line.script, other) else line
        }
    }

    /**
     * A line in two scripts can look fine to the Latin reader, which leaves out what it does not know. So where a page
     * has Indian letters, the reader that knows them gets a say on every line.
     */
    private fun withSecondScript(lines: List<Try>): List<Try> {
        val votes = Script.entries.associateWith { script ->
            lines.sumOf { if (it.script == script && it.reading.confidence >= LIKELY) script.own(it.reading.text) else 0 }
        }
        val (script, count) = votes.maxBy { it.value }
        if (count < 3) return lines
        return lines.map { line ->
            if (line.script == script) return@map line
            check()
            val other = page.read(line.quad, script)
            if (script.own(other.text) >= 2 && other.confidence >= line.reading.confidence - 0.1f) Try(line.quad, script, other) else line
        }
    }

    /** Only the Telugu reader knows the sign ₹: the others leave it out, or take it for a digit and make ₹80 into 780. */
    private fun withRupees(line: Try): Try {
        // Between Tamil words the Tamil reader means the rupee by it.
        val text = if (line.script.own(line.reading.text) > 0) line.reading.text.replace('¥', '₹') else line.reading.text
        val asked = line.script != Script.Telugu && line.reading.confidence >= FAIR && text.any { it in '0'..'9' }
        if (!asked || text.any { it in "₹$€£" }) return Try(line.quad, line.script, Reading(text, line.reading.confidence))
        check()
        val other = page.read(line.quad, Script.Telugu)
        // The words may be in letters that it gets wrong, so only the amounts are taken, and they must agree.
        if (other.confidence < 0.7f) return line
        return Try(line.quad, line.script, Reading(withRupees(text, other.text), line.reading.confidence))
    }

    private fun find(): List<Quad> {
        val longest = max(page.width, page.height).toFloat()
        // A small picture is made larger, but not more than twice.
        val side = max(longest, FINDER_SIZE / 2f)
        val whole = boxes(side)
        // Letters that fill the picture are too large for the finder: step back and look again.
        if (whole.isEmpty() && longest <= FINDER_SIZE * 1.25f) return boxes(side * 2)
        val scale = FINDER_SIZE / side
        val heights = whole.map { it.height * scale }.sorted()
        if (longest <= FINDER_SIZE * 1.25f || heights.isNotEmpty() && heights[heights.size / 4] >= SMALL) return whole
        val near = closer(longest)
        // What is cut into pieces by looking closer is taken from the first look.
        val large = whole.filter { it.height * scale >= LARGE }
        return large + near.filterNot { box -> large.any { it.contains(box.middle.x, box.middle.y) } }
    }

    private fun boxes(side: Float): List<Quad> {
        check()
        val scale = FINDER_SIZE / side
        val width = (page.width * scale).roundToInt().coerceIn(1, FINDER_SIZE)
        val height = (page.height * scale).roundToInt().coerceIn(1, FINDER_SIZE)
        val map = page.look(0f, 0f, side)
        val part = FloatArray(width * height)
        for (y in 0 until height) map.copyInto(part, y * width, y * FINDER_SIZE, y * FINDER_SIZE + width)
        return textBoxes(part, width, height).map { it.scaled(1 / scale, 1 / scale) }
    }

    /**
     * Looks at overlapping squares and puts the answers together before boxes are made of them, so that a line which
     * crosses from one into the next is still one line.
     */
    private fun closer(longest: Float): List<Quad> {
        val side = max(FINDER_SIZE.toFloat(), min(longest / 2, min(page.width, page.height) * 4 / 3f))
        val scale = FINDER_SIZE / side
        val width = (page.width * scale).roundToInt().coerceAtLeast(1)
        val height = (page.height * scale).roundToInt().coerceAtLeast(1)
        val all = FloatArray(width * height)
        for (top in pieces(height, FINDER_SIZE)) for (left in pieces(width, FINDER_SIZE)) {
            check()
            val map = page.look(left / scale, top / scale, side)
            // At its edge the finder guesses. The next square sees that part whole.
            val fromX = if (left == 0) 0 else EDGE
            val fromY = if (top == 0) 0 else EDGE
            val toX = if (left + FINDER_SIZE >= width) width - left else FINDER_SIZE - EDGE
            val toY = if (top + FINDER_SIZE >= height) height - top else FINDER_SIZE - EDGE
            for (y in fromY until toY) for (x in fromX until toX) {
                val at = (top + y) * width + left + x
                all[at] = max(all[at], map[y * FINDER_SIZE + x])
            }
        }
        return textBoxes(all, width, height).map { it.scaled(1 / scale, 1 / scale) }
    }

    private companion object {
        // How sure a reader is: 99 of 100 lines in its own script are above LIKELY, and nine of ten above CERTAIN.
        // In a script it does not know it is usually below 0.75.
        const val CERTAIN = 0.9f
        const val LIKELY = 0.85f
        const val FAIR = 0.8f

        /** More lines than a full page has. */
        const val MOST_LINES = 400

        /** In pixels of the finder's picture: below the first, it is worth looking closer; above the second, not. */
        const val SMALL = 20f
        const val LARGE = 32f
        const val EDGE = 24

        const val SHORT = 2.5f
    }
}

/** Turned by half if it is upside down. */
private fun Quad.asUpright(): Quad = if (topRight.x < topLeft.x) turned() else this

/** False for what was most likely no text, or text that no reader knows. */
internal fun worthShowing(text: String, confidence: Float): Boolean {
    val letters = text.count { it.isLetterOrDigit() }
    return letters > 0 && confidence >= if (letters <= 2) 0.9f else 0.8f
}

/**
 * Kannada looks like Telugu, and the Telugu reader gets it wrong while being fairly sure. On a page of Telugu half of
 * the lines are above 0.94, on one of Kannada half are below 0.84.
 */
internal fun withoutKannada(lines: List<ReadLine>): List<ReadLine> {
    val telugu = lines.filter { Script.Telugu.own(it.text) > 0 }
    if (telugu.isEmpty()) return lines
    val usual = telugu.map { it.confidence }.sorted()[telugu.size / 2]
    return if (usual >= 0.89f) lines else lines - telugu.toSet()
}

private const val AMOUNT = """\d(?:[\d,.]*\d)?"""
private val RUPEES = Regex("₹ ?($AMOUNT)")

/** [text] with a ₹ before each amount that has one in [other], in place of what was read instead of the sign. */
internal fun withRupees(text: String, other: String): String =
    RUPEES.findAll(other).map { it.groupValues[1] }.fold(text) { now, amount ->
        val misread = Regex("""(?<![^\s:(\-])(?:[\d¥{]|[रऱ¥{] )?[रऱ]?""" + Regex.escape(amount) + """(?!\d)""")
        misread.replaceFirst(now, Regex.escapeReplacement("₹$amount"))
    }

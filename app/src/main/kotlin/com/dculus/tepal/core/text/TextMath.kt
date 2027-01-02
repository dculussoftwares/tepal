package com.dculus.tepal.core.text

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Side of the square picture the finder looks at. */
internal const val FINDER_SIZE = 960

data class Spot(val x: Float, val y: Float)

/**
 * Four corners of a line of text, seen the way it is read: where its first letter starts at the top, then clockwise. For
 * text that lies on its side, [topLeft] is not the corner nearest the photo's own top left.
 */
data class Quad(val topLeft: Spot, val topRight: Spot, val bottomRight: Spot, val bottomLeft: Spot) {
    val middle: Spot
        get() = Spot(
            (topLeft.x + topRight.x + bottomRight.x + bottomLeft.x) / 4,
            (topLeft.y + topRight.y + bottomRight.y + bottomLeft.y) / 4,
        )

    /** Along the words, and across them. */
    val length: Float get() = ((topLeft to topRight).size + (bottomLeft to bottomRight).size) / 2
    val height: Float get() = ((topLeft to bottomLeft).size + (topRight to bottomRight).size) / 2

    fun contains(x: Float, y: Float): Boolean {
        val corners = corners
        var left = false
        var right = false
        for (i in corners.indices) {
            val from = corners[i]
            val to = corners[(i + 1) % corners.size]
            val side = (to.x - from.x) * (y - from.y) - (to.y - from.y) * (x - from.x)
            if (side > 0) left = true
            if (side < 0) right = true
        }
        return !(left && right)
    }

    /** The same box, read from the other end. */
    fun turned() = Quad(bottomRight, bottomLeft, topLeft, topRight)

    /** The same box, read along its other side. */
    fun quarter() = Quad(topRight, bottomRight, bottomLeft, topLeft)

    fun scaled(across: Float, down: Float): Quad {
        fun Spot.scaled() = Spot(x * across, y * down)
        return Quad(topLeft.scaled(), topRight.scaled(), bottomRight.scaled(), bottomLeft.scaled())
    }

    val corners: List<Spot> get() = listOf(topLeft, topRight, bottomRight, bottomLeft)
}

private val Pair<Spot, Spot>.size: Float get() = hypot(second.x - first.x, second.y - first.y)

/**
 * The boxes in the finder's answer, which says for each pixel how surely it is the middle of a line. The finder is
 * taught to mark lines thinner than they are, so that neighbours stay apart; every box is let out again.
 */
internal fun textBoxes(map: FloatArray, width: Int, height: Int): List<Quad> {
    val boxes = ArrayList<Quad>()
    val seen = BooleanArray(width * height)
    var waiting = IntArray(1024)
    val firstOf = IntArray(height)
    val lastOf = IntArray(height)
    for (start in 0 until width * height) {
        if (seen[start] || !(map[start] > MARKED)) continue
        // Everything that hangs together with this pixel, corners included.
        var count = 1
        var pixels = 0
        var sum = 0f
        var top = start / width
        var bottom = top
        firstOf[top] = start % width
        lastOf[top] = start % width
        seen[start] = true
        waiting[0] = start
        while (count > 0) {
            val at = waiting[--count]
            val x = at % width
            val y = at / width
            pixels++
            sum += map[at]
            while (y < top) firstOf[--top] = Int.MAX_VALUE.also { lastOf[top] = -1 }
            while (y > bottom) firstOf[++bottom] = Int.MAX_VALUE.also { lastOf[bottom] = -1 }
            if (x < firstOf[y]) firstOf[y] = x
            if (x > lastOf[y]) lastOf[y] = x
            for (ny in max(0, y - 1)..min(height - 1, y + 1)) for (nx in max(0, x - 1)..min(width - 1, x + 1)) {
                val next = ny * width + nx
                if (seen[next] || !(map[next] > MARKED)) continue
                seen[next] = true
                if (count == waiting.size) waiting = waiting.copyOf(count * 2)
                waiting[count++] = next
            }
        }
        if (pixels < SMALLEST_AREA || sum / pixels < SURE) continue
        // The ends of each row are all that the outline needs.
        val ends = ArrayList<Spot>()
        for (y in top..bottom) {
            ends += Spot(firstOf[y].toFloat(), y.toFloat())
            if (lastOf[y] != firstOf[y]) ends += Spot(lastOf[y].toFloat(), y.toFloat())
        }
        smallestBox(ends)?.let { boxes += it.asLine() }
    }
    return boxes
}

/** The smallest box, at any angle, around [points], made larger all round for what the finder leaves out. */
private fun smallestBox(points: List<Spot>): Quad? {
    val outline = outline(points)
    var best: Quad? = null
    var bestArea = Float.MAX_VALUE
    for (i in outline.indices) {
        val from = outline[i]
        val to = outline[(i + 1) % outline.size]
        val size = (from to to).size
        // One pixel, or a row of them, has no outline to follow.
        val ux = if (size > 0) (to.x - from.x) / size else 1f
        val uy = if (size > 0) (to.y - from.y) / size else 0f
        var left = Float.MAX_VALUE
        var right = -Float.MAX_VALUE
        var top = Float.MAX_VALUE
        var bottom = -Float.MAX_VALUE
        for (p in outline) {
            val along = p.x * ux + p.y * uy
            val across = p.y * ux - p.x * uy
            left = min(left, along)
            right = max(right, along)
            top = min(top, across)
            bottom = max(bottom, across)
        }
        // A pixel is as wide as it is, not a point.
        val long = right - left + 1
        val high = bottom - top + 1
        if (long * high >= bestArea) continue
        bestArea = long * high
        if (min(long, high) < THINNEST) {
            best = null
            continue
        }
        val more = long * high * LET_OUT / (2 * (long + high)) + 0.5f
        fun corner(along: Float, across: Float) = Spot(along * ux - across * uy, along * uy + across * ux)
        best = Quad(
            corner(left - more, top - more), corner(right + more, top - more),
            corner(right + more, bottom + more), corner(left - more, bottom + more),
        )
    }
    return best
}

/** The corners of the tightest outline around [points], in order. */
private fun outline(points: List<Spot>): List<Spot> {
    val sorted = points.sortedWith(compareBy(Spot::x, Spot::y))
    if (sorted.size < 3) return sorted
    fun half(from: List<Spot>): List<Spot> {
        val kept = ArrayList<Spot>()
        for (p in from) {
            while (kept.size > 1) {
                val a = kept[kept.size - 2]
                val b = kept.last()
                if ((b.x - a.x) * (p.y - a.y) - (b.y - a.y) * (p.x - a.x) > 0) break
                kept.removeAt(kept.lastIndex)
            }
            kept += p
        }
        return kept.dropLast(1)
    }
    return half(sorted) + half(sorted.asReversed())
}

/**
 * Turns the corners so that the box is read along its long side, from left to right, or downwards when it stands on
 * end. A box that is nearly square is read along the side that is more level.
 */
internal fun Quad.asLine(): Quad {
    val across = (topLeft to topRight).size
    val down = (topLeft to bottomLeft).size
    val level = abs(topRight.y - topLeft.y) <= abs(topRight.x - topLeft.x)
    val along = if (max(across, down) < min(across, down) * NEARLY_SQUARE) level else across >= down
    val line = if (along) this else quarter()
    val x = line.topRight.x - line.topLeft.x
    val y = line.topRight.y - line.topLeft.y
    val backwards = if (abs(x) >= abs(y) * 0.5f) x < 0 else y < 0
    return if (backwards) line.turned() else line
}

/** Where pieces of [side] pixels start so that they cover [length] and share at least a quarter with the next one. */
internal fun pieces(length: Int, side: Int): List<Int> {
    if (length <= side) return listOf(0)
    val steps = ceil((length - side) / (side * 0.75f)).toInt()
    return List(steps + 1) { (it * (length - side).toFloat() / steps).roundToInt() }
}

/** What a reader made of a line, and how sure it is, from 0 to 1. */
internal class Reading(val text: String, val confidence: Float)

/**
 * Puts a reader's answer together. It holds, for each of [steps] narrow strips of the line, how surely it shows each of
 * [letters]; the first stands for none. A letter that goes on over several strips is one letter.
 */
internal fun spell(answer: FloatArray, steps: Int, letters: List<String>): Reading {
    val text = StringBuilder()
    var sum = 0f
    var count = 0
    var before = 0
    for (step in 0 until steps) {
        val row = step * letters.size
        var best = 0
        for (i in 1 until letters.size) if (answer[row + i] > answer[row + best]) best = i
        if (best != before && best != 0) {
            text.append(letters[best])
            sum += answer[row + best]
            count++
        }
        before = best
    }
    return Reading(text.toString().trim(), if (count == 0) 0f else sum / count)
}

/** A line by where its middle is along the words and across them. */
private class Placed<T>(val line: T, val along: Float, val across: Float, val height: Float)

private class Row<T>(first: Placed<T>) {
    val lines = arrayListOf(first)
    val across get() = lines.map { it.across }.average().toFloat()
    val height get() = lines.map { it.height }.average().toFloat()
}

/** Rows from top to bottom, each from left to right, as seen by somebody who holds the page the right way up. */
internal fun <T> inReadingOrder(lines: List<T>, quad: (T) -> Quad): List<List<T>> {
    if (lines.isEmpty()) return emptyList()
    // Which way the words run, long lines counting for more.
    var x = 0f
    var y = 0f
    for (line in lines) with(quad(line)) {
        x += topRight.x - topLeft.x
        y += topRight.y - topLeft.y
    }
    val size = hypot(x, y)
    val ux = if (size > 0) x / size else 1f
    val uy = if (size > 0) y / size else 0f

    val placed = lines.map { line ->
        val quad = quad(line)
        val middle = quad.middle
        Placed(line, middle.x * ux + middle.y * uy, middle.y * ux - middle.x * uy, quad.height)
    }.sortedBy { it.across }
    val rows = ArrayList<Row<T>>()
    for (line in placed) {
        val row = rows.lastOrNull()
        if (row != null && abs(line.across - row.across) < min(line.height, row.height) / 2) row.lines += line else rows += Row(line)
    }
    return rows.map { row -> row.lines.sortedBy { it.along }.map { it.line } }
}

// From the finder's own settings file.
private const val MARKED = 0.2f
private const val SURE = 0.4f
private const val LET_OUT = 1.4f

// In pixels of the finder's picture. Less than this is noise.
private const val SMALLEST_AREA = 6
private const val THINNEST = 3f

private const val NEARLY_SQUARE = 1.5f
